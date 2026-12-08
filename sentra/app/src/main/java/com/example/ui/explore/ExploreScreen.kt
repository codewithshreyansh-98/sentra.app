package com.example.ui.explore

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.LocationSnapshot
import com.example.data.model.LocationStatus
import com.example.data.model.PoliceStation
import com.example.data.model.UiState
import com.example.location.LocationTracker
import com.example.sos.SosEngine
import com.example.sos.SosLaunchPlan
import com.example.ui.components.Emergency112QuickButton
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.SentraGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SentraBgPrimary
import com.example.ui.theme.SentraBgSecondary
import com.example.ui.theme.SentraBorderSubtle
import com.example.ui.theme.SentraBrightCyan
import com.example.ui.theme.SentraCardBg
import com.example.ui.theme.SentraElectricBlue
import com.example.ui.theme.SentraEmergencyRed
import com.example.ui.theme.SentraSuccessGreen
import com.example.ui.theme.SentraTextPrimary
import com.example.ui.theme.SentraTextSecondary
import com.example.ui.theme.SentraWarningAmber
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max

@Composable
fun ExploreScreen(
    location: LocationSnapshot,
    isLocationRefreshing: Boolean,
    stationsState: UiState<List<PoliceStation>>,
    activeSosPlan: SosLaunchPlan?,
    isOnline: Boolean,
    sosEngine: SosEngine,
    onRefreshLocation: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedStation by remember { mutableStateOf<PoliceStation?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) {
            onRefreshLocation()
        } else {
            onShowMessage("Location permission denied. Enable it in Settings to locate nearby stations.")
        }
    }

    val stationsList = (stationsState as? UiState.Success)?.data.orEmpty()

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

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nearby Police & Live Map",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SentraTextPrimary
                    )
                    Text(
                        text = "Real OpenStreetMap discovery around your GPS position",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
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
                    },
                    modifier = Modifier.testTag("explore_refresh_location_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh location and stations", tint = SentraBrightCyan)
                }
            }
        }

        // Prominent 112 Access & Honest Disclaimer
        item {
            SentraGlassCard(accentColor = SentraEmergencyRed) {
                Emergency112QuickButton(
                    onCall112 = {
                        if (!sosEngine.dialEmergency112(context)) {
                            onShowMessage("Unable to open phone dialer. Please dial 112 directly.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "SENTRA helps you locate nearby stations and prepare location details, but does not automatically notify or replace official 112 emergency services.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SentraTextSecondary
                )
            }
        }

        // Live GPS Location Card + Interactive Radar Visualization
        item {
            SentraGlassCard(accentColor = SentraElectricBlue) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, tint = SentraBrightCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Live Location Radar", style = MaterialTheme.typography.titleLarge, color = SentraTextPrimary)
                    }
                    StatusPill(
                        text = location.status.label,
                        color = when (location.status) {
                            LocationStatus.CAPTURED -> SentraSuccessGreen
                            LocationStatus.PERMISSION_DENIED -> SentraEmergencyRed
                            LocationStatus.UNAVAILABLE -> SentraWarningAmber
                        }
                    )
                }

                Spacer(Modifier.height(10.dp))

                if (location.status == LocationStatus.CAPTURED &&
                    location.latitude != null &&
                    location.longitude != null
                ) {
                    TacticalRadarMap(
                        userLat = location.latitude,
                        userLng = location.longitude,
                        stations = stationsList,
                        selectedStation = selectedStation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = location.readableAddress ?: String.format(
                            Locale.US,
                            "%.5f, %.5f",
                            location.latitude,
                            location.longitude
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = SentraTextPrimary
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "LAT %.5f • LNG %.5f%s",
                            location.latitude,
                            location.longitude,
                            location.accuracyMeters?.let { " • ±${it.toInt()}m" }.orEmpty()
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = SentraBrightCyan
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val summary = activeSosPlan?.messageBody ?: buildString {
                                append("My current location: ")
                                append(location.readableAddress ?: "${location.latitude}, ${location.longitude}")
                                location.shareLink?.let { append("\nMap: $it") }
                            }
                            if (!sosEngine.openShareSheet(context, summary)) {
                                onShowMessage("Unable to open share sheet.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_current_location_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (activeSosPlan != null) "Share SOS Incident & Location" else "Share Current Location")
                    }
                } else {
                    Text(
                        text = location.diagnosticMessage ?: "Location unavailable.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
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
                        colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            if (location.status == LocationStatus.PERMISSION_DENIED) {
                                "Grant Location Permission"
                            } else if (isLocationRefreshing) {
                                "Acquiring GPS..."
                            } else {
                                "Retry GPS Fix"
                            }
                        )
                    }
                }
            }
        }

        // Stations List
        item {
            Text(
                text = "Discovered Police Stations",
                style = MaterialTheme.typography.titleLarge,
                color = SentraTextPrimary
            )
        }

        when (stationsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(28.dp)
                    ) {
                        CircularProgressIndicator(color = SentraBrightCyan)
                    }
                }
            }

            is UiState.Error -> {
                item {
                    SentraGlassCard(accentColor = SentraWarningAmber) {
                        Text(
                            text = stationsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SentraTextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onRefreshLocation,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Retry Station Lookup")
                        }
                    }
                }
            }

            is UiState.Success -> {
                if (stationsState.data.isEmpty()) {
                    item {
                        SentraGlassCard {
                            Text(
                                text = "No OpenStreetMap police station entries found within 8 km of your coordinates. Call 112 for immediate emergency assistance.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SentraTextSecondary
                            )
                        }
                    }
                } else {
                    items(stationsState.data, key = { it.id }) { station ->
                        val isSelected = selectedStation?.id == station.id
                        SentraGlassCard(
                            accentColor = if (isSelected) SentraBrightCyan else SentraElectricBlue,
                            onClick = { selectedStation = station }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocalPolice,
                                        contentDescription = null,
                                        tint = SentraBrightCyan,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = station.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SentraTextPrimary
                                    )
                                }
                                StatusPill(
                                    text = LocationTracker.formatDistance(station.distanceMeters),
                                    color = SentraSuccessGreen
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = station.address,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SentraTextSecondary
                            )
                            if (!station.phoneNumber.isNullOrBlank()) {
                                Text(
                                    text = "Verified phone: ${station.phoneNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SentraBrightCyan,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            } else {
                                Text(
                                    text = "No direct phone listed in map directory — dial 112 for emergency dispatch.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SentraTextSecondary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (!sosEngine.openNavigationToCoordinates(
                                                context,
                                                station.latitude,
                                                station.longitude,
                                                station.name
                                            )
                                        ) {
                                            onShowMessage("No navigation app found on this device.")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Navigate")
                                }
                                if (!station.phoneNumber.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            if (!sosEngine.dialPhoneNumber(context, station.phoneNumber)) {
                                                onShowMessage("Unable to open dialer.")
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Call")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TacticalRadarMap(
    userLat: Double,
    userLng: Double,
    stations: List<PoliceStation>,
    selectedStation: PoliceStation?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = SentraBgPrimary,
        border = BorderStroke(1.dp, SentraBorderSubtle)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = (size.minDimension / 2f) * 0.85f

            // Concentric range rings
            listOf(0.33f, 0.66f, 1.0f).forEach { factor ->
                drawCircle(
                    color = SentraBorderSubtle.copy(alpha = 0.65f),
                    radius = maxRadius * factor,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            // Crosshairs
            drawLine(
                color = SentraBorderSubtle.copy(alpha = 0.45f),
                start = Offset(center.x, 0f),
                end = Offset(center.x, size.height),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = SentraBorderSubtle.copy(alpha = 0.45f),
                start = Offset(0f, center.y),
                end = Offset(size.width, center.y),
                strokeWidth = 1.dp.toPx()
            )

            val maxMeters = max(1500.0, stations.maxOfOrNull { it.distanceMeters } ?: 3000.0)
            val metersPerDegLat = 111_320.0
            val metersPerDegLng = 111_320.0 * cos(Math.toRadians(userLat))

            stations.forEach { st ->
                val dyMeters = (st.latitude - userLat) * metersPerDegLat
                val dxMeters = (st.longitude - userLng) * metersPerDegLng
                val px = center.x + ((dxMeters / maxMeters) * maxRadius).toFloat()
                val py = center.y - ((dyMeters / maxMeters) * maxRadius).toFloat()
                val pinOffset = Offset(
                    px.coerceIn(14f, size.width - 14f),
                    py.coerceIn(14f, size.height - 14f)
                )
                val isSelected = selectedStation?.id == st.id
                drawLine(
                    color = SentraElectricBlue.copy(alpha = if (isSelected) 0.7f else 0.25f),
                    start = center,
                    end = pinOffset,
                    strokeWidth = if (isSelected) 2.dp.toPx() else 1.dp.toPx()
                )
                drawCircle(
                    color = if (isSelected) SentraBrightCyan else SentraSuccessGreen,
                    radius = if (isSelected) 8.dp.toPx() else 5.5.dp.toPx(),
                    center = pinOffset
                )
            }

            // User GPS beacon
            drawCircle(
                color = SentraElectricBlue.copy(alpha = 0.28f),
                radius = 16.dp.toPx(),
                center = center
            )
            drawCircle(
                color = SentraBrightCyan,
                radius = 6.dp.toPx(),
                center = center
            )
        }
    }
}
