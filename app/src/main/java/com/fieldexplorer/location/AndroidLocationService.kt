package com.fieldexplorer.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.fieldexplorer.domain.repository.LocationService
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AndroidLocationService(
    private val context: Context,
) : LocationService {

    override suspend fun getLastKnownLocation(): Pair<Double, Double>? {
        locationPermissionState() ?: return null
        SharedLocationProvider.getAcceptedLocation(context)?.let { accepted ->
            return accepted.latitude to accepted.longitude
        }
        FieldLocationStore.latestAccepted()?.let { snapshot ->
            return snapshot.latitude to snapshot.longitude
        }
        FieldLocationStore.latest()?.let { snapshot ->
            return snapshot.latitude to snapshot.longitude
        }

        val client = LocationServices.getFusedLocationProviderClient(context)
        return suspendCancellableCoroutine { continuation ->
            client.lastLocation
                .addOnSuccessListener { location ->
                    continuation.resume(location?.toCoordinates())
                }
                .addOnFailureListener {
                    continuation.resume(null)
                }
        }
    }

    override suspend fun getCurrentLocation(): Pair<Double, Double>? {
        locationPermissionState() ?: return null
        SharedLocationProvider.getAcceptedLocation(context)?.let { accepted ->
            return accepted.latitude to accepted.longitude
        }
        FieldLocationStore.latestAccepted()?.let { snapshot ->
            return snapshot.latitude to snapshot.longitude
        }
        getLastKnownLocation()?.let { return it }

        val permissionState = locationPermissionState() ?: return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        val priority = if (permissionState == LocationPermissionState.FINE) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val tokenSource = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder()
            .setPriority(priority)
            .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
            .setDurationMillis(2_500L)
            .setMaxUpdateAgeMillis(1_000L)
            .build()

        val currentLocation = suspendCancellableCoroutine<Pair<Double, Double>?> { continuation ->
            continuation.invokeOnCancellation { tokenSource.cancel() }
            client.getCurrentLocation(request, tokenSource.token)
                .addOnSuccessListener { location ->
                    continuation.resume(location?.toCoordinates())
                }
                .addOnFailureListener {
                    continuation.resume(null)
                }
        }
        return currentLocation ?: getLastKnownLocation()
    }

    private fun locationPermissionState(): LocationPermissionState? {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return when {
            fineGranted -> LocationPermissionState.FINE
            coarseGranted -> LocationPermissionState.COARSE
            else -> null
        }
    }

    private fun android.location.Location.toCoordinates(): Pair<Double, Double> = latitude to longitude

    private enum class LocationPermissionState {
        FINE,
        COARSE,
    }
}
