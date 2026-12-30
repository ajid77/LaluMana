package my.muslimmaps.car

import android.Manifest
import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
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
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Circle
import com.google.android.gms.maps.model.CircleOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import my.muslimmaps.R
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.navigation.SmoothCarMotionEngine
import my.muslimmaps.navigation.YellowCar3DPuck
import my.muslimmaps.navigation.createCompactBadgeBitmap
import my.muslimmaps.navigation.createDestinationPinBitmap
import my.muslimmaps.navigation.createPrayerStopPinBitmap
import my.muslimmaps.prayer.JakimPrayerTimesRepository
import my.muslimmaps.prayer.JakimZoneCatalog
import my.muslimmaps.prayer.JakimZoneResolver
import my.muslimmaps.prayer.LivePrayerOverlayModel
import my.muslimmaps.prayer.MusafirPrayerMode
import my.muslimmaps.prayer.PrayerJourneyPlanner
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.report.CommunityHazardRepository
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.ui.NightVisibilityHelper
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicBoolean

internal class CarMapRenderer(private val carContext: CarContext) : SurfaceCallback {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val fusedClient = LocationServices.getFusedLocationProviderClient(carContext.applicationContext)

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var mapView: MapView? = null
    private var carMap: GoogleMap? = null
    private var hudOverlay: CarHudOverlayView? = null

    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var visibleArea: Rect? = null
    private var lastPassiveLocation: RoutePoint? = null
    private var passiveLocationStarted = false

    private var previewPlan: RoutePlan? = null
    private var mosquePins: List<NearbyPrayerPlace> = emptyList()
    private var appliedNightMode: Boolean? = null
    private var appliedSatellite: Boolean? = null
    private var lastCarBitmapKey: Int = Int.MIN_VALUE
    private var carMarker: Marker? = null
    private var lastVisualRouteRef: RoutePlan? = null
    private var lastVisualRouteSegIdx: Int = 0

    private val overlayPolylines = mutableListOf<Polyline>()
    private val overlayMarkers = mutableListOf<Marker>()
    private val overlayCircles = mutableListOf<Circle>()
    private val badgeCache = HashMap<String, BitmapDescriptor>()
    private val motionEngine = SmoothCarMotionEngine()
    @Volatile
    private var cachedSafetyAlerts: List<my.muslimmaps.safety.MalaysiaSafetyAlertPoint> = emptyList()
    @Volatile
    private var cachedPrayerOverlay: LivePrayerOverlayModel? = null
    private var lastPrayerEvalMs: Long = 0L
    private val prayerEvalBusy = AtomicBoolean(false)
    private var lastMosqueSyncLoc: RoutePoint? = null
    private val mosqueSyncBusy = AtomicBoolean(false)
    private var lastOverlayKey: String = ""

    private val zones by lazy { JakimZoneCatalog.read(carContext.applicationContext) }
    private val zoneResolver by lazy { JakimZoneResolver(carContext.applicationContext) }
    private val prayerRepo by lazy { JakimPrayerTimesRepository(carContext.applicationContext) }
    private val mosqueRepo by lazy { NearbyPrayerPlacesRepository(carContext.applicationContext) }

    var isPanMode: Boolean = false
    var isCameraDetachedByGesture: Boolean = false

    private val hudSecondTicker = object : Runnable {
        override fun run() {
            hudOverlay?.let { overlay ->
                val snap = GuidanceState.snapshot
                refreshPrayerOverlayIfNeeded(snap)
                overlay.render(
                    snapshot = snap,
                    locationPoint = resolveLiveOrFallbackLocation(),
                    prayerModel = if (snap.active) cachedPrayerOverlay else null,
                )
            }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    private val passiveCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val fix = result.lastLocation ?: return
            val pt = RoutePoint(fix.latitude, fix.longitude)
            lastPassiveLocation = pt
            refreshAutoMosquesIfNeeded(pt)
            if (!GuidanceState.snapshot.active && !isPanMode && !isCameraDetachedByGesture) {
                moveCameraTo(pt, zoom = 15.0f, tilt = 0f, bearing = 0f)
            }
        }
    }

    fun attach() {
        runCatching {
            MapsInitializer.initialize(carContext.applicationContext, MapsInitializer.Renderer.LATEST) {}
        }
        scope.launch(Dispatchers.IO) {
            cachedSafetyAlerts = runCatching {
                MalaysiaSafetyAlertRepository.loadAllActiveAlerts(carContext.applicationContext)
            }.getOrDefault(emptyList())
            resolveLiveOrFallbackLocation()?.let { refreshAutoMosquesIfNeeded(it) }
            mainHandler.post {
                lastOverlayKey = ""
                redrawOverlays(GuidanceState.snapshot)
            }
        }
        runCatching {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        }
    }

    fun detachAndDestroy() {
        mainHandler.removeCallbacks(hudSecondTicker)
        if (passiveLocationStarted) {
            runCatching { fusedClient.removeLocationUpdates(passiveCallback) }
            passiveLocationStarted = false
        }
        destroyMapSurface()
        scope.cancel()
    }

    @SuppressLint("MissingPermission")
    fun startPassiveLocationIfPermitted() {
        if (passiveLocationStarted) return
        val hasFine = ContextCompat.checkSelfPermission(
            carContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) return
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .build()
        runCatching {
            fusedClient.requestLocationUpdates(req, passiveCallback, Looper.getMainLooper())
            passiveLocationStarted = true
        }
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        mainHandler.post {
            val out = surfaceContainer.surface ?: return@post
            surfaceWidth = surfaceContainer.width.coerceAtLeast(1)
            surfaceHeight = surfaceContainer.height.coerceAtLeast(1)
            val dpi = surfaceContainer.dpi.coerceAtLeast(160)

            destroyMapSurface()

            val dm = carContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return@post
            val display = runCatching {
                dm.createVirtualDisplay(
                    "LaluManaCarMap",
                    surfaceWidth,
                    surfaceHeight,
                    dpi,
                    out,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
                )
            }.getOrNull() ?: return@post
            virtualDisplay = display

            val dispObj = display.display ?: run {
                runCatching { display.release() }
                virtualDisplay = null
                return@post
            }

            val themedContext = ContextThemeWrapper(
                carContext.createDisplayContext(dispObj),
                android.R.style.Theme_Material_Light_NoActionBar,
            )
            val screen = Presentation(themedContext, dispObj)
            presentation = screen

            val densityScale = (dpi / 160f).coerceIn(0.85f, 2.5f)
            val rootContainer = FrameLayout(screen.context)
            val view = MapView(screen.context)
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

            val shownResult = runCatching {
                MapsInitializer.initialize(carContext.applicationContext, MapsInitializer.Renderer.LATEST) {}
                screen.setContentView(rootContainer)
                screen.show()
                view.onCreate(null)
                view.onStart()
                view.onResume()
                true
            }

            if (shownResult.isFailure) {
                my.muslimmaps.diagnostics.DiagnosticLogRecorder.recordError(
                    context = carContext.applicationContext,
                    tag = "CAR_HUR",
                    message = "Gagal memulakan permukaan peta Android Auto (${surfaceWidth}x${surfaceHeight} @ ${dpi}dpi)",
                    throwable = shownResult.exceptionOrNull(),
                )
                destroyMapSurface()
                return@post
            }
            my.muslimmaps.diagnostics.DiagnosticLogRecorder.recordEvent(
                context = carContext.applicationContext,
                tag = "CAR_HUR",
                message = "Permukaan Android Auto sedia (${surfaceWidth}x${surfaceHeight} @ ${dpi}dpi)",
            )

            overlay.updateSafeArea(visibleArea, surfaceWidth, surfaceHeight)
            overlay.startSensors()
            mainHandler.removeCallbacks(hudSecondTicker)
            mainHandler.post(hudSecondTicker)

            GuidanceState.setCarProjectionSurfaceActive(true)
            view.getMapAsync { map ->
                carMap = map
                runCatching {
                    map.isBuildingsEnabled = true
                    map.isIndoorEnabled = true
                    map.uiSettings.apply {
                        isCompassEnabled = true
                        isMyLocationButtonEnabled = false
                        isMapToolbarEnabled = false
                    }
                    val hasFine = ContextCompat.checkSelfPermission(
                        carContext,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasFine) {
                        map.isMyLocationEnabled = !GuidanceState.snapshot.active
                    }
                }
                applyThemeAndTraffic(GuidanceState.snapshot)
                redrawOverlays(GuidanceState.snapshot)
                recenterOnDriver()
            }
        }
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea = visibleArea
        mainHandler.post {
            hudOverlay?.updateSafeArea(visibleArea, surfaceWidth, surfaceHeight)
            val map = carMap ?: return@post
            if (surfaceWidth <= 0 || surfaceHeight <= 0) return@post
            runCatching {
                map.setPadding(
                    visibleArea.left.coerceAtLeast(0),
                    visibleArea.top.coerceAtLeast(0),
                    (surfaceWidth - visibleArea.right).coerceAtLeast(0),
                    (surfaceHeight - visibleArea.bottom).coerceAtLeast(0),
                )
            }
        }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        mainHandler.post { destroyMapSurface() }
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        isCameraDetachedByGesture = true
        runCatching { carMap?.moveCamera(CameraUpdateFactory.scrollBy(distanceX, distanceY)) }
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        isCameraDetachedByGesture = true
        val delta = if (scaleFactor > 1f) 0.5f else -0.5f
        runCatching { carMap?.moveCamera(CameraUpdateFactory.zoomBy(delta)) }
    }

    fun renderSnapshot(snapshot: GuidanceSnapshot) {
        mainHandler.post {
            refreshPrayerOverlayIfNeeded(snapshot)
            val loc = resolveLiveOrFallbackLocation()
            if (loc != null && mosquePins.isEmpty()) refreshAutoMosquesIfNeeded(loc)
            hudOverlay?.render(snapshot, loc, if (snapshot.active) cachedPrayerOverlay else null)
            val map = carMap ?: return@post
            applyThemeAndTraffic(snapshot)
            val hasFine = ContextCompat.checkSelfPermission(
                carContext,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasFine) {
                runCatching { map.isMyLocationEnabled = !snapshot.active }
            }
            redrawOverlays(snapshot)
            updateCarMarkerAndCamera(snapshot)
        }
    }

    private fun refreshPrayerOverlayIfNeeded(snapshot: GuidanceSnapshot) {
        val plan = snapshot.route
        if (!snapshot.active || plan == null) {
            cachedPrayerOverlay = null
            return
        }
        val driverPt = snapshot.currentLocation ?: resolveLiveOrFallbackLocation() ?: return
        val nowMs = System.currentTimeMillis()
        if (cachedPrayerOverlay != null && nowMs - lastPrayerEvalMs < 35_000L) return
        if (!prayerEvalBusy.compareAndSet(false, true)) return
        lastPrayerEvalMs = nowMs
        scope.launch(Dispatchers.IO) {
            try {
                val prefs = carContext.applicationContext.getSharedPreferences("user_settings", Context.MODE_PRIVATE)
                val modeId = prefs.getString("musafir_prayer_mode", MusafirPrayerMode.MUKIM_TAMAM.id)
                val selectedMode = MusafirPrayerMode.fromId(modeId)
                val manualOverride = prefs.getBoolean("manual_musafir_override", false)
                val optIn = prefs.getBoolean("musafir_opt_in_enabled", true)
                val thresholdKm = prefs.getInt("musafir_distance_km", 82)
                cachedPrayerOverlay = runCatching {
                    PrayerJourneyPlanner.evaluateLiveOverlay(
                        driverPt = driverPt,
                        plan = plan,
                        liveRemainingSeconds = snapshot.remainingDurationSeconds,
                        selectedMode = selectedMode,
                        manualMusafirOverride = manualOverride,
                        musafirOptInForEligibleDistance = optIn,
                        musafirThresholdKm = thresholdKm,
                        now = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE),
                        zones = zones,
                        zoneResolver = zoneResolver,
                        prayerRepo = prayerRepo,
                        mosqueRepo = mosqueRepo,
                    )
                }.getOrNull()
            } finally {
                prayerEvalBusy.set(false)
            }
        }
    }

    private fun refreshAutoMosquesIfNeeded(pt: RoutePoint) {
        val prev = lastMosqueSyncLoc
        val movedFar = prev == null || my.muslimmaps.navigation.GeoMath.distanceMeters(prev, pt) >= 1_500.0
        if (mosquePins.isNotEmpty() && !movedFar) return
        if (!mosqueSyncBusy.compareAndSet(false, true)) return
        lastMosqueSyncLoc = pt
        scope.launch(Dispatchers.IO) {
            try {
                val androidLoc = Location("car").apply {
                    latitude = pt.latitude
                    longitude = pt.longitude
                }
                val nearest = runCatching { mosqueRepo.findNearby(androidLoc, radiusMeters = 10_000) }
                    .getOrDefault(emptyList())
                    .take(18)
                if (nearest.isNotEmpty()) {
                    mainHandler.post {
                        mosquePins = nearest
                        lastOverlayKey = ""
                        redrawOverlays(GuidanceState.snapshot)
                    }
                }
            } finally {
                mosqueSyncBusy.set(false)
            }
        }
    }

    fun adjustZoom(delta: Double) {
        isCameraDetachedByGesture = true
        runCatching { carMap?.animateCamera(CameraUpdateFactory.zoomBy(delta.toFloat())) }
    }

    fun recenterOnDriver() {
        isCameraDetachedByGesture = false
        val state = GuidanceState.snapshot
        val pos = (if (state.active) state.currentLocation else null) ?: resolveLiveOrFallbackLocation() ?: return
        if (state.active) {
            moveCameraTo(pos, zoom = 17.2f, tilt = 64f, bearing = state.bearingDegrees)
        } else {
            moveCameraTo(pos, zoom = 15.0f, tilt = 0f, bearing = 0f)
        }
    }

    @SuppressLint("MissingPermission")
    fun resolveLiveOrFallbackLocation(): RoutePoint? {
        GuidanceState.snapshot.currentLocation?.let { return it }
        lastPassiveLocation?.let { return it }
        val hasFine = ContextCompat.checkSelfPermission(
            carContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine) {
            val lm = carContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val gps: Location? = runCatching { lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
                ?: runCatching { lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
            if (gps != null) {
                return RoutePoint(gps.latitude, gps.longitude)
            }
        }
        return RoutePoint(3.1390, 101.6869)
    }

    fun showRoutePreviewOnMap(plan: RoutePlan, origin: RoutePoint?) {
        previewPlan = plan
        mainHandler.post {
            redrawOverlays(GuidanceState.snapshot)
            val map = carMap ?: return@post
            val pts = plan.geometry
            if (pts.size >= 2) {
                runCatching {
                    val b = LatLngBounds.Builder()
                    origin?.let { b.include(LatLng(it.latitude, it.longitude)) }
                    pts.forEach { b.include(LatLng(it.latitude, it.longitude)) }
                    map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 96))
                }
            }
        }
    }

    fun clearRoutePreview() {
        previewPlan = null
        mainHandler.post { redrawOverlays(GuidanceState.snapshot) }
    }

    fun showMosquePins(places: List<NearbyPrayerPlace>, origin: RoutePoint?) {
        mosquePins = places
        mainHandler.post {
            redrawOverlays(GuidanceState.snapshot)
            val map = carMap ?: return@post
            if (places.isNotEmpty()) {
                runCatching {
                    val b = LatLngBounds.Builder()
                    origin?.let { b.include(LatLng(it.latitude, it.longitude)) }
                    places.forEach { b.include(LatLng(it.latitude, it.longitude)) }
                    map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 96))
                }
            }
        }
    }

    fun clearMosquePins() {
        mosquePins = emptyList()
        mainHandler.post { redrawOverlays(GuidanceState.snapshot) }
    }

    fun refreshHazardPins() {
        lastOverlayKey = ""
        mainHandler.post { redrawOverlays(GuidanceState.snapshot) }
    }

    private fun applyThemeAndTraffic(snapshot: GuidanceSnapshot) {
        val map = carMap ?: return
        val showStreetTraffic = snapshot.liveTrafficOverlayOn && !snapshot.active && previewPlan == null && snapshot.route == null
        runCatching { map.isTrafficEnabled = showStreetTraffic }
        val isSat = snapshot.mapTheme.isSatellite
        val nightNow = if (isSat) {
            false
        } else if (snapshot.mapTheme.id == "AUTO_DAY_NIGHT") {
            NightVisibilityHelper.resolveIsNightForLocation(
                carContext,
                resolveLiveOrFallbackLocation(),
                snapshot.uiDarkMode,
            )
        } else {
            snapshot.mapTheme.isDark
        }

        if (appliedSatellite != isSat) {
            appliedSatellite = isSat
            runCatching {
                map.mapType = if (isSat) GoogleMap.MAP_TYPE_HYBRID else GoogleMap.MAP_TYPE_NORMAL
            }
        }
        if (appliedNightMode != nightNow) {
            appliedNightMode = nightNow
            runCatching {
                map.setMapStyle(
                    MapStyleOptions.loadRawResourceStyle(
                        carContext,
                        if (nightNow) R.raw.map_style_night else R.raw.map_style_day,
                    ),
                )
            }
        }
    }

    private fun redrawOverlays(snapshot: GuidanceSnapshot) {
        val map = carMap ?: return
        runCatching {
            val activePlan = snapshot.route ?: previewPlan
            val zoom = map.cameraPosition.zoom
            val zoomBucket = when {
                zoom >= 11.5f -> 2
                zoom >= 10.5f -> 1
                else -> 0
            }
            val activeReports = CommunityHazardRepository.readActiveReports(carContext)
            val safetyAlerts = cachedSafetyAlerts
            val overlayKey = "${activePlan?.destinationName}_${activePlan?.geometry?.size}_${mosquePins.size}_${activeReports.size}_${safetyAlerts.size}_$zoomBucket"
            if (overlayKey == lastOverlayKey) return@runCatching
            lastOverlayKey = overlayKey

            overlayPolylines.forEach { it.remove() }
            overlayPolylines.clear()
            overlayMarkers.forEach { it.remove() }
            overlayMarkers.clear()
            overlayCircles.forEach { it.remove() }
            overlayCircles.clear()

            activePlan?.let { plan ->
                if (plan.geometry.size >= 2) {
                    val pts = plan.geometry.map { LatLng(it.latitude, it.longitude) }
                    overlayPolylines += map.addPolyline(
                        PolylineOptions()
                            .addAll(pts)
                            .color(Color.parseColor("#0F2F7A"))
                            .width(24f)
                            .zIndex(1.5f),
                    )
                    overlayPolylines += map.addPolyline(
                        PolylineOptions()
                            .addAll(pts)
                            .color(Color.parseColor("#2563EB"))
                            .width(16f)
                            .zIndex(2f),
                    )
                    plan.trafficSpans.forEach { span ->
                        if (span.level >= 2) {
                            val sIdx = (span.startFraction * (pts.size - 1)).toInt().coerceIn(0, pts.lastIndex)
                            val eIdx = (span.endFraction * (pts.size - 1)).toInt().coerceIn(sIdx, pts.lastIndex)
                            if (eIdx > sIdx) {
                                val segColor = if (span.level >= 3) Color.parseColor("#EF4444") else Color.parseColor("#F59E0B")
                                overlayPolylines += map.addPolyline(
                                    PolylineOptions()
                                        .addAll(pts.subList(sIdx, eIdx + 1))
                                        .color(segColor)
                                        .width(16f)
                                        .zIndex(3f),
                                )
                            }
                        }
                    }
                }
                plan.geometry.lastOrNull()?.let { dest ->
                    val destIcon = badgeCache.getOrPut("dest") {
                        BitmapDescriptorFactory.fromBitmap(createDestinationPinBitmap())
                    }
                    overlayMarkers += map.addMarker(
                        MarkerOptions()
                            .position(LatLng(dest.latitude, dest.longitude))
                            .title(plan.destinationName.ifBlank { "Destinasi" })
                            .icon(destIcon)
                            .anchor(0.5f, 1.0f)
                            .zIndex(8f),
                    )!!
                }
            }

            // Mosque pins
            val mosqueIcon = badgeCache.getOrPut("mosque") {
                BitmapDescriptorFactory.fromBitmap(createPrayerStopPinBitmap())
            }
            mosquePins.forEach { m ->
                overlayMarkers += map.addMarker(
                    MarkerOptions()
                        .position(LatLng(m.latitude, m.longitude))
                        .title(m.name)
                        .icon(mosqueIcon)
                        .anchor(0.5f, 0.5f)
                        .zIndex(6f),
                )!!
            }

            // Safety / AWAS / Traffic Cameras
            val routePts = activePlan?.geometry.orEmpty()
            safetyAlerts.forEach { alert ->
                val onRoute = routePts.isNotEmpty() && routePts.any { pt ->
                    my.muslimmaps.navigation.GeoMath.distanceMeters(pt, RoutePoint(alert.latitude, alert.longitude)) <= 600.0
                }
                if (!onRoute && zoom < 10.5f) return@forEach

                val pos = LatLng(alert.latitude, alert.longitude)
                if (alert.category == my.muslimmaps.safety.SafetyAlertCategory.AWAS_AES && zoom >= 11.5f) {
                    overlayCircles += map.addCircle(
                        CircleOptions()
                            .center(pos)
                            .radius(500.0)
                            .fillColor(Color.argb(38, 229, 57, 53))
                            .strokeColor(Color.argb(135, 229, 57, 53))
                            .strokeWidth(2f),
                    )
                }
                val iconKey = "safety_${alert.category.id}_${alert.speedLimitKmh ?: "none"}"
                val icon = badgeCache.getOrPut(iconKey) {
                    BitmapDescriptorFactory.fromBitmap(
                        my.muslimmaps.navigation.SafetyMarkerIcons.safetyAlertBitmap(alert.category, alert.speedLimitKmh),
                    )
                }
                overlayMarkers += map.addMarker(
                    MarkerOptions()
                        .position(pos)
                        .title(alert.title)
                        .icon(icon)
                        .anchor(0.5f, 0.5f)
                        .zIndex(7f),
                )!!
            }

            // Highlighted Community hazards
            CommunityHazardRepository.readActiveReports(carContext).forEach { rep ->
                val hazardKey = "hazard_${rep.effectiveBadgeColorHex}_${rep.hazardType.titleMs.take(14)}"
                val hazardIcon = badgeCache.getOrPut(hazardKey) {
                    BitmapDescriptorFactory.fromBitmap(
                        my.muslimmaps.navigation.SafetyMarkerIcons.hazardPinBitmap(
                            rep.hazardType.titleMs,
                            rep.effectiveBadgeColorHex,
                        ),
                    )
                }
                overlayMarkers += map.addMarker(
                    MarkerOptions()
                        .position(LatLng(rep.latitude, rep.longitude))
                        .title(rep.hazardType.titleMs)
                        .icon(hazardIcon)
                        .anchor(0.5f, 0.5f)
                        .zIndex(8f),
                )!!
            }
        }
    }

    private val carMotionTicker = object : Runnable {
        override fun run() {
            val map = carMap
            val snap = GuidanceState.snapshot
            if (map != null && snap.active) {
                if (motionEngine.step(System.nanoTime(), allowDeadReckoning = !snap.gpsSignalLost)) {
                    var lat = motionEngine.displayLat
                    var lon = motionEngine.displayLon
                    var brg = motionEngine.displayBearing
                    val activeRoute = snap.route
                    if (activeRoute !== lastVisualRouteRef) {
                        lastVisualRouteRef = activeRoute
                        lastVisualRouteSegIdx = 0
                    }
                    val routeGeo = activeRoute?.geometry
                    if (!routeGeo.isNullOrEmpty()) {
                        val polySnap = GeoMath.lockToRoutePolyline(
                            here = RoutePoint(lat, lon),
                            headingDeg = brg,
                            geometry = routeGeo,
                            hintIndex = lastVisualRouteSegIdx,
                            maxLockMeters = 100.0,
                        )
                        if (polySnap != null) {
                            lat = polySnap.snappedPoint.latitude
                            lon = polySnap.snappedPoint.longitude
                            lastVisualRouteSegIdx = polySnap.segmentIndex
                            brg = GeoMath.lerpAngleDegrees(
                                brg,
                                polySnap.segmentBearingDegrees.toDouble(),
                                0.72,
                            )
                        }
                    }

                    val followCam = !isPanMode && !isCameraDetachedByGesture
                    val camBearing = if (followCam) brg.toFloat() else map.cameraPosition.bearing
                    val camTilt = if (followCam) {
                        motionEngine.displayTilt.toFloat().coerceIn(45f, 67f)
                    } else {
                        map.cameraPosition.tilt.coerceIn(0f, 67f)
                    }
                    val relHeading = GeoMath.shortestSignedAngleDelta(camBearing.toDouble(), brg).toFloat()
                    val desiredKey = YellowCar3DPuck.quantizeAngleKey(
                        sizePx = 148,
                        relativeHeadingDeg = relHeading,
                        tiltDeg = camTilt,
                        rollDeg = snap.carRollDegrees,
                        braking = snap.isBraking,
                    )
                    if (carMarker != null && lastCarBitmapKey != desiredKey) {
                        val (renderedKey, bmp) = YellowCar3DPuck.getOrRenderCachedBitmap(
                            sizePx = 148,
                            relativeHeadingDeg = relHeading,
                            tiltDeg = camTilt,
                            rollDeg = snap.carRollDegrees,
                            braking = snap.isBraking,
                        )
                        lastCarBitmapKey = renderedKey
                        carMarker?.setIcon(BitmapDescriptorFactory.fromBitmap(bmp))
                    }
                    carMarker?.position = LatLng(lat, lon)

                    if (followCam) {
                        val rad = Math.toRadians(brg)
                        val cosLat = kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.2)
                        val aheadLat = lat + (55.0 * kotlin.math.cos(rad)) / 111_320.0
                        val aheadLon = lon + (55.0 * kotlin.math.sin(rad)) / (111_320.0 * cosLat)
                        runCatching {
                            val cam = CameraPosition.Builder()
                                .target(LatLng(aheadLat, aheadLon))
                                .zoom(motionEngine.displayZoom.toFloat().coerceIn(15.0f, 19.0f))
                                .tilt(camTilt)
                                .bearing(brg.toFloat())
                                .build()
                            map.moveCamera(CameraUpdateFactory.newCameraPosition(cam))
                        }
                    }
                }
                mainHandler.postDelayed(this, 33L)
            }
        }
    }

    private fun updateCarMarkerAndCamera(snapshot: GuidanceSnapshot) {
        val map = carMap ?: return
        val pos = snapshot.currentLocation
        if (snapshot.active && pos != null) {
            val activeRoute = snapshot.route
            if (activeRoute !== lastVisualRouteRef) {
                lastVisualRouteRef = activeRoute
                lastVisualRouteSegIdx = 0
            }
            var snappedLat = pos.latitude
            var snappedLon = pos.longitude
            var snappedBrg = snapshot.bearingDegrees.toDouble()
            val routeGeo = activeRoute?.geometry
            if (!routeGeo.isNullOrEmpty()) {
                val polySnap = GeoMath.lockToRoutePolyline(
                    here = pos,
                    headingDeg = snappedBrg,
                    geometry = routeGeo,
                    hintIndex = lastVisualRouteSegIdx,
                    maxLockMeters = 100.0,
                )
                if (polySnap != null) {
                    snappedLat = polySnap.snappedPoint.latitude
                    snappedLon = polySnap.snappedPoint.longitude
                    lastVisualRouteSegIdx = polySnap.segmentIndex
                    snappedBrg = GeoMath.lerpAngleDegrees(
                        snappedBrg,
                        polySnap.segmentBearingDegrees.toDouble(),
                        0.72,
                    )
                }
            }

            val followCam = !isPanMode && !isCameraDetachedByGesture
            val camBearing = if (followCam) snappedBrg.toFloat() else map.cameraPosition.bearing
            val camTilt = if (followCam) 64f else map.cameraPosition.tilt.coerceIn(0f, 67f)
            val relHeading = GeoMath.shortestSignedAngleDelta(camBearing.toDouble(), snappedBrg).toFloat()
            val desiredKey = YellowCar3DPuck.quantizeAngleKey(
                sizePx = 148,
                relativeHeadingDeg = relHeading,
                tiltDeg = camTilt,
                rollDeg = snapshot.carRollDegrees,
                braking = snapshot.isBraking,
            )
            if (carMarker == null || lastCarBitmapKey != desiredKey) {
                val (renderedKey, bmp) = YellowCar3DPuck.getOrRenderCachedBitmap(
                    sizePx = 148,
                    relativeHeadingDeg = relHeading,
                    tiltDeg = camTilt,
                    rollDeg = snapshot.carRollDegrees,
                    braking = snapshot.isBraking,
                )
                lastCarBitmapKey = renderedKey
                val desc = BitmapDescriptorFactory.fromBitmap(bmp)
                if (carMarker == null) {
                    carMarker = map.addMarker(
                        MarkerOptions()
                            .position(LatLng(snappedLat, snappedLon))
                            .icon(desc)
                            .anchor(0.5f, 0.56f)
                            .flat(false)
                            .rotation(0f)
                            .zIndex(12f),
                    )
                } else {
                    carMarker?.setIcon(desc)
                }
            }
            motionEngine.updateTarget(
                lat = snappedLat,
                lon = snappedLon,
                bearingDeg = snappedBrg,
                tiltDeg = 64.0,
                zoom = 17.2,
                rollDeg = snapshot.carRollDegrees,
                speedMps = snapshot.currentSpeedKmh / 3.6f,
            )
            mainHandler.removeCallbacks(carMotionTicker)
            mainHandler.post(carMotionTicker)
        } else {
            mainHandler.removeCallbacks(carMotionTicker)
            motionEngine.reset()
            lastVisualRouteRef = null
            lastVisualRouteSegIdx = 0
            carMarker?.remove()
            carMarker = null
        }
    }

    private fun moveCameraTo(pt: RoutePoint, zoom: Float, tilt: Float, bearing: Float) {
        val map = carMap ?: return
        runCatching {
            val cam = CameraPosition.Builder()
                .target(LatLng(pt.latitude, pt.longitude))
                .zoom(zoom)
                .tilt(tilt)
                .bearing(bearing)
                .build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(cam), 500, null)
        }
    }

    private fun destroyMapSurface() {
        mainHandler.removeCallbacks(carMotionTicker)
        motionEngine.reset()
        GuidanceState.setCarProjectionSurfaceActive(false)
        lastOverlayKey = ""
        carMap = null
        carMarker = null
        overlayPolylines.clear()
        overlayMarkers.clear()
        overlayCircles.clear()
        hudOverlay?.stopSensors()
        hudOverlay = null
        mapView?.let { v ->
            runCatching {
                v.onPause()
                v.onStop()
                v.onDestroy()
            }
        }
        mapView = null
        runCatching { presentation?.dismiss() }
        presentation = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
    }
}