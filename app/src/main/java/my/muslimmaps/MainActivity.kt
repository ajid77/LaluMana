package my.muslimmaps

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.analytics.TripAnalyticsJournal
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.OsrmRoutingRepository
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.places.GoogleHybridSearchEngine
import my.muslimmaps.places.HybridPlaceCandidate
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.report.CommunityHazardRepository
import my.muslimmaps.report.RoadHazardSubType
import my.muslimmaps.report.RoadHazardType
import my.muslimmaps.ui.RightAlignedHazardBarsOverlay
import my.muslimmaps.ui.TripSynopsisCompactCard
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GuidanceState.refreshAutoDayNightTheme(this)
        setContent {
            LaluManaMainScreen()
        }
    }
}

@Composable
private fun LaluManaMainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guidance by GuidanceState.state.collectAsState()

    val routingRepo = remember { OsrmRoutingRepository() }
    val originPoint by remember { mutableStateOf(RoutePoint(3.1390, 101.6869)) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<HybridPlaceCandidate>>(emptyList()) }
    var candidateRoutes by remember { mutableStateOf<List<RoutePlan>>(emptyList()) }
    var selectedRoute by remember { mutableStateOf<RoutePlan?>(null) }
    var selectedDest by remember { mutableStateOf<NavigationDestination?>(null) }
    var showHazardMenu by remember { mutableStateOf(false) }
    var expandedHazardCategory by remember { mutableStateOf<RoadHazardType?>(null) }

    LaunchedEffect(guidance.mapVisualTheme) {
        GuidanceState.refreshAutoDayNightTheme(context)
        while (true) {
            delay(60_000L)
            GuidanceState.refreshAutoDayNightTheme(context)
        }
    }

    LaunchedEffect(guidance.isNavigating) {
        while (guidance.isNavigating) {
            delay(3_000L)
            val plan = guidance.route ?: continue
            GuidanceState.updateTelemetry(
                deltaDistanceMeters = 28.0,
                deltaMovingSeconds = 3L,
                deltaElapsedSeconds = 3L,
                speedKmh = 36.0,
                currentPoint = plan.geometry.firstOrNull(),
            )
        }
    }

    val mapStyleJson = remember(guidance.isDarkMapEffective) {
        buildOsmRasterStyleJson(isDark = guidance.isDarkMapEffective)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    getMapAsync { map ->
                        map.setStyle(Style.Builder().fromJson(mapStyleJson))
                        map.cameraPosition = CameraPosition.Builder()
                            .target(LatLng(originPoint.latitude, originPoint.longitude))
                            .zoom(13.5)
                            .build()
                    }
                }
            },
            update = { mapView ->
                mapView.getMapAsync { map ->
                    map.setStyle(Style.Builder().fromJson(mapStyleJson))
                }
            },
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFFFFDF7),
                border = BorderStroke(1.5.dp, Color(0xFF475569)),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = PrayerScheduleHelper.currentZoneLabel(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (guidance.isDarkMapEffective) Color(0xFF1E293B) else Color(0xFFE0F2FE),
                        border = BorderStroke(1.2.dp, Color(0xFF334155)),
                        modifier = Modifier.clickable {
                            GuidanceState.cycleMapVisualTheme(context)
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (guidance.isDarkMapEffective) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                                contentDescription = null,
                                tint = if (guidance.isDarkMapEffective) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = guidance.mapVisualTheme.labelMs,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (guidance.isDarkMapEffective) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFFFFDF7),
                border = BorderStroke(1.5.dp, Color(0xFF475569)),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = Color(0xFF475569))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { q ->
                            searchQuery = q
                            if (q.trim().length >= 2) {
                                scope.launch {
                                    searchResults = GoogleHybridSearchEngine.searchMalaysiaHybrid(
                                        context = context,
                                        query = q,
                                        origin = originPoint,
                                    )
                                }
                            } else {
                                searchResults = emptyList()
                            }
                        },
                        singleLine = true,
                        placeholder = { Text("Cari destinasi di Malaysia...") },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (searchResults.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFFFDF7),
                    border = BorderStroke(1.5.dp, Color(0xFF475569)),
                    shadowElevation = 8.dp,
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (hit in searchResults.take(4)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        searchResults = emptyList()
                                        searchQuery = hit.title
                                        val dest = NavigationDestination(
                                            name = hit.title,
                                            latitude = hit.latitude,
                                            longitude = hit.longitude,
                                            subtitle = hit.subtitle,
                                        )
                                        selectedDest = dest
                                        scope.launch {
                                            val routes = withContext(Dispatchers.IO) {
                                                routingRepo.routes(
                                                    context = context,
                                                    start = originPoint,
                                                    end = RoutePoint(hit.latitude, hit.longitude),
                                                    destinationName = hit.title,
                                                )
                                            }
                                            candidateRoutes = routes
                                            selectedRoute = routes.firstOrNull()
                                        }
                                    }
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (hit.subtitle.isNotBlank()) {
                                        Text(hit.subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                                    }
                                }
                                hit.distanceMeters?.let {
                                    Text(String.format(Locale.US, "%.1f km", it / 1000.0), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedDest != null && candidateRoutes.isNotEmpty() && !guidance.isNavigating && guidance.completedTripSynopsis == null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 18.dp, end = 88.dp)
                    .widthIn(max = 360.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFFFFDF7),
                border = BorderStroke(1.8.dp, Color(0xFF475569)),
                shadowElevation = 10.dp,
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Cadangan ke ${selectedDest!!.name}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                    )
                    for (r in candidateRoutes.take(3)) {
                        val active = selectedRoute?.id == r.id
                        val min = (r.effectiveDurationSeconds / 60.0).toInt().coerceAtLeast(1)
                        val km = r.distanceMeters / 1000.0
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) Color(0xFFDBEAFE) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.3.dp, if (active) Color(0xFF1D4ED8) else Color(0xFFCBD5E1)),
                            modifier = Modifier.fillMaxWidth().clickable { selectedRoute = r },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(r.routeBadge, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                Text(String.format(Locale.US, "%d min • %.1f km", min, km), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val chosen = selectedRoute ?: candidateRoutes.first()
                                GuidanceState.startNavigation(
                                    context = context,
                                    destination = selectedDest!!,
                                    selectedRoute = chosen,
                                    allCandidates = candidateRoutes,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mula", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                selectedDest = null
                                candidateRoutes = emptyList()
                            },
                        ) {
                            Text("Batal")
                        }
                    }
                }
            }
        }

        if (guidance.isNavigating) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 18.dp, end = 88.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFFFFDF7),
                border = BorderStroke(1.8.dp, Color(0xFF475569)),
                shadowElevation = 10.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = guidance.destination?.name ?: "Navigasi",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f km • %d min", guidance.totalDistanceMeters / 1000.0, (guidance.elapsedDurationSeconds / 60L).coerceAtLeast(1L)),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569),
                        )
                    }
                    Button(
                        onClick = {
                            val syn = GuidanceState.confirmArrivalAndBuildSynopsis(context)
                            if (syn != null) {
                                TripAnalyticsJournal.recordCompletedTrip(context, syn, guidance.musafirModeId)
                            }
                        },
                    ) {
                        Text("Tamat & Sinopsis", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (showHazardMenu) {
            RightAlignedHazardBarsOverlay(
                expandedCategory = expandedHazardCategory,
                onToggleCategory = { cat ->
                    expandedHazardCategory = if (expandedHazardCategory == cat) null else cat
                },
                onSelectHazard = { cat, sub ->
                    CommunityHazardRepository.submitReport(
                        context = context,
                        hazardType = cat,
                        subType = sub,
                        latitude = originPoint.latitude,
                        longitude = originPoint.longitude,
                    )
                    GuidanceState.recordReportedHazard(cat, sub)
                    showHazardMenu = false
                    expandedHazardCategory = null
                    val label = sub?.labelMs?.let { "${cat.titleMs} ($it)" } ?: cat.titleMs
                    Toast.makeText(context, "Laporan direkodkan: $label", Toast.LENGTH_SHORT).show()
                },
                onDismiss = {
                    showHazardMenu = false
                    expandedHazardCategory = null
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 86.dp),
            )
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFFEF3C7),
            border = BorderStroke(2.dp, Color(0xFFB45309)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 18.dp)
                .clickable {
                    showHazardMenu = !showHazardMenu
                    if (!showHazardMenu) expandedHazardCategory = null
                },
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Outlined.Warning, contentDescription = "Lapor", tint = Color(0xFFB45309))
                Text("LAPOR", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
            }
        }

        guidance.completedTripSynopsis?.let { synopsis ->
            TripSynopsisCompactCard(
                context = context,
                synopsis = synopsis,
                onClose = { GuidanceState.dismissTripSynopsis() },
            )
        }
    }
}

private fun buildOsmRasterStyleJson(isDark: Boolean): String {
    val tileUrl = if (isDark) {
        "https://a.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png"
    } else {
        "https://a.basemaps.cartocdn.com/light_all/{z}/{x}/{y}.png"
    }
    return "{
  "version": 8,
  "sources": {
    "osm": {
      "type": "raster",
      "tiles": ["$tileUrl"],
      "tileSize": 256
    }
  },
  "layers": [
    {
      "id": "osm-layer",
      "type": "raster",
      "source": "osm"
    }
  ]
}"
}
