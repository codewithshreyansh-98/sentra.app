package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.LocationSnapshot
import com.example.data.model.LocationStatus
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class LocationTracker(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isGpsEnabled(): Boolean {
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    @SuppressLint("MissingPermission")
    suspend fun captureCurrentLocation(): LocationSnapshot {
        if (!hasLocationPermission()) {
            return LocationSnapshot(
                status = LocationStatus.PERMISSION_DENIED,
                diagnosticMessage = "Location permission not granted. Grant permission for GPS coordinates."
            )
        }
        val gpsActive = isGpsEnabled()

        val freshLocation = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

        val resolved = freshLocation ?: withTimeoutOrNull(3_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        }

        if (resolved == null) {
            val diag = if (!gpsActive) {
                "Device GPS/Location services are turned off."
            } else {
                "Unable to acquire a GPS fix right now."
            }
            return LocationSnapshot(
                status = LocationStatus.UNAVAILABLE,
                diagnosticMessage = diag
            )
        }

        val address = reverseGeocode(resolved.latitude, resolved.longitude)
        val formattedLat = String.format(Locale.US, "%.6f", resolved.latitude)
        val formattedLng = String.format(Locale.US, "%.6f", resolved.longitude)
        val link = "https://maps.google.com/?q=$formattedLat,$formattedLng"

        return LocationSnapshot(
            status = LocationStatus.CAPTURED,
            latitude = resolved.latitude,
            longitude = resolved.longitude,
            accuracyMeters = if (resolved.hasAccuracy()) resolved.accuracy else null,
            readableAddress = address,
            shareLink = link,
            capturedAtMillis = System.currentTimeMillis(),
            diagnosticMessage = if (!gpsActive) "Using last known location (GPS currently off)." else null
        )
    }

    private suspend fun reverseGeocode(lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        try {
            val geocoder = Geocoder(appContext, Locale.getDefault())
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(3_500L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lng, 1) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    }
                }.orEmpty()
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lng, 1).orEmpty()
            }
            val first = addresses.firstOrNull() ?: return@withContext null
            val parts = listOfNotNull(
                first.featureName?.takeIf { it != first.subThoroughfare },
                first.thoroughfare,
                first.subLocality,
                first.locality,
                first.adminArea
            ).distinct()
            if (parts.isNotEmpty()) parts.joinToString(", ") else first.getAddressLine(0)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val earthRadiusMeters = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return earthRadiusMeters * c
        }

        fun formatDistance(meters: Double): String {
            return if (meters < 1000) {
                "${meters.toInt()} m"
            } else {
                String.format(Locale.US, "%.1f km", meters / 1000.0)
            }
        }
    }
}
