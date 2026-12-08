package com.example.ui.dashboard

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CachedAttemptEntity
import com.example.data.local.CachedIncidentEntity
import com.example.data.local.LocalSafetyPrefs
import com.example.data.local.PreferencesManager
import com.example.data.local.SentraCacheDao
import com.example.data.model.ActivationMethod
import com.example.data.model.AiChatMessage
import com.example.data.model.CheckInStatus
import com.example.data.model.DeliveryStatus
import com.example.data.model.EmergencyIncident
import com.example.data.model.IncidentStatus
import com.example.data.model.LocationSnapshot
import com.example.data.model.LocationStatus
import com.example.data.model.NotificationAttempt
import com.example.data.model.NotificationChannel
import com.example.data.model.PoliceStation
import com.example.data.model.SafetyCheckIn
import com.example.data.model.TrustedContact
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.remote.PoliceDiscoveryRepository
import com.example.data.remote.SentraAiRepository
import com.example.data.remote.SentraRepository
import com.example.location.LocationTracker
import com.example.notifications.SentraNotificationHelper
import com.example.sos.SosEngine
import com.example.sos.SosLaunchPlan
import com.example.voice.SentraVoiceAssistantHelper
import com.example.voice.VoiceGuardStatus
import com.example.voice.VoiceSosBus
import com.example.voice.VoiceSosService
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Date
import java.util.UUID

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val partialText: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

data class VoiceCountdownState(
    val active: Boolean = false,
    val heardTranscript: String = "",
    val secondsRemaining: Int = 5
)

class SentraMainViewModel(
    private val currentUserId: String,
    private val defaultDisplayName: String,
    private val defaultEmail: String?,
    private val defaultPhotoUrl: String?,
    private val sentraRepository: SentraRepository,
    private val aiRepository: SentraAiRepository,
    private val policeRepository: PoliceDiscoveryRepository,
    private val locationTracker: LocationTracker,
    private val sosEngine: SosEngine,
    private val cacheDao: SentraCacheDao,
    private val preferencesManager: PreferencesManager,
    private val voiceAssistantHelper: SentraVoiceAssistantHelper,
    private val appContext: Context
) : ViewModel() {

    companion object {
        private const val TAG = "SentraMainVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    val profileState: StateFlow<UiState<UserProfile?>> = sentraRepository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { profile ->
            if (profile != null) {
                preferencesManager.syncFromProfile(profile)
            }
            UiState.Success(profile)
        }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Profile observation failed", root)
            emit(UiState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val contactsState: StateFlow<UiState<List<TrustedContact>>> = sentraRepository.observeContacts(currentUserId)
        .map<List<TrustedContact>, UiState<List<TrustedContact>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Contacts observation failed", root)
            emit(UiState.Error(root.message ?: "Failed to load trusted contacts"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val cloudIncidentsFlow = sentraRepository.observeIncidents(currentUserId)
        .map<List<EmergencyIncident>, List<EmergencyIncident>?> { it }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Cloud incidents stream unavailable; falling back to local Room cache", fsError ?: error)
            emit(null)
        }

    val incidentsState: StateFlow<List<EmergencyIncident>> = combine(
        cloudIncidentsFlow,
        cacheDao.observeIncidents(currentUserId)
    ) { cloudList, localList ->
        val mappedLocal = localList.map { it.toDomain() }
        if (cloudList == null) {
            mappedLocal
        } else {
            val cloudIds = cloudList.map { it.id }.toSet()
            val pendingLocalOnly = mappedLocal.filter { it.id !in cloudIds }
            (pendingLocalOnly + cloudList).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val checkInsState: StateFlow<UiState<List<SafetyCheckIn>>> = sentraRepository.observeCheckIns(currentUserId)
        .map<List<SafetyCheckIn>, UiState<List<SafetyCheckIn>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            emit(UiState.Error(root.message ?: "Failed to load check-ins"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val localPrefs: StateFlow<LocalSafetyPrefs> = preferencesManager.prefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LocalSafetyPrefs())

    val voiceGuardStatus: StateFlow<VoiceGuardStatus> = VoiceSosBus.status

    private val _locationState = MutableStateFlow(LocationSnapshot())
    val locationState: StateFlow<LocationSnapshot> = _locationState.asStateFlow()

    private val _isLocationRefreshing = MutableStateFlow(false)
    val isLocationRefreshing: StateFlow<Boolean> = _isLocationRefreshing.asStateFlow()

    private val _policeStationsState = MutableStateFlow<UiState<List<PoliceStation>>>(UiState.Success(emptyList()))
    val policeStationsState: StateFlow<UiState<List<PoliceStation>>> = _policeStationsState.asStateFlow()

    private val _activeSosPlan = MutableStateFlow<SosLaunchPlan?>(null)
    val activeSosPlan: StateFlow<SosLaunchPlan?> = _activeSosPlan.asStateFlow()

    private val _isSosTriggering = MutableStateFlow(false)
    val isSosTriggering: StateFlow<Boolean> = _isSosTriggering.asStateFlow()

    private val _voiceCountdown = MutableStateFlow(VoiceCountdownState())
    val voiceCountdown: StateFlow<VoiceCountdownState> = _voiceCountdown.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<AiChatMessage>>(
        listOf(
            AiChatMessage(
                id = "welcome_ai",
                isUser = false,
                text = "Hello, I'm SENTRA AI — your personal safety companion. Ask me what to do if you feel unsafe, how your SOS system works, or how to prepare a safety plan. In immediate danger, always tap the SOS hold button or dial 112 directly."
            )
        )
    )
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    private val _aiStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    private val _isOnline = MutableStateFlow(checkCurrentNetworkOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _checkInRemainingSeconds = MutableStateFlow<Long?>(null)
    val checkInRemainingSeconds: StateFlow<Long?> = _checkInRemainingSeconds.asStateFlow()

    private var voiceCountdownJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        SentraNotificationHelper.ensureChannels(appContext)
        registerNetworkMonitor()
        observeVoicePhraseTriggers()
        observeActiveCheckInTicker()
        refreshLocationAndStationsIfPermitted()
        viewModelScope.launch {
            sosEngine.syncPendingOfflineIncidents(currentUserId)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()

    private fun checkCurrentNetworkOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkMonitor() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _isOnline.value = true
                viewModelScope.launch {
                    sosEngine.syncPendingOfflineIncidents(currentUserId)
                }
            }

            override fun onLost(network: Network) {
                _isOnline.value = checkCurrentNetworkOnline()
            }
        }
        networkCallback = cb
        try {
            cm.registerDefaultNetworkCallback(cb)
        } catch (_: Exception) {
        }
    }

    private fun observeVoicePhraseTriggers() {
        viewModelScope.launch {
            VoiceSosBus.phraseMatchedEvents.collect { transcript ->
                startVoiceConfirmationCountdown(transcript)
            }
        }
    }

    private fun observeActiveCheckInTicker() {
        viewModelScope.launch {
            while (true) {
                val state = checkInsState.value
                val active = (state as? UiState.Success)?.data
                    ?.firstOrNull { it.parsedStatus == CheckInStatus.ACTIVE }
                if (active != null && active.dueAtMillis > 0L) {
                    val remaining = (active.dueAtMillis - System.currentTimeMillis()) / 1000L
                    if (remaining <= 0L) {
                        _checkInRemainingSeconds.value = 0L
                        sentraRepository.updateCheckInStatus(active.id, CheckInStatus.MISSED)
                        SentraNotificationHelper.postCheckInNotification(
                            appContext,
                            title = "Safety Check-In Missed: ${active.title}",
                            body = "Your check-in timer expired. Confirm you are safe or trigger SOS."
                        )
                    } else {
                        _checkInRemainingSeconds.value = remaining
                    }
                } else {
                    _checkInRemainingSeconds.value = null
                }
                delay(1_000L)
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun refreshLocationAndStationsIfPermitted() {
        if (!locationTracker.hasLocationPermission()) {
            _locationState.value = LocationSnapshot(
                status = LocationStatus.PERMISSION_DENIED,
                diagnosticMessage = "Grant location permission to view GPS coordinates and nearby police stations."
            )
            return
        }
        refreshLocationAndStations()
    }

    fun refreshLocationAndStations() {
        viewModelScope.launch {
            _isLocationRefreshing.value = true
            val snapshot = locationTracker.captureCurrentLocation()
            _locationState.value = snapshot
            _isLocationRefreshing.value = false

            if (snapshot.status == LocationStatus.CAPTURED &&
                snapshot.latitude != null &&
                snapshot.longitude != null
            ) {
                loadNearbyPoliceStations(snapshot.latitude, snapshot.longitude)
            } else {
                _policeStationsState.value = UiState.Error(
                    snapshot.diagnosticMessage ?: "Location unavailable for station discovery."
                )
            }
        }
    }

    fun loadNearbyPoliceStations(lat: Double, lng: Double) {
        viewModelScope.launch {
            _policeStationsState.value = UiState.Loading
            if (!checkCurrentNetworkOnline()) {
                _policeStationsState.value = UiState.Error(
                    "Internet is unavailable. Nearby police station lookup requires network connectivity. Dial 112 directly for immediate emergency dispatch."
                )
                return@launch
            }
            val result = policeRepository.findNearbyPoliceStations(lat, lng)
            _policeStationsState.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { err ->
                    UiState.Error(
                        err.localizedMessage
                            ?: "Unable to reach OpenStreetMap station directory. Dial 112 for emergencies."
                    )
                }
            )
        }
    }

    fun ensureInitialProfile(
        fullName: String,
        phone: String?,
        emergencyInfo: String?,
        preferredLanguage: String,
        customMessage: String,
        photoUri: String?,
        markOnboardingDone: Boolean
    ) {
        viewModelScope.launch {
            val current = (profileState.value as? UiState.Success)?.data
            val updated = (current ?: UserProfile(
                userId = currentUserId,
                fullName = defaultDisplayName.ifBlank { "Sentra Guardian" },
                email = defaultEmail,
                photoUri = defaultPhotoUrl
            )).copy(
                userId = currentUserId,
                fullName = fullName.trim().ifBlank { defaultDisplayName.ifBlank { "Sentra Guardian" } },
                email = defaultEmail ?: current?.email,
                phoneNumber = phone?.trim()?.takeIf { it.isNotEmpty() },
                emergencyInfo = emergencyInfo?.trim()?.takeIf { it.isNotEmpty() },
                preferredLanguage = preferredLanguage.ifBlank { "en-IN" },
                customEmergencyMessage = customMessage.trim().ifBlank { UserProfile.DEFAULT_SOS_TEMPLATE },
                photoUri = photoUri ?: current?.photoUri ?: defaultPhotoUrl,
                onboardingCompleted = markOnboardingDone || (current?.onboardingCompleted == true)
            )
            sentraRepository.saveOrCreateProfile(updated)
                .onSuccess {
                    preferencesManager.syncFromProfile(updated)
                    if (!markOnboardingDone) {
                        _statusMessage.value = "Profile saved."
                    }
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Failed to save profile."
                }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            val current = (profileState.value as? UiState.Success)?.data ?: UserProfile(
                userId = currentUserId,
                fullName = defaultDisplayName.ifBlank { "Sentra Guardian" },
                email = defaultEmail,
                photoUri = defaultPhotoUrl
            )
            val updated = current.copy(
                userId = currentUserId,
                fullName = current.fullName.ifBlank { defaultDisplayName.ifBlank { "Sentra Guardian" } },
                onboardingCompleted = true
            )
            sentraRepository.saveOrCreateProfile(updated)
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Unable to finish onboarding." }
        }
    }

    fun updateSafetySettings(
        voiceSosEnabled: Boolean,
        voicePhrase: String,
        preferredLanguage: String,
        customEmergencyMessage: String,
        checkInReminderMinutes: Long,
        aiSpokenResponses: Boolean,
        locationSharingEnabled: Boolean
    ) {
        viewModelScope.launch {
            val current = (profileState.value as? UiState.Success)?.data ?: UserProfile(
                userId = currentUserId,
                fullName = defaultDisplayName.ifBlank { "Sentra Guardian" },
                email = defaultEmail
            )
            val cleanPhrase = voicePhrase.trim().ifBlank { UserProfile.DEFAULT_VOICE_PHRASE }
            val updated = current.copy(
                voiceSosEnabled = voiceSosEnabled,
                voicePhrase = cleanPhrase,
                preferredLanguage = preferredLanguage.ifBlank { "en-IN" },
                customEmergencyMessage = customEmergencyMessage.trim().ifBlank { UserProfile.DEFAULT_SOS_TEMPLATE },
                checkInReminderMinutes = checkInReminderMinutes.coerceIn(5L, 1440L),
                aiSpokenResponsesEnabled = aiSpokenResponses,
                locationSharingEnabled = locationSharingEnabled,
                onboardingCompleted = true
            )
            preferencesManager.syncFromProfile(updated)
            sentraRepository.saveOrCreateProfile(updated)
                .onSuccess { _statusMessage.value = "Safety preferences updated." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Saved locally; cloud sync pending." }
        }
    }

    fun toggleVoiceGuardService(enable: Boolean, phrase: String, language: String) {
        viewModelScope.launch {
            val cleanPhrase = phrase.trim().ifBlank { UserProfile.DEFAULT_VOICE_PHRASE }
            preferencesManager.setVoiceSosConfig(enable, cleanPhrase, language)
            val current = (profileState.value as? UiState.Success)?.data
            if (current != null) {
                sentraRepository.saveOrCreateProfile(
                    current.copy(voiceSosEnabled = enable, voicePhrase = cleanPhrase, preferredLanguage = language)
                )
            }
            if (enable) {
                VoiceSosService.start(appContext, cleanPhrase, language)
            } else {
                VoiceSosService.stop(appContext)
            }
        }
    }

    fun saveContact(contact: TrustedContact) {
        viewModelScope.launch {
            val existing = (contactsState.value as? UiState.Success)?.data.orEmpty()
            val nextPriority = (existing.maxOfOrNull { it.priority } ?: 0L) + 1L
            sentraRepository.upsertContact(contact, nextPriority)
                .onSuccess { _statusMessage.value = "Trusted contact saved." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not save contact." }
        }
    }

    fun deleteContact(contactId: String) {
        viewModelScope.launch {
            sentraRepository.deleteContact(contactId)
                .onSuccess { _statusMessage.value = "Contact removed." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not remove contact." }
        }
    }

    fun moveContactPriority(contacts: List<TrustedContact>, index: Int, moveUp: Boolean) {
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (index !in contacts.indices || targetIndex !in contacts.indices) return
        viewModelScope.launch {
            sentraRepository.swapContactPriorities(contacts[index], contacts[targetIndex])
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to reorder contacts." }
        }
    }

    fun triggerSos(method: ActivationMethod, note: String? = null) {
        if (_isSosTriggering.value) return
        viewModelScope.launch {
            _isSosTriggering.value = true
            val profile = (profileState.value as? UiState.Success)?.data
            val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()
            val plan = sosEngine.triggerSos(
                userId = currentUserId,
                activationMethod = method,
                profile = profile,
                contacts = contacts,
                extraNote = note
            )
            _activeSosPlan.value = plan
            _isSosTriggering.value = false
        }
    }

    private fun startVoiceConfirmationCountdown(transcript: String) {
        if (_voiceCountdown.value.active || _activeSosPlan.value != null) return
        voiceCountdownJob?.cancel()
        voiceCountdownJob = viewModelScope.launch {
            for (sec in 5 downTo 1) {
                _voiceCountdown.value = VoiceCountdownState(
                    active = true,
                    heardTranscript = transcript,
                    secondsRemaining = sec
                )
                delay(1_000L)
            }
            _voiceCountdown.value = VoiceCountdownState(active = false)
            triggerSos(ActivationMethod.VOICE_SOS, note = "Voice phrase matched: \"$transcript\"")
        }
    }

    fun cancelVoiceCountdown() {
        voiceCountdownJob?.cancel()
        _voiceCountdown.value = VoiceCountdownState(active = false)
        _statusMessage.value = "Voice SOS trigger cancelled."
    }

    fun confirmVoiceCountdownNow() {
        val heard = _voiceCountdown.value.heardTranscript
        voiceCountdownJob?.cancel()
        _voiceCountdown.value = VoiceCountdownState(active = false)
        triggerSos(ActivationMethod.VOICE_SOS, note = "Voice phrase confirmed: \"$heard\"")
    }

    fun markSmsComposerOpened(plan: SosLaunchPlan) {
        viewModelScope.launch {
            sentraRepository.updateIncidentStatus(plan.incident.id, IncidentStatus.SHARED)
            val updatedAttempts = plan.attempts.map { attempt ->
                sentraRepository.updateAttemptStatus(
                    incidentId = plan.incident.id,
                    attemptId = attempt.id,
                    status = DeliveryStatus.COMPOSER_OPENED,
                    channel = NotificationChannel.SMS_COMPOSER,
                    detail = "Native SMS composer opened; awaiting user tap to send."
                )
                attempt.copy(
                    deliveryStatus = DeliveryStatus.COMPOSER_OPENED.name,
                    detail = "Native SMS composer opened; awaiting user tap to send."
                )
            }
            _activeSosPlan.value = plan.copy(
                incident = plan.incident.copy(status = IncidentStatus.SHARED.name),
                attempts = updatedAttempts
            )
        }
    }

    fun markShareSheetOpened(plan: SosLaunchPlan) {
        viewModelScope.launch {
            sentraRepository.updateIncidentStatus(plan.incident.id, IncidentStatus.SHARED)
            val updatedAttempts = plan.attempts.map { attempt ->
                sentraRepository.updateAttemptStatus(
                    incidentId = plan.incident.id,
                    attemptId = attempt.id,
                    status = DeliveryStatus.SHARED,
                    channel = NotificationChannel.SHARE_SHEET,
                    detail = "System share sheet opened for user dispatch."
                )
                attempt.copy(
                    deliveryStatus = DeliveryStatus.SHARED.name,
                    channel = NotificationChannel.SHARE_SHEET.name,
                    detail = "System share sheet opened for user dispatch."
                )
            }
            _activeSosPlan.value = plan.copy(
                incident = plan.incident.copy(status = IncidentStatus.SHARED.name),
                attempts = updatedAttempts
            )
        }
    }

    fun markAttemptAcknowledged(incidentId: String, attemptId: String) {
        viewModelScope.launch {
            sentraRepository.updateAttemptStatus(
                incidentId = incidentId,
                attemptId = attemptId,
                status = DeliveryStatus.ACKNOWLEDGED,
                detail = "User confirmed contact acknowledged the alert."
            )
            sentraRepository.updateIncidentStatus(incidentId, IncidentStatus.ACKNOWLEDGED)
            _activeSosPlan.value?.let { plan ->
                if (plan.incident.id == incidentId) {
                    _activeSosPlan.value = plan.copy(
                        incident = plan.incident.copy(status = IncidentStatus.ACKNOWLEDGED.name),
                        attempts = plan.attempts.map {
                            if (it.id == attemptId) {
                                it.copy(
                                    deliveryStatus = DeliveryStatus.ACKNOWLEDGED.name,
                                    detail = "Contact acknowledged."
                                )
                            } else it
                        }
                    )
                }
            }
        }
    }

    fun resolveOrCancelIncident(incidentId: String, resolved: Boolean, note: String? = null) {
        viewModelScope.launch {
            val targetStatus = if (resolved) IncidentStatus.RESOLVED else IncidentStatus.CANCELLED
            sentraRepository.updateIncidentStatus(incidentId, targetStatus, note)
            cacheDao.upsertIncident(
                CachedIncidentEntity(
                    id = incidentId,
                    userId = currentUserId,
                    activationMethod = _activeSosPlan.value?.incident?.activationMethod ?: ActivationMethod.MANUAL_HOLD.name,
                    status = targetStatus.name,
                    locationStatus = _activeSosPlan.value?.incident?.locationStatus ?: LocationStatus.UNAVAILABLE.name,
                    latitude = _activeSosPlan.value?.incident?.latitude,
                    longitude = _activeSosPlan.value?.incident?.longitude,
                    accuracyMeters = _activeSosPlan.value?.incident?.accuracyMeters,
                    readableAddress = _activeSosPlan.value?.incident?.readableAddress,
                    emergencyMessage = _activeSosPlan.value?.incident?.emergencyMessage ?: "SOS Incident",
                    shareLink = _activeSosPlan.value?.incident?.shareLink,
                    notes = note,
                    createdAtMillis = System.currentTimeMillis(),
                    updatedAtMillis = System.currentTimeMillis(),
                    pendingCloudSync = false
                )
            )
            preferencesManager.setActiveIncidentId(null)
            _activeSosPlan.value = null
            _statusMessage.value = targetStatus.label
        }
    }

    fun observeAttemptsForIncident(incidentId: String) =
        sentraRepository.observeNotificationAttempts(currentUserId, incidentId)
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                emit(emptyList())
            }

    fun startSafetyCheckIn(title: String, intervalMinutes: Long) {
        viewModelScope.launch {
            val loc = _locationState.value
            sentraRepository.createCheckIn(
                title = title,
                intervalMinutes = intervalMinutes,
                latitude = loc.latitude,
                longitude = loc.longitude,
                readableAddress = loc.readableAddress
            ).onSuccess {
                _statusMessage.value = "Safety check-in timer started ($intervalMinutes min)."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to start safety check-in."
            }
        }
    }

    fun completeSafetyCheckIn(checkInId: String, safe: Boolean) {
        viewModelScope.launch {
            val target = if (safe) CheckInStatus.CHECKED_IN else CheckInStatus.CANCELLED
            sentraRepository.updateCheckInStatus(checkInId, target)
                .onSuccess { _statusMessage.value = target.label }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update check-in." }
        }
    }

    fun sendAiMessage(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isEmpty() || _aiStreamState.value is AiStreamState.Loading || _aiStreamState.value is AiStreamState.Streaming) {
            return
        }
        val historySnapshot = _chatMessages.value
            .filter { !it.isError && it.id != "welcome_ai" }
            .takeLast(12)
            .map { it.isUser to it.text }

        val userMsg = AiChatMessage(
            id = "u_${UUID.randomUUID()}",
            isUser = true,
            text = trimmed
        )
        _chatMessages.value = _chatMessages.value + userMsg
        _aiStreamState.value = AiStreamState.Loading

        viewModelScope.launch {
            val prefs = localPrefs.value
            val stations = (_policeStationsState.value as? UiState.Success)?.data.orEmpty()
            val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()

            if (!checkCurrentNetworkOnline()) {
                val offlineMsg = "You appear to be offline, so SENTRA AI cannot reach Gemini right now. Your manual SOS button, native SMS composer, and direct 112 emergency call remain available offline."
                _aiStreamState.value = AiStreamState.Error(offlineMsg)
                _chatMessages.value = _chatMessages.value + AiChatMessage(
                    id = "err_${UUID.randomUUID()}",
                    isUser = false,
                    text = offlineMsg,
                    isError = true
                )
                return@launch
            }

            try {
                var finalText = ""
                aiRepository.streamSafetyReply(
                    userPrompt = trimmed,
                    historyPairs = historySnapshot,
                    preferredLanguage = prefs.preferredLanguage,
                    location = _locationState.value,
                    nearestStation = stations.firstOrNull(),
                    trustedContactCount = contacts.size
                ).collect { accumulated ->
                    finalText = accumulated
                    _aiStreamState.value = AiStreamState.Streaming(accumulated)
                }

                _aiStreamState.value = AiStreamState.Idle
                if (finalText.isNotBlank()) {
                    _chatMessages.value = _chatMessages.value + AiChatMessage(
                        id = "ai_${UUID.randomUUID()}",
                        isUser = false,
                        text = finalText
                    )
                    if (prefs.aiSpokenResponses) {
                        voiceAssistantHelper.speak(finalText, prefs.preferredLanguage)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "SENTRA AI inference error", e)
                val errorText = e.localizedMessage
                    ?: "SENTRA AI could not respond right now. Use manual SOS or call 112 in an emergency."
                _aiStreamState.value = AiStreamState.Error(errorText)
                _chatMessages.value = _chatMessages.value + AiChatMessage(
                    id = "err_${UUID.randomUUID()}",
                    isUser = false,
                    text = errorText,
                    isError = true
                )
            }
        }
    }

    fun listenVoiceForAi(onCaptured: (String) -> Unit) {
        val lang = localPrefs.value.preferredLanguage
        voiceAssistantHelper.listenOnce(
            languageTag = lang,
            onResult = onCaptured,
            onError = { err -> _statusMessage.value = err }
        )
    }

    fun testVoicePhrase(onResult: (transcript: String, matched: Boolean) -> Unit) {
        val prefs = localPrefs.value
        voiceAssistantHelper.listenOnce(
            languageTag = prefs.preferredLanguage,
            onResult = { transcript ->
                val matched = VoiceSosBus.matchesPhrase(transcript, prefs.voicePhrase)
                onResult(transcript, matched)
            },
            onError = { err -> _statusMessage.value = err }
        )
    }

    suspend fun deleteAccountAndAllLocalData(): Result<Unit> {
        VoiceSosService.stop(appContext)
        val cloudResult = sentraRepository.deleteAllUserData()
        cacheDao.deleteUserAttempts(currentUserId)
        cacheDao.deleteUserIncidents(currentUserId)
        preferencesManager.clearAll()
        return cloudResult
    }

    override fun onCleared() {
        super.onCleared()
        voiceCountdownJob?.cancel()
        voiceAssistantHelper.release()
        networkCallback?.let { cb ->
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            try {
                cm?.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
            }
        }
    }

    private fun CachedIncidentEntity.toDomain(): EmergencyIncident =
        EmergencyIncident(
            id = id,
            userId = userId,
            activationMethod = activationMethod,
            status = status,
            locationStatus = locationStatus,
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = accuracyMeters,
            readableAddress = readableAddress,
            emergencyMessage = emergencyMessage,
            shareLink = shareLink,
            notes = notes,
            createdAt = Timestamp(Date(createdAtMillis)),
            updatedAt = Timestamp(Date(updatedAtMillis))
        )
}
