package my.muslimmaps.navigation

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Circle
import com.google.android.gms.maps.model.CircleOptions
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import kotlinx.coroutines.delay
import my.muslimmaps.R
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.ui.NightVisibilityHelper

data class MapTrafficPin(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val colorHex: String = "#D84315",
    val label: String = "",
)

@SuppressLint("MissingPermission")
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
    onMapReady: (GoogleMap) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(context) {
        runCatching { MapsInitializer.initialize(context.applicationContext, MapsInitializer.Renderer.LATEST) {} }
        MapView(context).apply { onCreate(null) }
    }

    val latestLongPress by rememberUpdatedState(onLongPress)
    val latestMapReady by rememberUpdatedState(onMapReady)
    val latestNavActive by rememberUpdatedState(navigationActive)
    val latestLiveTraffic by rememberUpdatedState(liveTrafficEnabled)
    val latestSelectRoute by rememberUpdatedState(onSelectRouteOnMap)
    val latestManualPinMode by rememberUpdatedState(manualPinDropMode)
    val latestTapPinCb by rememberUpdatedState(onMapTapForPin)
    val latestTrafficPinClick by rememberUpdatedState(onTrafficPinClick)
    val latestDetachedCb by rememberUpdatedState(onCameraDetachedChange)
    val latestGpsLost by rememberUpdatedState(gpsSignalLost)
    val latestCarRoll by rememberUpdatedState(carRollDegrees)
    val latestCarBraking by rememberUpdatedState(carBraking)

    var map by remember { mutableStateOf<GoogleMap?>(null) }
    var userCameraDetached by remember { mutableStateOf(false) }
    var userCustomZoom by remember { mutableFloatStateOf(17.2f) }
    var centeredInitialGps by remember { mutableStateOf(false) }
    var wasNavigating by remember { mutableStateOf(false) }
    var lastAppliedNight by remember { mutableStateOf<Boolean?>(null) }
    var lastAppliedSatellite by remember { mutableStateOf<Boolean?>(null) }
    var currentZoom by remember { mutableFloatStateOf(15.0f) }

    val motionEngine = remember { SmoothCarMotionEngine() }
    val overlayPolylines = remember { mutableListOf<Polyline>() }
    val overlayMarkers = remember { mutableListOf<Marker>() }
    val overlayCircles = remember { mutableListOf<Circle>() }
    var carMarker by remember { mutableStateOf<Marker?>(null) }
    var lastCarBitmapKey by remember { mutableIntStateOf(Int.MIN_VALUE) }
    var lastVisualRouteRef by remember { mutableStateOf<RoutePlan?>(null) }
    var lastVisualRouteSegIdx by remember { mutableIntStateOf(0) }
    val badgeCache = remember { HashMap<String, BitmapDescriptor>() }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> runCatching { mapView.onStart() }
                Lifecycle.Event.ON_RESUME -> runCatching { mapView.onResume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { mapView.onPause() }
                Lifecycle.Event.ON_STOP -> runCatching { mapView.onStop() }
                Lifecycle.Event.ON_DESTROY -> runCatching { mapView.onDestroy() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mapView.onDestroy() }
        }
    }

    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger > 0) {
            userCameraDetached = false
            latestDetachedCb?.invoke(false)
            val ready = map ?: return@LaunchedEffect
            val targetPt = navigationLocation
                ?: currentLocation?.let { RoutePoint(it.latitude, it.longitude) }
                ?: return@LaunchedEffect
            val cam = CameraPosition.Builder()
                .target(LatLng(targetPt.latitude, targetPt.longitude))
                .zoom(if (navigationActive) userCustomZoom.coerceIn(14.8f, 19.2f) else 15.6f)
                .tilt(if (navigationActive) 64f else 0f)
                .bearing(if (navigationActive) navigationBearing else 0f)
                .build()
            ready.animateCamera(CameraUpdateFactory.newCameraPosition(cam), 500, null)
        }
    }

    LaunchedEffect(map, mapTheme, currentLocation, navigationLocation) {
        val ready = map ?: return@LaunchedEffect
        val refPoint = navigationLocation ?: currentLocation?.let { RoutePoint(it.latitude, it.longitude) }
        val isSat = mapTheme.isSatellite
        val isNight = if (isSat) {
            false
        } else if (mapTheme == MapVisualTheme.AUTO_DAY_NIGHT) {
            NightVisibilityHelper.resolveIsNightForLocation(context, refPoint)
        } else {
            mapTheme.isDark
        }

        if (lastAppliedSatellite != isSat) {
            ready.mapType = if (isSat) GoogleMap.MAP_TYPE_HYBRID else GoogleMap.MAP_TYPE_NORMAL
            lastAppliedSatellite = isSat
        }
        if (lastAppliedNight != isNight) {
            ready.setMapStyle(
                MapStyleOptions.loadRawResourceStyle(
                    context,
                    if (isNight) R.raw.map_style_night else R.raw.map_style_day,
                ),
            )
            lastAppliedNight = isNight
        }
    }

    LaunchedEffect(map, liveTrafficEnabled, navigationActive, routeAlternatives) {
        val showStreetTraffic = liveTrafficEnabled && !navigationActive && routeAlternatives.isEmpty()
        map?.isTrafficEnabled = showStreetTraffic
    }

    LaunchedEffect(map, navigationActive) {
        val ready = map ?: return@LaunchedEffect
        val bottomPad = if (navigationActive) with(density) { 175.dp.toPx().toInt() } else 0
        ready.setPadding(0, 0, 0, bottomPad)
    }

    LaunchedEffect(
        map,
        routeAlternatives,
        selectedRouteIndex,
        navigationActive,
        traveledFraction,
        unplottedRoads,
        trafficPins,
        mosquePins,
        privatePins,
        selectedDestinationPin,
        currentZoom,
    ) {
        val ready = map ?: return@LaunchedEffect

        overlayPolylines.forEach { it.remove() }
        overlayPolylines.clear()
        overlayMarkers.forEach { it.remove() }
        overlayMarkers.clear()
        overlayCircles.forEach { it.remove() }
        overlayCircles.clear()

        // 1. Unplotted / community roads
        unplottedRoads.forEach { road ->
            if (road.points.size >= 2) {
                val color = when (road.accessStatus) {
                    CommunityRoadAccessStatus.PRIVATE -> Color.parseColor("#7C3AED")
                    CommunityRoadAccessStatus.ACCESS_REQUIRED -> Color.parseColor("#D97706")
                    CommunityRoadAccessStatus.NO_ACCESS -> Color.parseColor("#DC2626")
                    CommunityRoadAccessStatus.UNKNOWN -> Color.parseColor("#0284C7")
                }
                overlayPolylines += ready.addPolyline(
                    PolylineOptions()
                        .addAll(road.points.map { LatLng(it.latitude, it.longitude) })
                        .color(color)
                        .width(8f)
                        .pattern(listOf(Dash(18f), Gap(10f)))
                        .zIndex(1f),
                )
            }
        }

        // 2. Route alternatives + selected route (clean blue casing + level >= 2 traffic spans only)
        routeAlternatives.forEachIndexed { idx, plan ->
            if (plan.geometry.size >= 2) {
                val isSelected = idx == selectedRouteIndex
                val pts = plan.geometry.map { LatLng(it.latitude, it.longitude) }
                if (isSelected) {
                    overlayPolylines += ready.addPolyline(
                        PolylineOptions()
                            .addAll(pts)
                            .color(Color.parseColor("#0F2F7A"))
                            .width(22f)
                            .zIndex(2f),
                    )
                }
                val poly = ready.addPolyline(
                    PolylineOptions()
                        .addAll(pts)
                        .color(if (isSelected) Color.parseColor("#2563EB") else Color.parseColor("#94A3B8"))
                        .width(if (isSelected) 15f else 10f)
                        .clickable(true)
                        .zIndex(if (isSelected) 3f else 1.5f),
                )
                poly.tag = "route:$idx"
                overlayPolylines += poly

                if (isSelected && plan.trafficSpans.isNotEmpty()) {
                    plan.trafficSpans.forEach { span ->
                        if (span.level >= 2) {
                            val startIdx = (span.startFraction * (pts.size - 1)).toInt().coerceIn(0, pts.lastIndex)
                            val endIdx = (span.endFraction * (pts.size - 1)).toInt().coerceIn(startIdx, pts.lastIndex)
                            if (endIdx > startIdx) {
                                val segColor = if (span.level >= 3) Color.parseColor("#EF4444") else Color.parseColor("#F59E0B")
                                overlayPolylines += ready.addPolyline(
                                    PolylineOptions()
                                        .addAll(pts.subList(startIdx, endIdx + 1))
                                        .color(segColor)
                                        .width(15f)
                                        .zIndex(4f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Selected destination pin
        selectedDestinationPin?.let { dest ->
            val icon = badgeCache.getOrPut("dest_pin") {
                BitmapDescriptorFactory.fromBitmap(createDestinationPinBitmap())
            }
            overlayMarkers += ready.addMarker(
                MarkerOptions()
                    .position(LatLng(dest.latitude, dest.longitude))
                    .title(dest.name)
                    .icon(icon)
                    .anchor(0.5f, 1.0f)
                    .zIndex(8f),
            )!!
        }

        // 4. Mosque / Surau POI pins
        val mosqueIcon = badgeCache.getOrPut("mosque_pin") {
            BitmapDescriptorFactory.fromBitmap(createPrayerStopPinBitmap())
        }
        mosquePins.forEach { mosque ->
            overlayMarkers += ready.addMarker(
                MarkerOptions()
                    .position(LatLng(mosque.latitude, mosque.longitude))
                    .title(mosque.name)
                    .icon(mosqueIcon)
                    .anchor(0.5f, 0.5f)
                    .zIndex(6f),
            )!!
        }

        // 5. Private personal pins
        val privateIcon = badgeCache.getOrPut("private_pin") {
            BitmapDescriptorFactory.fromBitmap(createCompactBadgeBitmap("★", "#7C3AED"))
        }
        privatePins.forEach { pin ->
            overlayMarkers += ready.addMarker(
                MarkerOptions()
                    .position(LatLng(pin.latitude, pin.longitude))
                    .title(pin.label)
                    .icon(privateIcon)
                    .anchor(0.5f, 0.5f)
                    .zIndex(6f),
            )!!
        }

        // 6. Static AWAS / AES / Traffic Cameras & Safety Alerts + 500m AWAS radius circles
        val safetyAlerts = my.muslimmaps.safety.MalaysiaSafetyAlertRepository.loadAllActiveAlerts(context)
        val activeRoutePts = routeAlternatives.getOrNull(selectedRouteIndex)?.geometry.orEmpty()
        safetyAlerts.forEach { alert ->
            val onActiveRoute = activeRoutePts.isNotEmpty() && activeRoutePts.any { pt ->
                GeoMath.distanceMeters(pt, RoutePoint(alert.latitude, alert.longitude)) <= 600.0
            }
            if (!onActiveRoute && currentZoom < 10.5f) return@forEach

            val pos = LatLng(alert.latitude, alert.longitude)
            if (alert.category == my.muslimmaps.safety.SafetyAlertCategory.AWAS_AES && currentZoom >= 11.5f) {
                overlayCircles += ready.addCircle(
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
                    SafetyMarkerIcons.safetyAlertBitmap(alert.category, alert.speedLimitKmh),
                )
            }
            val snippet = alert.speedLimitKmh?.let { "Had Laju $it km/j • ${alert.highwayOrRoad}" } ?: alert.highwayOrRoad
            overlayMarkers += ready.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(alert.title)
                    .snippet(snippet)
                    .icon(icon)
                    .anchor(0.5f, 0.5f)
                    .zIndex(7f),
            )!!
        }

        // 7. Highlighted Community Hazard pins (Kemalangan, Kenderaan Rosak, Objek, Banjir, etc.)
        trafficPins.forEach { pin ->
            val pos = LatLng(pin.latitude, pin.longitude)
            val badgeKey = "hazard_${pin.colorHex}_${pin.label.take(14)}"
            val icon = badgeCache.getOrPut(badgeKey) {
                BitmapDescriptorFactory.fromBitmap(
                    SafetyMarkerIcons.hazardPinBitmap(pin.label, pin.colorHex),
                )
            }
            val marker = ready.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(pin.label)
                    .icon(icon)
                    .anchor(0.5f, 0.5f)
                    .zIndex(8f),
            )
            if (marker != null) {
                marker.tag = "traffic:${pin.id}"
                overlayMarkers += marker
            }
        }
    }

    // Feed GPS target into SmoothCarMotionEngine
    LaunchedEffect(
        map,
        navigationActive,
        navigationLocation,
        currentLocation,
        navigationBearing,
        navigationSpeedKmh,
        carRollDegrees,
        carBraking,
        gpsSignalLost,
        carProjectionActive,
    ) {
        val ready = map ?: return@LaunchedEffect
        val targetPt = navigationLocation ?: currentLocation?.let { RoutePoint(it.latitude, it.longitude) }

        if (!centeredInitialGps && targetPt != null && !navigationActive) {
            centeredInitialGps = true
            ready.moveCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(targetPt.latitude, targetPt.longitude), 15.2f),
            )
        }

        if (navigationActive != wasNavigating) {
            wasNavigating = navigationActive
            if (navigationActive) {
                userCameraDetached = false
                latestDetachedCb?.invoke(false)
                motionEngine.reset()
            } else {
                motionEngine.reset()
            }
        }

        if (navigationActive && targetPt != null && !carProjectionActive) {
            val activeRoute = GuidanceState.snapshot.route
            if (activeRoute !== lastVisualRouteRef) {
                lastVisualRouteRef = activeRoute
                lastVisualRouteSegIdx = 0
            }
            var snappedLat = targetPt.latitude
            var snappedLon = targetPt.longitude
            var snappedBrg = navigationBearing.toDouble()
            val routeGeo = activeRoute?.geometry
            if (!routeGeo.isNullOrEmpty()) {
                val polySnap = GeoMath.lockToRoutePolyline(
                    here = targetPt,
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

            val camBearing = if (!userCameraDetached) snappedBrg.toFloat() else ready.cameraPosition.bearing
            val camTilt = if (!userCameraDetached) 64f else ready.cameraPosition.tilt.coerceIn(0f, 67f)
            val relHeading = GeoMath.shortestSignedAngleDelta(camBearing.toDouble(), snappedBrg).toFloat()
            val desiredKey = YellowCar3DPuck.quantizeAngleKey(
                sizePx = 148,
                relativeHeadingDeg = relHeading,
                tiltDeg = camTilt,
                rollDeg = carRollDegrees,
                braking = carBraking,
            )
            if (carMarker == null || lastCarBitmapKey != desiredKey) {
                val (renderedKey, bmp) = YellowCar3DPuck.getOrRenderCachedBitmap(
                    sizePx = 148,
                    relativeHeadingDeg = relHeading,
                    tiltDeg = camTilt,
                    rollDeg = carRollDegrees,
                    braking = carBraking,
                )
                lastCarBitmapKey = renderedKey
                val desc = BitmapDescriptorFactory.fromBitmap(bmp)
                if (carMarker == null) {
                    carMarker = ready.addMarker(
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
                zoom = userCustomZoom.coerceIn(14.8f, 19.2f).toDouble(),
                rollDeg = carRollDegrees,
                speedMps = navigationSpeedKmh / 3.6f,
            )
        } else {
            carMarker?.remove()
            carMarker = null
        }
    }

    // Smooth 30fps interpolation + 3D horizontal look-ahead camera + strict road-centerline lock
    LaunchedEffect(map, navigationActive, carProjectionActive) {
        val ready = map ?: return@LaunchedEffect
        if (!navigationActive || carProjectionActive) return@LaunchedEffect
        while (navigationActive && !carProjectionActive) {
            if (motionEngine.step(System.nanoTime(), allowDeadReckoning = !latestGpsLost)) {
                var lat = motionEngine.displayLat
                var lon = motionEngine.displayLon
                var brg = motionEngine.displayBearing
                val activeRoute = GuidanceState.snapshot.route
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

                val followCam = !userCameraDetached
                val camBearing = if (followCam) brg.toFloat() else ready.cameraPosition.bearing
                val camTilt = if (followCam) {
                    motionEngine.displayTilt.toFloat().coerceIn(45f, 67f)
                } else {
                    ready.cameraPosition.tilt.coerceIn(0f, 67f)
                }
                val relHeading = GeoMath.shortestSignedAngleDelta(camBearing.toDouble(), brg).toFloat()
                val desiredKey = YellowCar3DPuck.quantizeAngleKey(
                    sizePx = 148,
                    relativeHeadingDeg = relHeading,
                    tiltDeg = camTilt,
                    rollDeg = latestCarRoll,
                    braking = latestCarBraking,
                )
                if (carMarker != null && lastCarBitmapKey != desiredKey) {
                    val (renderedKey, bmp) = YellowCar3DPuck.getOrRenderCachedBitmap(
                        sizePx = 148,
                        relativeHeadingDeg = relHeading,
                        tiltDeg = camTilt,
                        rollDeg = latestCarRoll,
                        braking = latestCarBraking,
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
                    val cam = CameraPosition.Builder()
                        .target(LatLng(aheadLat, aheadLon))
                        .zoom(motionEngine.displayZoom.toFloat().coerceIn(14.8f, 19.2f))
                        .tilt(camTilt)
                        .bearing(brg.toFloat())
                        .build()
                    ready.moveCamera(CameraUpdateFactory.newCameraPosition(cam))
                }
            }
            delay(33L)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { mapView },
        update = { view ->
            if (map == null) {
                view.getMapAsync { googleMap ->
                    map = googleMap
                    googleMap.isBuildingsEnabled = true
                    googleMap.isIndoorEnabled = true
                    googleMap.isTrafficEnabled = latestLiveTraffic
                    googleMap.uiSettings.isCompassEnabled = true
                    googleMap.uiSettings.isMyLocationButtonEnabled = false
                    googleMap.uiSettings.isMapToolbarEnabled = false

                    val hasFine = ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasFine) {
                        googleMap.isMyLocationEnabled = !latestNavActive
                    }

                    googleMap.setOnCameraMoveStartedListener { reason ->
                        if (reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) {
                            userCameraDetached = true
                            latestDetachedCb?.invoke(true)
                        }
                    }

                    googleMap.setOnCameraIdleListener {
                        val z = googleMap.cameraPosition.zoom
                        currentZoom = z
                        if (latestNavActive && userCameraDetached) {
                            userCustomZoom = z
                        }
                    }

                    googleMap.setOnMapLongClickListener { latLng ->
                        latestLongPress(latLng.latitude, latLng.longitude)
                    }

                    googleMap.setOnMapClickListener { latLng ->
                        if (latestManualPinMode) {
                            latestTapPinCb?.invoke(latLng.latitude, latLng.longitude)
                        }
                    }

                    googleMap.setOnPolylineClickListener { poly ->
                        val tag = poly.tag as? String ?: return@setOnPolylineClickListener
                        if (tag.startsWith("route:")) {
                            tag.removePrefix("route:").toIntOrNull()?.let { idx ->
                                latestSelectRoute?.invoke(idx)
                            }
                        }
                    }

                    googleMap.setOnMarkerClickListener { marker ->
                        val tag = marker.tag as? String
                        if (tag != null && tag.startsWith("traffic:")) {
                            latestTrafficPinClick?.invoke(tag.removePrefix("traffic:"))
                            true
                        } else {
                            false
                        }
                    }

                    latestMapReady(googleMap)
                }
            } else {
                val hasFine = ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                if (hasFine) {
                    map?.isMyLocationEnabled = !navigationActive
                }
            }
        },
    )
}

internal fun createCompactBadgeBitmap(label: String, colorHex: String): Bitmap {
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 24f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val textW = textPaint.measureText(label)
    val w = (textW + 28f).toInt().coerceAtLeast(56)
    val h = 64
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val rect = RectF(3f, 3f, w - 3f, 46f)
    val fillColor = runCatching { Color.parseColor(colorHex) }.getOrDefault(Color.parseColor("#D84315"))
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.WHITE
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
    val size = 88
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy + 2.5f, 35f, shadowPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 34f, ringPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#059669")
    }
    canvas.drawCircle(cx, cy, 28.5f, fillPaint)

    val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    canvas.drawArc(RectF(cx - 12.5f, cy - 8f, cx + 12.5f, cy + 12f), 180f, 180f, true, domePaint)
    canvas.drawRect(RectF(cx - 13.5f, cy + 2f, cx + 13.5f, cy + 13f), domePaint)
    canvas.drawRect(RectF(cx - 1.8f, cy - 15f, cx + 1.8f, cy - 6.5f), domePaint)
    return bmp
}

internal fun createYellowCarBitmap(): Bitmap =
    YellowCar3DPuck.renderBitmap(sizePx = 148, relativeHeadingDeg = 0f, tiltDeg = 56f)

internal const val YELLOW_CAR_IMAGE = "navigation-yellow-car"