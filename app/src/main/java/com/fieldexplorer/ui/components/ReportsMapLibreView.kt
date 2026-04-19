package com.fieldexplorer.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.domain.model.ReportWithPhotos
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.roundToInt

private const val DEFAULT_MAP_ZOOM = 13.0
private const val DETAIL_MAP_ZOOM = 16.0
private const val MAP_ANIMATION_DURATION_MS = 700
private const val LOGO_BOTTOM_MARGIN_DP = 176
private const val ATTRIBUTION_BOTTOM_MARGIN_DP = 174
private const val ORNAMENT_SIDE_MARGIN_DP = 16
private const val ATTRIBUTION_START_MARGIN_DP = 84

const val MAP_STYLE_SATELLITE = "asset://map_styles/satellite.json"
const val MAP_STYLE_STREET = "https://tiles.openfreemap.org/styles/liberty"

data class MapCameraRequest(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
    val sequence: Long,
)

@Composable
fun ReportsMapLibreView(
    reports: List<ReportWithPhotos>,
    selectedReportId: String?,
    mapStyleUri: String,
    cameraRequest: MapCameraRequest?,
    currentLocation: Pair<Double, Double>,
    showUserLocation: Boolean,
    zoomInClicks: Int,
    zoomOutClicks: Int,
    modifier: Modifier = Modifier,
    onReportSelected: (String) -> Unit,
) {
    val context = LocalContext.current
    val mapView = rememberMapViewWithLifecycle()
    val reportSelectedState by rememberUpdatedState(onReportSelected)
    val markerIcons = remember(context) {
        ReportMarkerIcons(
            open = createMarkerIcon(context, statusColor(ReportStatus.OPEN).toArgb()),
            progress = createMarkerIcon(context, statusColor(ReportStatus.PROGRESS).toArgb()),
            close = createMarkerIcon(context, statusColor(ReportStatus.CLOSE).toArgb()),
            user = createUserLocationIcon(context),
        )
    }
    val markerIdToReportId = remember { linkedMapOf<Long, String>() }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var appliedStyleUri by remember { mutableStateOf<String?>(null) }

    DisposableEffect(mapView) {
        mapView.getMapAsync { map ->
            mapLibreMap = map
            map.uiSettings.isCompassEnabled = false
            map.uiSettings.setLogoGravity(Gravity.BOTTOM or Gravity.START)
            map.uiSettings.setAttributionGravity(Gravity.BOTTOM or Gravity.START)
            map.uiSettings.setLogoMargins(
                ORNAMENT_SIDE_MARGIN_DP.dpToPx(context),
                0,
                0,
                LOGO_BOTTOM_MARGIN_DP.dpToPx(context),
            )
            map.uiSettings.setAttributionMargins(
                ATTRIBUTION_START_MARGIN_DP.dpToPx(context),
                0,
                0,
                ATTRIBUTION_BOTTOM_MARGIN_DP.dpToPx(context),
            )
            map.setOnMarkerClickListener { marker ->
                markerIdToReportId[marker.id]?.let(reportSelectedState)
                true
            }
        }
        onDispose {
            mapLibreMap = null
        }
    }

    LaunchedEffect(mapLibreMap, mapStyleUri) {
        val map = mapLibreMap ?: return@LaunchedEffect
        map.setStyle(Style.Builder().fromUri(mapStyleUri)) {
            appliedStyleUri = mapStyleUri
            syncMarkers(
                map = map,
                reports = reports,
                currentLocation = currentLocation,
                showUserLocation = showUserLocation,
                markerIcons = markerIcons,
                markerIdToReportId = markerIdToReportId,
            )
            highlightSelectedMarker(map, selectedReportId, markerIdToReportId)
        }
    }

    LaunchedEffect(mapLibreMap, reports, appliedStyleUri) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (appliedStyleUri == null) return@LaunchedEffect
        syncMarkers(
            map = map,
            reports = reports,
            currentLocation = currentLocation,
            showUserLocation = showUserLocation,
            markerIcons = markerIcons,
            markerIdToReportId = markerIdToReportId,
        )
        highlightSelectedMarker(map, selectedReportId, markerIdToReportId)
    }

    LaunchedEffect(mapLibreMap, selectedReportId, reports, currentLocation, showUserLocation) {
        val map = mapLibreMap ?: return@LaunchedEffect
        highlightSelectedMarker(map, selectedReportId, markerIdToReportId)
    }

    LaunchedEffect(mapLibreMap, cameraRequest?.sequence) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val request = cameraRequest ?: return@LaunchedEffect
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(request.latitude, request.longitude))
                    .zoom(request.zoom)
                    .build(),
            ),
            MAP_ANIMATION_DURATION_MS,
        )
    }

    LaunchedEffect(mapLibreMap, zoomInClicks) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (zoomInClicks == 0) return@LaunchedEffect
        map.animateCamera(
            CameraUpdateFactory.zoomIn(),
            MAP_ANIMATION_DURATION_MS,
        )
    }

    LaunchedEffect(mapLibreMap, zoomOutClicks) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (zoomOutClicks == 0) return@LaunchedEffect
        map.animateCamera(
            CameraUpdateFactory.zoomOut(),
            MAP_ANIMATION_DURATION_MS,
        )
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}

private fun syncMarkers(
    map: MapLibreMap,
    reports: List<ReportWithPhotos>,
    currentLocation: Pair<Double, Double>,
    showUserLocation: Boolean,
    markerIcons: ReportMarkerIcons,
    markerIdToReportId: MutableMap<Long, String>,
) {
    map.clear()
    markerIdToReportId.clear()
    reports.forEach { report ->
        val marker = map.addMarker(
            MarkerOptions()
                .position(LatLng(report.report.latitude, report.report.longitude))
                .title(report.report.blockCode)
                .snippet(report.report.findingTitle)
                .icon(
                    when (report.report.status) {
                        ReportStatus.OPEN -> markerIcons.open
                        ReportStatus.PROGRESS -> markerIcons.progress
                        ReportStatus.CLOSE -> markerIcons.close
                    },
                ),
        )
        markerIdToReportId[marker.id] = report.report.id
    }
    if (showUserLocation) {
        map.addMarker(
            MarkerOptions()
                .position(LatLng(currentLocation.first, currentLocation.second))
                .title("Lokasi Anda")
                .icon(markerIcons.user),
        )
    }
}

private fun highlightSelectedMarker(
    map: MapLibreMap,
    selectedReportId: String?,
    markerIdToReportId: Map<Long, String>,
) {
    if (selectedReportId == null) {
        map.deselectMarkers()
        return
    }
    val selectedMarker = map.markers.firstOrNull { markerIdToReportId[it.id] == selectedReportId }
    if (selectedMarker != null) {
        map.selectMarker(selectedMarker)
    } else {
        map.deselectMarkers()
    }
}

private data class ReportMarkerIcons(
    val open: org.maplibre.android.annotations.Icon,
    val progress: org.maplibre.android.annotations.Icon,
    val close: org.maplibre.android.annotations.Icon,
    val user: org.maplibre.android.annotations.Icon,
)

private fun createMarkerIcon(context: Context, color: Int): org.maplibre.android.annotations.Icon {
    val sizePx = 22.dpToPx(context)
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.argb(70, 0, 0, 0)
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3.dpToPx(context).toFloat() / 2f
    }
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = sizePx / 2f - 3.dpToPx(context) / 2f
    val center = sizePx / 2f
    canvas.drawCircle(center, center + 1.dpToPx(context), radius, shadowPaint)
    canvas.drawCircle(center, center, radius, fillPaint)
    canvas.drawCircle(center, center, radius, strokePaint)
    return IconFactory.getInstance(context).fromBitmap(bitmap)
}

private fun createUserLocationIcon(context: Context): org.maplibre.android.annotations.Icon {
    val sizePx = 26.dpToPx(context)
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(80, 33, 150, 243)
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#2196F3")
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3.dpToPx(context).toFloat() / 2f
    }
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f
    canvas.drawCircle(center, center, sizePx * 0.44f, haloPaint)
    canvas.drawCircle(center, center, sizePx * 0.24f, fillPaint)
    canvas.drawCircle(center, center, sizePx * 0.24f, strokePaint)
    return IconFactory.getInstance(context).fromBitmap(bitmap)
}

@Composable
private fun rememberMapViewWithLifecycle(): MapView {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
        }
    }

    return mapView
}

private fun Int.dpToPx(context: Context): Int =
    (this * context.resources.displayMetrics.density).roundToInt()

fun defaultMapCameraRequest(
    reports: List<ReportWithPhotos>,
    currentLocation: Pair<Double, Double>,
    sequence: Long,
): MapCameraRequest {
    val target = reports.firstOrNull()?.report
    return MapCameraRequest(
        latitude = target?.latitude ?: currentLocation.first,
        longitude = target?.longitude ?: currentLocation.second,
        zoom = DEFAULT_MAP_ZOOM,
        sequence = sequence,
    )
}

fun reportCameraRequest(
    report: ReportWithPhotos,
    sequence: Long,
): MapCameraRequest = MapCameraRequest(
    latitude = report.report.latitude,
    longitude = report.report.longitude,
    zoom = DETAIL_MAP_ZOOM,
    sequence = sequence,
)

fun locationCameraRequest(
    currentLocation: Pair<Double, Double>,
    sequence: Long,
): MapCameraRequest = MapCameraRequest(
    latitude = currentLocation.first,
    longitude = currentLocation.second,
    zoom = DETAIL_MAP_ZOOM,
    sequence = sequence,
)
