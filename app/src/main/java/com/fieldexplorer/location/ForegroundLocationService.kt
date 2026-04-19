package com.fieldexplorer.location

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.fieldexplorer.FieldExplorerApplication
import com.fieldexplorer.MainActivity
import com.fieldexplorer.R
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ForegroundLocationService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Tracking GPS for field capture"))
        primeLocationSnapshot()
        val settingsRepository = (application as FieldExplorerApplication).container.settingsRepository
        serviceScope.launch {
            settingsRepository.appSettings.collectLatest { settings ->
                restartLocationUpdates(settings.gpsIntervalSeconds)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasLocationPermission()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun restartLocationUpdates(intervalSeconds: Int) {
        if (!hasLocationPermission()) return
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }

        val intervalMillis = intervalSeconds
            .coerceIn(DEFAULT_BACKGROUND_REFRESH_SECONDS, DEFAULT_BACKGROUND_REFRESH_SECONDS) * 1_000L
        val request = LocationRequest.Builder(
            resolvePriority(),
            intervalMillis,
        )
            .setMinUpdateIntervalMillis((intervalMillis / 2).coerceAtLeast(1_000L))
            .setMinUpdateDistanceMeters(0f)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val latest = result.lastLocation ?: return
                publishLocation(latest)
            }
        }
        locationCallback = callback
        fusedLocationClient.requestLocationUpdates(
            request,
            callback,
            mainLooper,
        )
    }

    private fun primeLocationSnapshot() {
        if (!hasLocationPermission()) return
        fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
                location?.let(::publishLocation)
            }
        val tokenSource = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder()
            .setPriority(resolvePriority())
            .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
            .setDurationMillis(2_500L)
            .setMaxUpdateAgeMillis(1_000L)
            .build()
        fusedLocationClient.getCurrentLocation(request, tokenSource.token)
            .addOnSuccessListener { location ->
                location?.let(::publishLocation)
            }
    }

    private fun publishLocation(location: Location) {
        FieldLocationStore.update(location)
        startForeground(
            NOTIFICATION_ID,
            buildNotification(
                "GPS ${"%.5f".format(location.latitude)}, ${"%.5f".format(location.longitude)} | ±${location.accuracy.toInt()} m",
            ),
        )
    }

    private fun resolvePriority(): Int =
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    private fun buildNotification(contentText: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Field GPS Tracking",
            NotificationManager.IMPORTANCE_LOW,
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "field_location_tracking"
        private const val NOTIFICATION_ID = 4102
        private const val DEFAULT_BACKGROUND_REFRESH_SECONDS = 5

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ForegroundLocationService::class.java),
                )
            }
        }
    }
}
