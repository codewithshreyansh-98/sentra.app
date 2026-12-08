package com.example.data.remote

import android.util.Log
import com.example.data.model.LocationSnapshot
import com.example.data.model.LocationStatus
import com.example.data.model.PoliceStation
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

class SentraAiRepository {

    companion object {
        private const val TAG = "SentraAiRepo"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private fun buildSystemInstruction(): Content = content {
        text(
            """
            You are SENTRA AI, a calm, supportive, concise personal safety companion inside the SENTRA Android app.
            Rules you must strictly follow:
            1. Keep answers clear, practical, calm, and easy to scan under stress.
            2. Respect the user's preferred language if specified in context.
            3. NEVER pretend to be a police officer, doctor, paramedic, or official emergency dispatcher.
            4. NEVER claim that you or SENTRA have contacted anyone, sent an SMS, or dispatched police unless the user confirms it in the app.
            5. NEVER invent GPS coordinates, addresses, police station names, or phone numbers. Only cite location or station facts explicitly provided in the app context; otherwise advise checking the Explore tab or calling 112.
            6. If the user expresses immediate danger, immediately remind them to use the manual SOS button or dial 112 (India's national emergency number) or local emergency services right away.
            7. Explain SENTRA's real features accurately: press-and-hold SOS creates an incident, captures GPS when permitted, prepares an alert message, and opens Android's native SMS composer or system share sheet for user confirmation; Voice SOS uses a user-enabled foreground microphone service with a persistent notification.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = buildSystemInstruction()
        )

    private val primaryModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamSafetyReply(
        userPrompt: String,
        historyPairs: List<Pair<Boolean, String>>,
        preferredLanguage: String,
        location: LocationSnapshot,
        nearestStation: PoliceStation?,
        trustedContactCount: Int
    ): Flow<String> = flow {
        val contextHeader = buildString {
            append("[App Context — do not invent beyond these facts] ")
            append("PreferredLanguage=$preferredLanguage; ")
            append("TrustedContactsConfigured=$trustedContactCount; ")
            if (location.status == LocationStatus.CAPTURED && location.latitude != null && location.longitude != null) {
                append("CurrentLocation=${location.readableAddress ?: "${location.latitude},${location.longitude}"}; ")
            } else {
                append("CurrentLocation=Unavailable(${location.status.name}); ")
            }
            if (nearestStation != null) {
                append("NearestDiscoveredStation=${nearestStation.name} (${nearestStation.address}, ~${nearestStation.distanceMeters.toInt()}m")
                if (!nearestStation.phoneNumber.isNullOrBlank()) {
                    append(", phone=${nearestStation.phoneNumber}")
                }
                append("); ")
            }
            append("EmergencyNumberIndia=112.\n\n")
        }

        val chatHistory = historyPairs.map { (isUser, text) ->
            content(if (isUser) "user" else "model") { text(text) }
        }

        val finalPrompt = contextHeader + userPrompt
        val fullResponse = runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(finalPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullResponse.isBlank()) {
            throw IllegalStateException("SENTRA AI returned an empty response. Please try again.")
        }
    }
}
