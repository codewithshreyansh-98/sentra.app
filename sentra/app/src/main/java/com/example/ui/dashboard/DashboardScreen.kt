package com.example.ui.dashboard

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.LocalSafetyPrefs
import com.example.data.model.ActivationMethod
import com.example.data.model.CheckInStatus
import com.example.data.model.DeliveryStatus
import com.example.data.model.EmergencyIncident
import com.example.data.model.IncidentStatus
import com.example.data.model.LocationSnapshot
import com.example.data.model.LocationStatus
import com.example.data.model.PoliceStation
import com.example.data.model.SafetyCheckIn
import com.example.data.model.TrustedContact
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.location.LocationTracker
import com.example.sos.SosEngine
import com.example.sos.SosLaunchPlan
import com.example.ui.components.Emergency112QuickButton
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.SentraGlassCard
import com.example.ui.components.SentraSosHoldButton
import com.example.ui.components.StatusPill
import com.example.ui.theme.SentraBgPrimary
import com.example.ui.theme.SentraBgSecondary
import com.example.ui.theme.SentraBrightCyan
import com.example.ui.theme.SentraElectricBlue
import com.example.ui.theme.SentraEmergencyRed
import com.example.ui.theme.SentraSuccessGreen
import com.example.ui.theme.SentraTextPrimary
import com.example.ui.theme.SentraTextSecondary
import com.example.ui.theme.SentraWarningAmber
import com.example.voice.VoiceGuardStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    profile: UserProfile?,
    contacts: List<TrustedContact>,
    incidents: List<EmergencyIncident>,
    checkInsState: UiState<List<SafetyCheckIn>>,
    checkInRemainingSeconds: Long?,
    location: LocationSnapshot,
    isLocationRefreshing: Boolean,
    stationsState: UiState<List<PoliceStation>>,
    localPrefs: LocalSafetyPrefs,
    voiceGuardStatus: VoiceGuardStatus,
    voiceCountdown: VoiceCountdownState,
    activeSosPlan: SosLaunchPlan?,
    isSosTriggering: Boolean,
    isOnline: Boolean,
    sosEngine: SosEngine,
    onTriggerSos: () -> Unit,
    onCancelVoiceCountdown: () -> Unit,
    onConfirmVoiceCountdownNow: () -> Unit,
    onToggleVoiceGuard: (Boolean) -> Unit,
    onMarkSmsOpened: (SosLaunchPlan) -> Unit,
    onMarkShared: (SosLaunchPlan) -> Unit,
    onMarkAttemptAcknowledged: (String, String) -> Unit,
    onResolveIncident: (String, Boolean) -> Unit,
    onRefreshLocation: () -> Unit,
    onStartCheckIn: (String, Long) -> Unit,
    onCompleteCheckIn: (String, Boolean) -> Unit,
    onNavigateExplore: () -> Unit,
    onNavigateAi: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateProfile: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showCheckInDialog by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleVoiceGuard(true)
        } else {
            onShowMessage("Microphone permission denied. Voice SOS remains off; manual SOS is always available.")
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) {
            onRefreshLocation()
        } else {
            onShowMessage("Location permission denied.")
        }
    }

    val greetingPrefix = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            else -> "Good Evening"
        }
    }
    val todayLabel = remember {
        SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date())
    }
    val displayName = profile?.fullName?.takeIf { it.isNotBlank() } ?: "Guardian"

    val activeCheckIn = (checkInsState as? UiState.Success)?.data
        ?.firstOrNull { it.parsedStatus == CheckInStatus.ACTIVE || it.parsedStatus == CheckInStatus.MISSED }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SentraBgPrimary, SentraBgSecondary, SentraBgPrimary)))
    ) {
        item {
            OfflineStatusBanner(isOnline = isOnline)
        }

        // Greeting Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(SentraBgSecondary)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_sentra_hero_banner),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.32f)
                )
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = todayLabel.uppercase(Locale.getDefault()),
                                style = MaterialTheme.typography.labelSmall,
                                color = SentraBrightCyan
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "$greetingPrefix, $displayName",
                                style = MaterialTheme.typography.headlineMedium,
                                color = SentraTextPrimary
                            )
                        }
                        StatusPill(
                            text = if (activeSosPlan != null) "SOS ACTIVE" else "GUARD READY",
                            color = if (activeSosPlan != null) SentraEmergencyRed else SentraSuccessGreen,
                            icon = Icons.Default.Shield
                        )
                    }
                }
            }
        }

        // Voice SOS Trigger Confirmation Safeguard Banner
        if (voiceCountdown.active) {
            item {
                SentraGlassCard(accentColor = SentraEmergencyRed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = SentraEmergencyRed)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Voice SOS Phrase Detected (${voiceCountdown.secondsRemaining}s)",
                            style = MaterialTheme.typography.titleMedium,
                            color = SentraEmergencyRed
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Heard: \"${voiceCountdown.heardTranscript}\". Confirming to avoid accidental trigger.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextPrimary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onCancelVoiceCountdown,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = onConfirmVoiceCountdownNow,
                            colors = ButtonDefaults.buttonColors(containerColor = SentraEmergencyRed),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Trigger Now")
                        }
                    }
                }
            }
        }

        // Active Missed Check-In Urgent Alert
        if (activeCheckIn?.parsedStatus == CheckInStatus.MISSED) {
            item {
                SentraGlassCard(accentColor = SentraEmergencyRed) {
                    Text(
                        text = "MISSED CHECK-IN: ${activeCheckIn.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = SentraEmergencyRed,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Your check-in deadline passed. Confirm you are safe or launch an SOS alert.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextPrimary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onCompleteCheckIn(activeCheckIn.id, true) },
                            colors = ButtonDefaults.buttonColors(containerColor = SentraSuccessGreen),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("I'm Safe", color = SentraBgPrimary, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onTriggerSos,
                            colors = ButtonDefaults.buttonColors(containerColor = SentraEmergencyRed),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Trigger SOS")
                        }
                    }
                }
            }
        }

        // Central SOS Hold Button OR Active SOS Incident Panel
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                SentraSosHoldButton(
                    isTriggering = isSosTriggering,
                    onSosActivated = onTriggerSos
                )
                Spacer(Modifier.height(12.dp))
                Emergency112QuickButton(
                    onCall112 = {
                        if (!sosEngine.dialEmergency112(context)) {
                            onShowMessage("Unable to open phone dialer on this device. Dial 112 manually.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Live Active SOS Incident Card (Honest Delivery Statuses)
        if (activeSosPlan != null) {
            item {
                ActiveSosIncidentCard(
                    plan = activeSosPlan,
                    onSendSms = {
                        val opened = sosEngine.openSmsComposer(
                            context,
                            activeSosPlan.smsRecipients,
                            activeSosPlan.messageBody
                        )
                        if (opened) {
                            onMarkSmsOpened(activeSosPlan)
                        } else {
                            onShowMessage("No SMS app available. Use Share Alert or Call 112.")
                        }
                    },
                    onShareSheet = {
                        val opened = sosEngine.openShareSheet(context, activeSosPlan.messageBody)
                        if (opened) {
                            onMarkShared(activeSosPlan)
                        } else {
                            onShowMessage("Unable to open share sheet.")
                        }
                    },
                    onAcknowledgeAttempt = { attemptId ->
                        onMarkAttemptAcknowledged(activeSosPlan.incident.id, attemptId)
                    },
                    onResolve = { onResolveIncident(activeSosPlan.incident.id, true) },
                    onCancel = { onResolveIncident(activeSosPlan.incident.id, false) }
                )
            }
        }

        // Voice SOS Card + Trusted Contacts Row
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SentraGlassCard(
                    accentColor = if (voiceGuardStatus.isServiceActive) SentraBrightCyan else SentraElectricBlue,
                    onClick = onNavigateProfile,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = SentraBrightCyan)
                        StatusPill(
                            text = if (voiceGuardStatus.isServiceActive) "LISTENING" else "OFF",
                            color = if (voiceGuardStatus.isServiceActive) SentraSuccessGreen else SentraTextSecondary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Voice SOS", style = MaterialTheme.typography.titleMedium, color = SentraTextPrimary)
                    Text(
                        text = "\"${localPrefs.voicePhrase}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            if (voiceGuardStatus.isServiceActive) {
                                onToggleVoiceGuard(false)
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    onToggleVoiceGuard(true)
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("toggle_voice_sos_button")
                    ) {
                        Text(if (voiceGuardStatus.isServiceActive) "Stop Voice" else "Start Voice")
                    }
                }

                SentraGlassCard(
                    accentColor = if (contacts.isEmpty()) SentraWarningAmber else SentraSuccessGreen,
                    onClick = onNavigateProfile,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = null, tint = SentraElectricBlue)
                        StatusPill(
                            text = "${contacts.size} SAVED",
                            color = if (contacts.isEmpty()) SentraWarningAmber else SentraSuccessGreen
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Trusted Circle", style = MaterialTheme.typography.titleMedium, color = SentraTextPrimary)
                    Text(
                        text = contacts.firstOrNull()?.let { "Primary: ${it.name}" }
                            ?: "No contacts yet — tap to add",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary,
                        maxLines = 2
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onNavigateProfile,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(if (contacts.isEmpty()) "Add Contact" else "Manage")
                    }
                }
            }
        }

        // Safety Check-In Card
        item {
            SentraGlassCard(
                accentColor = if (activeCheckIn != null) SentraBrightCyan else SentraElectricBlue
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = SentraBrightCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Safety Check-In", style = MaterialTheme.typography.titleLarge, color = SentraTextPrimary)
                    }
                    if (activeCheckIn != null && checkInRemainingSeconds != null) {
                        val mins = checkInRemainingSeconds / 60
                        val secs = checkInRemainingSeconds % 60
                        StatusPill(
                            text = String.format(Locale.US, "%02d:%02d LEFT", mins, secs),
                            color = SentraBrightCyan
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (activeCheckIn?.parsedStatus == CheckInStatus.ACTIVE) {
                    Text(
                        text = "Active: ${activeCheckIn.title}. Tap 'I'm Safe' before the timer runs out.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onCompleteCheckIn(activeCheckIn.id, true) },
                            colors = ButtonDefaults.buttonColors(containerColor = SentraSuccessGreen),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SentraBgPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("I'm Safe", color = SentraBgPrimary, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onCompleteCheckIn(activeCheckIn.id, false) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Cancel Timer")
                        }
                    }
                } else {
                    Text(
                        text = "Set a timed check-in reminder for commutes or walks. If missed, SENTRA notifies you immediately.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showCheckInDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("start_checkin_button")
                    ) {
                        Text("Start Safety Check-In")
                    }
                }
            }
        }

        // Current Location & Nearby Police Discovery
        item {
            SentraGlassCard(accentColor = SentraElectricBlue) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = SentraBrightCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Location & Nearby Police", style = MaterialTheme.typography.titleLarge, color = SentraTextPrimary)
                    }
                    IconButton(
                        onClick = {
                            if (location.status == LocationStatus.PERMISSION_DENIED) {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else {
                                onRefreshLocation()
                            }
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh location", tint = SentraBrightCyan)
                    }
                }

                Text(
                    text = when (location.status) {
                        LocationStatus.CAPTURED -> {
                            val addr = location.readableAddress ?: String.format(
                                Locale.US,
                                "%.5f, %.5f",
                                location.latitude ?: 0.0,
                                location.longitude ?: 0.0
                            )
                            val acc = location.accuracyMeters?.let { " • Accuracy ~${it.toInt()}m" }.orEmpty()
                            "$addr$acc"
                        }
                        LocationStatus.PERMISSION_DENIED -> "Location permission required for GPS and nearby police lookup."
                        LocationStatus.UNAVAILABLE -> location.diagnosticMessage ?: "GPS fix unavailable."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = SentraTextSecondary
                )

                val nearest = (stationsState as? UiState.Success)?.data?.firstOrNull()
                if (nearest != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Nearest station: ${nearest.name} (${LocationTracker.formatDistance(nearest.distanceMeters)})",
                        style = MaterialTheme.typography.labelLarge,
                        color = SentraSuccessGreen
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onNavigateExplore,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.LocalPolice, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Police Map")
                    }
                    OutlinedButton(
                        onClick = {
                            if (location.status == LocationStatus.PERMISSION_DENIED) {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else {
                                onRefreshLocation()
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(if (isLocationRefreshing) "Locating..." else "Update GPS")
                    }
                }
            }
        }

        // SENTRA AI & Emergency History Cards
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SentraGlassCard(
                    accentColor = SentraBrightCyan,
                    onClick = onNavigateAi,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = SentraBrightCyan)
                    Spacer(Modifier.height(8.dp))
                    Text("SENTRA AI", style = MaterialTheme.typography.titleMedium, color = SentraTextPrimary)
                    Text(
                        text = "Calm safety companion powered by Gemini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
                }
                SentraGlassCard(
                    accentColor = SentraElectricBlue,
                    onClick = onNavigateHistory,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = SentraElectricBlue)
                    Spacer(Modifier.height(8.dp))
                    Text("History", style = MaterialTheme.typography.titleMedium, color = SentraTextPrimary)
                    Text(
                        text = "${incidents.size} logged incident(s).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showCheckInDialog) {
        var checkInTitle by remember { mutableStateOf("Safe Commute Check-In") }
        var selectedMinutes by remember { mutableStateOf(localPrefs.checkInReminderMinutes) }
        AlertDialog(
            onDismissRequest = { showCheckInDialog = false },
            title = { Text("Start Safety Check-In") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = checkInTitle,
                        onValueChange = { checkInTitle = it },
                        label = { Text("Activity Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Reminder Interval", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15L, 30L, 60L).forEach { mins ->
                            OutlinedButton(
                                onClick = { selectedMinutes = mins },
                                border = BorderStroke(
                                    1.dp,
                                    if (selectedMinutes == mins) SentraBrightCyan else SentraTextSecondary.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("${mins}m")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onStartCheckIn(checkInTitle, selectedMinutes)
                        showCheckInDialog = false
                    }
                ) {
                    Text("Start Timer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCheckInDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ActiveSosIncidentCard(
    plan: SosLaunchPlan,
    onSendSms: () -> Unit,
    onShareSheet: () -> Unit,
    onAcknowledgeAttempt: (String) -> Unit,
    onResolve: () -> Unit,
    onCancel: () -> Unit
) {
    val inc = plan.incident
    SentraGlassCard(accentColor = SentraEmergencyRed) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "EMERGENCY INCIDENT ACTIVE",
                style = MaterialTheme.typography.titleMedium,
                color = SentraEmergencyRed,
                fontWeight = FontWeight.Bold
            )
            StatusPill(text = inc.parsedStatus.label, color = SentraEmergencyRed)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "ID: ${inc.id} • ${inc.parsedLocationStatus.label}",
            style = MaterialTheme.typography.labelMedium,
            color = SentraBrightCyan
        )
        if (!plan.syncedToCloud) {
            Text(
                text = "Saved locally offline (will sync automatically when online).",
                style = MaterialTheme.typography.bodyMedium,
                color = SentraWarningAmber,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SentraBgPrimary.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = plan.messageBody,
                style = MaterialTheme.typography.bodyMedium,
                color = SentraTextPrimary,
                modifier = Modifier.padding(12.dp)
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onSendSms,
                enabled = plan.smsRecipients.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                modifier = Modifier.weight(1f).height(48.dp).testTag("open_sms_composer_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("SMS Contacts")
            }
            OutlinedButton(
                onClick = onShareSheet,
                modifier = Modifier.weight(1f).height(48.dp).testTag("share_sos_button")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Alert")
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("Recipient Delivery Status", style = MaterialTheme.typography.labelLarge, color = SentraTextPrimary)
        if (plan.attempts.isEmpty()) {
            Text(
                text = "No trusted contacts configured. Use Share Alert or Call 112.",
                style = MaterialTheme.typography.bodyMedium,
                color = SentraWarningAmber
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                plan.attempts.forEach { attempt ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SentraBgSecondary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(attempt.contactName, style = MaterialTheme.typography.titleMedium, color = SentraTextPrimary)
                                Text(
                                    text = attempt.parsedDeliveryStatus.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = when (attempt.parsedDeliveryStatus) {
                                        DeliveryStatus.ACKNOWLEDGED -> SentraSuccessGreen
                                        DeliveryStatus.COMPOSER_OPENED, DeliveryStatus.SHARED -> SentraBrightCyan
                                        else -> SentraWarningAmber
                                    }
                                )
                            }
                            if (attempt.parsedDeliveryStatus != DeliveryStatus.ACKNOWLEDGED) {
                                TextButton(onClick = { onAcknowledgeAttempt(attempt.id) }) {
                                    Text("Acknowledge")
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onResolve,
                colors = ButtonDefaults.buttonColors(containerColor = SentraSuccessGreen),
                modifier = Modifier.weight(1f).height(48.dp).testTag("resolve_sos_button")
            ) {
                Text("Resolve Safe", color = SentraBgPrimary, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(48.dp).testTag("cancel_sos_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Cancel")
            }
        }
    }
}
