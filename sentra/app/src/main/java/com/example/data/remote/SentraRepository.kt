package com.example.data.remote

import com.example.data.model.ActivationMethod
import com.example.data.model.CheckInStatus
import com.example.data.model.DeliveryStatus
import com.example.data.model.EmergencyIncident
import com.example.data.model.IncidentStatus
import com.example.data.model.LocationStatus
import com.example.data.model.NotificationAttempt
import com.example.data.model.NotificationChannel
import com.example.data.model.SafetyCheckIn
import com.example.data.model.TrustedContact
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SentraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun contactsCol(uid: String) = userDoc(uid).collection("contacts")
    private fun incidentsCol(uid: String) = userDoc(uid).collection("incidents")
    private fun attemptsCol(uid: String, incidentId: String) =
        incidentsCol(uid).document(incidentId).collection("attempts")
    private fun checkInsCol(uid: String) = userDoc(uid).collection("checkins")

    private fun <T> Flow<T>.wrapFirestoreError(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .wrapFirestoreError(userId, OperationType.GET, path)
        )
    }

    fun observeContacts(userId: String): Flow<List<TrustedContact>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/contacts"
        emitAll(
            contactsCol(userId)
                .orderBy("priority", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TrustedContact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreError(userId, OperationType.LIST, path)
        )
    }

    fun observeIncidents(userId: String): Flow<List<EmergencyIncident>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/incidents"
        emitAll(
            incidentsCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EmergencyIncident::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreError(userId, OperationType.LIST, path)
        )
    }

    fun observeNotificationAttempts(userId: String, incidentId: String): Flow<List<NotificationAttempt>> = flow {
        require(userId.isNotBlank() && incidentId.isNotBlank())
        val path = "users/$userId/incidents/$incidentId/attempts"
        emitAll(
            attemptsCol(userId, incidentId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        NotificationAttempt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreError(userId, OperationType.LIST, path)
        )
    }

    fun observeCheckIns(userId: String): Flow<List<SafetyCheckIn>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/checkins"
        emitAll(
            checkInsCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SafetyCheckIn::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .wrapFirestoreError(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveOrCreateProfile(profile: UserProfile): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = userDoc(uid)
            val existing = docRef.get().await()

            val fullName = profile.fullName.trim().ifBlank { "Sentra Guardian" }.take(80)
            val email = profile.email?.trim()?.take(120)
            val phone = profile.phoneNumber?.trim()?.take(30)
            val photoUri = profile.photoUri?.trim()?.take(500)
            val emergencyInfo = profile.emergencyInfo?.trim()?.take(500)
            val preferredLang = profile.preferredLanguage.trim().ifBlank { "en-IN" }.take(20)
            val customMsg = profile.customEmergencyMessage.trim().take(500)
            val voicePhrase = profile.voicePhrase.trim().ifBlank { UserProfile.DEFAULT_VOICE_PHRASE }.take(80)
            val checkInMins = profile.checkInReminderMinutes.coerceIn(5L, 1440L)

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to fullName,
                    "email" to email,
                    "phoneNumber" to phone,
                    "photoUri" to photoUri,
                    "emergencyInfo" to emergencyInfo,
                    "preferredLanguage" to preferredLang,
                    "customEmergencyMessage" to customMsg,
                    "onboardingCompleted" to profile.onboardingCompleted,
                    "voicePhrase" to voicePhrase,
                    "voiceSosEnabled" to profile.voiceSosEnabled,
                    "checkInReminderMinutes" to checkInMins,
                    "aiSpokenResponsesEnabled" to profile.aiSpokenResponsesEnabled,
                    "locationSharingEnabled" to profile.locationSharingEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "fullName" to fullName,
                    "preferredLanguage" to preferredLang,
                    "customEmergencyMessage" to customMsg,
                    "onboardingCompleted" to profile.onboardingCompleted,
                    "voicePhrase" to voicePhrase,
                    "voiceSosEnabled" to profile.voiceSosEnabled,
                    "checkInReminderMinutes" to checkInMins,
                    "aiSpokenResponsesEnabled" to profile.aiSpokenResponsesEnabled,
                    "locationSharingEnabled" to profile.locationSharingEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (email != null) updates["email"] = email
                if (phone != null) updates["phoneNumber"] = phone
                if (photoUri != null) updates["photoUri"] = photoUri
                if (emergencyInfo != null) updates["emergencyInfo"] = emergencyInfo
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertContact(contact: TrustedContact, nextPriority: Long = 1L): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contacts"
        return try {
            val uid = requireUserId()
            val name = contact.name.trim().take(80)
            val phone = contact.phoneNumber.trim().take(30)
            val relationship = contact.relationship.trim().ifBlank { "Family" }.take(50)
            val email = contact.email?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
            require(name.isNotEmpty()) { "Contact name is required." }
            require(phone.length >= 3) { "Valid phone number is required." }

            if (contact.id.isBlank()) {
                val docRef = contactsCol(uid).document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "name" to name,
                    "phoneNumber" to phone,
                    "relationship" to relationship,
                    "priority" to (if (contact.priority > 0) contact.priority else nextPriority).coerceIn(1L, 50L),
                    "email" to email,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = contactsCol(uid).document(contact.id)
                docPath = docRef.path
                val updates = mutableMapOf<String, Any>(
                    "name" to name,
                    "phoneNumber" to phone,
                    "relationship" to relationship,
                    "priority" to contact.priority.coerceIn(1L, 50L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (email != null) updates["email"] = email
                docRef.update(updates).await()
                Result.success(contact.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun swapContactPriorities(first: TrustedContact, second: TrustedContact): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contacts"
        return try {
            val uid = requireUserId()
            require(first.id.isNotBlank() && second.id.isNotBlank())
            docPath = "users/$uid/contacts"
            val batch = db.batch()
            batch.update(
                contactsCol(uid).document(first.id),
                mapOf("priority" to second.priority.coerceIn(1L, 50L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                contactsCol(uid).document(second.id),
                mapOf("priority" to first.priority.coerceIn(1L, 50L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contactId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contacts/$contactId"
        return try {
            val uid = requireUserId()
            require(contactId.isNotBlank())
            val docRef = contactsCol(uid).document(contactId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveIncident(incident: EmergencyIncident): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/incidents/${incident.id}"
        return try {
            val uid = requireUserId()
            require(incident.id.isNotBlank()) { "Incident ID must not be blank" }
            val docRef = incidentsCol(uid).document(incident.id)
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "activationMethod" to ActivationMethod.fromString(incident.activationMethod).name,
                "status" to IncidentStatus.fromString(incident.status).name,
                "locationStatus" to LocationStatus.fromString(incident.locationStatus).name,
                "latitude" to incident.latitude?.coerceIn(-90.0, 90.0),
                "longitude" to incident.longitude?.coerceIn(-180.0, 180.0),
                "accuracyMeters" to incident.accuracyMeters?.coerceIn(0.0, 50000.0),
                "readableAddress" to incident.readableAddress?.take(300),
                "emergencyMessage" to incident.emergencyMessage.ifBlank { UserProfile.DEFAULT_SOS_TEMPLATE }.take(1000),
                "shareLink" to incident.shareLink?.take(300),
                "notes" to incident.notes?.take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateIncidentStatus(
        incidentId: String,
        newStatus: IncidentStatus,
        notes: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/incidents/$incidentId"
        return try {
            val uid = requireUserId()
            require(incidentId.isNotBlank())
            val docRef = incidentsCol(uid).document(incidentId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!notes.isNullOrBlank()) updates["notes"] = notes.trim().take(500)
            if (newStatus.isTerminal) updates["resolvedAt"] = FieldValue.serverTimestamp()
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveNotificationAttempt(attempt: NotificationAttempt): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/incidents/${attempt.incidentId}/attempts/${attempt.id}"
        return try {
            val uid = requireUserId()
            require(attempt.id.isNotBlank() && attempt.incidentId.isNotBlank())
            val docRef = attemptsCol(uid, attempt.incidentId).document(attempt.id)
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "incidentId" to attempt.incidentId,
                "contactId" to attempt.contactId.ifBlank { "system" }.take(128),
                "contactName" to attempt.contactName.ifBlank { "Contact" }.take(80),
                "contactPhone" to attempt.contactPhone.ifBlank { "N/A" }.take(30),
                "channel" to NotificationChannel.fromString(attempt.channel).name,
                "deliveryStatus" to DeliveryStatus.fromString(attempt.deliveryStatus).name,
                "detail" to attempt.detail?.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAttemptStatus(
        incidentId: String,
        attemptId: String,
        status: DeliveryStatus,
        channel: NotificationChannel? = null,
        detail: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/incidents/$incidentId/attempts/$attemptId"
        return try {
            val uid = requireUserId()
            val docRef = attemptsCol(uid, incidentId).document(attemptId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>(
                "deliveryStatus" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (channel != null) updates["channel"] = channel.name
            if (!detail.isNullOrBlank()) updates["detail"] = detail.take(300)
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createCheckIn(
        title: String,
        intervalMinutes: Long,
        latitude: Double? = null,
        longitude: Double? = null,
        readableAddress: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/checkins"
        return try {
            val uid = requireUserId()
            val docRef = checkInsCol(uid).document()
            docPath = docRef.path
            val clampedMinutes = intervalMinutes.coerceIn(5L, 1440L)
            val dueAt = System.currentTimeMillis() + clampedMinutes * 60_000L
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "Safety Check-In" }.take(120),
                "intervalMinutes" to clampedMinutes,
                "status" to CheckInStatus.ACTIVE.name,
                "dueAtMillis" to dueAt,
                "latitude" to latitude?.coerceIn(-90.0, 90.0),
                "longitude" to longitude?.coerceIn(-180.0, 180.0),
                "readableAddress" to readableAddress?.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCheckInStatus(checkInId: String, status: CheckInStatus): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/checkins/$checkInId"
        return try {
            val uid = requireUserId()
            val docRef = checkInsCol(uid).document(checkInId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"

            val contacts = contactsCol(uid).get().await()
            for (doc in contacts.documents) {
                doc.reference.delete().await()
            }

            val incidents = incidentsCol(uid).get().await()
            for (inc in incidents.documents) {
                val attempts = inc.reference.collection("attempts").get().await()
                for (att in attempts.documents) {
                    att.reference.delete().await()
                }
                inc.reference.delete().await()
            }

            val checkIns = checkInsCol(uid).get().await()
            for (chk in checkIns.documents) {
                chk.reference.delete().await()
            }

            userDoc(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
