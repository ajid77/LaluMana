package my.muslimmaps.car

import android.app.Presentation
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import androidx.car.app.AppManager
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.model.Distance
import androidx.car.app.navigation.model.Maneuver
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.RoutePoint
import org.maplibre.android.camera.CameraUpdateFactory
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
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Android Auto turn card and a MapLibre route surface. */
internal class MuslimMapsCarScreen(carContext: androidx.car.app.CarContext) : Screen(carContext), SurfaceCallback {
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var mapView: MapView? = null
    private var carMap: MapLibreMap? = null
    private var navReported = false
    private var snapshot = GuidanceState.snapshot
    private val mainHandler = Handler(Looper.getMainLooper())
    private val navManager by lazy { carContext.getCarService(NavigationManager::class.java) }
    private val observer: (GuidanceSnapshot) -> Unit = { update ->
        snapshot = update
        mainHandler.post {
            if (update.active && !navReported) { navManager.navigationStarted(); navReported = true }
            else if (!update.active && navReported) { navManager.navigationEnded(); navReported = false }
            renderCarMap(update)
            invalidate()
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                navManager.setNavigationManagerCallback(object : NavigationManagerCallback {
                    override fun onStopNavigation() {
                        GuidanceState.stop()
                        carContext.stopService(Intent(carContext, NavigationTrackingService::class.java))
                    }
                })
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(this@MuslimMapsCarScreen)
                GuidanceState.observe(observer)
            }
            override fun onStop(owner: LifecycleOwner) {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
                GuidanceState.remove(observer)
                if (navReported) { navManager.navigationEnded(); navReported = false }
            }
            override fun onDestroy(owner: LifecycleOwner) { destroyMapSurface() }
        })
    }

    override fun onGetTemplate(): NavigationTemplate {
        val builder = NavigationTemplate.Builder()
            .setActionStrip(ActionStrip.Builder()
                .addAction(Action.APP_ICON)
                .addAction(Action.Builder().setTitle("End").setOnClickListener {
                    GuidanceState.stop()
                    carContext.stopService(Intent(carContext, NavigationTrackingService::class.java))
                }.build()).build())
            .setMapActionStrip(ActionStrip.Builder().addAction(Action.PAN).build())
        val route = snapshot.route
        if (snapshot.active && route != null && route.steps.isNotEmpty()) {
            val i = snapshot.stepIndex.coerceIn(route.steps.indices)
            val current = route.steps[i]
            val step = Step.Builder().setCue(current.instruction).apply {
                current.road.takeIf(String::isNotBlank)?.let(::setRoad)
                setManeuver(Maneuver.Builder(carManeuver(current.maneuver)).build())
            }.build()
            val info = RoutingInfo.Builder()
                .setCurrentStep(step, Distance.create(snapshot.distanceToNextMeters.toDouble().coerceAtLeast(0.0), Distance.UNIT_METERS))
            route.steps.getOrNull(i + 1)?.let { next ->
                info.setNextStep(Step.Builder().setCue(next.instruction).build())
            }
            builder.setNavigationInfo(info.build())
        }
        return builder.build()
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        destroyMapSurface()
        val out = surfaceContainer.surface ?: return
        if (surfaceContainer.width <= 0 || surfaceContainer.height <= 0 || surfaceContainer.dpi <= 0) return
        val dm = carContext.getSystemService(DisplayManager::class.java) ?: return
        val display = dm.createVirtualDisplay("LaluMana-Map", surfaceContainer.width, surfaceContainer.height, surfaceContainer.dpi, out, DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY) ?: return
        virtualDisplay = display
        val screen = Presentation(carContext, display.display)
        presentation = screen
        val view = MapView(carContext)
        mapView = view
        view.onCreate(null); view.onStart(); view.onResume()
        screen.setContentView(view)
        screen.show()
        view.getMapAsync { map ->
            carMap = map
            map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")) { style ->
                style.addSource(GeoJsonSource("car-route", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(LineLayer("car-route-line", "car-route").withProperties(lineColor("#1769AA"), lineWidth(7f)))
                style.addSource(GeoJsonSource("car-position", FeatureCollection.fromFeatures(emptyArray())))
                style.addLayer(CircleLayer("car-position-dot", "car-position").withProperties(circleColor("#D84315"), circleRadius(8f)))
                renderCarMap(snapshot)
            }
        }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        destroyMapSurface()
        surfaceContainer.surface?.release()
    }

    override fun onScroll(distanceX: Float, distanceY: Float) { /* Keep navigation map centered for driver safety. */ }
    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) { carMap?.animateCamera(CameraUpdateFactory.zoomBy(scaleFactor.toDouble() - 1.0)) }

    private fun renderCarMap(state: GuidanceSnapshot) {
        val map = carMap ?: return
        val style = map.style ?: return
        val route = state.route?.geometry.orEmpty()
        val line = if (route.size >= 2) Feature.fromGeometry(LineString.fromLngLats(route.map { Point.fromLngLat(it.longitude, it.latitude) })) else null
        style.getSourceAs<GeoJsonSource>("car-route")?.setGeoJson(line?.let(FeatureCollection::fromFeature) ?: FeatureCollection.fromFeatures(emptyArray()))
        state.currentLocation?.let { pos ->
            style.getSourceAs<GeoJsonSource>("car-position")?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(pos.longitude, pos.latitude)))
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(pos.latitude, pos.longitude), 16.0))
        } ?: route.firstOrNull()?.let { map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 13.0)) }
    }

    private fun destroyMapSurface() {
        mapView?.onPause(); mapView?.onStop(); mapView?.onDestroy()
        mapView = null; carMap = null
        presentation?.dismiss(); presentation = null
        virtualDisplay?.release(); virtualDisplay = null
    }

    private fun carManeuver(modifier: String): Int = when (modifier) {
        "left", "slight left" -> Maneuver.TYPE_TURN_NORMAL_LEFT
        "sharp left" -> Maneuver.TYPE_TURN_SHARP_LEFT
        "right", "slight right" -> Maneuver.TYPE_TURN_NORMAL_RIGHT
        "sharp right" -> Maneuver.TYPE_TURN_SHARP_RIGHT
        "uturn" -> Maneuver.TYPE_U_TURN_LEFT
        else -> Maneuver.TYPE_STRAIGHT
    }
}
