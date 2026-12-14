package my.muslimmaps.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.location.Location
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconPitchAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.rasterFadeDuration
import org.maplibre.android.style.layers.PropertyFactory.rasterOpacity
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

data class MapTrafficPin(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val colorHex: String = "#D84315",
    val label: String = "",
)

@Composable
fun OpenMapPanel(
    modifier: Modifier = Modifier,
    currentLocation: Location?,
    trafficPins: List<MapTrafficPin>,
    mosquePins: List<NearbyPrayerPlace> = emptyList(),
    selectedDestinationPin: NavigationDestination? = null,
    routeAlternatives: List<RoutePlan>,
    selectedRouteIndex: Int,
    navigationActive: Boolean,
    navigationLocation: RoutePoint?,
    navigationBearing: Float = 0f,
    navigationSpeedKmh: Float = 0f,
    carRollDegrees: Float = 0f,
    carBraking: Boolean = false,
    gpsSignalLost: Boolean = false,
    liveTrafficEnabled: Boolean = true,
    traveledFraction: Float = 0f,
    onSelectRouteOnMap: ((Int) -> Unit)? = null,
    onLongPress: (Double, Double) -> Unit,
    onMapReady: (MapLibreMap) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(context) { MapView(context) }
    val latestLongPress by rememberUpdatedState(onLongPress)
    val latestMapReady by rememberUpdatedState(onMapReady)
    val latestRoutes by rememberUpdatedState(routeAlternatives)
    val latestNavActive by rememberUpdatedState(navigationActive)
    val latestNavBearing by rememberUpdatedState(navigationBearing)
    val latestCarRoll by rememberUpdatedState(carRollDegrees)
    val latestCarBraking by rememberUpdatedState(carBraking)
    val latestGpsLost by rememberUpdatedState(gpsSignalLost)
    val latestSelectRoute by rememberUpdatedState(onSelectRouteOnMap)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var centeredInitialGps by remember { mutableStateOf(false) }
    var wasNavigating by remember { mutableStateOf(false) }
    var navTransitionEndMs by remember { mutableLongStateOf(0L) }
    var lastCarMeshKey by remember { mutableIntStateOf(Int.MIN_VALUE) }
    val motionEngine = remember { SmoothCarMotionEngine() }

    fun refresh3DCarSpriteIfNeeded(ready: MapLibreMap, carHeadingDeg: Float, rollDeg: Float, braking: Boolean) {
        val style = ready.style ?: return
        val camBearing = ready.cameraPosition.bearing.toFloat()
        val camTilt = ready.cameraPosition.tilt.toFloat()
        val relativeHeading = ((carHeadingDeg - camBearing) % 360f + 360f) % 360f
        val (key, bmp) = YellowCar3DPuck.getOrRenderCachedBitmap(
            sizePx = 152,
            relativeHeadingDeg = relativeHeading,
            tiltDeg = camTilt,
            rollDeg = rollDeg,
            braking = braking,
        )
        if (key != lastCarMeshKey) {
            lastCarMeshKey = key
            style.addImage(YELLOW_CAR_IMAGE, bmp)
        }
    }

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
                val trafficTileSet = TileSet("2.2.0", GoogleLiveTrafficRepository.TRAFFIC_TILE_URL).apply {
                    maxZoom = 16f
                }
                style.addSource(RasterSource("google-traffic-src", trafficTileSet, 256))
                val googleTrafficLayer = RasterLayer("google-traffic-layer", "google-traffic-src").withProperties(
                    rasterOpacity(0.64f),
                    rasterFadeDuration(800f),
                    visibility(if (liveTrafficEnabled) Property.VISIBLE else Property.NONE),
                )
                when {
                    style.getLayer("building-3d") != null -> style.addLayerAbove(googleTrafficLayer, "building-3d")
                    style.getLayer("building") != null -> style.addLayerAbove(googleTrafficLayer, "building")
                    style.getLayer("poi_r20") != null -> style.addLayerBelow(googleTrafficLayer, "poi_r20")
                    style.getLayer("highway-name-path") != null -> style.addLayerBelow(googleTrafficLayer, "highway-name-path")
                    else -> style.addLayer(googleTrafficLayer)
                }

                style.addImage(DESTINATION_PIN_IMAGE, createDestinationPinBitmap())
                style.addImage(PRAYER_STOP_PIN_IMAGE, createPrayerStopPinBitmap())
                style.addImage(YELLOW_CAR_IMAGE, createYellowCarBitmap())

                repeat(MAX_ROUTES) { index ->
                    val sourceId = "route-$index"
                    style.addSource(GeoJsonSource(sourceId, FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        LineLayer("$sourceId-casing", sourceId).withProperties(
                            lineColor("#607D8B"),
                            lineWidth(7.5f),
                            lineCap(Property.LINE_CAP_ROUND),
                            lineJoin(Property.LINE_JOIN_ROUND),
                        )
                    )
                    style.addLayer(
                        LineLayer("$sourceId-layer", sourceId).withProperties(
                            lineColor("#CFD8DC"),
                            lineWidth(4.8f),
                            lineCap(Property.LINE_CAP_ROUND),
                            lineJoin(Property.LINE_JOIN_ROUND),
                        )
                    )
                }

                style.addSource(GeoJsonSource("selected-route", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    LineLayer("selected-route-casing", "selected-route").withProperties(
                        lineColor("#0D47A1"),
                        lineWidth(12f),
                        lineCap(Property.LINE_CAP_ROUND),
                        lineJoin(Property.LINE_JOIN_ROUND),
                    )
                )
                style.addLayer(
                    LineLayer("selected-route-layer", "selected-route").withProperties(
                        lineColor("#29B6F6"),
                        lineWidth(7.8f),
                        lineCap(Property.LINE_CAP_ROUND),
                        lineJoin(Property.LINE_JOIN_ROUND),
                    )
                )
                style.addSource(GeoJsonSource("selected-route-traffic", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    LineLayer("selected-route-traffic-layer", "selected-route-traffic").withProperties(
                        lineColor(Expression.toColor(Expression.get("trafficColor"))),
                        lineWidth(8.0f),
                        lineCap(Property.LINE_CAP_ROUND),
                        lineJoin(Property.LINE_JOIN_ROUND),
                    )
                )

                style.addSource(GeoJsonSource("mosque-pins", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    CircleLayer("mosque-pins-layer", "mosque-pins").withProperties(
                        circleColor("#2E7D32"),
                        circleRadius(6.5f),
                        circleStrokeColor("#FFFFFF"),
                        circleStrokeWidth(2f),
                    )
                )

                style.addSource(GeoJsonSource("traffic-pins", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    CircleLayer("traffic-pins-halo", "traffic-pins").withProperties(
                        circleColor(Expression.toColor(Expression.get("pinColor"))),
                        circleOpacity(0.26f),
                        circleRadius(14f),
                    )
                )
                style.addLayer(
                    CircleLayer("traffic-pins-layer", "traffic-pins").withProperties(
                        circleColor(Expression.toColor(Expression.get("pinColor"))),
                        circleRadius(8.5f),
                        circleStrokeColor("#FFD600"),
                        circleStrokeWidth(2.4f),
                    )
                )

                style.addSource(GeoJsonSource("prayer-stop-pin", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    CircleLayer("prayer-stop-target", "prayer-stop-pin").withProperties(
                        circleColor("#059669"),
                        circleOpacity(0.25f),
                        circleRadius(13f),
                        circleStrokeColor("#059669"),
                        circleStrokeWidth(2f),
                    )
                )
                style.addLayer(
                    SymbolLayer("prayer-stop-symbol", "prayer-stop-pin").withProperties(
                        iconImage(PRAYER_STOP_PIN_IMAGE),
                        iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                        iconAllowOverlap(true),
                        iconIgnorePlacement(true),
                    )
                )

                style.addSource(GeoJsonSource("current-position", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    CircleLayer("current-position-layer", "current-position").withProperties(
                        circleColor("#1769AA"),
                        circleRadius(8f),
                        circleStrokeColor("#FFFFFF"),
                        circleStrokeWidth(2.5f),
                    )
                )
                style.addLayer(
                    SymbolLayer("nav-yellow-car-layer", "current-position").withProperties(
                        iconImage(YELLOW_CAR_IMAGE),
                        iconSize(0.95f),
                        iconAnchor(Property.ICON_ANCHOR_CENTER),
                        iconAllowOverlap(true),
                        iconIgnorePlacement(true),
                        iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                        iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                        iconRotate(0f),
                        visibility(Property.NONE),
                    )
                )

                style.addSource(GeoJsonSource("destination-pin", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    CircleLayer("destination-pin-target", "destination-pin").withProperties(
                        circleColor("#C62828"),
                        circleOpacity(0.24f),
                        circleRadius(13f),
                        circleStrokeColor("#C62828"),
                        circleStrokeWidth(2f),
                    )
                )
                style.addLayer(
                    SymbolLayer("destination-pin-symbol", "destination-pin").withProperties(
                        iconImage(DESTINATION_PIN_IMAGE),
                        iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                        iconAllowOverlap(true),
                        iconIgnorePlacement(true),
                    )
                )

                ready.uiSettings.isRotateGesturesEnabled = true
                ready.uiSettings.isTiltGesturesEnabled = true

                ready.addOnCameraMoveListener {
                    if (latestNavActive) {
                        val hdg = if (motionEngine.hasPosition) motionEngine.displayBearing.toFloat() else latestNavBearing
                        val roll = if (motionEngine.hasPosition) motionEngine.displayRoll else latestCarRoll
                        refresh3DCarSpriteIfNeeded(
                            ready = ready,
                            carHeadingDeg = hdg,
                            rollDeg = roll,
                            braking = latestCarBraking,
                        )
                    }
                }

                ready.addOnMapClickListener { clickedLatLng ->
                    val routes = latestRoutes
                    val callback = latestSelectRoute
                    if (!latestNavActive && routes.size > 1 && callback != null) {
                        val tapPt = RoutePoint(clickedLatLng.latitude, clickedLatLng.longitude)
                        val zoomScale = (16.0 - ready.cameraPosition.zoom).coerceIn(-2.0, 7.0)
                        val thresholdMeters = 180.0 * Math.pow(1.85, zoomScale)
                        var bestIdx = -1
                        var bestDist = thresholdMeters
                        routes.forEachIndexed { idx, plan ->
                            val step = (plan.geometry.size / 90).coerceAtLeast(1)
                            for (i in plan.geometry.indices step step) {
                                val d = GeoMath.distanceMeters(tapPt, plan.geometry[i])
                                if (d < bestDist) {
                                    bestDist = d
                                    bestIdx = idx
                                }
                            }
                        }
                        if (bestIdx >= 0) {
                            callback(bestIdx)
                            return@addOnMapClickListener true
                        }
                    }
                    false
                }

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
        map?.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder().target(LatLng(4.2105, 101.9758)).zoom(5.4).tilt(0.0).build(),
            )
        )
    }

    // 1. Kemas kini sasaran kedudukan & kamera (terasing daripada pin/trafik supaya animasi tidak terganggu)
    LaunchedEffect(
        map,
        currentLocation?.latitude,
        currentLocation?.longitude,
        navigationActive,
        navigationLocation,
        navigationBearing,
        navigationSpeedKmh,
        carRollDegrees,
        carBraking,
    ) {
        val ready = map ?: return@LaunchedEffect
        val style = ready.style ?: return@LaunchedEffect
        val loc = navigationLocation?.let {
            Location("LaluMana").apply { latitude = it.latitude; longitude = it.longitude }
        } ?: currentLocation

        val resolvedBearing = when {
            navigationBearing != 0f -> navigationBearing.toDouble()
            currentLocation?.hasBearing() == true -> currentLocation.bearing.toDouble()
            else -> ready.cameraPosition.bearing
        }

        style.getLayerAs<CircleLayer>("current-position-layer")?.setProperties(
            visibility(if (navigationActive) Property.NONE else Property.VISIBLE),
        )
        style.getLayerAs<SymbolLayer>("nav-yellow-car-layer")?.setProperties(
            visibility(if (navigationActive) Property.VISIBLE else Property.NONE),
        )

        loc?.let {
            val viewHeight = mapView.height.takeIf { h -> h > 0 } ?: 1600
            val wazeForwardBiasPx = (viewHeight * 0.34).coerceIn(160.0, 520.0)
            val speedMps = (navigationSpeedKmh / 3.6f).coerceAtLeast(
                if (currentLocation?.hasSpeed() == true) currentLocation.speed else 0f
            )

            if (navigationActive && !wasNavigating) {
                wasNavigating = true
                navTransitionEndMs = System.currentTimeMillis() + 1750L
                motionEngine.updateTarget(
                    lat = it.latitude,
                    lon = it.longitude,
                    bearingDeg = resolvedBearing,
                    tiltDeg = 58.0,
                    zoom = 17.6,
                    rollDeg = carRollDegrees,
                    speedMps = speedMps,
                    snapImmediately = true,
                )
                style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                    Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)),
                )
                refresh3DCarSpriteIfNeeded(ready, resolvedBearing.toFloat(), carRollDegrees, carBraking)

                val start2d = CameraPosition.Builder()
                    .target(LatLng(it.latitude, it.longitude))
                    .zoom(ready.cameraPosition.zoom.coerceIn(13.5, 16.0))
                    .bearing(0.0)
                    .tilt(0.0)
                    .padding(0.0, 0.0, 0.0, 0.0)
                    .build()
                ready.moveCamera(CameraUpdateFactory.newCameraPosition(start2d))

                val waze3d = CameraPosition.Builder()
                    .target(LatLng(it.latitude, it.longitude))
                    .zoom(17.6)
                    .bearing(resolvedBearing)
                    .tilt(58.0)
                    .padding(0.0, wazeForwardBiasPx, 0.0, 0.0)
                    .build()
                ready.animateCamera(CameraUpdateFactory.newCameraPosition(waze3d), 1700)
            } else if (navigationActive) {
                motionEngine.updateTarget(
                    lat = it.latitude,
                    lon = it.longitude,
                    bearingDeg = resolvedBearing,
                    tiltDeg = 58.0,
                    zoom = 17.6,
                    rollDeg = carRollDegrees,
                    speedMps = speedMps,
                    snapImmediately = false,
                )
            } else if (!navigationActive && wasNavigating) {
                wasNavigating = false
                navTransitionEndMs = 0L
                motionEngine.reset()
                style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                    Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)),
                )
                val backTo2d = CameraPosition.Builder()
                    .target(LatLng(it.latitude, it.longitude))
                    .zoom(15.2)
                    .bearing(0.0)
                    .tilt(0.0)
                    .padding(0.0, 0.0, 0.0, 0.0)
                    .build()
                ready.animateCamera(CameraUpdateFactory.newCameraPosition(backTo2d), 1100)
            } else {
                style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                    Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)),
                )
                if (!centeredInitialGps && selectedDestinationPin == null) {
                    centeredInitialGps = true
                    ready.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 15.0))
                }
            }
        }
    }

    // 2. Gelung animasi VSync 60fps ala Waze (menggerakkan kereta kuning 3D + kamera serentak)
    LaunchedEffect(map, navigationActive) {
        val ready = map ?: return@LaunchedEffect
        if (!navigationActive) return@LaunchedEffect
        while (true) {
            withFrameNanos { frameNanos ->
                val style = ready.style ?: return@withFrameNanos
                if (System.currentTimeMillis() < navTransitionEndMs) return@withFrameNanos
                if (!motionEngine.step(frameNanos, allowDeadReckoning = !latestGpsLost)) return@withFrameNanos

                val viewHeight = mapView.height.takeIf { h -> h > 0 } ?: 1600
                val wazeForwardBiasPx = (viewHeight * 0.34).coerceIn(160.0, 520.0)

                style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                    Feature.fromGeometry(Point.fromLngLat(motionEngine.displayLon, motionEngine.displayLat)),
                )
                val follow3d = CameraPosition.Builder()
                    .target(LatLng(motionEngine.displayLat, motionEngine.displayLon))
                    .zoom(motionEngine.displayZoom)
                    .bearing(motionEngine.displayBearing)
                    .tilt(motionEngine.displayTilt)
                    .padding(0.0, wazeForwardBiasPx, 0.0, 0.0)
                    .build()
                ready.moveCamera(CameraUpdateFactory.newCameraPosition(follow3d))

                refresh3DCarSpriteIfNeeded(
                    ready = ready,
                    carHeadingDeg = motionEngine.displayBearing.toFloat(),
                    rollDeg = motionEngine.displayRoll,
                    braking = latestCarBraking,
                )
            }
        }
    }

    // 3. Kemas kini pin, laluan alternatif, & jalur kesesakan trafik secara berasingan
    LaunchedEffect(
        map,
        selectedDestinationPin,
        navigationActive,
        trafficPins,
        mosquePins,
        routeAlternatives,
        selectedRouteIndex,
        liveTrafficEnabled,
        traveledFraction,
    ) {
        val ready = map ?: return@LaunchedEffect
        val style = ready.style ?: return@LaunchedEffect

        val pinFeature = selectedDestinationPin?.let { pin ->
            Feature.fromGeometry(Point.fromLngLat(pin.longitude, pin.latitude))
        }
        style.getSourceAs<GeoJsonSource>("destination-pin")?.setGeoJson(
            pinFeature?.let { FeatureCollection.fromFeature(it) }
                ?: FeatureCollection.fromFeatures(emptyArray()),
        )

        val activeIndex = if (selectedRouteIndex in routeAlternatives.indices) selectedRouteIndex else 0
        val activePlan = routeAlternatives.getOrNull(activeIndex)

        val stopPointToDisplay = if (navigationActive) {
            activePlan?.prayerStopPoint
        } else {
            activePlan?.prayerStopPoint ?: routeAlternatives.firstOrNull { it.prayerStopPoint != null }?.prayerStopPoint
        }
        style.getSourceAs<GeoJsonSource>("prayer-stop-pin")?.setGeoJson(
            stopPointToDisplay?.let { pt ->
                FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(pt.longitude, pt.latitude)))
            } ?: FeatureCollection.fromFeatures(emptyArray()),
        )

        val mosqueFeatures = mosquePins.map {
            Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude))
        }
        style.getSourceAs<GeoJsonSource>("mosque-pins")?.setGeoJson(FeatureCollection.fromFeatures(mosqueFeatures))

        val trafficFeatures = trafficPins.map { pin ->
            Feature.fromGeometry(Point.fromLngLat(pin.longitude, pin.latitude)).apply {
                addStringProperty("id", pin.id)
                addStringProperty("pinColor", pin.colorHex)
                addStringProperty("label", pin.label)
            }
        }
        style.getSourceAs<GeoJsonSource>("traffic-pins")?.setGeoJson(FeatureCollection.fromFeatures(trafficFeatures))

        repeat(MAX_ROUTES) { index ->
            val plan = routeAlternatives.getOrNull(index)
            val points = if (navigationActive || index == activeIndex) emptyList() else plan?.geometry.orEmpty()
            val routeFeature = if (points.size >= 2) {
                Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) }))
            } else null
            val sourceId = "route-$index"
            style.getSourceAs<GeoJsonSource>(sourceId)?.setGeoJson(
                routeFeature?.let { FeatureCollection.fromFeature(it) } ?: FeatureCollection.fromFeatures(emptyArray()),
            )
            val isPrayerOption = plan?.isPrayerStopRoute == true
            style.getLayerAs<LineLayer>("$sourceId-casing")?.setProperties(
                lineColor(if (isPrayerOption) "#047857" else "#607D8B"),
                lineWidth(7.5f),
            )
            style.getLayerAs<LineLayer>("$sourceId-layer")?.setProperties(
                lineColor(if (isPrayerOption) "#6EE7B7" else "#B0BEC5"),
                lineWidth(4.8f),
            )
        }

        val selectedPoints = activePlan?.geometry.orEmpty()
        val selectedFeature = if (selectedPoints.size >= 2) {
            Feature.fromGeometry(LineString.fromLngLats(selectedPoints.map { Point.fromLngLat(it.longitude, it.latitude) }))
        } else null
        style.getSourceAs<GeoJsonSource>("selected-route")?.setGeoJson(
            selectedFeature?.let { FeatureCollection.fromFeature(it) } ?: FeatureCollection.fromFeatures(emptyArray()),
        )
        val isPrayerSelected = activePlan?.isPrayerStopRoute == true
        style.getLayerAs<LineLayer>("selected-route-casing")?.setProperties(
            lineColor(if (isPrayerSelected) "#064E3B" else "#0D47A1"),
            lineWidth(12f),
        )
        style.getLayerAs<LineLayer>("selected-route-layer")?.setProperties(
            lineColor(if (isPrayerSelected) "#10B981" else "#29B6F6"),
            lineWidth(7.8f),
        )
        style.getLayer("google-traffic-layer")?.setProperties(
            visibility(if (liveTrafficEnabled) Property.VISIBLE else Property.NONE),
        )
        val congestionFc = if (liveTrafficEnabled && activePlan != null && activePlan.trafficSpans.isNotEmpty()) {
            GoogleLiveTrafficRepository.buildCongestionFeatureCollection(
                geometry = activePlan.geometry,
                spans = activePlan.trafficSpans,
                traveledFraction = if (navigationActive) traveledFraction else 0f,
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
        style.getSourceAs<GeoJsonSource>("selected-route-traffic")?.setGeoJson(congestionFc)
    }
}

internal fun createDestinationPinBitmap(): Bitmap {
    val w = 96
    val h = 124
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val cx = w / 2f
    val headCy = 42f
    val headR = 34f
    val tipY = h - 4f

    val pinPath = Path().apply {
        moveTo(cx, tipY)
        cubicTo(cx - 16f, tipY - 26f, cx - headR, headCy + 18f, cx - headR, headCy)
        arcTo(cx - headR, headCy - headR, cx + headR, headCy + headR, 180f, 180f, false)
        cubicTo(cx + headR, headCy + 18f, cx + 16f, tipY - 26f, cx, tipY)
        close()
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#D32F2F")
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    val innerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    canvas.drawPath(pinPath, fillPaint)
    canvas.drawPath(pinPath, borderPaint)
    canvas.drawCircle(cx, headCy, 12.5f, innerDotPaint)
    return bmp
}

internal fun createPrayerStopPinBitmap(): Bitmap {
    val w = 92
    val h = 118
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val cx = w / 2f
    val headCy = 40f
    val headR = 32f
    val tipY = h - 4f

    val pinPath = Path().apply {
        moveTo(cx, tipY)
        cubicTo(cx - 15f, tipY - 24f, cx - headR, headCy + 17f, cx - headR, headCy)
        arcTo(cx - headR, headCy - headR, cx + headR, headCy + headR, 180f, 180f, false)
        cubicTo(cx + headR, headCy + 17f, cx + 15f, tipY - 24f, cx, tipY)
        close()
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#059669")
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.5f
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    canvas.drawPath(pinPath, fillPaint)
    canvas.drawPath(pinPath, borderPaint)

    canvas.drawArc(RectF(cx - 13f, headCy - 9f, cx + 13f, headCy + 13f), 180f, 180f, true, domePaint)
    canvas.drawRect(RectF(cx - 14f, headCy + 2f, cx + 14f, headCy + 13f), domePaint)
    canvas.drawRect(RectF(cx - 1.8f, headCy - 16f, cx + 1.8f, headCy - 7f), domePaint)
    return bmp
}

internal fun createYellowCarBitmap(): Bitmap =
    YellowCar3DPuck.renderBitmap(sizePx = 152, relativeHeadingDeg = 0f, tiltDeg = 58f)

private const val MAX_ROUTES = 4
private const val DESTINATION_PIN_IMAGE = "destination-drop-pin"
private const val PRAYER_STOP_PIN_IMAGE = "prayer-stop-mosque-pin"
internal const val YELLOW_CAR_IMAGE = "navigation-yellow-car"
