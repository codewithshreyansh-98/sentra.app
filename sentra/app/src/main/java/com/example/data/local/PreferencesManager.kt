package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sentraDataStore: DataStore<Preferences> by preferencesDataStore(name = "sentra_preferences")

data class LocalSafetyPrefs(
    val voiceSosEnabled: Boolean = false,
    val voiceServiceRunning: Boolean = false,
    val voicePhrase: String = UserProfile.DEFAULT_VOICE_PHRASE,
    val preferredLanguage: String = "en-IN",
    val aiSpokenResponses: Boolean = false,
    val locationSharingEnabled: Boolean = true,
    val customEmergencyMessage: String = UserProfile.DEFAULT_SOS_TEMPLATE,
    val checkInReminderMinutes: Long = 30L,
    val activeIncidentId: String? = null
)

class PreferencesManager(context: Context) {
    private val dataStore = context.applicationContext.sentraDataStore

    private object Keys {
        val VOICE_SOS_ENABLED = booleanPreferencesKey("voice_sos_enabled")
        val VOICE_SERVICE_RUNNING = booleanPreferencesKey("voice_service_running")
        val VOICE_PHRASE = stringPreferencesKey("voice_phrase")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val AI_SPOKEN_RESPONSES = booleanPreferencesKey("ai_spoken_responses")
        val LOCATION_SHARING_ENABLED = booleanPreferencesKey("location_sharing_enabled")
        val CUSTOM_SOS_MESSAGE = stringPreferencesKey("custom_sos_message")
        val CHECKIN_REMINDER_MINUTES = longPreferencesKey("checkin_reminder_minutes")
        val ACTIVE_INCIDENT_ID = stringPreferencesKey("active_incident_id")
    }

    val prefsFlow: Flow<LocalSafetyPrefs> = dataStore.data.map { prefs ->
        LocalSafetyPrefs(
            voiceSosEnabled = prefs[Keys.VOICE_SOS_ENABLED] ?: false,
            voiceServiceRunning = prefs[Keys.VOICE_SERVICE_RUNNING] ?: false,
            voicePhrase = prefs[Keys.VOICE_PHRASE] ?: UserProfile.DEFAULT_VOICE_PHRASE,
            preferredLanguage = prefs[Keys.PREFERRED_LANGUAGE] ?: "en-IN",
            aiSpokenResponses = prefs[Keys.AI_SPOKEN_RESPONSES] ?: false,
            locationSharingEnabled = prefs[Keys.LOCATION_SHARING_ENABLED] ?: true,
            customEmergencyMessage = prefs[Keys.CUSTOM_SOS_MESSAGE] ?: UserProfile.DEFAULT_SOS_TEMPLATE,
            checkInReminderMinutes = prefs[Keys.CHECKIN_REMINDER_MINUTES] ?: 30L,
            activeIncidentId = prefs[Keys.ACTIVE_INCIDENT_ID]?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun getSnapshot(): LocalSafetyPrefs = prefsFlow.first()

    suspend fun syncFromProfile(profile: UserProfile) {
        dataStore.edit { prefs ->
            prefs[Keys.VOICE_SOS_ENABLED] = profile.voiceSosEnabled
            prefs[Keys.VOICE_PHRASE] = profile.voicePhrase.ifBlank { UserProfile.DEFAULT_VOICE_PHRASE }
            prefs[Keys.PREFERRED_LANGUAGE] = profile.preferredLanguage.ifBlank { "en-IN" }
            prefs[Keys.AI_SPOKEN_RESPONSES] = profile.aiSpokenResponsesEnabled
            prefs[Keys.LOCATION_SHARING_ENABLED] = profile.locationSharingEnabled
            prefs[Keys.CUSTOM_SOS_MESSAGE] = profile.customEmergencyMessage.ifBlank { UserProfile.DEFAULT_SOS_TEMPLATE }
            prefs[Keys.CHECKIN_REMINDER_MINUTES] = profile.checkInReminderMinutes.coerceIn(5L, 1440L)
        }
    }

    suspend fun setVoiceSosConfig(enabled: Boolean, phrase: String, language: String) {
        dataStore.edit { prefs ->
            prefs[Keys.VOICE_SOS_ENABLED] = enabled
            prefs[Keys.VOICE_PHRASE] = phrase.trim().ifBlank { UserProfile.DEFAULT_VOICE_PHRASE }
            prefs[Keys.PREFERRED_LANGUAGE] = language.ifBlank { "en-IN" }
        }
    }

    suspend fun setVoiceServiceRunning(running: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.VOICE_SERVICE_RUNNING] = running
        }
    }

    suspend fun setActiveIncidentId(incidentId: String?) {
        dataStore.edit { prefs ->
            if (incidentId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_INCIDENT_ID)
            } else {
                prefs[Keys.ACTIVE_INCIDENT_ID] = incidentId
            }
        }
    }

    suspend fun clearAll() {
        dataStore.edit { it.clear() }
    }
}
