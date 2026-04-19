package com.fieldexplorer.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class AcceptedLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Long,
) {
    fun isAccepted(
        maxAccuracyMeters: Float = 15f,
        maxAgeMillis: Long = 5_000L,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean = accuracy <= maxAccuracyMeters && nowMillis - timestamp in 0..maxAgeMillis
}

object SharedLocationProvider {
    @Volatile
    private var lastAcceptedLocation: AcceptedLocation? = null

    suspend fun getAcceptedLocation(context: Context): AcceptedLocation? {
        if (!hasLocationPermission(context)) return null
        lastAcceptedLocation?.takeIf { cached -> cached.isAccepted() }?.let { return it }
        FieldLocationStore.latestAccepted()?.toAcceptedLocation()?.let { accepted ->
            lastAcceptedLocation = accepted
        }
        val client = LocationServices.getFusedLocationProviderClient(context)
        val current = client.awaitCurrentLocation()?.toAcceptedLocation()
        val stored = FieldLocationStore.latestAccepted()?.toAcceptedLocation()
        val last = client.awaitLastLocation()?.toAcceptedLocation()
        val bestAccepted = listOfNotNull(lastAcceptedLocation, current, stored, last)
            .filter { it.isAccepted() }
            .minWithOrNull(
                compareBy<AcceptedLocation> { it.accuracy }
                    .thenByDescending { it.timestamp },
            )

        if (bestAccepted != null) {
            lastAcceptedLocation = bestAccepted
            return bestAccepted
        }

        return lastAcceptedLocation?.takeIf { it.isAccepted() }
    }

    private fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    private suspend fun com.google.android.gms.location.FusedLocationProviderClient.awaitCurrentLocation(): Location? {
        val tokenSource = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
            .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
            .setDurationMillis(3_500L)
            .setMaxUpdateAgeMillis(1_500L)
            .build()
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { tokenSource.cancel() }
            getCurrentLocation(request, tokenSource.token)
                .addOnSuccessListener { continuation.resume(it) }
                .addOnFailureListener { continuation.resume(null) }
        }
    }

    private suspend fun com.google.android.gms.location.FusedLocationProviderClient.awaitLastLocation(): Location? =
        suspendCancellableCoroutine { continuation ->
            lastLocation
                .addOnSuccessListener { continuation.resume(it) }
                .addOnFailureListener { continuation.resume(null) }
        }

    private fun Location.toAcceptedLocation(): AcceptedLocation = AcceptedLocation(
        latitude = latitude,
        longitude = longitude,
        accuracy = accuracy,
        timestamp = time,
    )

    private fun com.fieldexplorer.domain.model.LocationSnapshot.toAcceptedLocation(): AcceptedLocation = AcceptedLocation(
        latitude = latitude,
        longitude = longitude,
        accuracy = accuracy,
        timestamp = timestamp,
    )
}
