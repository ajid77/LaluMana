package my.muslimmaps

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.location.*
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.MapTrafficPin
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.navigation.RouteStep
import my.muslimmaps.navigation.OsrmRoutingRepository
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.OpenMapPanel
import my.muslimmaps.prayer.*
import my.muslimmaps.qibla.QiblaCard
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date
import java.text.DateFormat

private const val TRAFFIC_PREFS = "community_traffic"
private const val REPORTS_KEY = "reports_json"
private val MALAYSIA_ZONE: ZoneId = ZoneId.of("Asia/Kuala_Lumpur")

data class LocalTrafficReport(
    val id: String, val type: String, val latitude: Double, val longitude: Double,
    val createdAt: Long, val expiresAt: Long,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { LaluManaHome() } }
    }
}

@Composable
private fun LaluManaHome() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val zones = remember { JakimZoneCatalog.read(context) }
    val zoneResolver = remember { JakimZoneResolver(context) }
    val mosqueRepo = remember { NearbyPrayerPlacesRepository(context) }
    val prayerRepo = remember { JakimPrayerTimesRepository(context.applicationContext) }
    val prefs = remember { context.getSharedPreferences("user_settings", Context.MODE_PRIVATE) }
    var permission by remember { mutableStateOf(hasLocation(context)) }
    var location by remember { mutableStateOf(lastLocation(context)) }
    var selectedZone by remember { mutableStateOf<JakimZone?>(null) }
    var mosqueList by remember { mutableStateOf<List<NearbyPrayerPlace>>(emptyList()) }
    var reports by remember { mutableStateOf(readReports(context)) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var destination by remember { mutableStateOf<NavigationDestination?>(null) }
    var routeAlternatives by remember { mutableStateOf<List<RoutePlan>>(emptyList()) }
    var selectedRouteIndex by remember { mutableIntStateOf(-1) }
    var route by remember { mutableStateOf<RoutePlan?>(null) }
    var routeLoading by remember { mutableStateOf(false) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var navigating by remember { mutableStateOf(false) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var guidanceSnapshot by remember { mutableStateOf(GuidanceState.snapshot) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var reportMenu by remember { mutableStateOf(false) }
    var reportPoint by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var now by remember { mutableStateOf(ZonedDateTime.now(MALAYSIA_ZONE)) }
    LaunchedEffect(Unit) { while (true) { now = ZonedDateTime.now(MALAYSIA_ZONE); delay(1000) } }
    DisposableEffect(Unit) {
        val observer: (GuidanceSnapshot) -> Unit = { state ->
            guidanceSnapshot = state
            navigating = state.active
            stepIndex = state.stepIndex
        }
        GuidanceState.observe(observer)
        onDispose { GuidanceState.remove(observer) }
    }
    LaunchedEffect(reports) { saveReports(context, reports) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            reports = reports.filter { it.expiresAt > System.currentTimeMillis() }
        }
    }

    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permission = hasLocation(context)
    }
    LaunchedEffect(Unit) { if (!permission) requestPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    LaunchedEffect(permission, owner, navigating) {
        if (!permission) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val client = LocationServices.getFusedLocationProviderClient(context)
            runCatching {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                    .addOnSuccessListener { fix -> if (fix != null && (location == null || fix.time >= location!!.time)) location = fix }
            }
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) { result.lastLocation?.let { location = it } }
            }
            val interval = if (navigating) 2000L else 5000L
            val minimumDistance = if (navigating) 5f else 20f
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, interval)
                .setMinUpdateIntervalMillis(interval)
                .setMinUpdateDistanceMeters(minimumDistance)
                .build()
            runCatching { client.requestLocationUpdates(req, callback, Looper.getMainLooper()) }
            try { kotlinx.coroutines.awaitCancellation() } finally { client.removeLocationUpdates(callback) }
        }
    }
    LaunchedEffect(location?.latitude, location?.longitude) {
        val fix = location ?: return@LaunchedEffect
        selectedZone = withContext(Dispatchers.Default) { zoneResolver.findZone(fix.latitude, fix.longitude, zones) }
        selectedZone?.let { prefs.edit().putBoolean("auto_jakim_zone", true).putString("jakim_zone", it.code).apply() }
        runCatching { mosqueRepo.findNearby(fix) }.onSuccess { mosqueList = it }
        reportPoint = fix.latitude to fix.longitude
    }
    val date = now.toLocalDate()
    val today by produceState<Result<LoadedPrayerDay>?>(null, selectedZone?.code, date) {
        value = selectedZone?.let { runCatching { prayerRepo.today(it, date) } }
    }
    val tomorrow by produceState<Result<LoadedPrayerDay>?>(null, selectedZone?.code, date.plusDays(1)) {
        value = selectedZone?.let { runCatching { prayerRepo.today(it, date.plusDays(1)) } }
    }
    val upcomingPrayer = today?.getOrNull()?.let { nextPrayerTime(it.day, tomorrow?.getOrNull()?.day, date, now) }

    suspend fun fetchRoutes(target: NavigationDestination): Pair<RoutePoint, List<RoutePlan>> {
        val fix = location ?: error("Waiting for your current GPS location")
        val origin = RoutePoint(fix.latitude, fix.longitude)
        val end = RoutePoint(target.latitude, target.longitude)
        val alternatives = withContext(Dispatchers.IO) { OsrmRoutingRepository().routes(origin, end, target.name) }
        return origin to alternatives
    }

    fun applyRouteOptions(origin: RoutePoint, options: List<RoutePlan>) {
        if (options.isEmpty()) error("The routing service returned no route options")
        routeAlternatives = options
        selectedRouteIndex = -1
        route = null
        map?.let { ready ->
            val bounds = org.maplibre.android.geometry.LatLngBounds.Builder().apply {
                include(LatLng(origin.latitude, origin.longitude))
                options.flatMap { it.geometry }.forEach { include(LatLng(it.latitude, it.longitude)) }
            }.build()
            ready.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 56))
        }
        message = "${options.size} route option${if (options.size == 1) "" else "s"} · choose one to continue"
    }

    fun searchAndPlan() {
        scope.launch {
            searching = true
            routeLoading = true
            routeError = null
            message = null
            try {
                val result = withContext(Dispatchers.IO) { searchOpenMap(query) }
                val target = NavigationDestination(result.third.substringBefore(","), result.first, result.second)
                destination = target
                val (origin, options) = fetchRoutes(target)
                applyRouteOptions(origin, options)
            } catch (error: Exception) {
                routeError = "Search or route failed: ${error.message.orEmpty()}"
            } finally {
                searching = false
                routeLoading = false
            }
        }
    }

    fun beginNavigation(plan: RoutePlan, optionIndex: Int) {
        if (!hasLocation(context)) return
        route = plan
        selectedRouteIndex = optionIndex
        stepIndex = plan.steps.indices.firstOrNull { it > 0 } ?: 0
        navigating = true
        GuidanceState.publish(GuidanceSnapshot(plan, true, stepIndex, location?.let { RoutePoint(it.latitude, it.longitude) }, 0f))
        ContextCompat.startForegroundService(context, Intent(context, my.muslimmaps.navigation.NavigationTrackingService::class.java))
    }

    Box(Modifier.fillMaxSize()) {
        OpenMapPanel(
            modifier = Modifier.fillMaxSize(), currentLocation = location,
            trafficPins = reports.map { MapTrafficPin(it.id, it.latitude, it.longitude) },
            routeAlternatives = routeAlternatives,
            selectedRouteIndex = selectedRouteIndex,
            navigationActive = navigating,
            navigationLocation = guidanceSnapshot.currentLocation,
            onLongPress = { lat, lon ->
                reportPoint = lat to lon
                destination = NavigationDestination("Dropped pin", lat, lon)
                route = null
                routeAlternatives = emptyList()
                selectedRouteIndex = -1
                routeError = null
                message = "Destination pin set. Tap Get route to plan a drive."
            },
            onMapReady = { map = it },
        )
        if (navigating && route != null) {
            val turn = route?.steps?.getOrNull(stepIndex)
            Surface(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 36.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 8.dp,
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        if (guidanceSnapshot.distanceToNextMeters > 0) formatDistance(guidanceSnapshot.distanceToNextMeters.toDouble()) else "Next turn",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(turn?.instruction ?: "Follow the highlighted route", style = MaterialTheme.typography.headlineSmall)
                    Text("To ${destination?.name ?: route?.destinationName.orEmpty()} · ${formatDuration(route?.durationSeconds ?: 0.0)} remaining estimate", style = MaterialTheme.typography.bodySmall)
                }
            }
            Button(
                onClick = {
                    navigating = false
                    GuidanceState.stop()
                    context.stopService(Intent(context, my.muslimmaps.navigation.NavigationTrackingService::class.java))
                },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            ) { Text("End navigation") }
        }
        if (!navigating) Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 430.dp), shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Text("LaluMana", style = MaterialTheme.typography.titleLarge); Text("OpenStreetMap · Malaysia", style = MaterialTheme.typography.bodySmall) }
                    Text(
                        upcomingPrayer?.let { "Next ${it.first} · ${it.second.toLocalTime()}" } ?: "Detecting prayer time…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Box {
                        Button(onClick = { reportMenu = true }) { Text("＋ Report") }
                        DropdownMenu(expanded = reportMenu, onDismissRequest = { reportMenu = false }) {
                            listOf("Traffic jam", "Crash", "Flood", "Road hazard", "Road closure").forEach { type ->
                                DropdownMenuItem(text = { Text(type) }, onClick = {
                                    val point = reportPoint ?: location?.let { it.latitude to it.longitude }
                                    if (point != null) {
                                        val ttl = if (type == "Traffic jam") 30 * 60_000L else 4 * 60 * 60_000L
                                        reports = (reports.filter { it.expiresAt > System.currentTimeMillis() } + LocalTrafficReport(java.util.UUID.randomUUID().toString(), type, point.first, point.second, System.currentTimeMillis(), System.currentTimeMillis() + ttl))
                                        message = "$type reported at the selected point (saved on this device)"
                                    } else message = "Waiting for a GPS fix or long-press a map location first"
                                    reportMenu = false
                                })
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Where to?") },
                        placeholder = { Text("Enter destination") },
                        supportingText = { Text(if (location == null) "Getting your location…" else "Starting from your current location") },
                        singleLine = true,
                    )
                    Button(enabled = query.isNotBlank() && location != null && !searching, onClick = ::searchAndPlan) {
                        Text(if (searching) "…" else "Go")
                    }
                }
                destination?.let { target ->
                    Text("Route to ${target.name}", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    if (routeLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (routeAlternatives.isEmpty() && !routeLoading) {
                        Button(enabled = location != null, onClick = {
                            scope.launch {
                                routeLoading = true; routeError = null
                                try {
                                    val (origin, options) = fetchRoutes(target)
                                    applyRouteOptions(origin, options)
                                } catch (error: Exception) { routeError = error.message ?: "Could not find route alternatives" }
                                finally { routeLoading = false }
                            }
                        }) { Text("Find route options") }
                    }
                    routeAlternatives.forEachIndexed { index, option ->
                        Card(
                            onClick = {
                                selectedRouteIndex = index
                                route = option
                                beginNavigation(option, index)
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selectedRouteIndex == index) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Route ${index + 1}${if (index == 0) " · Recommended" else ""}", style = MaterialTheme.typography.titleSmall)
                                    Text("${formatDuration(option.durationSeconds)} · ${formatDistance(option.distanceMeters)} · ${option.steps.size} turns", style = MaterialTheme.typography.bodySmall)
                                }
                                if (selectedRouteIndex == index) Text("Selected", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    routeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text("Community traffic reports · ${reports.count { it.expiresAt > System.currentTimeMillis() }} active · stored on this device")
                QiblaCard(location)
                Card { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Masjid & surau nearby", style = MaterialTheme.typography.titleMedium)
                    if (mosqueList.isEmpty()) Text("Finding mapped prayer places…")
                    mosqueList.take(5).forEach { place ->
                        TextButton(onClick = { map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(place.latitude, place.longitude), 16.0)) }) {
                            Text("${place.name} · ${if (place.distanceMeters < 1000) "${place.distanceMeters} m" else "%.1f km".format(place.distanceMeters / 1000.0)}")
                        }
                    }
                } }
                if (today?.isFailure == true) Text("JAKIM time unavailable · ${today?.exceptionOrNull()?.localizedMessage.orEmpty()}", style = MaterialTheme.typography.labelSmall)
                Text("Map © OpenStreetMap contributors · map tiles by OpenFreeMap. Traffic reports are local to this phone until LaluMana sync is added.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun searchOpenMap(query: String): Triple<Double, Double, String> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val connection = URL("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=1&countrycodes=my").openConnection() as HttpURLConnection
    connection.connectTimeout = 8000; connection.readTimeout = 8000
    connection.setRequestProperty("User-Agent", "LaluMana/0.3 Android")
    try {
        val arr = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
        if (arr.length() == 0) error("No place found")
        val item = arr.getJSONObject(0)
        return Triple(item.getString("lat").toDouble(), item.getString("lon").toDouble(), item.optString("display_name", query).take(100))
    } finally { connection.disconnect() }
}

private fun readReports(context: Context): List<LocalTrafficReport> = runCatching {
    val array = JSONArray(context.getSharedPreferences(TRAFFIC_PREFS, 0).getString(REPORTS_KEY, "[]"))
    (0 until array.length()).map { i -> array.getJSONObject(i).let { LocalTrafficReport(it.getString("id"), it.getString("type"), it.getDouble("lat"), it.getDouble("lon"), it.getLong("created"), it.getLong("expires")) } }.filter { it.expiresAt > System.currentTimeMillis() }
}.getOrDefault(emptyList())

private fun saveReports(context: Context, reports: List<LocalTrafficReport>) {
    val now = System.currentTimeMillis()
    val array = JSONArray()
    reports.filter { it.expiresAt > now }.forEach { array.put(JSONObject().put("id", it.id).put("type", it.type).put("lat", it.latitude).put("lon", it.longitude).put("created", it.createdAt).put("expires", it.expiresAt)) }
    context.getSharedPreferences(TRAFFIC_PREFS, 0).edit().putString(REPORTS_KEY, array.toString()).apply()
}

private fun nextPrayerTime(today: PrayerDay, tomorrow: PrayerDay?, date: LocalDate, now: ZonedDateTime): Pair<String, ZonedDateTime>? {
    listOf("Subuh" to today.subuh, "Zohor" to today.zohor, "Asar" to today.asar, "Maghrib" to today.maghrib, "Isyak" to today.isyak)
        .firstOrNull { runCatching { now.toLocalTime().isBefore(LocalTime.parse(it.second)) }.getOrDefault(false) }
        ?.let { return it.first to date.atTime(LocalTime.parse(it.second)).atZone(MALAYSIA_ZONE) }
    val fajr = tomorrow?.subuh ?: return null
    return "Subuh" to date.plusDays(1).atTime(LocalTime.parse(fajr)).atZone(MALAYSIA_ZONE)
}

private fun haversineMeters(a: RoutePoint, b: RoutePoint): Float {
    val radius = 6_371_000.0
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val deltaLat = lat2 - lat1
    val deltaLon = Math.toRadians(b.longitude - a.longitude)
    val h = kotlin.math.sin(deltaLat / 2) * kotlin.math.sin(deltaLat / 2) +
        kotlin.math.cos(lat1) * kotlin.math.cos(lat2) * kotlin.math.sin(deltaLon / 2) * kotlin.math.sin(deltaLon / 2)
    return (2 * radius * kotlin.math.asin(kotlin.math.sqrt(h))).toFloat()
}

private fun RouteStep.geometryIndex(geometry: List<RoutePoint>): Int =
    geometry.indices.minByOrNull { haversineMeters(point, geometry[it]) } ?: 0

private fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m" else "%.1f km".format(meters / 1000.0)

private fun formatDuration(seconds: Double): String {
    val minutes = (seconds / 60).toInt().coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} hr ${minutes % 60} min"
}

private fun hasLocation(context: Context) = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
private fun lastLocation(context: Context): Location? = runCatching {
    if (!hasLocation(context)) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
    listOf("gps", "network", "passive").mapNotNull(manager::getLastKnownLocation).maxByOrNull { it.time }
}.getOrNull()
