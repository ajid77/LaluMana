package my.muslimmaps.navigation

import android.location.Location
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.LineString

data class MapTrafficPin(val id: String, val latitude: Double, val longitude: Double)

@Composable
fun OpenMapPanel(
    modifier: Modifier = Modifier,
    currentLocation: Location?,
    trafficPins: List<MapTrafficPin>,
    routeAlternatives: List<RoutePlan>,
    selectedRouteIndex: Int,
    navigationActive: Boolean,
    navigationLocation: RoutePoint?,
    onLongPress: (Double, Double) -> Unit,
    onMapReady: (MapLibreMap) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(context) { MapView(context) }
    val latestLongPress by rememberUpdatedState(onLongPress)
    val latestMapReady by rememberUpdatedState(onMapReady)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }

    DisposableEffect(mapView, lifecycleOwner) {
        mapView.onCreate(null)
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
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.getMapAsync { ready ->
            map = ready
            ready.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")) { style ->
                style.addSource(GeoJsonSource("traffic-pins", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(CircleLayer("traffic-pins-layer", "traffic-pins").withProperties(
                    circleColor("#D84315"), circleRadius(8f),
                ))
                style.addSource(GeoJsonSource("current-position", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(CircleLayer("current-position-layer", "current-position").withProperties(
                    circleColor("#1769AA"), circleRadius(7f),
                ))
                repeat(MAX_ROUTES) { index ->
                    val sourceId = "route-$index"
                    style.addSource(GeoJsonSource(sourceId, FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(LineLayer("$sourceId-layer", sourceId).withProperties(
                        lineColor(if (index == 0) "#1769AA" else "#78909C"), lineWidth(if (index == 0) 7f else 5f),
                    ))
                }
                ready.uiSettings.isRotateGesturesEnabled = true
                ready.uiSettings.isTiltGesturesEnabled = true
                ready.addOnMapLongClickListener { point ->
                    latestLongPress(point.latitude, point.longitude)
                    true
                }
                latestMapReady(ready)
            }
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    AndroidView(modifier = modifier, factory = { mapView })

    LaunchedEffect(map) {
        map?.let { ready ->
            ready.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder().target(LatLng(4.2105, 101.9758)).zoom(5.4).build(),
            ))
        }
    }
    LaunchedEffect(map, currentLocation?.latitude, currentLocation?.longitude, navigationActive, navigationLocation, trafficPins, routeAlternatives, selectedRouteIndex) {
        val ready = map ?: return@LaunchedEffect
        val style = ready.style ?: return@LaunchedEffect
        val loc = navigationLocation?.let { Location("LaluMana").apply { latitude = it.latitude; longitude = it.longitude } } ?: currentLocation
        loc?.let {
            style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)),
            )
            if (navigationActive) {
                val position = CameraPosition.Builder()
                    .target(LatLng(it.latitude, it.longitude))
                    .zoom(17.0)
                    .bearing(currentLocation?.takeIf { it.hasBearing() }?.bearing?.toDouble() ?: ready.cameraPosition.bearing)
                    .tilt(45.0)
                    .build()
                ready.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newCameraPosition(position))
            } else if (ready.cameraPosition.zoom < 10.0) {
                ready.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 15.0))
            }
        }
        val features = trafficPins.map { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)).apply { addStringProperty("id", it.id) } }
        style.getSourceAs<GeoJsonSource>("traffic-pins")?.setGeoJson(FeatureCollection.fromFeatures(features))
        repeat(MAX_ROUTES) { index ->
            val points = routeAlternatives.getOrNull(index)?.geometry.orEmpty()
            val routeFeature = if (points.size >= 2) Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) })) else null
            val sourceId = "route-$index"
            style.getSourceAs<GeoJsonSource>(sourceId)?.setGeoJson(
                routeFeature?.let { FeatureCollection.fromFeature(it) } ?: FeatureCollection.fromFeatures(emptyArray()),
            )
            style.getLayerAs<LineLayer>("$sourceId-layer")?.setProperties(
                lineColor(if (selectedRouteIndex == index) "#1769AA" else "#78909C"),
                lineWidth(if (selectedRouteIndex == index) 7f else 5f),
            )
        }
    }
}

private const val MAX_ROUTES = 3
