package com.fieldexplorer.ui.components

import android.graphics.PointF
import android.view.Gravity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.fieldexplorer.domain.model.FieldData
import com.fieldexplorer.domain.model.LocationSnapshot
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val SOURCE_FIELD_DATA = "field-data-source"
private const val SOURCE_USER_LOCATION = "user-location-source"
private const val LAYER_CLUSTERS = "field-data-clusters"
private const val LAYER_CLUSTER_COUNT = "field-data-cluster-count"
private const val LAYER_UNCLUSTERED = "field-data-unclustered"
private const val LAYER_USER_LOCATION = "field-data-user-location"

const val FIELD_MAP_STYLE_SATELLITE = "asset://map_styles/satellite.json"
const val FIELD_MAP_STYLE_STREET = "https://tiles.openfreemap.org/styles/liberty"

data class FieldMapCameraRequest(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
    val sequence: Long,
)

@Composable
fun FieldDataMapLibreView(
    items: List<FieldData>,
    currentLocation: LocationSnapshot?,
    mapStyleUri: String,
    cameraRequest: FieldMapCameraRequest?,
    modifier: Modifier = Modifier,
    onItemSelected: (Long) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        MapView(context).apply { onCreate(null) }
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

    LaunchedEffect(mapStyleUri) {
        mapView.getMapAsync { map ->
            map.uiSettings.isCompassEnabled = false
            map.uiSettings.setLogoGravity(Gravity.BOTTOM or Gravity.START)
            map.uiSettings.setAttributionGravity(Gravity.BOTTOM or Gravity.START)
            map.setStyle(Style.Builder().fromUri(mapStyleUri)) { style ->
                ensureSources(style)
                ensureLayers(style)
                map.addOnMapClickListener { point ->
                    handleMapClick(
                        map = map,
                        point = point,
                        onItemSelected = onItemSelected,
                    )
                }
                syncSources(style, items, currentLocation)
            }
        }
    }

    LaunchedEffect(items, currentLocation) {
        mapView.getMapAsync { map ->
            map.style?.let { style ->
                ensureSources(style)
                ensureLayers(style)
                syncSources(style, items, currentLocation)
            }
        }
    }

    LaunchedEffect(cameraRequest?.sequence) {
        val request = cameraRequest ?: return@LaunchedEffect
        mapView.getMapAsync { map ->
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(request.latitude, request.longitude))
                        .zoom(request.zoom)
                        .build(),
                ),
                600,
            )
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}

private fun ensureSources(style: Style) {
    if (style.getSource(SOURCE_FIELD_DATA) == null) {
        style.addSource(
            GeoJsonSource(
                SOURCE_FIELD_DATA,
                FeatureCollection.fromFeatures(emptyList()),
                GeoJsonOptions()
                    .withCluster(true)
                    .withClusterRadius(50)
                    .withClusterMaxZoom(16),
            ),
        )
    }
    if (style.getSource(SOURCE_USER_LOCATION) == null) {
        style.addSource(
            GeoJsonSource(
                SOURCE_USER_LOCATION,
                FeatureCollection.fromFeatures(emptyList()),
            ),
        )
    }
}

private fun ensureLayers(style: Style) {
    if (style.getLayer(LAYER_CLUSTERS) == null) {
        style.addLayer(
            CircleLayer(LAYER_CLUSTERS, SOURCE_FIELD_DATA).withProperties(
                circleColor("#D97706"),
                circleRadius(20f),
                circleOpacity(0.85f),
            ).withFilter(org.maplibre.android.style.expressions.Expression.has("point_count")),
        )
    }
    if (style.getLayer(LAYER_CLUSTER_COUNT) == null) {
        style.addLayer(
            SymbolLayer(LAYER_CLUSTER_COUNT, SOURCE_FIELD_DATA).withProperties(
                textField("{point_count}"),
                textSize(14f),
            ).withFilter(org.maplibre.android.style.expressions.Expression.has("point_count")),
        )
    }
    if (style.getLayer(LAYER_UNCLUSTERED) == null) {
        style.addLayer(
            CircleLayer(LAYER_UNCLUSTERED, SOURCE_FIELD_DATA).withProperties(
                circleColor(get("markerColor")),
                circleRadius(8f),
                circleOpacity(0.95f),
            ).withFilter(org.maplibre.android.style.expressions.Expression.not(org.maplibre.android.style.expressions.Expression.has("point_count"))),
        )
    }
    if (style.getLayer(LAYER_USER_LOCATION) == null) {
        style.addLayer(
            CircleLayer(LAYER_USER_LOCATION, SOURCE_USER_LOCATION).withProperties(
                circleColor("#0F62FE"),
                circleRadius(7f),
                circleOpacity(0.95f),
            ),
        )
    }
}

private fun syncSources(
    style: Style,
    items: List<FieldData>,
    currentLocation: LocationSnapshot?,
) {
    val features = items.map { item ->
        Feature.fromGeometry(Point.fromLngLat(item.longitude, item.latitude)).apply {
            addNumberProperty("id", item.id)
            addStringProperty("markerColor", colorHex(item.status))
        }
    }
    (style.getSourceAs<GeoJsonSource>(SOURCE_FIELD_DATA))?.setGeoJson(
        FeatureCollection.fromFeatures(features),
    )

    val userFeature = currentLocation?.let { location ->
        Feature.fromGeometry(Point.fromLngLat(location.longitude, location.latitude))
    }
    (style.getSourceAs<GeoJsonSource>(SOURCE_USER_LOCATION))?.setGeoJson(
        FeatureCollection.fromFeatures(userFeature?.let(::listOf) ?: emptyList()),
    )
}

private fun handleMapClick(
    map: MapLibreMap,
    point: LatLng,
    onItemSelected: (Long) -> Unit,
): Boolean {
    val screenPoint: PointF = map.projection.toScreenLocation(point)
    val clusterFeatures = map.queryRenderedFeatures(screenPoint, LAYER_CLUSTERS)
    if (clusterFeatures.isNotEmpty()) {
        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(point, map.cameraPosition.zoom + 2),
            400,
        )
        return true
    }

    val itemFeature = map.queryRenderedFeatures(screenPoint, LAYER_UNCLUSTERED).firstOrNull()
    val id = itemFeature?.getNumberProperty("id")?.toLong()
    if (id != null) {
        onItemSelected(id)
        return true
    }
    return false
}

private fun colorHex(status: com.fieldexplorer.domain.model.FieldDataStatus): String = when (status) {
    com.fieldexplorer.domain.model.FieldDataStatus.PENDING -> "#D97706"
    com.fieldexplorer.domain.model.FieldDataStatus.COMPLETED -> "#2B8A3E"
    com.fieldexplorer.domain.model.FieldDataStatus.FOLLOW_UP -> "#1971C2"
}
