package my.muslimmaps.car

import android.Manifest
import android.annotation.SuppressLint
import android.app.Presentation
import android.content.pm.PackageManager
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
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
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.navigation.YELLOW_CAR_IMAGE
import my.muslimmaps.navigation.createYellowCarBitmap
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconPitchAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * Menguruskan permukaan peta MapLibre merentas semua skrin Android Auto
 * termasuk penjejakan lokasi semasa memandu bebas (free-drive) apabila telefon terkunci.
 */
internal class CarMapRenderer(private val carContext: CarContext) : SurfaceCallback {
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var mapView: MapView? = null
    private var carMap: MapLibreMap? = null

    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var lastRenderedGeometry: List<RoutePoint>? = null
    private var previewMosques: List<NearbyPrayerPlace> = emptyList()
    private var visibleArea: Rect? = null
    private var userZoom: Double = 16.5
    var isPanMode: Boolean = false

    @Volatile
    private var liveFreeDrivePoint: RoutePoint? = null
    private var liveFreeDriveBearing: Float = 0f
    private var passiveUpdatesActive = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(carContext) }

    private val passiveLocationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val fix = result.lastLocation ?: return
            liveFreeDrivePoint = RoutePoint(fix.latitude, fix.longitude)
            if (fix.hasBearing() && (!fix.hasSpeed() || fix.speed > 1.2f)) {
                liveFreeDriveBearing = fix.bearing
            }
            if (!GuidanceState.snapshot.active) {
                renderSnapshot(GuidanceState.snapshot)
            }
        }
    }

    fun attach() {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        startPassiveLocationIfPermitted()
    }

    fun detachAndDestroy() {
        stopPassiveLocation()
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        destroyMapSurface()
    }

    @SuppressLint("MissingPermission")
    fun startPassiveLocationIfPermitted() {
        if (passiveUpdatesActive || !hasLocationPermission()) return
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
            .setMinUpdateIntervalMillis(2000L)
            .setMinUpdateDistanceMeters(8f)
            .build()
        runCatching {
            fusedClient.lastLocation.addOnSuccessListener { fix ->
                if (fix != null && liveFreeDrivePoint == null) {
                    liveFreeDrivePoint = RoutePoint(fix.latitude, fix.longitude)
                    if (!GuidanceState.snapshot.active) renderSnapshot(GuidanceState.snapshot)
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
        destroyMapSurface()
        val out = surfaceContainer.surface ?: return
        if (surfaceContainer.width <= 0 || surfaceContainer.height <= 0 || surfaceContainer.dpi <= 0) return

        surfaceWidth = surfaceContainer.width
        surfaceHeight = surfaceContainer.height

        val dm = carContext.getSystemService(DisplayManager::class.java) ?: return
        val display = dm.createVirtualDisplay(
            "LaluMana-Map",
            surfaceContainer.width,
            surfaceContainer.height,
            surfaceContainer.dpi,
            out,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        ) ?: return
        virtualDisplay = display

        val screen = Presentation(carContext, display.display)
        presentation = screen

        // Gunakan screen.context supaya skala label & ketebalan garisan MapLibre mengikut DPI skrin kereta
        val view = MapView(screen.context)
        mapView = view
        view.onCreate(null)
        view.onStart()
        view.onResume()
        screen.setContentView(view)
        screen.show()

        view.getMapAsync { map ->
            carMap = map
            map.uiSettings.apply {
                isCompassEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
            }
            applyVisiblePadding()

            map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")) { style ->
                style.addSource(GeoJsonSource("car-route", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    LineLayer("car-route-casing", "car-route").withProperties(
                        lineColor("#0D47A1"),
                        lineWidth(11f),
                        lineCap(Property.LINE_CAP_ROUND),
                        lineJoin(Property.LINE_JOIN_ROUND)
                    )
                )
                style.addLayer(
                    LineLayer("car-route-line", "car-route").withProperties(
                        lineColor("#42A5F5"),
                        lineWidth(7f),
                        lineCap(Property.LINE_CAP_ROUND),
                        lineJoin(Property.LINE_JOIN_ROUND)
                    )
                )

                style.addSource(GeoJsonSource("car-mosques", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(
                    CircleLayer("car-mosques-pins", "car-mosques").withProperties(
                        circleColor("#2E7D32"),
                        circleRadius(8f),
                        circleStrokeColor("#FFFFFF"),
                        circleStrokeWidth(2.5f)
                    )
                )

                style.addImage(YELLOW_CAR_IMAGE, createYellowCarBitmap())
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
                        iconSize(0.85f),
                        iconAnchor(Property.ICON_ANCHOR_CENTER),
                        iconAllowOverlap(true),
                        iconIgnorePlacement(true),
                        iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                        iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                        visibility(Property.NONE)
                    )
                )

                lastRenderedGeometry = null
                renderMosquePins()
                renderSnapshot(GuidanceState.snapshot)
            }
        }
    }

    override fun onVisibleAreaChanged(area: Rect) {
        visibleArea = area
        mainHandler.post { applyVisiblePadding() }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        // Jangan panggil surfaceContainer.surface?.release() kerana Surface dimiliki oleh host Android Auto
        destroyMapSurface()
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        if (!isPanMode) return
        carMap?.scrollBy(-distanceX, -distanceY)
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        adjustZoom((scaleFactor.toDouble() - 1.0) * 2.5)
    }

    fun adjustZoom(delta: Double) {
        userZoom = (userZoom + delta).coerceIn(10.0, 19.5)
        carMap?.animateCamera(CameraUpdateFactory.zoomTo(userZoom), 250)
    }

    fun showMosquePins(mosques: List<NearbyPrayerPlace>, userOrigin: RoutePoint?) {
        previewMosques = mosques
        renderMosquePins()
        val map = carMap ?: return
        if (mosques.isEmpty()) return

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

    fun clearMosquePins() {
        if (previewMosques.isEmpty()) return
        previewMosques = emptyList()
        renderMosquePins()
        renderSnapshot(GuidanceState.snapshot)
    }

    private fun renderMosquePins() {
        val style = carMap?.style ?: return
        val features = previewMosques.map { place ->
            Feature.fromGeometry(Point.fromLngLat(place.longitude, place.latitude))
        }
        style.getSourceAs<GeoJsonSource>("car-mosques")
            ?.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    fun renderSnapshot(state: GuidanceSnapshot) {
        val map = carMap ?: return
        val style = map.style ?: return

        val activeGeometry = if (state.active) state.route?.geometry.orEmpty() else emptyList()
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
        }

        val pos = (if (state.active) state.currentLocation else null) ?: resolveLiveOrFallbackLocation()
        if (pos != null) {
            val heading = if (state.active) state.bearingDegrees.toDouble() else liveFreeDriveBearing.toDouble()
            style.getSourceAs<GeoJsonSource>("car-position")?.setGeoJson(
                Feature.fromGeometry(Point.fromLngLat(pos.longitude, pos.latitude))
            )
            style.getLayerAs<CircleLayer>("car-position-dot")?.setProperties(
                visibility(if (state.active) Property.NONE else Property.VISIBLE)
            )
            style.getLayerAs<SymbolLayer>("car-yellow-vehicle")?.setProperties(
                visibility(if (state.active) Property.VISIBLE else Property.NONE),
                iconRotate(heading.toFloat())
            )
            if (!isPanMode && previewMosques.isEmpty()) {
                val cameraPos = CameraPosition.Builder()
                    .target(LatLng(pos.latitude, pos.longitude))
                    .zoom(if (state.active) userZoom.coerceAtLeast(17.2) else userZoom)
                    .bearing(heading)
                    .tilt(if (state.active) 56.0 else 0.0)
                    .build()
                map.animateCamera(CameraUpdateFactory.newCameraPosition(cameraPos), 750)
            }
        }
    }

    private fun applyVisiblePadding() {
        val area = visibleArea ?: return
        val map = carMap ?: return
        val w = mapView?.width?.takeIf { it > 0 } ?: surfaceWidth
        val h = mapView?.height?.takeIf { it > 0 } ?: surfaceHeight
        if (w <= 0 || h <= 0) return

        val rightPad = (w - area.right).coerceAtLeast(0)
        val forwardBias = (area.height() * 0.22).toInt().coerceAtLeast(0)
        val topPad = (area.top + forwardBias).coerceAtMost(h / 2)
        val bottomPad = (h - area.bottom).coerceAtLeast(0)
        map.setPadding(area.left, topPad, rightPad, bottomPad)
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
        lastRenderedGeometry = null
        mapView?.onPause()
        mapView?.onStop()
        mapView?.onDestroy()
        mapView = null
        carMap = null
        presentation?.dismiss()
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
    }
}
