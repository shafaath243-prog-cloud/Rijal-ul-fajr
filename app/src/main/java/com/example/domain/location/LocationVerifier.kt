package com.example.domain.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.data.model.LocationVerificationStatus
import com.example.data.model.MosqueSettings
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LocationCheckResult(
    val status: LocationVerificationStatus,
    val distanceMeters: Double? = null,
    val note: String? = null
)

object LocationVerifier {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusMeters * c
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentCoordinates(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        return suspendCancellableCoroutine { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        cont.resume(loc.latitude to loc.longitude)
                    } else {
                        client.lastLocation
                            .addOnSuccessListener { last ->
                                cont.resume(last?.let { it.latitude to it.longitude })
                            }
                            .addOnFailureListener { cont.resume(null) }
                    }
                }
                .addOnFailureListener {
                    client.lastLocation
                        .addOnSuccessListener { last ->
                            cont.resume(last?.let { it.latitude to it.longitude })
                        }
                        .addOnFailureListener { cont.resume(null) }
                }
        }
    }

    suspend fun verifyAgainstMosque(context: Context, settings: MosqueSettings): LocationCheckResult {
        if (!settings.locationVerificationEnabled) {
            return LocationCheckResult(LocationVerificationStatus.NOT_REQUIRED)
        }
        if (!hasLocationPermission(context)) {
            return LocationCheckResult(
                status = LocationVerificationStatus.PERMISSION_DENIED,
                note = "Location permission was not granted while mosque verification was enabled."
            )
        }
        val coords = getCurrentCoordinates(context)
            ?: return LocationCheckResult(
                status = LocationVerificationStatus.LOCATION_UNAVAILABLE,
                note = "GPS coordinates unavailable during submission."
            )
        val distance = haversineMeters(
            coords.first,
            coords.second,
            settings.latitude,
            settings.longitude
        )
        return if (distance <= settings.permittedRadiusMeters) {
            LocationCheckResult(
                status = LocationVerificationStatus.WITHIN_RADIUS,
                distanceMeters = distance
            )
        } else {
            LocationCheckResult(
                status = LocationVerificationStatus.OUTSIDE_RADIUS,
                distanceMeters = distance,
                note = "Submitted ${distance.toInt()}m away from mosque (limit ${settings.permittedRadiusMeters.toInt()}m)."
            )
        }
    }
}
