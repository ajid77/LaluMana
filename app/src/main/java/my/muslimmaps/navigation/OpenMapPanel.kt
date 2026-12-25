package my.muslimmaps.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import my.muslimmaps.ui.NightVisibilityHelper
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.backgroundOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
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
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.rasterFadeDuration
import org.maplibre.android.style.layers.PropertyFactory.rasterOpacity
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textSize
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
    privatePins: List<MapTrafficPin> = emptyList(),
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
    mapTheme: MapVisualTheme = MapVisualTheme.AUTO_DAY_NIGHT,
    carProjectionActive: Boolean = false,
    recenterTrigger: Int = 0,
    onCameraDetachedChange: ((Boolean) -> Unit)? = null,
    traveledFraction: Float = 0f,
    unplottedRoads: List<LearnedCommunityRoad> = emptyList(),
    manualPinDropMode: Boolean = false,
    onMapTapForPin: ((Double, Double) -> Unit)? = null,
    onTrafficPinClick: ((String) -> Unit)? = null,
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
    val latestLiveTraffic by rememberUpdatedState(liveTrafficEnabled)
    val latestSelectRoute by rememberUpdatedState(onSelectRouteOnMap)
    val latestManualPinMode by rememberUpdatedState(manualPinDropMode)
    val latestTapPinCb by rememberUpdatedState(onMapTapForPin)
    val latestTrafficPinClick by rememberUpdatedState(onTrafficPinClick)
    val latestDetachedCb by rememberUpdatedState(onCameraDetachedChange)

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleGeneration by remember { mutableIntStateOf(0) }
    var loadedThemeId by remember { mutableStateOf("") }
    var userCameraDetached by remember { mutableStateOf(false) }
    var userCustomZoom by remember { mutableDoubleStateOf(17.5) }
    var centeredInitialGps by remember { mutableStateOf(false) }
    var wasNavigating by remember { mutableStateOf(false) }
    var navTransitionEndMs by remember { mutableLongStateOf(0L) }
    var lastCarMeshKey by remember { mutableIntStateOf(Int.MIN_VALUE) }
    val motionEngine = remember { SmoothCarMotionEngine() }

    fun setDetached(detached: Boolean) {
        if (userCameraDetached != detached) {
            userCameraDetached = detached
            latestDetachedCb?.invoke(detached)
        }
    }

    fun configureOpenMapStyle(ready: MapLibreMap, theme: MapVisualTheme) {
        ready.setStyle(Style.Builder().fromUri(theme.styleUrl)) { style ->
            val trafficTileSet = TileSet("2.2.0", GoogleLiveTrafficRepository.TRAFFIC_TILE_URL).apply {
                maxZoom = 18f
            }
            style.addSource(RasterSource("google-traffic-src", trafficTileSet, 256))
            // Sembunyikan jubin trafik hijau penuh (elak visual serabut); jalur kesesakan SLOW/JAM kekal pada selected-route-traffic-layer
            val googleTrafficLayer = RasterLayer("google-traffic-layer", "google-traffic-src").withProperties(
                rasterOpacity(if (latestNavActive) 0.58f else if (theme.isDark) 0.76f else 0.66f),
                rasterFadeDuration(800f),
                visibility(Property.NONE),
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
            style.addImage(MOSQUE_POI_BADGE_IMAGE, createMosquePoiBadgeBitmap())
            style.addImage(YELLOW_CAR_IMAGE, createYellowCarBitmap())
            style.addImage(TRAFFIC_SIGNAL_IMAGE, createTrafficSignalBitmap(false))
            style.addImage(TRAFFIC_SIGNAL_JAM_IMAGE, createTrafficSignalBitmap(true))

            repeat(MAX_ROUTES) { index ->
                val sourceId = "route-$index"
                style.addSource(GeoJsonSource(sourceId, FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    LineLayer("$sourceId-casing", sourceId).withProperties(
                        lineColor(if (theme.isDark) "#475569" else "#64748B"),
                        lineWidth(8.0f),
                        lineCap(Property.LINE_CAP_ROUND),
                        lineJoin(Property.LINE_JOIN_ROUND),
                    )
                )
                style.addLayer(
                    LineLayer("$sourceId-layer", sourceId).withProperties(
                        lineColor(if (theme.isDark) "#94A3B8" else "#CBD5E1"),
                        lineWidth(5.2f),
                        lineCap(Property.LINE_CAP_ROUND),
                        lineJoin(Property.LINE_JOIN_ROUND),
                    )
                )
            }

            val fullRoadCasingWidth = Expression.interpolate(
                Expression.exponential(1.5f),
                Expression.zoom(),
                Expression.stop(10, 10f),
                Expression.stop(13, 14f),
                Expression.stop(15, 20f),
                Expression.stop(17, 28f),
                Expression.stop(18.5, 36f),
                Expression.stop(20, 46f),
            )
            val fullRoadFillWidth = Expression.interpolate(
                Expression.exponential(1.5f),
                Expression.zoom(),
                Expression.stop(10, 7.5f),
                Expression.stop(13, 11f),
                Expression.stop(15, 16.5f),
                Expression.stop(17, 24f),
                Expression.stop(18.5, 32f),
                Expression.stop(20, 42f),
            )
            style.addSource(GeoJsonSource("unplotted-roads-src", FeatureCollection.fromFeatures(emptyArray())))
            style.addLayer(
                LineLayer("unplotted-roads-casing", "unplotted-roads-src").withProperties(
                    lineColor(if (theme.isDark) "#064E3B" else "#047857"),
                    lineWidth(6.5f),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                )
            )
            style.addLayer(
                LineLayer("unplotted-roads-line", "unplotted-roads-src").withProperties(
                    lineColor(if (theme.isDark) "#34D399" else "#10B981"),
                    lineWidth(3.8f),
                    lineDasharray(arrayOf(2.2f, 1.4f)),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                )
            )

            style.addSource(GeoJsonSource("selected-route", FeatureCollection.fromFeatures(emptyArray())))
            style.addLayer(
                LineLayer("selected-route-casing", "selected-route").withProperties(
                    lineColor(if (theme.isDark) "#0369A1" else "#1E40AF"),
                    lineWidth(fullRoadCasingWidth),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                )
            )
            style.addLayer(
                LineLayer("selected-route-layer", "selected-route").withProperties(
                    lineColor(if (theme.isDark) "#38BDF8" else "#2563EB"),
                    lineWidth(fullRoadFillWidth),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                )
            )
            style.addSource(GeoJsonSource("selected-route-traffic", FeatureCollection.fromFeatures(emptyArray())))
            style.addLayer(
                LineLayer("selected-route-traffic-layer", "selected-route-traffic").withProperties(
                    lineColor(Expression.toColor(Expression.get("trafficColor"))),
                    lineWidth(fullRoadFillWidth),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                )
            )

            // Gelembung masa atas garisan laluan ala Vela Maps ("27 min")
            style.addSource(GeoJsonSource("route-time-pills", FeatureCollection.fromFeatures(emptyArray())))
            style.addLayer(
                SymbolLayer("route-time-pills-layer", "route-time-pills").withProperties(
                    iconImage(Expression.get("pillImg")),
                    iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true),
                )
            )

            style.addSource(GeoJsonSource("private-pins", FeatureCollection.fromFeatures(emptyArray())))
            style.addLayer(
                CircleLayer("private-pins-halo", "private-pins").withProperties(
                    circleColor("#7C3AED"),
                    circleOpacity(0.24f),
                    circleRadius(13f),
                )
            )
            style.addLayer(
                CircleLayer("private-pins-layer", "private-pins").withProperties(
                    circleColor("#7C3AED"),
                    circleRadius(7.5f),
                    circleStrokeColor("#FFFFFF"),
                    circleStrokeWidth(2.2f),
                )
            )
            style.addLayer(
                SymbolLayer("private-pins-labels", "private-pins").withProperties(
                    textField(Expression.get("label")),
                    textSize(10.5f),
                    textColor("#F5F3FF"),
                    textHaloColor("#4C1D95"),
                    textHaloWidth(1.5f),
                    iconAllowOverlap(true),
                )
            )

            // Pin POI Masjid Berwarna Zamrud ala Vela Maps
            style.addSource(GeoJsonSource("mosque-pins", FeatureCollection.fromFeatures(emptyArray())))
            style.addLayer(
                SymbolLayer("mosque-pins-layer", "mosque-pins").withProperties(
                    iconImage(MOSQUE_POI_BADGE_IMAGE),
                    iconSize(0.86f),
                    iconAnchor(Property.ICON_ANCHOR_CENTER),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(false),
                )
            )

            style.addSource(GeoJsonSource("traffic-pins", FeatureCollection.fromFeatures(emptyArray())))
            style.addLayer(
                CircleLayer("traffic-pins-halo", "traffic-pins").withProperties(
                    circleColor(Expression.toColor(Expression.get("pinColor"))),
                    circleOpacity(0.28f),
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
            style.addSource(GeoJsonSource("route-traffic-signals", FeatureCollection.fromFeatures(emptyArray())))
            style.addLayer(
                SymbolLayer("route-traffic-signals-layer", "route-traffic-signals").withProperties(
                    iconImage(Expression.get("signalIcon")),
                    iconSize(0.72f),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true),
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
                CircleLayer("current-position-halo", "current-position").withProperties(
                    circleColor("#3B82F6"),
                    circleOpacity(0.22f),
                    circleRadius(16f),
                )
            )
            style.addLayer(
                CircleLayer("current-position-layer", "current-position").withProperties(
                    circleColor("#2563EB"),
                    circleRadius(8.5f),
                    circleStrokeColor("#FFFFFF"),
                    circleStrokeWidth(3f),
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

            NightVisibilityHelper.enhanceNightMapVisibility(style, theme.isDark)
            configureSatelliteImageryLayerIfNeeded(style, theme.isSatellite)
            applyCleanNavigationStyleFilter(style, theme.isDark, theme.isSatellite)
            lastCarMeshKey = Int.MIN_VALUE
            loadedThemeId = theme.id
            styleGeneration++
        }
    }

    fun refresh3DCarSpriteIfNeeded(ready: MapLibreMap, carHeadingDeg: Float, rollDeg: Float, braking: Boolean) {
        val style = ready.style ?: return
        val camBearing = ready.cameraPosition.bearing.toFloat()
        val camTilt = ready.cameraPosition.tilt.toFloat()
        val relativeHeading = ((carHeadingDeg - camBearing) % 360f + 360f) % 360f
        val (key, bmp) = YellowCar3DPuck.getOrRenderCachedBitmap(
            sizePx = 148,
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
            ready.uiSettings.apply {
                isCompassEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
                isRotateGesturesEnabled = true
                isTiltGesturesEnabled = true
                isZoomGesturesEnabled = true
                isScrollGesturesEnabled = true
            }

            ready.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    setDetached(true)
                }
            }

            ready.addOnCameraMoveListener {
                if (userCameraDetached) {
                    userCustomZoom = ready.cameraPosition.zoom.coerceIn(10.0, 19.5)
                }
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
                val trafficHit = runCatching {
                    val screenPoint: PointF = ready.projection.toScreenLocation(clickedLatLng)
                    ready.queryRenderedFeatures(screenPoint, "traffic-pins-layer").firstOrNull()
                        ?.getStringProperty("id")
                }.getOrNull()
                if (!trafficHit.isNullOrBlank()) {
                    latestTrafficPinClick?.invoke(trafficHit)
                    return@addOnMapClickListener true
                }
                if (!latestNavActive && latestManualPinMode && latestTapPinCb != null) {
                    latestTapPinCb?.invoke(clickedLatLng.latitude, clickedLatLng.longitude)
                    return@addOnMapClickListener true
                }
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

            val refPt = navigationLocation ?: currentLocation?.let { RoutePoint(it.latitude, it.longitude) }
            val initNight = NightVisibilityHelper.resolveIsNightForLocation(context, refPt, GuidanceState.snapshot.uiDarkMode)
            configureOpenMapStyle(ready, mapTheme.resolveEffectiveTheme(initNight))
            latestMapReady(ready)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    AndroidView(modifier = modifier, factory = { mapView })

    var autoClockTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(mapTheme) {
        if (mapTheme == MapVisualTheme.AUTO_DAY_NIGHT) {
            while (true) {
                delay(45_000L)
                autoClockTick++
            }
        }
    }

    val effectiveMapTheme = remember(mapTheme, autoClockTick, currentLocation?.latitude, navigationLocation?.latitude) {
        val refPt = navigationLocation ?: currentLocation?.let { RoutePoint(it.latitude, it.longitude) }
        val nightNow = NightVisibilityHelper.resolveIsNightForLocation(context, refPt, GuidanceState.snapshot.uiDarkMode)
        mapTheme.resolveEffectiveTheme(nightNow)
    }

    LaunchedEffect(map, effectiveMapTheme) {
        val ready = map ?: return@LaunchedEffect
        if (loadedThemeId.isNotEmpty() && loadedThemeId != effectiveMapTheme.id) {
            configureOpenMapStyle(ready, effectiveMapTheme)
        }
    }

    // Butang Khas "Kembali ke Lokasi Semasa" (Recenter)
    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger <= 0) return@LaunchedEffect
        val ready = map ?: return@LaunchedEffect
        setDetached(false)
        userCustomZoom = 17.5
        val pt = navigationLocation ?: currentLocation?.let { RoutePoint(it.latitude, it.longitude) } ?: return@LaunchedEffect
        if (navigationActive) {
            val viewHeight = mapView.height.takeIf { h -> h > 0 } ?: 1600
            val wazeForwardBiasPx = (viewHeight * 0.34).coerceIn(160.0, 520.0)
            val hdg = navigationBearing.toDouble()
            motionEngine.updateTarget(
                lat = pt.latitude,
                lon = pt.longitude,
                bearingDeg = hdg,
                tiltDeg = 56.0,
                zoom = 17.5,
                rollDeg = carRollDegrees,
                speedMps = navigationSpeedKmh / 3.6f,
                snapImmediately = true,
            )
            ready.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(pt.latitude, pt.longitude))
                        .zoom(17.5)
                        .bearing(hdg)
                        .tilt(56.0)
                        .padding(0.0, wazeForwardBiasPx, 0.0, 0.0)
                        .build()
                ),
                500,
            )
        } else {
            ready.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(pt.latitude, pt.longitude))
                        .zoom(15.6)
                        .bearing(0.0)
                        .tilt(0.0)
                        .padding(0.0, 0.0, 0.0, 0.0)
                        .build()
                ),
                500,
            )
        }
    }

    LaunchedEffect(map) {
        map?.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder().target(LatLng(4.2105, 101.9758)).zoom(5.4).tilt(0.0).build(),
            )
        )
    }

    LaunchedEffect(map, styleGeneration, unplottedRoads) {
        val style = map?.style ?: return@LaunchedEffect
        val features = unplottedRoads.mapNotNull { road ->
            if (road.points.size < 2) null
            else Feature.fromGeometry(
                LineString.fromLngLats(road.points.map { Point.fromLngLat(it.longitude, it.latitude) })
            )
        }
        style.getSourceAs<GeoJsonSource>("unplotted-roads-src")?.setGeoJson(
            FeatureCollection.fromFeatures(features.toTypedArray())
        )
    }

    // 1. Kemas kini sasaran kedudukan & kamera
    LaunchedEffect(
        map,
        styleGeneration,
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

        style.getLayerAs<CircleLayer>("current-position-halo")?.setProperties(
            visibility(if (navigationActive) Property.NONE else Property.VISIBLE),
        )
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
                setDetached(false)
                userCustomZoom = 17.5
                navTransitionEndMs = System.currentTimeMillis() + 1650L
                motionEngine.updateTarget(
                    lat = it.latitude,
                    lon = it.longitude,
                    bearingDeg = resolvedBearing,
                    tiltDeg = 56.0,
                    zoom = 17.5,
                    rollDeg = carRollDegrees,
                    speedMps = speedMps,
                    snapImmediately = true,
                )
                style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                    Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)),
                )
                refresh3DCarSpriteIfNeeded(ready, resolvedBearing.toFloat(), carRollDegrees, carBraking)

                val waze3d = CameraPosition.Builder()
                    .target(LatLng(it.latitude, it.longitude))
                    .zoom(17.5)
                    .bearing(resolvedBearing)
                    .tilt(56.0)
                    .padding(0.0, wazeForwardBiasPx, 0.0, 0.0)
                    .build()
                ready.animateCamera(CameraUpdateFactory.newCameraPosition(waze3d), 1550)
            } else if (navigationActive) {
                motionEngine.updateTarget(
                    lat = it.latitude,
                    lon = it.longitude,
                    bearingDeg = resolvedBearing,
                    tiltDeg = 56.0,
                    zoom = if (userCameraDetached) userCustomZoom else 17.5,
                    rollDeg = carRollDegrees,
                    speedMps = speedMps,
                    snapImmediately = false,
                )
            } else if (!navigationActive && wasNavigating) {
                wasNavigating = false
                setDetached(false)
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
                ready.animateCamera(CameraUpdateFactory.newCameraPosition(backTo2d), 950)
            } else {
                style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                    Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)),
                )
                if (!centeredInitialGps && selectedDestinationPin == null) {
                    centeredInitialGps = true
                    ready.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 15.2))
                }
            }
        }
    }

    // 2. Gelung animasi Kereta Kuning 3D:
    //    Apabila HeadUnit Reloaded (carProjectionActive) sedang memancarkan peta kereta, gelung telefon diturunkan
    //    secara pintar ke mod teman (3fps) supaya MainThread tidak pernah tepu atau mencetuskan ANR "Please Wait / Exit"!
    LaunchedEffect(map, navigationActive, carProjectionActive) {
        val ready = map ?: return@LaunchedEffect
        if (!navigationActive) return@LaunchedEffect
        while (true) {
            if (carProjectionActive) {
                delay(320L)
                val style = ready.style
                if (style != null && System.currentTimeMillis() >= navTransitionEndMs) {
                    if (motionEngine.step(System.nanoTime(), allowDeadReckoning = !latestGpsLost)) {
                        style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                            Feature.fromGeometry(Point.fromLngLat(motionEngine.displayLon, motionEngine.displayLat)),
                        )
                        if (!userCameraDetached) {
                            val viewHeight = mapView.height.takeIf { h -> h > 0 } ?: 1600
                            val wazeForwardBiasPx = (viewHeight * 0.34).coerceIn(160.0, 520.0)
                            ready.moveCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    CameraPosition.Builder()
                                        .target(LatLng(motionEngine.displayLat, motionEngine.displayLon))
                                        .zoom(motionEngine.displayZoom)
                                        .bearing(motionEngine.displayBearing)
                                        .tilt(motionEngine.displayTilt)
                                        .padding(0.0, wazeForwardBiasPx, 0.0, 0.0)
                                        .build()
                                )
                            )
                        }
                    }
                }
            } else {
                withFrameNanos { frameNanos ->
                    val style = ready.style ?: return@withFrameNanos
                    if (System.currentTimeMillis() < navTransitionEndMs) return@withFrameNanos
                    if (!motionEngine.step(frameNanos, allowDeadReckoning = !latestGpsLost)) return@withFrameNanos

                    style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                        Feature.fromGeometry(Point.fromLngLat(motionEngine.displayLon, motionEngine.displayLat)),
                    )
                    if (!userCameraDetached) {
                        val viewHeight = mapView.height.takeIf { h -> h > 0 } ?: 1600
                        val wazeForwardBiasPx = (viewHeight * 0.34).coerceIn(160.0, 520.0)
                        val follow3d = CameraPosition.Builder()
                            .target(LatLng(motionEngine.displayLat, motionEngine.displayLon))
                            .zoom(motionEngine.displayZoom)
                            .bearing(motionEngine.displayBearing)
                            .tilt(motionEngine.displayTilt)
                            .padding(0.0, wazeForwardBiasPx, 0.0, 0.0)
                            .build()
                        ready.moveCamera(CameraUpdateFactory.newCameraPosition(follow3d))
                    }

                    refresh3DCarSpriteIfNeeded(
                        ready = ready,
                        carHeadingDeg = motionEngine.displayBearing.toFloat(),
                        rollDeg = motionEngine.displayRoll,
                        braking = latestCarBraking,
                    )
                }
            }
        }
    }

    // 3. Kemas kini pin, laluan alternatif, gelembung masa ala Vela ("27 min") & jalur kesesakan trafik
    LaunchedEffect(
        map,
        styleGeneration,
        selectedDestinationPin,
        navigationActive,
        trafficPins,
        mosquePins,
        privatePins,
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

        val privateFeatures = if (!navigationActive) {
            privatePins.map { pin ->
                Feature.fromGeometry(Point.fromLngLat(pin.longitude, pin.latitude)).apply {
                    addStringProperty("id", pin.id)
                    addStringProperty("label", pin.label)
                }
            }
        } else emptyList()
        style.getSourceAs<GeoJsonSource>("private-pins")?.setGeoJson(FeatureCollection.fromFeatures(privateFeatures))

        val trafficFeatures = trafficPins.map { pin ->
            Feature.fromGeometry(Point.fromLngLat(pin.longitude, pin.latitude)).apply {
                addStringProperty("id", pin.id)
                addStringProperty("pinColor", pin.colorHex)
                addStringProperty("label", pin.label)
            }
        }
        style.getSourceAs<GeoJsonSource>("traffic-pins")?.setGeoJson(FeatureCollection.fromFeatures(trafficFeatures))

        val pillFeatures = ArrayList<Feature>()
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
                lineColor(if (isPrayerOption) "#047857" else "#64748B"),
                lineWidth(8.0f),
            )
            style.getLayerAs<LineLayer>("$sourceId-layer")?.setProperties(
                lineColor(if (isPrayerOption) "#6EE7B7" else "#CBD5E1"),
                lineWidth(5.2f),
            )

            if (!navigationActive && plan != null && plan.geometry.size >= 4) {
                val fracPos = when (index) {
                    0 -> 0.48
                    1 -> 0.62
                    2 -> 0.36
                    else -> 0.55
                }
                val anchorIdx = (plan.geometry.lastIndex * fracPos).toInt().coerceIn(0, plan.geometry.lastIndex)
                val anchorPt = plan.geometry[anchorIdx]
                val mins = (plan.effectiveDurationSeconds / 60.0).toInt().coerceAtLeast(1)
                val durTxt = if (mins >= 60) "${mins / 60}j ${mins % 60}m" else "$mins min"
                val imgId = "route-pill-$index-$mins-${index == activeIndex}-${plan.isPrayerStopRoute}"
                style.addImage(
                    imgId,
                    createRouteTimePillBitmap(
                        label = durTxt,
                        isSelected = index == activeIndex,
                        isPrayer = plan.isPrayerStopRoute,
                    ),
                )
                pillFeatures += Feature.fromGeometry(Point.fromLngLat(anchorPt.longitude, anchorPt.latitude)).apply {
                    addStringProperty("pillImg", imgId)
                }
            }
        }
        style.getSourceAs<GeoJsonSource>("route-time-pills")?.setGeoJson(
            FeatureCollection.fromFeatures(pillFeatures.toTypedArray()),
        )

        val selectedPoints = activePlan?.geometry.orEmpty()
        val selectedFeature = if (selectedPoints.size >= 2) {
            Feature.fromGeometry(LineString.fromLngLats(selectedPoints.map { Point.fromLngLat(it.longitude, it.latitude) }))
        } else null
        style.getSourceAs<GeoJsonSource>("selected-route")?.setGeoJson(
            selectedFeature?.let { FeatureCollection.fromFeature(it) } ?: FeatureCollection.fromFeatures(emptyArray()),
        )
        val isPrayerSelected = activePlan?.isPrayerStopRoute == true
        style.getLayerAs<LineLayer>("selected-route-casing")?.setProperties(
            lineColor(if (isPrayerSelected) "#064E3B" else "#1E40AF"),
        )
        style.getLayerAs<LineLayer>("selected-route-layer")?.setProperties(
            lineColor(if (isPrayerSelected) "#059669" else "#2563EB"),
        )
        // Kekalkan google-traffic-layer tersembunyi supaya garisan hijau trafik lancar tidak menyerabutkan peta
        style.getLayer("google-traffic-layer")?.setProperties(
            visibility(Property.NONE),
            rasterOpacity(if (navigationActive) 0.58f else if (mapTheme.isDark) 0.76f else 0.66f),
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
        val signalFeatures = activePlan?.trafficSignalPoints.orEmpty().map { point ->
            Feature.fromGeometry(Point.fromLngLat(point.longitude, point.latitude))
        }
        style.getSourceAs<GeoJsonSource>("route-traffic-signals")?.setGeoJson(
            FeatureCollection.fromFeatures(signalFeatures.mapIndexed { index, feature ->
                val signalPoint = activePlan?.trafficSignalPoints?.getOrNull(index)
                feature.apply {
                    addStringProperty(
                        "signalIcon",
                        if (activePlan != null && signalPoint != null && signalNearHeavyTraffic(signalPoint, activePlan)) {
                            TRAFFIC_SIGNAL_JAM_IMAGE
                        } else TRAFFIC_SIGNAL_IMAGE,
                    )
                }
            }),
        )
    }
}

/**
 * Menambah lapisan imej Satelit Dunia (Esri World Imagery, percuma untuk rujukan penyuntingan OSM)
 * di bawah lapisan jalan raya & label nama tempat supaya bangunan, R&R, dan lokasi surau dapat dikenalpasti dengan tepat.
 */
internal fun configureSatelliteImageryLayerIfNeeded(style: Style, isSatellite: Boolean) {
    if (!isSatellite) return
    val tileSet = TileSet(
        "2.2.0",
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
    ).apply {
        maxZoom = 19f
    }
    style.addSource(RasterSource("esri-satellite-src", tileSet, 256))
    val satLayer = RasterLayer("esri-satellite-layer", "esri-satellite-src").withProperties(
        rasterOpacity(1.0f),
        rasterFadeDuration(400f),
    )
    val anchorBelow = style.layers.firstOrNull { layer ->
        val lid = layer.id.lowercase()
        layer is LineLayer || lid.contains("road") || lid.contains("highway") || lid.contains("street") ||
            lid.contains("bridge") || lid.contains("tunnel") || lid.contains("transportation") ||
            lid.startsWith("route-") || lid.startsWith("selected-route")
    }
    if (anchorBelow != null) {
        style.addLayerBelow(satLayer, anchorBelow.id)
    } else {
        style.addLayer(satLayer)
    }
}

/**
 * Penapis gaya peta navigasi bersih untuk mod Siang, Malam & Satelit (dikongsi antara telefon dan Android Auto):
 * - Sembunyikan jalan servis, lorong parkir & laluan pejalan kaki pada zum jauh (< 16.2)
 * - Pudarkan poligon guna tanah (landuse/landcover) & bangunan di tepi jalan (atau telus ketika mod Satelit)
 * - Lembutkan garisan tepi jalan (casing) supaya simpang bertingkat tidak berserabut
 */
internal fun applyCleanNavigationStyleFilter(style: Style, isDark: Boolean, isSatellite: Boolean = false) {
    val customPrefixes = listOf(
        "route-",
        "selected-route",
        "unplotted-roads",
        "mosque-pins",
        "private-pins",
        "traffic-pins",
        "prayer-stop",
        "current-position",
        "nav-yellow-car",
        "destination-pin",
        "google-traffic",
        "esri-satellite",
        "car-",
    )
    for (layer in style.layers) {
        val id = layer.id.lowercase()
        if (customPrefixes.any { id.startsWith(it) }) continue

        if (isSatellite && layer is BackgroundLayer) {
            layer.setProperties(backgroundOpacity(0f))
            continue
        }

        if (id.contains("service") || id.contains("parking") || id.contains("path") || id.contains("track")) {
            runCatching { layer.minZoom = 16.2f }
        }

        if (layer is FillLayer) {
            if (isSatellite) {
                if (id.contains("building")) {
                    layer.setProperties(fillOpacity(0.10f))
                } else {
                    layer.setProperties(fillOpacity(0.0f))
                }
            } else {
                when {
                    id.contains("building") -> {
                        layer.setProperties(fillOpacity(if (isDark) 0.18f else 0.28f))
                    }
                    id.contains("landuse") ||
                        id.contains("landcover") ||
                        id.contains("commercial") ||
                        id.contains("industrial") ||
                        id.contains("residential") ||
                        id.contains("retail") ||
                        id.contains("parking") ||
                        id.contains("park") ||
                        id.contains("grass") ||
                        id.contains("wood") ||
                        id.contains("forest") -> {
                        layer.setProperties(fillOpacity(if (isDark) 0.14f else 0.20f))
                    }
                }
            }
        }

        if (layer is LineLayer && id.contains("casing")) {
            layer.setProperties(lineOpacity(if (isSatellite) 0.55f else if (isDark) 0.32f else 0.38f))
        }
    }
}

private fun createMosquePoiBadgeBitmap(): Bitmap {
    val size = 44
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val r = 18f

    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#059669")
    }
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
        color = Color.WHITE
    }
    val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    canvas.drawCircle(cx, cy, r, fill)
    canvas.drawCircle(cx, cy, r, ring)
    canvas.drawArc(RectF(cx - 8.5f, cy - 5f, cx + 8.5f, cy + 8f), 180f, 180f, true, fg)
    canvas.drawRect(RectF(cx - 9f, cy + 1f, cx + 9f, cy + 8.5f), fg)
    canvas.drawRect(RectF(cx - 1.2f, cy - 10f, cx + 1.2f, cy - 4f), fg)
    return bmp
}

private fun createTrafficSignalBitmap(nearHeavyTraffic: Boolean): Bitmap {
    val size = 64
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    if (nearHeavyTraffic) {
        canvas.drawCircle(32f, 28f, 27f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B91C1C")
            style = Paint.Style.FILL
        })
    }
    val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 4f }
    val housing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#172033"); style = Paint.Style.FILL }
    canvas.drawRoundRect(RectF(14f, 4f, 50f, 52f), 10f, 10f, housing)
    canvas.drawRoundRect(RectF(14f, 4f, 50f, 52f), 10f, 10f, outline)
    canvas.drawCircle(32f, 16f, 5.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EF4444") })
    canvas.drawCircle(32f, 28f, 5.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FACC15") })
    canvas.drawCircle(32f, 40f, 5.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#22C55E") })
    canvas.drawRect(RectF(29f, 51f, 35f, 63f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#334155") })
    return bmp
}

private fun signalNearHeavyTraffic(point: RoutePoint, route: RoutePlan): Boolean {
    if (route.trafficSpans.none { it.level >= 2 } || route.geometry.size < 2) return false
    val snap = GeoMath.snapToPolyline(point, route.geometry) ?: return false
    if (snap.crossTrackMeters > 100.0) return false
    val totalMeters = route.geometry.zipWithNext().sumOf { (a, b) -> GeoMath.distanceMeters(a, b) }
    if (totalMeters <= 1.0) return false
    val routeFraction = ((totalMeters - snap.remainingMeters) / totalMeters).toFloat().coerceIn(0f, 1f)
    return route.trafficSpans.any { span ->
        span.level >= 2 && routeFraction >= span.startFraction - 0.004f && routeFraction <= span.endFraction + 0.004f
    }
}

private fun createRouteTimePillBitmap(label: String, isSelected: Boolean, isPrayer: Boolean): Bitmap {
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 27f
        typeface = Typeface.DEFAULT_BOLD
        color = if (isSelected) Color.WHITE else Color.parseColor("#1E293B")
    }
    val textW = textPaint.measureText(label)
    val w = (textW + 36f).toInt().coerceAtLeast(86)
    val h = 58
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val bgColor = when {
        isSelected && isPrayer -> Color.parseColor("#059669")
        isSelected -> Color.parseColor("#2563EB")
        else -> Color.WHITE
    }
    val borderColor = when {
        isSelected && isPrayer -> Color.WHITE
        isSelected -> Color.WHITE
        else -> Color.parseColor("#94A3B8")
    }

    val rect = RectF(4f, 4f, w - 4f, h - 12f)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = bgColor
    }
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        color = borderColor
    }
    canvas.drawRoundRect(rect, 15f, 15f, fill)
    canvas.drawRoundRect(rect, 15f, 15f, border)

    val ptr = Path().apply {
        moveTo(w / 2f - 7f, rect.bottom)
        lineTo(w / 2f + 7f, rect.bottom)
        lineTo(w / 2f, h - 3f)
        close()
    }
    canvas.drawPath(ptr, fill)

    val tx = (w - textW) / 2f
    val ty = rect.centerY() - ((textPaint.descent() + textPaint.ascent()) / 2f)
    canvas.drawText(label, tx, ty, textPaint)
    return bmp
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
    YellowCar3DPuck.renderBitmap(sizePx = 148, relativeHeadingDeg = 0f, tiltDeg = 56f)

private const val MAX_ROUTES = 4
private const val DESTINATION_PIN_IMAGE = "destination-drop-pin"
private const val PRAYER_STOP_PIN_IMAGE = "prayer-stop-mosque-pin"
private const val MOSQUE_POI_BADGE_IMAGE = "mosque-poi-badge"
private const val TRAFFIC_SIGNAL_IMAGE = "route-traffic-signal"
private const val TRAFFIC_SIGNAL_JAM_IMAGE = "route-traffic-signal-near-jam"
internal const val YELLOW_CAR_IMAGE = "navigation-yellow-car"