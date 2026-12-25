package my.muslimmaps.car

import android.Manifest
import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.widget.FrameLayout
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.navigation.SmoothCarMotionEngine
import my.muslimmaps.navigation.TrafficCongestionSpan
import my.muslimmaps.navigation.UnplottedRoadLearner
import my.muslimmaps.navigation.YELLOW_CAR_IMAGE
import my.muslimmaps.navigation.YellowCar3DPuck
import my.muslimmaps.navigation.applyCleanNavigationStyleFilter
import my.muslimmaps.navigation.configureSatelliteImageryLayerIfNeeded
import my.muslimmaps.navigation.createDestinationPinBitmap
import my.muslimmaps.navigation.createPrayerStopPinBitmap
import my.muslimmaps.navigation.createYellowCarBitmap
import my.muslimmaps.prayer.JakimPrayerTimesRepository
import my.muslimmaps.prayer.JakimZoneCatalog
import my.muslimmaps.prayer.JakimZoneResolver
import my.muslimmaps.prayer.LivePrayerOverlayModel
import my.muslimmaps.prayer.MusafirPrayerMode
import my.muslimmaps.prayer.MusafirTravelPrefs
import my.muslimmaps.prayer.PrayerJourneyPlanner
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.prayer.TimeFormat12h
import my.muslimmaps.report.CommunityHazardRepository
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import my.muslimmaps.ui.NightVisibilityHelper
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Layer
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
import java.time.ZonedDateTime

internal class CarMapRenderer(private val carContext: CarContext) : SurfaceCallback {
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var mapView: MapView? = null
    private var hudOverlay: CarHudOverlayView? = null
    private var carMap: MapLibreMap? = null

    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var surfaceDpi: Int = 160
    private var lastRenderedGeometry: List<RoutePoint>? = null
    private var lastRenderedSpans: List<TrafficCongestionSpan>? = null
    private var lastTraveledStepBucket: Int = -1
    private var lastDestKey: String = ""
    private var lastPrayerStopKey: String = ""
    private var lastHazardRefreshMs: Long = 0L
    private var lastCarMeshKey: Int = Int.MIN_VALUE
    private var previewMosques: List<NearbyPrayerPlace> = emptyList()
    private var ambientMosques: List<NearbyPrayerPlace> = emptyList()
    private var visibleArea: Rect? = null
    private var userZoom: Double = 17.2
    var isPanMode: Boolean = false
    var isCameraDetachedByGesture: Boolean = false
    private var previewRouteGeometry: List<RoutePoint>? = null
    private var appliedThemeId: String = ""
    private var appliedEffectiveDark: Boolean = false
    private var appliedEffectiveSatellite: Boolean = false

    @Volatile
    private var liveFreeDrivePoint: RoutePoint? = null
    private var liveFreeDriveBearing: Float = 0f
    private var liveFreeDriveSpeedMps: Float = 0f
    private var passiveUpdatesActive = false
    private var wasNavigating = false
    private var navTransitionEndMs = 0L
    private var centeredInitialGps = false

    private val motionEngine = SmoothCarMotionEngine()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val choreographer: Choreographer by lazy { Choreographer.getInstance() }
    private var frameLoopActive = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val zones by lazy { JakimZoneCatalog.read(carContext) }
    private val zoneResolver by lazy { JakimZoneResolver(carContext) }
    private val mosqueRepo by lazy { NearbyPrayerPlacesRepository(carContext) }
    private val prayerRepo by lazy { JakimPrayerTimesRepository(carContext.applicationContext) }
    private val prefs by lazy { carContext.getSharedPreferences("user_settings", Context.MODE_PRIVATE) }

    private var lastContextResolvePt: RoutePoint? = null
    private var lastPrayerComputeMs: Long = 0L
    private var lastPrayerRouteRef: RoutePlan? = null
    private var latestPrayerOverlay: LivePrayerOverlayModel? = null
    private var contextResolveJob: Job? = null

    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(carContext) }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!frameLoopActive) return
            runCatching { stepAnimationFrame(frameTimeNanos) }
            if (frameLoopActive) {
                choreographer.postFrameCallback(this)
            }
        }
    }

    private val hudSecondTicker = object : Runnable {
        override fun run() {
            runCatching { hudOverlay?.refreshPrayerCountdown() }
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    private val passiveLocationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val fix = result.lastLocation ?: return
            liveFreeDrivePoint = RoutePoint(fix.latitude, fix.longitude)
            liveFreeDriveSpeedMps = if (fix.hasSpeed()) fix.speed.coerceAtLeast(0f) else 0f
            if (fix.hasBearing() && (!fix.hasSpeed() || fix.speed > 1.8f)) {
                liveFreeDriveBearing = fix.bearing
            }
            if (!GuidanceState.snapshot.active) {
                runOnMain { renderSnapshot(GuidanceState.snapshot) }
            } else {
                runCatching { CarInProcessNavigator.onCarPassiveFix(fix) }
            }
        }
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { block() }
        } else {
            mainHandler.post { runCatching { block() } }
        }
    }

    fun attach() {
        runCatching { carContext.getCarService(AppManager::class.java).setSurfaceCallback(this) }
        startPassiveLocationIfPermitted()
    }

    fun detachAndDestroy() {
        stopPassiveLocation()
        contextResolveJob?.cancel()
        scope.cancel()
        runCatching { carContext.getCarService(AppManager::class.java).setSurfaceCallback(null) }
        runOnMain { destroyMapSurface() }
    }

    @SuppressLint("MissingPermission")
    fun startPassiveLocationIfPermitted() {
        if (passiveUpdatesActive || !hasLocationPermission()) return
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .setMinUpdateDistanceMeters(2f)
            .build()
        runCatching {
            fusedClient.lastLocation.addOnSuccessListener { fix ->
                if (fix != null && liveFreeDrivePoint == null) {
                    liveFreeDrivePoint = RoutePoint(fix.latitude, fix.longitude)
                    if (!GuidanceState.snapshot.active) {
                        runOnMain { renderSnapshot(GuidanceState.snapshot) }
                    }
                }
            }
            fusedClient.requestLocationUpdates(req, passiveLocationCallback, Looper.getMainLooper())
            passiveUpdatesActive = true
        }
    }

    private fun stopPassiveLocation() {
        if (!passiveUpdatesActive) return
        runCatching { fusedClient.removeLocationUpdates(passiveLocationCallback) }
        passiveUpdatesActive = false
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(carContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(carContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        runOnMain {
            destroyMapSurface()
            val out = surfaceContainer.surface ?: return@runOnMain
            if (!out.isValid) return@runOnMain
            if (surfaceContainer.width <= 0 || surfaceContainer.height <= 0 || surfaceContainer.dpi <= 0) return@runOnMain

            runCatching { MapLibre.getInstance(carContext.applicationContext) }

            surfaceWidth = surfaceContainer.width
            surfaceHeight = surfaceContainer.height
            surfaceDpi = surfaceContainer.dpi

            val dm = carContext.getSystemService(DisplayManager::class.java) ?: return@runOnMain
            val display = runCatching {
                dm.createVirtualDisplay(
                    "LaluMana-Map",
                    surfaceContainer.width,
                    surfaceContainer.height,
                    surfaceContainer.dpi,
                    out,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
                )
            }.getOrNull() ?: return@runOnMain
            virtualDisplay = display

            val dispObj = display.display ?: run {
                runCatching { display.release() }
                virtualDisplay = null
                return@runOnMain
            }

            val screen = Presentation(carContext, dispObj)
            presentation = screen

            val densityScale = (surfaceContainer.dpi / 160f).coerceIn(0.85f, 2.5f)
            val rootContainer = FrameLayout(screen.context)
            val mapOptions = MapLibreMapOptions.createFromAttributes(screen.context).textureMode(true)
            val view = MapView(screen.context, mapOptions)
            mapView = view
            val overlay = CarHudOverlayView(screen.context, densityScale)
            hudOverlay = overlay

            rootContainer.addView(
                view,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
            )
            rootContainer.addView(
                overlay,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
            )

            val shownOk = runCatching {
                screen.setContentView(rootContainer)
                screen.show()
                view.onCreate(null)
                view.onStart()
                view.onResume()
                true
            }.getOrDefault(false)

            if (!shownOk) {
                destroyMapSurface()
                return@runOnMain
            }

            overlay.updateSafeArea(visibleArea, surfaceWidth, surfaceHeight)
            overlay.startSensors()
            mainHandler.removeCallbacks(hudSecondTicker)
            mainHandler.post(hudSecondTicker)

            GuidanceState.setCarProjectionSurfaceActive(true)
            view.getMapAsync { map ->
                carMap = map
                runCatching {
                    map.uiSettings.apply {
                        isCompassEnabled = false
                        isLogoEnabled = false
                        isAttributionEnabled = false
                    }
                    applyVisiblePadding()

                    val snapNow = GuidanceState.snapshot
                    val nightNow = NightVisibilityHelper.resolveIsNightForLocation(carContext, resolveLiveOrFallbackLocation(), snapNow.uiDarkMode)
                    val effTheme = snapNow.mapTheme.resolveEffectiveTheme(nightNow)
                    appliedThemeId = effTheme.id
                    appliedEffectiveDark = effTheme.isDark
                    appliedEffectiveSatellite = effTheme.isSatellite
                    loadCarMapStyle(map, effTheme.styleUrl)
                }
            }
        }
    }

    private fun loadCarMapStyle(map: MapLibreMap, styleUrl: String) {
        runCatching {
            map.setStyle(Style.Builder().fromUri(styleUrl)) { style ->
                runCatching {
                    val trafficTiles = TileSet("2.2.0", GoogleLiveTrafficRepository.TRAFFIC_TILE_URL).apply {
                        maxZoom = 18f
                    }
                    style.addSource(RasterSource(CAR_TRAFFIC_SRC, trafficTiles, 256))
                    // Sembunyikan jubin trafik hijau penuh (elak visual serabut); jalur kesesakan SLOW/JAM kekal pada car-route-traffic-layer
                    val trafficLayer = RasterLayer(CAR_TRAFFIC_LAYER, CAR_TRAFFIC_SRC).withProperties(
                        rasterOpacity(0.65f),
                        rasterFadeDuration(800f),
                        visibility(Property.NONE),
                    )
                    placeAboveGeometryBelowLabels(style, trafficLayer)

                    style.addImage(CAR_DEST_PIN_IMAGE, createDestinationPinBitmap())
                    style.addImage(CAR_PRAYER_PIN_IMAGE, createPrayerStopPinBitmap())
                    style.addImage(YELLOW_CAR_IMAGE, createYellowCarBitmap())

                    val carFullCasingW = Expression.interpolate(
                        Expression.exponential(1.5f),
                        Expression.zoom(),
                        Expression.stop(10, 10f),
                        Expression.stop(13, 14f),
                        Expression.stop(15, 20f),
                        Expression.stop(17, 27f),
                        Expression.stop(18.5, 35f),
                        Expression.stop(20, 44f),
                    )
                    val carFullFillW = Expression.interpolate(
                        Expression.exponential(1.5f),
                        Expression.zoom(),
                        Expression.stop(10, 7.5f),
                        Expression.stop(13, 11f),
                        Expression.stop(15, 16.5f),
                        Expression.stop(17, 23.5f),
                        Expression.stop(18.5, 31f),
                        Expression.stop(20, 40f),
                    )
                    val isNightCar = appliedEffectiveDark
                    NightVisibilityHelper.enhanceNightMapVisibility(style, isNightCar)
                    configureSatelliteImageryLayerIfNeeded(style, appliedEffectiveSatellite)
                    applyCleanNavigationStyleFilter(style, isNightCar, appliedEffectiveSatellite)
                    val verifiedRoads = UnplottedRoadLearner.loadAllVerifiedCommunityRoads(carContext)
                    val roadFeatures = verifiedRoads.mapNotNull { r ->
                        if (r.points.size < 2) null
                        else Feature.fromGeometry(LineString.fromLngLats(r.points.map { Point.fromLngLat(it.longitude, it.latitude) }))
                    }
                    style.addSource(GeoJsonSource("car-unplotted-roads", FeatureCollection.fromFeatures(roadFeatures.toTypedArray())))
                    style.addLayer(
                        LineLayer("car-unplotted-roads-line", "car-unplotted-roads").withProperties(
                            lineColor(if (isNightCar) "#34D399" else "#059669"),
                            lineWidth(3.8f),
                            lineCap(Property.LINE_CAP_ROUND),
                            lineJoin(Property.LINE_JOIN_ROUND)
                        )
                    )
                    style.addSource(GeoJsonSource("car-route", FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        LineLayer("car-route-casing", "car-route").withProperties(
                            lineColor(if (appliedEffectiveDark) "#0369A1" else "#1E40AF"),
                            lineWidth(carFullCasingW),
                            lineCap(Property.LINE_CAP_ROUND),
                            lineJoin(Property.LINE_JOIN_ROUND)
                        )
                    )
                    style.addLayer(
                        LineLayer("car-route-line", "car-route").withProperties(
                            lineColor(if (appliedEffectiveDark) "#38BDF8" else "#2563EB"),
                            lineWidth(carFullFillW),
                            lineCap(Property.LINE_CAP_ROUND),
                            lineJoin(Property.LINE_JOIN_ROUND)
                        )
                    )
                    style.addSource(GeoJsonSource("car-route-traffic-src", FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        LineLayer("car-route-traffic-layer", "car-route-traffic-src").withProperties(
                            lineColor(Expression.toColor(Expression.get("trafficColor"))),
                            lineWidth(carFullFillW),
                            lineCap(Property.LINE_CAP_ROUND),
                            lineJoin(Property.LINE_JOIN_ROUND)
                        )
                    )

                    style.addSource(GeoJsonSource("car-mosques", FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        CircleLayer("car-mosques-pins", "car-mosques").withProperties(
                            circleColor("#2E7D32"),
                            circleRadius(7.5f),
                            circleStrokeColor("#FFFFFF"),
                            circleStrokeWidth(2.2f)
                        )
                    )

                    style.addSource(GeoJsonSource("car-traffic-pins", FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        CircleLayer("car-traffic-pins-halo", "car-traffic-pins").withProperties(
                            circleColor(Expression.toColor(Expression.get("pinColor"))),
                            circleOpacity(0.28f),
                            circleRadius(14f),
                        )
                    )
                    style.addLayer(
                        CircleLayer("car-traffic-pins-layer", "car-traffic-pins").withProperties(
                            circleColor(Expression.toColor(Expression.get("pinColor"))),
                            circleRadius(8.5f),
                            circleStrokeColor("#FFD600"),
                            circleStrokeWidth(2.4f),
                        )
                    )

                    style.addSource(GeoJsonSource("car-prayer-stop-pin", FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        CircleLayer("car-prayer-stop-target", "car-prayer-stop-pin").withProperties(
                            circleColor("#059669"),
                            circleOpacity(0.25f),
                            circleRadius(13f),
                            circleStrokeColor("#059669"),
                            circleStrokeWidth(2f),
                        )
                    )
                    style.addLayer(
                        SymbolLayer("car-prayer-stop-symbol", "car-prayer-stop-pin").withProperties(
                            iconImage(CAR_PRAYER_PIN_IMAGE),
                            iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                            iconAllowOverlap(true),
                            iconIgnorePlacement(true),
                        )
                    )

                    style.addSource(GeoJsonSource("car-destination-pin", FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        CircleLayer("car-destination-target", "car-destination-pin").withProperties(
                            circleColor("#C62828"),
                            circleOpacity(0.24f),
                            circleRadius(13f),
                            circleStrokeColor("#C62828"),
                            circleStrokeWidth(2f),
                        )
                    )
                    style.addLayer(
                        SymbolLayer("car-destination-symbol", "car-destination-pin").withProperties(
                            iconImage(CAR_DEST_PIN_IMAGE),
                            iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                            iconAllowOverlap(true),
                            iconIgnorePlacement(true),
                        )
                    )

                    style.addSource(GeoJsonSource("car-position", FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        CircleLayer("car-position-dot", "car-position").withProperties(
                            circleColor("#1E88E5"),
                            circleRadius(9.5f),
                            circleStrokeColor("#FFFFFF"),
                            circleStrokeWidth(3f)
                        )
                    )
                    style.addLayer(
                        SymbolLayer("car-yellow-vehicle", "car-position").withProperties(
                            iconImage(YELLOW_CAR_IMAGE),
                            iconSize(0.95f),
                            iconAnchor(Property.ICON_ANCHOR_CENTER),
                            iconAllowOverlap(true),
                            iconIgnorePlacement(true),
                            iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                            iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                            iconRotate(0f),
                            visibility(Property.NONE)
                        )
                    )

                    lastRenderedGeometry = null
                    lastRenderedSpans = null
                    lastTraveledStepBucket = -1
                    lastDestKey = ""
                    lastPrayerStopKey = ""
                    lastHazardRefreshMs = 0L
                    lastCarMeshKey = Int.MIN_VALUE
                    renderMosquePins()
                    refreshHazardPins()
                    renderSnapshot(GuidanceState.snapshot)
                    startFrameLoop()
                }
            }
        }
    }

    private fun startFrameLoop() {
        if (frameLoopActive) return
        frameLoopActive = true
        choreographer.postFrameCallback(frameCallback)
    }

    private fun stopFrameLoop() {
        frameLoopActive = false
        runCatching { choreographer.removeFrameCallback(frameCallback) }
    }

    private fun stepAnimationFrame(frameNanos: Long) {
        val map = carMap ?: return
        val state = GuidanceState.snapshot
        val style = map.style ?: return
        if (!state.active) return
        if (System.currentTimeMillis() < navTransitionEndMs) return
        if (!motionEngine.step(frameNanos, allowDeadReckoning = !state.gpsSignalLost)) return

        style.getSourceAs<GeoJsonSource>("car-position")?.setGeoJson(
            Feature.fromGeometry(Point.fromLngLat(motionEngine.displayLon, motionEngine.displayLat)),
        )

        if (!isPanMode && !isCameraDetachedByGesture && previewMosques.isEmpty() && previewRouteGeometry == null) {
            val pad = computeCameraPadding()
            val follow = CameraPosition.Builder()
                .target(LatLng(motionEngine.displayLat, motionEngine.displayLon))
                .zoom(motionEngine.displayZoom)
                .bearing(motionEngine.displayBearing)
                .tilt(motionEngine.displayTilt)
                .padding(pad[0], pad[1], pad[2], pad[3])
                .build()
            map.moveCamera(CameraUpdateFactory.newCameraPosition(follow))
        }

        val camBearing = if (isPanMode) map.cameraPosition.bearing.toFloat() else motionEngine.displayBearing.toFloat()
        val relHeading = ((motionEngine.displayBearing.toFloat() - camBearing) % 360f + 360f) % 360f
        val (meshKey, bmp) = YellowCar3DPuck.getOrRenderCachedBitmap(
            sizePx = 152,
            relativeHeadingDeg = relHeading,
            tiltDeg = motionEngine.displayTilt.toFloat(),
            rollDeg = motionEngine.displayRoll,
            braking = state.isBraking,
        )
        if (meshKey != lastCarMeshKey) {
            lastCarMeshKey = meshKey
            style.addImage(YELLOW_CAR_IMAGE, bmp)
        }
    }

    private fun placeAboveGeometryBelowLabels(style: Style, layer: Layer) {
        when {
            style.getLayer("building-3d") != null -> style.addLayerAbove(layer, "building-3d")
            style.getLayer("building") != null -> style.addLayerAbove(layer, "building")
            style.getLayer("poi_r20") != null -> style.addLayerBelow(layer, "poi_r20")
            style.getLayer("highway-name-path") != null -> style.addLayerBelow(layer, "highway-name-path")
            else -> style.addLayer(layer)
        }
    }

    override fun onVisibleAreaChanged(area: Rect) {
        visibleArea = area
        runOnMain {
            applyVisiblePadding()
            hudOverlay?.updateSafeArea(area, surfaceWidth, surfaceHeight)
        }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        runOnMain { destroyMapSurface() }
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        if (distanceX.isNaN() || distanceY.isNaN()) return
        runOnMain {
            isCameraDetachedByGesture = true
            carMap?.scrollBy(-distanceX, -distanceY)
        }
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        if (scaleFactor.isNaN() || scaleFactor.isInfinite()) return
        runOnMain {
            adjustZoom((scaleFactor.toDouble() - 1.0) * 2.5)
        }
    }

    fun adjustZoom(delta: Double) {
        if (delta.isNaN() || delta.isInfinite()) return
        userZoom = (userZoom + delta).coerceIn(10.0, 19.5)
        if (GuidanceState.snapshot.active && !isPanMode) {
            motionEngine.updateCameraFramingOnly(58.0, userZoom.coerceAtLeast(17.4), motionEngine.displayRoll)
        } else {
            runCatching { carMap?.animateCamera(CameraUpdateFactory.zoomTo(userZoom), 250) }
        }
    }

    fun recenterOnDriver() {
        runOnMain {
            isPanMode = false
            isCameraDetachedByGesture = false
            previewRouteGeometry = null
            val state = GuidanceState.snapshot
            val posNow = (if (state.active) state.currentLocation else null) ?: resolveLiveOrFallbackLocation()
            if (posNow != null && state.active) {
                val pad = computeCameraPadding()
                val navZoom = userZoom.coerceAtLeast(17.2)
                motionEngine.updateTarget(
                    lat = posNow.latitude,
                    lon = posNow.longitude,
                    bearingDeg = state.bearingDegrees.toDouble(),
                    tiltDeg = 56.0,
                    zoom = navZoom,
                    rollDeg = state.carRollDegrees,
                    speedMps = state.currentSpeedKmh / 3.6f,
                    snapImmediately = true,
                )
                carMap?.animateCamera(
                    CameraPosition.Builder()
                        .target(LatLng(posNow.latitude, posNow.longitude))
                        .zoom(navZoom)
                        .bearing(state.bearingDegrees.toDouble())
                        .tilt(56.0)
                        .padding(pad[0], pad[1], pad[2], pad[3])
                        .build()
                        .let(CameraUpdateFactory::newCameraPosition),
                    420,
                )
            }
            val pos = (if (state.active) state.currentLocation else null) ?: resolveLiveOrFallbackLocation()
            if (pos != null && !state.active) {
                val pad = computeCameraPadding()
                carMap?.animateCamera(
                    CameraPosition.Builder()
                        .target(LatLng(pos.latitude, pos.longitude))
                        .zoom(userZoom)
                        .bearing(0.0)
                        .tilt(0.0)
                        .padding(pad[0], pad[1], pad[2], pad[3])
                        .build()
                        .let(CameraUpdateFactory::newCameraPosition),
                    450,
                )
            }
            renderSnapshot(state)
        }
    }

    fun refreshHazardPins() {
        runOnMain {
            val style = carMap?.style ?: return@runOnMain
            lastHazardRefreshMs = System.currentTimeMillis()
            val reports = CommunityHazardRepository.readActiveReports(carContext)
            val safetyAlerts = MalaysiaSafetyAlertRepository.loadAllActiveAlerts(carContext)
            val features = ArrayList<Feature>(reports.size + safetyAlerts.size)
            reports.forEach { rep ->
                features += Feature.fromGeometry(Point.fromLngLat(rep.longitude, rep.latitude)).apply {
                    addStringProperty("id", rep.id)
                    addStringProperty("pinColor", rep.effectiveBadgeColorHex)
                    addStringProperty("label", rep.displayTitleMs)
                }
            }
            safetyAlerts.forEach { sa ->
                features += Feature.fromGeometry(Point.fromLngLat(sa.longitude, sa.latitude)).apply {
                    addStringProperty("id", sa.id)
                    addStringProperty("pinColor", sa.category.badgeColorHex)
                    addStringProperty("label", sa.title)
                }
            }
            style.getSourceAs<GeoJsonSource>("car-traffic-pins")
                ?.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
        }
    }

    fun showMosquePins(mosques: List<NearbyPrayerPlace>, userOrigin: RoutePoint?) {
        runOnMain {
            previewMosques = mosques
            renderMosquePins()
            val map = carMap ?: return@runOnMain
            if (mosques.isEmpty()) return@runOnMain

            val boundsBuilder = LatLngBounds.Builder()
            var count = 0
            userOrigin?.let {
                boundsBuilder.include(LatLng(it.latitude, it.longitude))
                count++
            }
            mosques.forEach {
                boundsBuilder.include(LatLng(it.latitude, it.longitude))
                count++
            }
            if (count >= 2) {
                runCatching {
                    map.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 90), 500)
                }
            }
        }
    }

    fun showRoutePreviewOnMap(plan: RoutePlan, origin: RoutePoint?) {
        runOnMain {
            previewRouteGeometry = plan.geometry
            val map = carMap ?: return@runOnMain
            val style = map.style ?: return@runOnMain
            if (plan.geometry.size >= 2) {
                val line = Feature.fromGeometry(
                    LineString.fromLngLats(plan.geometry.map { Point.fromLngLat(it.longitude, it.latitude) })
                )
                style.getSourceAs<GeoJsonSource>("car-route")?.setGeoJson(FeatureCollection.fromFeature(line))
                val b = LatLngBounds.Builder()
                origin?.let { b.include(LatLng(it.latitude, it.longitude)) }
                plan.geometry.forEach { b.include(LatLng(it.latitude, it.longitude)) }
                runCatching { map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 95), 500) }
            }
        }
    }

    fun clearRoutePreview() {
        runOnMain {
            if (previewRouteGeometry == null) return@runOnMain
            previewRouteGeometry = null
            lastRenderedGeometry = null
            renderSnapshot(GuidanceState.snapshot)
        }
    }

    fun clearMosquePins() {
        runOnMain {
            if (previewMosques.isEmpty()) return@runOnMain
            previewMosques = emptyList()
            renderMosquePins()
            renderSnapshot(GuidanceState.snapshot)
        }
    }

    private fun renderMosquePins() {
        val style = carMap?.style ?: return
        val combined = (previewMosques + ambientMosques + latestPrayerOverlay?.nearbyMosques.orEmpty()).distinctBy { it.id }
        val features = combined.map { place ->
            Feature.fromGeometry(Point.fromLngLat(place.longitude, place.latitude))
        }
        style.getSourceAs<GeoJsonSource>("car-mosques")
            ?.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    fun renderSnapshot(state: GuidanceSnapshot) {
        runOnMain {
            val pos = (if (state.active) state.currentLocation else null) ?: resolveLiveOrFallbackLocation()
            maybeRefreshIslamicContext(pos, state)
            hudOverlay?.render(state, pos, latestPrayerOverlay)

            val map = carMap ?: return@runOnMain
            val nightCarNow = NightVisibilityHelper.resolveIsNightForLocation(carContext, pos, state.uiDarkMode)
            val effCarTheme = state.mapTheme.resolveEffectiveTheme(nightCarNow)
            if (effCarTheme.id != appliedThemeId) {
                appliedThemeId = effCarTheme.id
                appliedEffectiveDark = effCarTheme.isDark
                appliedEffectiveSatellite = effCarTheme.isSatellite
                loadCarMapStyle(map, effCarTheme.styleUrl)
                return@runOnMain
            }
            val style = map.style ?: return@runOnMain

            // Kekalkan CAR_TRAFFIC_LAYER tersembunyi supaya garisan hijau trafik lancar tidak menyerabutkan peta
            style.getLayer(CAR_TRAFFIC_LAYER)?.setProperties(
                visibility(Property.NONE),
                rasterOpacity(if (state.active) 0.56f else 0.68f),
            )

            val nowMs = System.currentTimeMillis()
            if (nowMs - lastHazardRefreshMs > 15_000L) {
                refreshHazardPins()
            }

            val activeRoute = if (state.active) state.route else null
            val activeGeometry = if (state.active) activeRoute?.geometry.orEmpty() else previewRouteGeometry.orEmpty()
            if (activeGeometry !== lastRenderedGeometry) {
                lastRenderedGeometry = activeGeometry
                val line = if (activeGeometry.size >= 2) {
                    Feature.fromGeometry(
                        LineString.fromLngLats(activeGeometry.map { Point.fromLngLat(it.longitude, it.latitude) })
                    )
                } else null
                style.getSourceAs<GeoJsonSource>("car-route")?.setGeoJson(
                    line?.let(FeatureCollection::fromFeature) ?: FeatureCollection.fromFeatures(emptyArray())
                )
                val isPrayerRoute = activeRoute?.isPrayerStopRoute == true
                style.getLayerAs<LineLayer>("car-route-casing")?.setProperties(
                    lineColor(if (isPrayerRoute) "#064E3B" else "#1E40AF")
                )
                style.getLayerAs<LineLayer>("car-route-line")?.setProperties(
                    lineColor(if (isPrayerRoute) "#059669" else "#2563EB")
                )
            }

            val destKey = activeRoute?.let { "${it.destination.latitude},${it.destination.longitude}" }.orEmpty()
            if (destKey != lastDestKey) {
                lastDestKey = destKey
                val destFc = activeRoute?.let {
                    FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(it.destination.longitude, it.destination.latitude)))
                } ?: FeatureCollection.fromFeatures(emptyArray())
                style.getSourceAs<GeoJsonSource>("car-destination-pin")?.setGeoJson(destFc)
            }

            val stopPt = activeRoute?.prayerStopPoint
            val stopKey = stopPt?.let { "${it.latitude},${it.longitude}" }.orEmpty()
            if (stopKey != lastPrayerStopKey) {
                lastPrayerStopKey = stopKey
                val stopFc = stopPt?.let {
                    FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)))
                } ?: FeatureCollection.fromFeatures(emptyArray())
                style.getSourceAs<GeoJsonSource>("car-prayer-stop-pin")?.setGeoJson(stopFc)
            }

            val spans = activeRoute?.trafficSpans.orEmpty()
            val bucket = (state.traveledFraction * 100f).toInt()
            if (spans !== lastRenderedSpans || bucket != lastTraveledStepBucket || activeGeometry.isEmpty()) {
                lastRenderedSpans = spans
                lastTraveledStepBucket = bucket
                val trafficFc = if (state.liveTrafficOverlayOn && activeGeometry.size >= 2 && spans.isNotEmpty()) {
                    GoogleLiveTrafficRepository.buildCongestionFeatureCollection(
                        geometry = activeGeometry,
                        spans = spans,
                        traveledFraction = state.traveledFraction,
                    )
                } else {
                    FeatureCollection.fromFeatures(emptyArray())
                }
                style.getSourceAs<GeoJsonSource>("car-route-traffic-src")?.setGeoJson(trafficFc)
            }

            if (pos != null) {
                val heading = if (state.active) state.bearingDegrees.toDouble() else liveFreeDriveBearing.toDouble()
                style.getLayerAs<CircleLayer>("car-position-dot")?.setProperties(
                    visibility(if (state.active) Property.NONE else Property.VISIBLE)
                )
                style.getLayerAs<SymbolLayer>("car-yellow-vehicle")?.setProperties(
                    visibility(if (state.active) Property.VISIBLE else Property.NONE)
                )

                if (state.active && !wasNavigating) {
                    wasNavigating = true
                    isPanMode = false
                    isCameraDetachedByGesture = false
                    previewRouteGeometry = null
                    navTransitionEndMs = System.currentTimeMillis() + 1_650L
                    val navZoom = userZoom.coerceAtLeast(17.4)
                    motionEngine.updateTarget(
                        lat = pos.latitude,
                        lon = pos.longitude,
                        bearingDeg = heading,
                        tiltDeg = 58.0,
                        zoom = navZoom,
                        rollDeg = state.carRollDegrees,
                        speedMps = state.currentSpeedKmh / 3.6f,
                        snapImmediately = true,
                    )
                    style.getSourceAs<GeoJsonSource>("car-position")?.setGeoJson(
                        Feature.fromGeometry(Point.fromLngLat(pos.longitude, pos.latitude))
                    )
                    applyVisiblePadding()
                    if (!isPanMode && !isCameraDetachedByGesture && previewMosques.isEmpty() && previewRouteGeometry == null) {
                        val pad = computeCameraPadding()
                        map.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(pos.latitude, pos.longitude))
                                    .zoom(navZoom)
                                    .bearing(heading)
                                    .tilt(58.0)
                                    .padding(pad[0], pad[1], pad[2], pad[3])
                                    .build()
                            ),
                            1_550,
                        )
                    }
                } else if (state.active) {
                    motionEngine.updateTarget(
                        lat = pos.latitude,
                        lon = pos.longitude,
                        bearingDeg = heading,
                        tiltDeg = 58.0,
                        zoom = userZoom.coerceAtLeast(17.4),
                        rollDeg = state.carRollDegrees,
                        speedMps = state.currentSpeedKmh / 3.6f,
                        snapImmediately = false,
                    )
                } else {
                    if (wasNavigating) {
                        wasNavigating = false
                        navTransitionEndMs = 0L
                        motionEngine.reset()
                        applyVisiblePadding()
                    }
                    style.getSourceAs<GeoJsonSource>("car-position")?.setGeoJson(
                        Feature.fromGeometry(Point.fromLngLat(pos.longitude, pos.latitude))
                    )
                    if (!isPanMode && !isCameraDetachedByGesture && previewMosques.isEmpty() && previewRouteGeometry == null) {
                        val pad = computeCameraPadding()
                        val targetZoom = if (!centeredInitialGps) {
                            centeredInitialGps = true
                            userZoom
                        } else map.cameraPosition.zoom.coerceIn(13.5, 18.5)
                        map.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(pos.latitude, pos.longitude))
                                    .zoom(targetZoom)
                                    .bearing(0.0)
                                    .tilt(0.0)
                                    .padding(pad[0], pad[1], pad[2], pad[3])
                                    .build()
                            ),
                            550,
                        )
                    }
                }
            }
        }
    }

    private fun maybeRefreshIslamicContext(pos: RoutePoint?, state: GuidanceSnapshot) {
        pos ?: return
        val nowMs = System.currentTimeMillis()
        val movedFar = lastContextResolvePt?.let { GeoMath.distanceMeters(it, pos) >= 600.0 } ?: true
        val routeChanged = state.route !== lastPrayerRouteRef
        val stalePrayer = nowMs - lastPrayerComputeMs >= 55_000L

        if (!movedFar && !routeChanged && !stalePrayer) return
        lastPrayerComputeMs = nowMs
        lastPrayerRouteRef = state.route

        contextResolveJob?.cancel()
        contextResolveJob = scope.launch {
            if (movedFar) {
                lastContextResolvePt = pos
                val loc = Location("car").apply {
                    latitude = pos.latitude
                    longitude = pos.longitude
                }
                val nearby = runCatching { mosqueRepo.findNearby(loc) }.getOrDefault(emptyList())
                if (nearby.isNotEmpty()) {
                    ambientMosques = nearby
                    renderMosquePins()
                }
            }

            val nowZdt = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)
            val activeRoute = state.route
            val computed: LivePrayerOverlayModel? = if (state.active && activeRoute != null) {
                val mode = MusafirPrayerMode.fromId(prefs.getString("musafir_prayer_mode", state.musafirModeId))
                val thresholdKm = prefs.getInt("musafir_threshold_km", 81).coerceIn(40, 300)
                val manualOverride = prefs.getBoolean("manual_musafir_override", false)
                runCatching {
                    PrayerJourneyPlanner.evaluateLiveOverlay(
                        driverPt = pos,
                        plan = activeRoute,
                        liveRemainingSeconds = state.remainingDurationSeconds,
                        selectedMode = mode,
                        manualMusafirOverride = manualOverride,
                        musafirOptInForEligibleDistance = MusafirTravelPrefs.isMusafirEnabled(carContext),
                        musafirThresholdKm = thresholdKm,
                        now = nowZdt,
                        zones = zones,
                        zoneResolver = zoneResolver,
                        prayerRepo = prayerRepo,
                        mosqueRepo = mosqueRepo,
                    )
                }.getOrNull()
            } else {
                runCatching {
                    val summary = PrayerScheduleHelper.resolveForCoordinate(carContext, pos.latitude, pos.longitude)
                    val activeW = summary?.activeWindow
                    val upName = summary?.upcomingName
                    val upTime = summary?.upcomingTime
                    if (summary != null && activeW != null) {
                        val nearestMosqueName = ambientMosques.firstOrNull()?.name ?: summary.zone.name
                        val subuhImsakNote = if (activeW.name == "Subuh") {
                            val ims = activeW.imsakTime?.let { TimeFormat12h.format(it) } ?: TimeFormat12h.formatRaw24hClock(summary.today.imsak)
                            "Imsak $ims | "
                        } else ""
                        LivePrayerOverlayModel(
                            titleLine = "${activeW.name} (${subuhImsakNote}Tamat ${activeW.endBoundaryName} ${TimeFormat12h.format(activeW.endTime)})",
                            targetDateTime = activeW.endTime,
                            mosqueLine = "Terdekat: $nearestMosqueName",
                            modeBadge = "Baki ${activeW.name} • ${summary.zone.code}",
                            nearbyMosques = emptyList(),
                        )
                    } else if (summary != null && upName != null && upTime != null) {
                        val nearestMosqueName = ambientMosques.firstOrNull()?.name ?: summary.zone.name
                        val subuhImsakPart = if (upName == "Subuh") {
                            val ims = summary.upcomingImsakTime?.let { TimeFormat12h.format(it) } ?: TimeFormat12h.formatRaw24hClock(summary.today.imsak)
                            " (Imsak $ims | Tamat Syuruk ${summary.upcomingEndTime?.let { TimeFormat12h.format(it) }.orEmpty()})"
                        } else {
                            val endB = summary.upcomingEndBoundaryName
                            val endT = summary.upcomingEndTime?.let { TimeFormat12h.format(it) }
                            if (endB != null && endT != null) " (Tamat $endB $endT)" else ""
                        }
                        LivePrayerOverlayModel(
                            titleLine = "$upName ${TimeFormat12h.format(upTime)}$subuhImsakPart",
                            targetDateTime = upTime,
                            mosqueLine = "Terdekat: $nearestMosqueName",
                            modeBadge = summary.zone.code,
                            nearbyMosques = emptyList(),
                        )
                    } else null
                }.getOrNull()
            }

            if (computed != null) {
                latestPrayerOverlay = computed
                renderMosquePins()
                hudOverlay?.render(GuidanceState.snapshot, pos, latestPrayerOverlay)
            }
        }
    }

    private fun computeCameraPadding(): DoubleArray {
        val area = visibleArea ?: return doubleArrayOf(0.0, 0.0, 0.0, 0.0)
        val w = mapView?.width?.takeIf { it > 0 } ?: surfaceWidth
        val h = mapView?.height?.takeIf { it > 0 } ?: surfaceHeight
        if (w <= 0 || h <= 0) return doubleArrayOf(0.0, 0.0, 0.0, 0.0)

        val rightPad = (w - area.right).coerceAtLeast(0).toDouble()
        val forwardBias = if (GuidanceState.snapshot.active) {
            (area.height() * 0.28).coerceAtLeast(0.0)
        } else 0.0
        val topPad = (area.top + forwardBias).coerceAtMost(h / 2.0)
        val bottomPad = (h - area.bottom).coerceAtLeast(0).toDouble()
        return doubleArrayOf(area.left.toDouble(), topPad, rightPad, bottomPad)
    }

    private fun applyVisiblePadding() {
        val map = carMap ?: return
        val pad = computeCameraPadding()
        val cur = map.cameraPosition
        runCatching {
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder(cur)
                        .padding(pad[0], pad[1], pad[2], pad[3])
                        .build()
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun resolveLiveOrFallbackLocation(): RoutePoint? {
        GuidanceState.snapshot.currentLocation?.let { return it }
        liveFreeDrivePoint?.let { return it }
        if (!hasLocationPermission()) return null

        val lm = carContext.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) best = loc
        }
        return best?.let { RoutePoint(it.latitude, it.longitude) }
    }

    private fun destroyMapSurface() {
        GuidanceState.setCarProjectionSurfaceActive(false)
        stopFrameLoop()
        mainHandler.removeCallbacks(hudSecondTicker)
        runCatching { hudOverlay?.stopSensors() }
        hudOverlay = null
        lastRenderedGeometry = null
        lastRenderedSpans = null
        lastTraveledStepBucket = -1
        lastDestKey = ""
        lastPrayerStopKey = ""
        runCatching { mapView?.onPause() }
        runCatching { mapView?.onStop() }
        runCatching { mapView?.onDestroy() }
        mapView = null
        carMap = null
        runCatching { presentation?.dismiss() }
        presentation = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
    }

    private companion object {
        const val CAR_TRAFFIC_SRC = "car-google-traffic-src"
        const val CAR_TRAFFIC_LAYER = "car-google-traffic-layer"
        const val CAR_DEST_PIN_IMAGE = "car-dest-pin-img"
        const val CAR_PRAYER_PIN_IMAGE = "car-prayer-pin-img"
    }
}