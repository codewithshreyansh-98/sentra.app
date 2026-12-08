package com.example.voice

import android.Manifest
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.example.data.local.PreferencesManager
import com.example.data.model.UserProfile
import com.example.notifications.SentraNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

data class VoiceGuardStatus(
    val isServiceActive: Boolean = false,
    val isListeningNow: Boolean = false,
    val speechRecognitionAvailable: Boolean = true,
    val lastHeardText: String = "",
    val errorMessage: String? = null
)

object VoiceSosBus {
    private val _status = MutableStateFlow(VoiceGuardStatus())
    val status: StateFlow<VoiceGuardStatus> = _status.asStateFlow()

    private val _phraseMatchedEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val phraseMatchedEvents: SharedFlow<String> = _phraseMatchedEvents.asSharedFlow()

    fun updateStatus(transform: (VoiceGuardStatus) -> VoiceGuardStatus) {
        _status.value = transform(_status.value)
    }

    fun emitPhraseMatched(transcript: String) {
        _phraseMatchedEvents.tryEmit(transcript)
    }

    fun matchesPhrase(transcript: String, targetPhrase: String): Boolean {
        val normTranscript = normalize(transcript)
        val normTarget = normalize(targetPhrase)
        if (normTranscript.isEmpty() || normTarget.isEmpty()) return false
        return normTranscript.contains(normTarget)
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.getDefault())
            .replace(Regex("[^a-z0-9\\p{L}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}

class VoiceSosService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferencesManager: PreferencesManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentPhrase: String = UserProfile.DEFAULT_VOICE_PHRASE
    private var currentLanguage: String = "en-IN"
    private var isStopping = false
    private var lastTriggerMillis = 0L

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopGuardService()
            return START_NOT_STICKY
        }

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPermission) {
            VoiceSosBus.updateStatus {
                it.copy(
                    isServiceActive = false,
                    isListeningNow = false,
                    errorMessage = "Microphone permission is required for Voice SOS."
                )
            }
            stopSelf()
            return START_NOT_STICKY
        }

        currentPhrase = intent?.getStringExtra(EXTRA_PHRASE)?.takeIf { it.isNotBlank() }
            ?: UserProfile.DEFAULT_VOICE_PHRASE
        currentLanguage = intent?.getStringExtra(EXTRA_LANGUAGE)?.takeIf { it.isNotBlank() }
            ?: "en-IN"

        val stopIntent = PendingIntent.getService(
            this,
            201,
            Intent(this, VoiceSosService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = SentraNotificationHelper.buildVoiceServiceNotification(
            this,
            phrase = currentPhrase,
            stopPendingIntent = stopIntent
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                SentraNotificationHelper.NOTIFICATION_ID_VOICE_SERVICE,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(SentraNotificationHelper.NOTIFICATION_ID_VOICE_SERVICE, notification)
        }

        serviceScope.launch {
            preferencesManager.setVoiceServiceRunning(true)
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            VoiceSosBus.updateStatus {
                it.copy(
                    isServiceActive = false,
                    isListeningNow = false,
                    speechRecognitionAvailable = false,
                    errorMessage = "Speech recognition service is unavailable on this device. Use manual SOS."
                )
            }
            stopGuardService()
            return START_NOT_STICKY
        }

        VoiceSosBus.updateStatus {
            it.copy(
                isServiceActive = true,
                speechRecognitionAvailable = true,
                errorMessage = null
            )
        }

        mainHandler.post { startListeningLoop() }
        return START_STICKY
    }

    private fun startListeningLoop() {
        if (isStopping) return
        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    VoiceSosBus.updateStatus { it.copy(isListeningNow = true, errorMessage = null) }
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    VoiceSosBus.updateStatus { it.copy(isListeningNow = false) }
                }

                override fun onError(error: Int) {
                    VoiceSosBus.updateStatus { it.copy(isListeningNow = false) }
                    if (!isStopping) {
                        val delay = when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                VoiceSosBus.updateStatus {
                                    it.copy(errorMessage = "Microphone permission denied.")
                                }
                                stopGuardService()
                                return
                            }
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1200L
                            else -> 650L
                        }
                        mainHandler.postDelayed({ startListeningLoop() }, delay)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    handleTranscripts(matches)
                    if (!isStopping) {
                        mainHandler.postDelayed({ startListeningLoop() }, 350L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    handleTranscripts(matches)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLanguage)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer.startListening(recIntent)
        } catch (e: Exception) {
            VoiceSosBus.updateStatus {
                it.copy(
                    isListeningNow = false,
                    errorMessage = e.localizedMessage ?: "Voice listener encountered an error."
                )
            }
        }
    }

    private fun handleTranscripts(matches: List<String>) {
        val top = matches.firstOrNull().orEmpty()
        if (top.isNotBlank()) {
            VoiceSosBus.updateStatus { it.copy(lastHeardText = top) }
        }
        val matched = matches.firstOrNull { VoiceSosBus.matchesPhrase(it, currentPhrase) }
        if (matched != null) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerMillis > 12_000L) {
                lastTriggerMillis = now
                VoiceSosBus.emitPhraseMatched(matched)
            }
        }
    }

    private fun stopGuardService() {
        isStopping = true
        mainHandler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        serviceScope.launch {
            preferencesManager.setVoiceServiceRunning(false)
        }
        VoiceSosBus.updateStatus { it.copy(isServiceActive = false, isListeningNow = false) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isStopping = true
        mainHandler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        serviceScope.cancel()
        VoiceSosBus.updateStatus { it.copy(isServiceActive = false, isListeningNow = false) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.voice.ACTION_START"
        const val ACTION_STOP = "com.example.voice.ACTION_STOP"
        const val EXTRA_PHRASE = "extra_phrase"
        const val EXTRA_LANGUAGE = "extra_language"

        fun start(context: Context, phrase: String, language: String) {
            val intent = Intent(context, VoiceSosService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PHRASE, phrase)
                putExtra(EXTRA_LANGUAGE, language)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, VoiceSosService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}

class SentraVoiceAssistantHelper(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var activeRecognizer: SpeechRecognizer? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
            }
        } catch (_: Exception) {
            ttsReady = false
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun speak(text: String, languageTag: String) {
        if (!ttsReady || text.isBlank()) return
        try {
            tts?.language = Locale.forLanguageTag(languageTag)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sentra_ai_tts")
        } catch (_: Exception) {
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun listenOnce(
        languageTag: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isSpeechRecognitionAvailable()) {
            onError("Speech recognition service is unavailable on this device.")
            return
        }
        try {
            activeRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            activeRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected. Try speaking clearly."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out. Please try again."
                        else -> "Speech recognition error (code $error)."
                    }
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (text.isBlank()) {
                        onError("Could not recognize speech. Please try again.")
                    } else {
                        onResult(text)
                    }
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Unable to start speech recognition.")
        }
    }

    fun release() {
        try {
            activeRecognizer?.destroy()
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
    }
}
