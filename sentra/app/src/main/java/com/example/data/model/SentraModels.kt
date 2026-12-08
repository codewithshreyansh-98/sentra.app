package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ActivationMethod {
    MANUAL_HOLD,
    VOICE_SOS,
    CHECKIN_MISSED;

    companion object {
        fun fromString(raw: String?): ActivationMethod =
            entries.firstOrNull { it.name == raw } ?: MANUAL_HOLD
    }
}

enum class IncidentStatus(val label: String) {
    CREATED("SOS Created"),
    ALERT_PREPARED("Alert Prepared"),
    SHARED("Message Shared / Composer Opened"),
    ACKNOWLEDGED("Contact Acknowledged"),
    RESOLVED("Incident Resolved"),
    CANCELLED("Incident Cancelled");

    val isTerminal: Boolean
        get() = this == RESOLVED || this == CANCELLED

    companion object {
        fun fromString(raw: String?): IncidentStatus =
            entries.firstOrNull { it.name == raw } ?: CREATED
    }
}

enum class LocationStatus(val label: String) {
    CAPTURED("Location Captured"),
    UNAVAILABLE("Location Unavailable"),
    PERMISSION_DENIED("Location Permission Denied");

    companion object {
        fun fromString(raw: String?): LocationStatus =
            entries.firstOrNull { it.name == raw } ?: UNAVAILABLE
    }
}

enum class NotificationChannel(val label: String) {
    SMS_COMPOSER("Native SMS Composer"),
    SHARE_SHEET("System Share Sheet"),
    CALL_112("Emergency Call 112"),
    LOCAL_QUEUE("Offline Local Queue");

    companion object {
        fun fromString(raw: String?): NotificationChannel =
            entries.firstOrNull { it.name == raw } ?: SMS_COMPOSER
    }
}

enum class DeliveryStatus(val label: String) {
    PREPARED("Alert Prepared"),
    COMPOSER_OPENED("SMS Composer Opened (Awaiting User Send)"),
    SHARED("Shared via System Sheet"),
    UNCONFIRMED("Delivery Unconfirmed"),
    ACKNOWLEDGED("Contact Acknowledged"),
    FAILED("Unable to Dispatch");

    companion object {
        fun fromString(raw: String?): DeliveryStatus =
            entries.firstOrNull { it.name == raw } ?: UNCONFIRMED
    }
}

enum class CheckInStatus(val label: String) {
    ACTIVE("Active Timer"),
    CHECKED_IN("Checked In Safely"),
    MISSED("Check-In Missed"),
    CANCELLED("Cancelled");

    val isTerminal: Boolean
        get() = this == CHECKED_IN || this == CANCELLED

    companion object {
        fun fromString(raw: String?): CheckInStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val photoUri: String? = null,
    val emergencyInfo: String? = null,
    val preferredLanguage: String = "en-IN",
    val customEmergencyMessage: String = DEFAULT_SOS_TEMPLATE,
    val onboardingCompleted: Boolean = false,
    val voicePhrase: String = DEFAULT_VOICE_PHRASE,
    val voiceSosEnabled: Boolean = false,
    val checkInReminderMinutes: Long = 30L,
    val aiSpokenResponsesEnabled: Boolean = false,
    val locationSharingEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val DEFAULT_VOICE_PHRASE = "Sentra, I need help"
        const val DEFAULT_SOS_TEMPLATE =
            "EMERGENCY ALERT — I may need immediate assistance. Please contact me and help arrange assistance."
    }
}

@Keep
@IgnoreExtraProperties
data class TrustedContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phoneNumber: String = "",
    val relationship: String = "Family",
    val priority: Long = 1L,
    val email: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmergencyIncident(
    @DocumentId val id: String = "",
    val userId: String = "",
    val activationMethod: String = ActivationMethod.MANUAL_HOLD.name,
    val status: String = IncidentStatus.CREATED.name,
    val locationStatus: String = LocationStatus.UNAVAILABLE.name,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Double? = null,
    val readableAddress: String? = null,
    val emergencyMessage: String = "",
    val shareLink: String? = null,
    val notes: String? = null,
    val resolvedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMethod: ActivationMethod get() = ActivationMethod.fromString(activationMethod)
    val parsedStatus: IncidentStatus get() = IncidentStatus.fromString(status)
    val parsedLocationStatus: LocationStatus get() = LocationStatus.fromString(locationStatus)
}

@Keep
@IgnoreExtraProperties
data class NotificationAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val incidentId: String = "",
    val contactId: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val channel: String = NotificationChannel.SMS_COMPOSER.name,
    val deliveryStatus: String = DeliveryStatus.PREPARED.name,
    val detail: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedChannel: NotificationChannel get() = NotificationChannel.fromString(channel)
    val parsedDeliveryStatus: DeliveryStatus get() = DeliveryStatus.fromString(deliveryStatus)
}

@Keep
@IgnoreExtraProperties
data class SafetyCheckIn(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Safety Check-In",
    val intervalMinutes: Long = 30L,
    val status: String = CheckInStatus.ACTIVE.name,
    val dueAtMillis: Long = 0L,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val readableAddress: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: CheckInStatus get() = CheckInStatus.fromString(status)
}

data class LocationSnapshot(
    val status: LocationStatus = LocationStatus.UNAVAILABLE,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val readableAddress: String? = null,
    val shareLink: String? = null,
    val capturedAtMillis: Long = System.currentTimeMillis(),
    val diagnosticMessage: String? = null
)

data class PoliceStation(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double,
    val phoneNumber: String? = null,
    val openingHours: String? = null
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isError: Boolean = false
)
