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
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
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
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

data class MapTrafficPin(val id: String, val latitude: Double, val longitude: Double)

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
    onLongPress: (Double, Double) -> Unit,
    onMapReady: (MapLibreMap) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(context) { MapView(context) }
    val latestLongPress by rememberUpdatedState(onLongPress)
    val latestMapReady by rememberUpdatedState(onMapReady)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var centeredInitialGps by remember { mutableStateOf(false) }
    var wasNavigating by remember { mutableStateOf(false) }
    var navTransitionEndMs by remember { mutableLongStateOf(0L) }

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
                style.addImage(DESTINATION_PIN_IMAGE, createDestinationPinBitmap())
                style.addImage(YELLOW_CAR_IMAGE, createYellowCarBitmap())

                repeat(MAX_ROUTES) { index ->
                    val sourceId = "route-$index"
                    style.addSource(GeoJsonSource(sourceId, FeatureCollection.fromFeatures(emptyArray())))
                    style.addLayer(
                        LineLayer("$sourceId-casing", sourceId).withProperties(
                            lineColor(if (index == 0) "#0D47A1" else "#607D8B"),
                            lineWidth(if (index == 0) 11f else 7f),
                            lineCap(Property.LINE_CAP_ROUND),
                            lineJoin(Property.LINE_JOIN_ROUND),
                        )
                    )
                    style.addLayer(
                        LineLayer("$sourceId-layer", sourceId).withProperties(
                            lineColor(if (index == 0) "#29B6F6" else "#B0BEC5"),
                            lineWidth(if (index == 0) 7f else 4.5f),
                            lineCap(Property.LINE_CAP_ROUND),
                            lineJoin(Property.LINE_JOIN_ROUND),
                        )
                    )
                }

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
                    CircleLayer("traffic-pins-layer", "traffic-pins").withProperties(
                        circleColor("#D84315"),
                        circleRadius(8f),
                        circleStrokeColor("#FFFFFF"),
                        circleStrokeWidth(2f),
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
                // Ikon Kereta Kuning 3D apabila navigasi bermula (rata di atas satah jalan ala Waze)
                style.addLayer(
                    SymbolLayer("nav-yellow-car-layer", "current-position").withProperties(
                        iconImage(YELLOW_CAR_IMAGE),
                        iconSize(0.85f),
                        iconAnchor(Property.ICON_ANCHOR_CENTER),
                        iconAllowOverlap(true),
                        iconIgnorePlacement(true),
                        iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                        iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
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

    LaunchedEffect(
        map,
        currentLocation?.latitude,
        currentLocation?.longitude,
        selectedDestinationPin,
        navigationActive,
        navigationLocation,
        navigationBearing,
        trafficPins,
        mosquePins,
        routeAlternatives,
        selectedRouteIndex,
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

        // Tukar antara titik biru (mod 2D biasa) dengan Ikon Kereta Kuning (mod navigasi 3D)
        style.getLayerAs<CircleLayer>("current-position-layer")?.setProperties(
            visibility(if (navigationActive) Property.NONE else Property.VISIBLE),
        )
        style.getLayerAs<SymbolLayer>("nav-yellow-car-layer")?.setProperties(
            visibility(if (navigationActive) Property.VISIBLE else Property.NONE),
            iconRotate(resolvedBearing.toFloat()),
        )

        loc?.let {
            style.getSourceAs<GeoJsonSource>("current-position")?.setGeoJson(
                Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)),
            )

            val viewHeight = mapView.height.takeIf { h -> h > 0 } ?: 1600
            // Anjak kereta ke bahagian bawah-tengah skrin supaya ufuk jalan 3D di hadapan luas seperti Waze
            val wazeForwardBiasPx = (viewHeight * 0.34).coerceIn(160.0, 520.0)

            if (navigationActive && !wasNavigating) {
                // Animasi sinematik berubah dari 2D (rata) kepada 3D (58 darjah ala Waze) apabila navigasi bermula
                wasNavigating = true
                navTransitionEndMs = System.currentTimeMillis() + 1750L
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
                if (System.currentTimeMillis() >= navTransitionEndMs) {
                    val follow3d = CameraPosition.Builder()
                        .target(LatLng(it.latitude, it.longitude))
                        .zoom(17.6)
                        .bearing(resolvedBearing)
                        .tilt(58.0)
                        .padding(0.0, wazeForwardBiasPx, 0.0, 0.0)
                        .build()
                    ready.animateCamera(CameraUpdateFactory.newCameraPosition(follow3d), 800)
                }
            } else if (!navigationActive && wasNavigating) {
                // Animasi lembut kembali dari 3D ke pandangan peta 2D apabila navigasi ditamatkan
                wasNavigating = false
                navTransitionEndMs = 0L
                val backTo2d = CameraPosition.Builder()
                    .target(LatLng(it.latitude, it.longitude))
                    .zoom(15.2)
                    .bearing(0.0)
                    .tilt(0.0)
                    .padding(0.0, 0.0, 0.0, 0.0)
                    .build()
                ready.animateCamera(CameraUpdateFactory.newCameraPosition(backTo2d), 1100)
            } else if (!centeredInitialGps && selectedDestinationPin == null) {
                centeredInitialGps = true
                ready.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 15.0))
            }
        }

        val pinFeature = selectedDestinationPin?.let { pin ->
            Feature.fromGeometry(Point.fromLngLat(pin.longitude, pin.latitude))
        }
        style.getSourceAs<GeoJsonSource>("destination-pin")?.setGeoJson(
            pinFeature?.let { FeatureCollection.fromFeature(it) }
                ?: FeatureCollection.fromFeatures(emptyArray()),
        )

        val mosqueFeatures = mosquePins.map {
            Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude))
        }
        style.getSourceAs<GeoJsonSource>("mosque-pins")?.setGeoJson(FeatureCollection.fromFeatures(mosqueFeatures))

        val trafficFeatures = trafficPins.map {
            Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)).apply { addStringProperty("id", it.id) }
        }
        style.getSourceAs<GeoJsonSource>("traffic-pins")?.setGeoJson(FeatureCollection.fromFeatures(trafficFeatures))

        val activeIndex = if (selectedRouteIndex in routeAlternatives.indices) selectedRouteIndex else 0
        repeat(MAX_ROUTES) { index ->
            val rawPoints = routeAlternatives.getOrNull(index)?.geometry.orEmpty()
            // Semasa navigasi aktif, hanya lukis laluan pilihan utama supaya jalan 3D bersih
            val points = if (navigationActive && index != activeIndex) emptyList() else rawPoints
            val routeFeature = if (points.size >= 2) {
                Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) }))
            } else null
            val sourceId = "route-$index"
            style.getSourceAs<GeoJsonSource>(sourceId)?.setGeoJson(
                routeFeature?.let { FeatureCollection.fromFeature(it) } ?: FeatureCollection.fromFeatures(emptyArray()),
            )
            val isHighlighted = activeIndex == index
            style.getLayerAs<LineLayer>("$sourceId-casing")?.setProperties(
                lineColor(if (isHighlighted) "#0D47A1" else "#78909C"),
                lineWidth(if (isHighlighted) 11.5f else 7f),
            )
            style.getLayerAs<LineLayer>("$sourceId-layer")?.setProperties(
                lineColor(if (isHighlighted) "#29B6F6" else "#CFD8DC"),
                lineWidth(if (isHighlighted) 7.5f else 4.5f),
            )
        }
    }
}

/** Lukis ikon Drop Pin merah berkontras tinggi dengan hujung bawah tepat pada koordinat lokasi. */
private fun createDestinationPinBitmap(): Bitmap {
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

/**
 * Lukis ikon Kereta Kuning gaya Waze (pandangan atas 3D menghadap Utara/0 darjah)
 * lengkap dengan bayang jalan, tayar, cermin sisi, cermin hadapan/belakang, dan lampu.
 */
internal fun createYellowCarBitmap(): Bitmap {
    val w = 104
    val h = 124
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // Bayang lembut di bawah kereta supaya kelihatan timbul di atas jalan 3D
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(72, 0, 0, 0)
    }
    canvas.drawOval(RectF(20f, 16f, 84f, 114f), shadowPaint)

    // 4 tayar hitam di sisi badan kereta
    val tirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#1F2937")
    }
    canvas.drawRoundRect(RectF(19f, 26f, 28f, 46f), 4f, 4f, tirePaint)
    canvas.drawRoundRect(RectF(76f, 26f, 85f, 46f), 4f, 4f, tirePaint)
    canvas.drawRoundRect(RectF(19f, 76f, 28f, 96f), 4f, 4f, tirePaint)
    canvas.drawRoundRect(RectF(76f, 76f, 85f, 96f), 4f, 4f, tirePaint)

    // Badan utama kereta warna Kuning terang + garisan sempadan gelap yang kemas
    val bodyRect = RectF(24f, 12f, 80f, 108f)
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD600")
    }
    val bodyOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        color = Color.parseColor("#374151")
    }
    canvas.drawRoundRect(bodyRect, 20f, 20f, bodyPaint)

    // Cermin sisi kiri & kanan berwarna kuning
    canvas.drawRoundRect(RectF(17f, 42f, 25f, 50f), 3f, 3f, bodyPaint)
    canvas.drawRoundRect(RectF(17f, 42f, 25f, 50f), 3f, 3f, bodyOutline)
    canvas.drawRoundRect(RectF(79f, 42f, 87f, 50f), 3f, 3f, bodyPaint)
    canvas.drawRoundRect(RectF(79f, 42f, 87f, 50f), 3f, 3f, bodyOutline)

    canvas.drawRoundRect(bodyRect, 20f, 20f, bodyOutline)

    // Cermin hadapan (windshield) gelap
    val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#1E293B")
    }
    val frontWindshield = Path().apply {
        moveTo(31f, 34f)
        lineTo(73f, 34f)
        lineTo(69f, 50f)
        lineTo(35f, 50f)
        close()
    }
    canvas.drawPath(frontWindshield, glassPaint)

    // Bumbung kereta kuning cerah (kesan kilauan 3D)
    val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFF176")
    }
    canvas.drawRoundRect(RectF(34f, 51f, 70f, 77f), 8f, 8f, roofPaint)

    // Cermin belakang
    val rearWindow = Path().apply {
        moveTo(35f, 79f)
        lineTo(69f, 79f)
        lineTo(72f, 91f)
        lineTo(32f, 91f)
        close()
    }
    canvas.drawPath(rearWindow, glassPaint)

    // Lampu hadapan putih-kuning & lampu brek belakang merah
    val headlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFFDE7")
    }
    canvas.drawRoundRect(RectF(30f, 13f, 41f, 18f), 3f, 3f, headlightPaint)
    canvas.drawRoundRect(RectF(63f, 13f, 74f, 18f), 3f, 3f, headlightPaint)

    val taillightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#D32F2F")
    }
    canvas.drawRoundRect(RectF(31f, 103f, 42f, 107f), 2.5f, 2.5f, taillightPaint)
    canvas.drawRoundRect(RectF(62f, 103f, 73f, 107f), 2.5f, 2.5f, taillightPaint)

    return bmp
}

private const val MAX_ROUTES = 3
private const val DESTINATION_PIN_IMAGE = "destination-drop-pin"
internal const val YELLOW_CAR_IMAGE = "navigation-yellow-car"
