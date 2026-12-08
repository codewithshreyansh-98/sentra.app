package com.example.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivationMethod
import com.example.data.model.CheckInStatus
import com.example.data.model.DeliveryStatus
import com.example.data.model.EmergencyIncident
import com.example.data.model.IncidentStatus
import com.example.data.model.NotificationAttempt
import com.example.data.model.SafetyCheckIn
import com.example.data.model.UiState
import com.example.ui.components.SentraGlassCard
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
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    incidents: List<EmergencyIncident>,
    checkInsState: UiState<List<SafetyCheckIn>>,
    observeAttempts: (String) -> Flow<List<NotificationAttempt>>,
    onMarkAttemptAcknowledged: (String, String) -> Unit,
    onResolveIncident: (String, Boolean) -> Unit
) {
    var inspectedIncident by remember { mutableStateOf<EmergencyIncident?>(null) }

    val checkIns = (checkInsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SentraBgPrimary, SentraBgSecondary, SentraBgPrimary)))
    ) {
        item {
            Text(
                text = "Emergency & Check-In History",
                style = MaterialTheme.typography.headlineMedium,
                color = SentraTextPrimary
            )
            Text(
                text = "Synced with Cloud Firestore & preserved locally offline",
                style = MaterialTheme.typography.bodyMedium,
                color = SentraTextSecondary
            )
        }

        if (incidents.isEmpty()) {
            item {
                SentraGlassCard {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = SentraBrightCyan,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No SOS Incidents Recorded",
                            style = MaterialTheme.typography.titleMedium,
                            color = SentraTextPrimary
                        )
                        Text(
                            text = "When you activate manual or Voice SOS, full timestamps, GPS coordinates, and recipient statuses appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SentraTextSecondary
                        )
                    }
                }
            }
        } else {
            items(incidents, key = { it.id }) { inc ->
                val statusColor = when (inc.parsedStatus) {
                    IncidentStatus.RESOLVED -> SentraSuccessGreen
                    IncidentStatus.CANCELLED -> SentraTextSecondary
                    IncidentStatus.ACKNOWLEDGED -> SentraBrightCyan
                    else -> SentraEmergencyRed
                }
                val dateLabel = inc.createdAt?.toDate()?.let {
                    SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault()).format(it)
                } ?: "Pending timestamp"

                SentraGlassCard(
                    accentColor = statusColor,
                    onClick = { inspectedIncident = inc }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (inc.parsedMethod == ActivationMethod.VOICE_SOS) {
                                    Icons.Default.Mic
                                } else {
                                    Icons.Default.Shield
                                },
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when (inc.parsedMethod) {
                                    ActivationMethod.VOICE_SOS -> "Voice SOS"
                                    ActivationMethod.CHECKIN_MISSED -> "Missed Check-In SOS"
                                    ActivationMethod.MANUAL_HOLD -> "Manual Hold SOS"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = SentraTextPrimary
                            )
                        }
                        StatusPill(text = inc.parsedStatus.label, color = statusColor)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(dateLabel, style = MaterialTheme.typography.labelMedium, color = SentraBrightCyan)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = SentraTextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = inc.readableAddress ?: inc.parsedLocationStatus.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SentraTextSecondary,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = "Tap to inspect ID & delivery log",
                        style = MaterialTheme.typography.labelSmall,
                        color = SentraElectricBlue,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        if (checkIns.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Safety Check-In Logs",
                    style = MaterialTheme.typography.titleLarge,
                    color = SentraTextPrimary
                )
            }
            items(checkIns, key = { it.id }) { chk ->
                val color = when (chk.parsedStatus) {
                    CheckInStatus.CHECKED_IN -> SentraSuccessGreen
                    CheckInStatus.MISSED -> SentraEmergencyRed
                    CheckInStatus.ACTIVE -> SentraBrightCyan
                    CheckInStatus.CANCELLED -> SentraTextSecondary
                }
                SentraGlassCard(accentColor = color) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(chk.title, style = MaterialTheme.typography.titleMedium, color = SentraTextPrimary)
                        StatusPill(text = chk.parsedStatus.label, color = color)
                    }
                    Text(
                        text = "Interval: ${chk.intervalMinutes} min • Due: ${
                            SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(chk.dueAtMillis))
                        }",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }

    inspectedIncident?.let { inc ->
        val attempts by observeAttempts(inc.id).collectAsStateWithLifecycle(initialValue = emptyList())
        AlertDialog(
            onDismissRequest = { inspectedIncident = null },
            title = { Text("Incident Details") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text("Incident ID: ${inc.id}", style = MaterialTheme.typography.labelMedium, color = SentraBrightCyan)
                    Text("Status: ${inc.parsedStatus.label}", style = MaterialTheme.typography.titleMedium)
                    Text("Location: ${inc.readableAddress ?: inc.parsedLocationStatus.label}", style = MaterialTheme.typography.bodyMedium)
                    if (inc.latitude != null && inc.longitude != null) {
                        Text(
                            text = String.format(Locale.US, "Coords: %.5f, %.5f", inc.latitude, inc.longitude),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SentraBgPrimary
                    ) {
                        Text(
                            text = inc.emergencyMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Text("Notification Attempts (${attempts.size})", style = MaterialTheme.typography.labelLarge)
                    if (attempts.isEmpty()) {
                        Text("No trusted contact attempts logged for this incident.", style = MaterialTheme.typography.bodyMedium, color = SentraTextSecondary)
                    } else {
                        attempts.forEach { att ->
                            Surface(shape = RoundedCornerShape(10.dp), color = SentraBgSecondary) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().padding(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(att.contactName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${att.parsedChannel.label} • ${att.parsedDeliveryStatus.label}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SentraTextSecondary
                                        )
                                    }
                                    if (att.parsedDeliveryStatus != DeliveryStatus.ACKNOWLEDGED && !inc.parsedStatus.isTerminal) {
                                        TextButton(onClick = { onMarkAttemptAcknowledged(inc.id, att.id) }) {
                                            Text("Ack")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!inc.parsedStatus.isTerminal) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onResolveIncident(inc.id, true)
                                    inspectedIncident = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SentraSuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SentraBgPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Resolve", color = SentraBgPrimary, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onResolveIncident(inc.id, false)
                                    inspectedIncident = null
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedIncident = null }) { Text("Close") }
            }
        )
    }
}
