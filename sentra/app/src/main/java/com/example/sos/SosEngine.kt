package com.example.sos

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.local.CachedAttemptEntity
import com.example.data.local.CachedIncidentEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.SentraCacheDao
import com.example.data.model.ActivationMethod
import com.example.data.model.DeliveryStatus
import com.example.data.model.EmergencyIncident
import com.example.data.model.IncidentStatus
import com.example.data.model.LocationSnapshot
import com.example.data.model.LocationStatus
import com.example.data.model.NotificationAttempt
import com.example.data.model.NotificationChannel
import com.example.data.model.TrustedContact
import com.example.data.model.UserProfile
import com.example.data.remote.SentraRepository
import com.example.location.LocationTracker
import com.example.notifications.SentraNotificationHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class SosLaunchPlan(
    val incident: EmergencyIncident,
    val attempts: List<NotificationAttempt>,
    val smsRecipients: List<String>,
    val messageBody: String,
    val syncedToCloud: Boolean
)

class SosEngine(
    private val context: Context,
    private val locationTracker: LocationTracker,
    private val cacheDao: SentraCacheDao,
    private val sentraRepository: SentraRepository,
    private val preferencesManager: PreferencesManager
) {
    private val appContext = context.applicationContext

    fun vibrateEmergencyPulse() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 120, 60, 180), -1)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(250L)
            }
        } catch (_: Exception) {
            // Haptics unavailable on some devices/tests
        }
    }

    fun formatEmergencyMessage(
        profile: UserProfile?,
        location: LocationSnapshot,
        timestampMillis: Long
    ): String {
        val baseTemplate = profile?.customEmergencyMessage
            ?.takeIf { it.isNotBlank() }
            ?: UserProfile.DEFAULT_SOS_TEMPLATE

        val timeText = SimpleDateFormat("dd MMM yyyy, HH:mm:ss z", Locale.getDefault())
            .format(Date(timestampMillis))

        val includeLocation = profile?.locationSharingEnabled ?: true
        val locationText = when {
            !includeLocation -> "Location sharing disabled in preferences"
            location.status == LocationStatus.CAPTURED && location.latitude != null && location.longitude != null -> {
                val coords = String.format(Locale.US, "%.5f, %.5f", location.latitude, location.longitude)
                val acc = location.accuracyMeters?.let { " (~${it.toInt()}m)" }.orEmpty()
                val addr = location.readableAddress?.takeIf { it.isNotBlank() }?.let { "$it ($coords)" } ?: coords
                "$addr$acc ${location.shareLink.orEmpty()}".trim()
            }
            location.status == LocationStatus.PERMISSION_DENIED -> "Unavailable (location permission not granted)"
            else -> "Unavailable (GPS fix could not be obtained)"
        }

        return buildString {
            append(baseTemplate.trim())
            append("\nLocation: ")
            append(locationText)
            append("\nTime: ")
            append(timeText)
            profile?.emergencyInfo?.takeIf { it.isNotBlank() }?.let { info ->
                append("\nEmergency Info: ")
                append(info.trim())
            }
        }
    }

    suspend fun triggerSos(
        userId: String,
        activationMethod: ActivationMethod,
        profile: UserProfile?,
        contacts: List<TrustedContact>,
        extraNote: String? = null
    ): SosLaunchPlan {
        vibrateEmergencyPulse()

        val now = System.currentTimeMillis()
        val shortCode = UUID.randomUUID().toString().take(8).uppercase(Locale.US)
        val incidentId = "inc_${now}_$shortCode"

        val location = if (profile?.locationSharingEnabled != false) {
            locationTracker.captureCurrentLocation()
        } else {
            LocationSnapshot(
                status = LocationStatus.UNAVAILABLE,
                diagnosticMessage = "Location sharing disabled by user preference."
            )
        }

        val message = formatEmergencyMessage(profile, location, now)
        val initialStatus = IncidentStatus.ALERT_PREPARED

        val incident = EmergencyIncident(
            id = incidentId,
            userId = userId,
            activationMethod = activationMethod.name,
            status = initialStatus.name,
            locationStatus = location.status.name,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracyMeters?.toDouble(),
            readableAddress = location.readableAddress,
            emergencyMessage = message,
            shareLink = location.shareLink,
            notes = extraNote
        )

        // 1. Always preserve locally in Room first (works 100% offline)
        cacheDao.upsertIncident(
            CachedIncidentEntity(
                id = incident.id,
                userId = userId,
                activationMethod = incident.activationMethod,
                status = incident.status,
                locationStatus = incident.locationStatus,
                latitude = incident.latitude,
                longitude = incident.longitude,
                accuracyMeters = incident.accuracyMeters,
                readableAddress = incident.readableAddress,
                emergencyMessage = incident.emergencyMessage,
                shareLink = incident.shareLink,
                notes = incident.notes,
                createdAtMillis = now,
                updatedAtMillis = now,
                pendingCloudSync = true
            )
        )
        preferencesManager.setActiveIncidentId(incidentId)

        // 2. Sync incident to Firestore (best-effort; offline writes stay queued locally)
        val syncedIncident = sentraRepository.saveIncident(incident).isSuccess
        if (syncedIncident) {
            cacheDao.markIncidentSynced(incidentId)
        }

        // 3. Build honest per-contact notification attempts
        val sortedContacts = contacts.sortedBy { it.priority }
        val attempts = sortedContacts.mapIndexed { idx, contact ->
            val attemptId = "att_${now}_${idx + 1}"
            val attempt = NotificationAttempt(
                id = attemptId,
                userId = userId,
                incidentId = incidentId,
                contactId = contact.id.ifBlank { "contact_${idx + 1}" },
                contactName = contact.name,
                contactPhone = contact.phoneNumber,
                channel = NotificationChannel.SMS_COMPOSER.name,
                deliveryStatus = DeliveryStatus.PREPARED.name,
                detail = "Prepared alert for ${contact.name}. Tap Send Alert to confirm via SMS or Share."
            )
            cacheDao.upsertAttempt(
                CachedAttemptEntity(
                    id = attemptId,
                    userId = userId,
                    incidentId = incidentId,
                    contactId = attempt.contactId,
                    contactName = attempt.contactName,
                    contactPhone = attempt.contactPhone,
                    channel = attempt.channel,
                    deliveryStatus = attempt.deliveryStatus,
                    detail = attempt.detail,
                    createdAtMillis = now,
                    pendingCloudSync = true
                )
            )
            if (syncedIncident && sentraRepository.saveNotificationAttempt(attempt).isSuccess) {
                cacheDao.markAttemptSynced(attemptId)
            }
            attempt
        }

        SentraNotificationHelper.postSosNotification(
            appContext,
            incidentId = shortCode,
            statusText = if (sortedContacts.isEmpty()) {
                "SOS created. No trusted contacts configured — use Call 112 or Share Alert."
            } else {
                "SOS prepared for ${sortedContacts.size} contact(s). Confirm sending in SMS or Share."
            }
        )

        return SosLaunchPlan(
            incident = incident,
            attempts = attempts,
            smsRecipients = sortedContacts.map { it.phoneNumber.trim() }.filter { it.isNotEmpty() },
            messageBody = message,
            syncedToCloud = syncedIncident
        )
    }

    suspend fun syncPendingOfflineIncidents(userId: String) {
        val pendingIncidents = cacheDao.getPendingSyncIncidents(userId)
        for (entity in pendingIncidents) {
            val incident = EmergencyIncident(
                id = entity.id,
                userId = entity.userId,
                activationMethod = entity.activationMethod,
                status = entity.status,
                locationStatus = entity.locationStatus,
                latitude = entity.latitude,
                longitude = entity.longitude,
                accuracyMeters = entity.accuracyMeters,
                readableAddress = entity.readableAddress,
                emergencyMessage = entity.emergencyMessage,
                shareLink = entity.shareLink,
                notes = entity.notes
            )
            if (sentraRepository.saveIncident(incident).isSuccess) {
                cacheDao.markIncidentSynced(entity.id)
            }
        }
        val pendingAttempts = cacheDao.getPendingSyncAttempts(userId)
        for (att in pendingAttempts) {
            val attempt = NotificationAttempt(
                id = att.id,
                userId = att.userId,
                incidentId = att.incidentId,
                contactId = att.contactId,
                contactName = att.contactName,
                contactPhone = att.contactPhone,
                channel = att.channel,
                deliveryStatus = att.deliveryStatus,
                detail = att.detail
            )
            if (sentraRepository.saveNotificationAttempt(attempt).isSuccess) {
                cacheDao.markAttemptSynced(att.id)
            }
        }
    }

    fun openSmsComposer(activityContext: Context, recipients: List<String>, messageBody: String): Boolean {
        val cleanNumbers = recipients.map { it.replace(Regex("[\\s-]"), "") }.filter { it.isNotBlank() }
        val separator = if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) "," else ";"
        val uriString = "smsto:${cleanNumbers.joinToString(separator)}"
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(uriString)).apply {
            putExtra("sms_body", messageBody)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            activityContext.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun openShareSheet(activityContext: Context, messageBody: String): Boolean {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "SENTRA Emergency SOS Alert")
            putExtra(Intent.EXTRA_TEXT, messageBody)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Emergency Alert").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            activityContext.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dialEmergency112(activityContext: Context): Boolean = dialPhoneNumber(activityContext, "112")

    fun dialPhoneNumber(activityContext: Context, phone: String): Boolean {
        val clean = phone.trim()
        if (clean.isEmpty()) return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(clean)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            activityContext.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openNavigationToCoordinates(activityContext: Context, lat: Double, lng: Double, label: String): Boolean {
        val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            activityContext.startActivity(intent)
            true
        } catch (_: Exception) {
            val webUri = Uri.parse("https://maps.google.com/?q=$lat,$lng")
            try {
                activityContext.startActivity(Intent(Intent.ACTION_VIEW, webUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
