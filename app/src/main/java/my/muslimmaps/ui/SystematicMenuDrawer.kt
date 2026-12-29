package my.muslimmaps.ui

import my.muslimmaps.BuildConfig

import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.location.Location
import kotlinx.coroutines.launch
import my.muslimmaps.analytics.TripAnalyticsJournal
import my.muslimmaps.backup.SettingsBackupManager
import my.muslimmaps.backup.SupabaseCloudBackupRepository
import my.muslimmaps.car.CarAutoReadiness
import my.muslimmaps.report.SupabaseCommunityReportRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import my.muslimmaps.offline.DownloadedOfflinePackInfo
import my.muslimmaps.offline.MalaysiaOfflineMapManager
import my.muslimmaps.navigation.HabitualRouteManager
import my.muslimmaps.navigation.MalaysiaRouteProfile
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.places.GoogleHybridSearchEngine
import my.muslimmaps.places.OsmPrayerPoiContributor
import my.muslimmaps.places.PrivatePlacesRepository
import my.muslimmaps.traffic.GoogleRoutesV2Client
import my.muslimmaps.places.SearchHistoryRepository
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.safety.SafetyAlertCategory
import my.muslimmaps.update.GitHubReleaseInfo
import my.muslimmaps.update.GitHubReleaseUpdater
import java.util.Locale
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.DoaSettings
import my.muslimmaps.navigation.DoaTriggerMode
import my.muslimmaps.navigation.FamousMaleQari
import my.muslimmaps.navigation.AppUiDarkMode
import my.muslimmaps.navigation.MapVisualTheme
import my.muslimmaps.navigation.UnplottedRoadLearner
import my.muslimmaps.navigation.NavAudioMode
import my.muslimmaps.prayer.MusafirPrayerMode
import my.muslimmaps.prayer.MusafirTravelPrefs

/**
 * Petikan ikonik LaluMana? di bahagian bawah skrin dalam fon kecil & italic:
 * "Ijazah terbaik datangnya dari jalanan"
 */
@Composable
fun IconicStreetQuoteText(
    modifier: Modifier = Modifier,
    textColor: Color = Color(0xFF374151),
) {
    Text(
        text = "\"Ijazah terbaik datangnya dari jalanan\"",
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.Medium,
        color = textColor,
        textAlign = TextAlign.Center,
        softWrap = true,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Ikon Tiga Line Mini (Mini Hamburger Menu Button) di penjuru atas kiri skrin.
 */
@Composable
fun MiniThreeLineMenuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.4.dp, Color(0xFF059669)),
        tonalElevation = 5.dp,
        shadowElevation = 7.dp,
        modifier = modifier.size(38.dp),
    ) {
        val barColor = MaterialTheme.colorScheme.primary
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(18.dp)) {
                val w = size.width
                val h = size.height
                val strokePx = 2.3.dp.toPx()
                drawLine(
                    color = barColor,
                    start = Offset(w * 0.14f, h * 0.24f),
                    end = Offset(w * 0.86f, h * 0.24f),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = barColor,
                    start = Offset(w * 0.14f, h * 0.50f),
                    end = Offset(w * 0.86f, h * 0.50f),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = barColor,
                    start = Offset(w * 0.14f, h * 0.76f),
                    end = Offset(w * 0.86f, h * 0.76f),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/**
 * Panel Menu Utama Sistematik (dibuka melalui Ikon Tiga Line Mini di penjuru atas kiri):
 * Menyusun semua menu & sub-menu secara kemas kepada 3 bahagian utama:
 * 1. "Tetapan"
 * 2. "Perjalanan"
 * 3. "Perihal aplikasi"
 */
@Composable
fun SystematicMiniMenuDrawer(
    screenAlwaysOn: Boolean,
    onToggleScreenAlwaysOn: (Boolean) -> Unit,
    liveTrafficOn: Boolean,
    onToggleLiveTraffic: (Boolean) -> Unit,
    uiDarkMode: AppUiDarkMode = AppUiDarkMode.AUTO_NIGHT,
    onSelectUiDarkMode: (AppUiDarkMode) -> Unit = {},
    mapTheme: MapVisualTheme = MapVisualTheme.AUTO_DAY_NIGHT,
    onSelectMapTheme: (MapVisualTheme) -> Unit = {},
    routeProfile: MalaysiaRouteProfile = MalaysiaRouteProfile.PRACTICAL_FAST,
    onSelectRouteProfile: (MalaysiaRouteProfile) -> Unit = {},
    onOpenFavouritesDialog: () -> Unit = {},
    onOpenPrivatePlacesDialog: () -> Unit = {},
    onOpenContributeOsmPoi: () -> Unit = {},
    onEnableSatellitePinDrop: () -> Unit = {},
    onOpenPrayerScheduleDialog: () -> Unit = {},
    onOpenAndroidAutoSetup: () -> Unit,
    musafirMode: MusafirPrayerMode,
    musafirDistanceKm: Int,
    manualMusafirOverride: Boolean,
    musafirOptInEnabled: Boolean = false,
    onUpdateMusafirConfig: (MusafirPrayerMode, Int, Boolean, Boolean) -> Unit,
    doaSettings: DoaSettings,
    onUpdateDoaSettings: (DoaSettings) -> Unit,
    audioMode: NavAudioMode,
    onUpdateAudioMode: (NavAudioMode) -> Unit,
    showMosqueIconUnderSearch: Boolean,
    onToggleShowMosqueIconUnderSearch: (Boolean) -> Unit,
    onQuickTriggerNearbyMosques: () -> Unit,
    currentGpsLocation: Location? = null,
    onRequestSaveBackupFile: () -> Unit = {},
    onRequestRestoreBackupFile: () -> Unit = {},
    onFoundGitHubRelease: (GitHubReleaseInfo) -> Unit = {},
    onStatusBannerMessage: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val autoReady = remember { CarAutoReadiness.inspect(context).isReadyForCar }

    // Kawalan kembang/lipat kategori utama & sub-menu supaya tersusun rapi dan tidak berserabut
    var expandTetapan by remember { mutableStateOf(true) }
    var expandPerjalanan by remember { mutableStateOf(true) }
    var expandPerihal by remember { mutableStateOf(false) }

    val drawerScope = rememberCoroutineScope()
    var openOfflineMapSub by remember { mutableStateOf(false) }
    var openGoogleSearchSub by remember { mutableStateOf(false) }
    var openRouteProfileSub by remember { mutableStateOf(false) }
    var openSafetyRepoSub by remember { mutableStateOf(false) }
    var openUnplottedRoadsSub by remember { mutableStateOf(false) }
    var requiredRoadPasses by remember { mutableIntStateOf(UnplottedRoadLearner.getRequiredPasses(context)) }
    var learnedRoadsTotal by remember { mutableIntStateOf(UnplottedRoadLearner.readLocalLearnedRoads(context).size) }
    var verifiedRoadsTotal by remember { mutableIntStateOf(UnplottedRoadLearner.loadAllVerifiedCommunityRoads(context).size) }
    var openBackupSub by remember { mutableStateOf(false) }

    var nativeGoogleOn by remember { mutableStateOf(GoogleHybridSearchEngine.isNativeGoogleGeocoderEnabled(context)) }
    var googleApiKeyDraft by remember { mutableStateOf(GoogleHybridSearchEngine.readGoogleApiKey(context)) }
    var totalSafetyAlerts by remember { mutableIntStateOf(MalaysiaSafetyAlertRepository.loadAllActiveAlerts(context).size) }
    var pendingAlertContrib by remember { mutableIntStateOf(MalaysiaSafetyAlertRepository.pendingContributionCount(context)) }
    var syncingGitHubAlerts by remember { mutableStateOf(false) }
    var newAlertTitleDraft by remember { mutableStateOf("") }
    var newAlertSpeedDraft by remember { mutableStateOf("90") }
    var favCount by remember { mutableIntStateOf(FavouritePlacesRepository.readAll(context).size) }
    var privateCount by remember { mutableIntStateOf(PrivatePlacesRepository.readAll(context).size) }
    var osmPoiCount by remember { mutableIntStateOf(OsmPrayerPoiContributor.readAll(context).size) }
    var osmPoiPending by remember { mutableIntStateOf(OsmPrayerPoiContributor.pendingCount(context)) }
    var openOsmPoiContribSub by remember { mutableStateOf(false) }
    var syncingOsmPoiNotes by remember { mutableStateOf(false) }
    var habitualCount by remember { mutableIntStateOf(HabitualRouteManager.readAll(context).size) }
    var openMusafirSub by remember { mutableStateOf(false) }
    var openDoaSub by remember { mutableStateOf(false) }
    var openAudioSub by remember { mutableStateOf(false) }
    var openTripStudySub by remember { mutableStateOf(false) }

    var offlineMosqueCount by remember { mutableIntStateOf(MalaysiaOfflineMapManager.readOfflineMosqueCount(context)) }
    var offlinePacks by remember { mutableStateOf<List<DownloadedOfflinePackInfo>>(emptyList()) }
    var offlineDownloading by remember { mutableStateOf(false) }
    var offlineProgressPct by remember { mutableIntStateOf(0) }
    var offlineProgressNote by remember { mutableStateOf("") }

    var historyCount by remember { mutableIntStateOf(SearchHistoryRepository.readAll(context).size) }
    var studyEmailDraft by remember { mutableStateOf(TripAnalyticsJournal.readRecipientEmail(context)) }
    var todayStudySummary by remember { mutableStateOf(TripAnalyticsJournal.summarizeToday(context)) }
    var monthStudySummary by remember { mutableStateOf(TripAnalyticsJournal.summarizeCurrentMonth(context)) }

    var autoCheckRelease by remember { mutableStateOf(GitHubReleaseUpdater.isAutoCheckEnabled(context)) }
    var checkingReleaseNow by remember { mutableStateOf(false) }
    var releaseCheckStatus by remember { mutableStateOf("") }

    LaunchedEffect(openOfflineMapSub) {
        if (openOfflineMapSub) {
            offlineMosqueCount = MalaysiaOfflineMapManager.readOfflineMosqueCount(context)
            MalaysiaOfflineMapManager.listDownloadedMapPacks(context) { packs -> offlinePacks = packs }
        }
    }

    var distanceDraft by remember(musafirDistanceKm) { mutableStateOf(musafirDistanceKm.toString()) }
    var doaKmDraft by remember(doaSettings.minDistanceKm) { mutableStateOf(doaSettings.minDistanceKm.toString()) }
    var previewTts by remember { mutableStateOf<TextToSpeech?>(null) }

    val previewAudioAttrs = remember {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    DisposableEffect(Unit) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                previewTts = instance
            }
        }
        onDispose {
            DoaKenderaanManager.stopActivePlayback()
            instance?.stop()
            instance?.shutdown()
        }
    }

    BackHandler(onBack = onDismiss)

    Box(modifier = Modifier.fillMaxSize()) {
        // Latar gelap separuh lutsinar di sebelah kanan (ketik luar untuk tutup menu)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
        )

        // Panel Drawer Sistematik di sebelah kiri skrin
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxHeight()
                .fillMaxWidth(0.88f)
                .widthIn(max = 370.dp),
            shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp,
            shadowElevation = 18.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                // Pengepala Drawer
                Surface(
                    color = Color(0xFF064E3B),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Menu LaluMana?",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                softWrap = true,
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} | Peta Auto Siang/Malam, Bar Amaran Pastel & Kajian Laluan",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA7F3D0),
                                softWrap = true,
                            )
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "Tutup",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Senarai 3 Kategori Utama yang Boleh Discroll
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // =====================================================
                    // 1. KATEGORI: "Tetapan"
                    // =====================================================
                    MenuSectionCard(
                        sectionTitle = "Tetapan",
                        sectionSubtitle = "Android Auto, Paparan Skrin & Trafik",
                        expanded = expandTetapan,
                        onToggleExpand = { expandTetapan = !expandTetapan },
                    ) {
                        // Sub-menu 1.1: Aktifkan Android Auto ~ Deskripsi ringkas
                        Surface(
                            onClick = onOpenAndroidAutoSetup,
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Aktifkan Android Auto",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true,
                                    )
                                    Text(
                                        text = "Pancar peta 3D, waktu solat & trafik langsung terus ke skrin kereta anda.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        softWrap = true,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (autoReady) Color(0xFFD1FAE5) else Color(0xFFFEF3C7),
                                ) {
                                    Text(
                                        text = if (autoReady) "Sedia" else "Setup",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (autoReady) Color(0xFF065F46) else Color(0xFFB45309),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        // Sub-menu 1.2: Skrin sentiasa ON - On/Off
                        Surface(
                            onClick = { onToggleScreenAlwaysOn(!screenAlwaysOn) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Skrin sentiasa ON (${if (screenAlwaysOn) "On" else "Off"})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true,
                                    )
                                    Text(
                                        text = "Kekalkan skrin telefon menyala ketika mod navigasi aktif.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        softWrap = true,
                                    )
                                }
                                Switch(
                                    checked = screenAlwaysOn,
                                    onCheckedChange = onToggleScreenAlwaysOn,
                                )
                            }
                        }

                        // Sub-menu 1.2a: Mod Gelap Aplikasi & Peta Malam Mesra Mata (v2.5)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Text(
                                    text = "Mod Gelap Aplikasi & Peta Malam",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = true,
                                )
                                Text(
                                    text = "Mod Auto bertukar secara automatik ke Paparan Gelap & Peta Malam Terang apabila masuk Maghrib hingga Syuruk.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    softWrap = true,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        AppUiDarkMode.AUTO_NIGHT to "Auto Malam",
                                        AppUiDarkMode.ALWAYS_DARK to "Gelap",
                                        AppUiDarkMode.ALWAYS_LIGHT to "Cerah",
                                    ).forEach { (dMode, dLabel) ->
                                        val chosen = uiDarkMode == dMode
                                        Surface(
                                            onClick = { onSelectUiDarkMode(dMode) },
                                            shape = RoundedCornerShape(9.dp),
                                            color = if (chosen) Color(0xFF065F46) else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, if (chosen) Color(0xFF34D399) else MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = dLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (chosen) Color.White else MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Sub-menu 1.2b: Tema Peta OpenStreetMap (Ala Vela Maps + Satelit OSM)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            @OptIn(ExperimentalLayoutApi::class)
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Text(
                                    text = "Tema Peta Navigasi",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = true,
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MapVisualTheme.entries.forEach { tOpt ->
                                        val chosen = mapTheme == tOpt
                                        Surface(
                                            onClick = { onSelectMapTheme(tOpt) },
                                            shape = RoundedCornerShape(9.dp),
                                            color = if (chosen) Color(0xFF065F46) else Color.White,
                                            border = BorderStroke(1.dp, if (chosen) Color(0xFF065F46) else Color(0xFFA7F3D0)),
                                        ) {
                                            Text(
                                                text = tOpt.shortBadge.removePrefix("Peta: "),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (chosen) Color.White else Color(0xFF065F46),
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 10.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Sub-menu 1.3: Trafik Live: ON ~ default ON
                        Surface(
                            onClick = { onToggleLiveTraffic(!liveTrafficOn) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (liveTrafficOn) "Trafik Live: ON" else "Trafik Live: OFF",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (liveTrafficOn) Color(0xFF065F46) else MaterialTheme.colorScheme.onSurface,
                                        softWrap = true,
                                    )
                                    Text(
                                        text = "Papar jalur kesesakan jalan raya & insiden masa nyata (Lalai: ON).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        softWrap = true,
                                    )
                                }
                                Switch(
                                    checked = liveTrafficOn,
                                    onCheckedChange = onToggleLiveTraffic,
                                )
                            }
                        }

                        SubMenuAccordionItem(
                            title = "Data Masjid & Surau Luar Talian",
                            valueSummary = "$offlineMosqueCount Masjid/Surau offline",
                            expanded = openOfflineMapSub,
                            onToggle = { openOfflineMapSub = !openOfflineMapSub },
                        ) {
                            Text(
                                text = "Segerakkan pangkalan data lengkap Masjid, Surau & Musolla (termasuk surau taman & R&R) untuk carian tanpa internet.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF065F46),
                                softWrap = true,
                            )
                            if (offlineDownloading) {
                                LinearProgressIndicator(
                                    progress = { (offlineProgressPct / 100f).coerceIn(0.02f, 1f) },
                                    color = Color(0xFF059669),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(offlineProgressNote, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF065F46), softWrap = true)
                            } else if (offlineProgressNote.isNotBlank()) {
                                Text(offlineProgressNote, style = MaterialTheme.typography.labelSmall, color = Color(0xFF047857), softWrap = true)
                            }
                            if (currentGpsLocation != null) {
                                Button(
                                    enabled = !offlineDownloading,
                                    onClick = {
                                        val gpsPreset = MalaysiaOfflineMapManager.buildCurrentGpsRadiusPreset(currentGpsLocation.latitude, currentGpsLocation.longitude, 35.0)
                                        offlineDownloading = true
                                        offlineProgressPct = 5
                                        offlineProgressNote = "Menyegerak Masjid/Surau & Peta 35 km sekitar GPS..."
                                        MalaysiaOfflineMapManager.downloadOfflineRegionAndMosques(
                                            context = context,
                                            preset = gpsPreset,
                                            theme = mapTheme,
                                            onProgress = { pct, txt -> offlineProgressPct = pct; offlineProgressNote = txt },
                                            onFinished = { _, msg ->
                                                offlineDownloading = false
                                                offlineProgressNote = msg
                                                offlineMosqueCount = MalaysiaOfflineMapManager.readOfflineMosqueCount(context)
                                                onStatusBannerMessage(msg)
                                                MalaysiaOfflineMapManager.listDownloadedMapPacks(context) { offlinePacks = it }
                                            },
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Muat Turun Sekitar GPS Semasa (35 km + Semua Surau)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, softWrap = true)
                                }
                            }
                            MalaysiaOfflineMapManager.presets.forEach { preset ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(preset.titleMs, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF064E3B), softWrap = true)
                                        Text(preset.subtitleMs, style = MaterialTheme.typography.labelSmall, color = Color(0xFF4B5563), softWrap = true)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilledTonalButton(
                                                enabled = !offlineDownloading,
                                                onClick = {
                                                    offlineDownloading = true
                                                    offlineProgressPct = 3
                                                    offlineProgressNote = "Memulakan muat turun ${preset.titleMs}..."
                                                    MalaysiaOfflineMapManager.downloadOfflineRegionAndMosques(
                                                        context = context,
                                                        preset = preset,
                                                        theme = mapTheme,
                                                        onProgress = { pct, txt -> offlineProgressPct = pct; offlineProgressNote = txt },
                                                        onFinished = { _, msg ->
                                                            offlineDownloading = false
                                                            offlineProgressNote = msg
                                                            offlineMosqueCount = MalaysiaOfflineMapManager.readOfflineMosqueCount(context)
                                                            onStatusBannerMessage(msg)
                                                            MalaysiaOfflineMapManager.listDownloadedMapPacks(context) { offlinePacks = it }
                                                        },
                                                    )
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("Peta + Masjid", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                enabled = !offlineDownloading,
                                                onClick = {
                                                    offlineDownloading = true
                                                    offlineProgressPct = 40
                                                    offlineProgressNote = "Menyegerak semua Masjid & Surau OSM (${preset.titleMs})..."
                                                    drawerScope.launch {
                                                        val total = MalaysiaOfflineMapManager.syncOfflineMuslimPlacesForArea(
                                                            context, preset.minLat, preset.minLon, preset.maxLat, preset.maxLon
                                                        )
                                                        offlineDownloading = false
                                                        offlineMosqueCount = total
                                                        offlineProgressNote = "Selesai! $total Masjid, Surau & Musolla tersimpan secara offline."
                                                        onStatusBannerMessage(offlineProgressNote)
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("Segerak Masjid Sahaja", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                            if (offlinePacks.isNotEmpty()) {
                                offlinePacks.forEach { pack ->
                                    val mb = String.format(Locale.US, "%.1f MB", pack.completedBytes / (1024.0 * 1024.0))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${pack.title} ($mb)", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), softWrap = true)
                                        TextButton(onClick = {
                                            MalaysiaOfflineMapManager.deleteOfflinePack(context, pack.regionId) {
                                                MalaysiaOfflineMapManager.listDownloadedMapPacks(context) { offlinePacks = it }
                                            }
                                        }) {
                                            Text("Padam", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB91C1C))
                                        }
                                    }
                                }
                            }
                        }

                        SubMenuAccordionItem(
                            title = "Google Routes API v2 (Trafik Live) & Places",
                            valueSummary = when {
                                googleApiKeyDraft.trim().length >= 20 -> "Routes API v2 (Elak Jem) + Places Aktif"
                                nativeGoogleOn -> "Google Geocoder Aktif (Tanpa API Key)"
                                else -> "OSRM Sahaja (Percuma)"
                            },
                            expanded = openGoogleSearchSub,
                            onToggle = { openGoogleSearchSub = !openGoogleSearchSub },
                        ) {
                            var testingRoutesKey by remember { mutableStateOf(false) }
                            var routesTestResult by remember { mutableStateOf<String?>(null) }

                            Text(
                                text = "Masukkan kunci Google Cloud (Routes API + Places API) untuk mengaktifkan penghalaan elak jem masa nyata (TRAFFIC_AWARE_OPTIMAL), warna trafik Oren/Merah tepat di atas peta & carian lokasi hibrid.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF065F46),
                                softWrap = true,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Aktifkan Enjin Google Geocoder Peranti (Percuma)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = nativeGoogleOn,
                                    onCheckedChange = { enabled ->
                                        nativeGoogleOn = enabled
                                        GoogleHybridSearchEngine.setNativeGoogleGeocoderEnabled(context, enabled)
                                    },
                                )
                            }
                            OutlinedTextField(
                                value = googleApiKeyDraft,
                                onValueChange = { nextKey ->
                                    googleApiKeyDraft = nextKey
                                    routesTestResult = null
                                    GoogleHybridSearchEngine.saveGoogleApiKey(context, nextKey)
                                },
                                singleLine = true,
                                label = { Text("Google Routes v2 & Places API Key (BYOK)", style = MaterialTheme.typography.labelSmall) },
                                placeholder = { Text("AIzaSy... (Kosongkan jika guna OSRM percuma)", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (googleApiKeyDraft.trim().length >= 20) {
                                FilledTonalButton(
                                    enabled = !testingRoutesKey,
                                    onClick = {
                                        testingRoutesKey = true
                                        routesTestResult = "Menguji sambungan ke Google Routes API v2..."
                                        val samplePt = currentGpsLocation?.let { RoutePoint(it.latitude, it.longitude) }
                                        drawerScope.launch {
                                            val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                GoogleRoutesV2Client.testApiKeyConnection(googleApiKeyDraft, samplePt)
                                            }
                                            routesTestResult = res.fold(
                                                onSuccess = { msg ->
                                                    onStatusBannerMessage(msg)
                                                    msg
                                                },
                                                onFailure = { err ->
                                                    "Ralat API: ${err.localizedMessage ?: "Sila semak tetapan Routes API di Google Cloud"}"
                                                },
                                            )
                                            testingRoutesKey = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = if (testingRoutesKey) "Menguji Routes API v2..." else "Uji Sambungan Google Routes API v2",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            routesTestResult?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (msg.startsWith("Berjaya")) Color(0xFF065F46) else Color(0xFFB91C1C),
                                    softWrap = true,
                                )
                            }
                        }

                        SubMenuAccordionItem(
                            title = "Profil Laluan Praktikal & Laluan Kebiasaan",
                            valueSummary = "${routeProfile.shortChip} | $habitualCount Laluan Kebiasaan | $favCount Kesukaan",
                            expanded = openRouteProfileSub,
                            onToggle = { openRouteProfileSub = !openRouteProfileSub },
                        ) {
                            Text(
                                text = "Nota: Destinasi rutin yang mempunyai 'Laluan Kebiasaan' akan memintas (bypass) profil di bawah secara automatik sambil mengekalkan amaran Banjir/Jalan Tutup.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF92400E),
                                softWrap = true,
                            )
                            MalaysiaRouteProfile.entries.forEach { prof ->
                                val isSel = routeProfile == prof
                                Surface(
                                    onClick = { onSelectRouteProfile(prof) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) Color(0xFFDBEAFE) else Color.White,
                                    border = BorderStroke(1.2.dp, if (isSel) Color(0xFF1D4ED8) else Color(0xFFCBD5E1)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(9.dp)) {
                                        Text(prof.titleMs, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E3A8A))
                                        Text(prof.subtitleMs, style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569), softWrap = true)
                                    }
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    onDismiss()
                                    onOpenFavouritesDialog()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Urus Koleksi Lokasi Kesukaan ($favCount lokasi)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenPrivatePlacesDialog()
                                },
                                border = BorderStroke(1.2.dp, Color(0xFF6D28D9)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Lokasi Peribadi Saya ($privateCount persendirian)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF5B21B6))
                            }
                        }

                        SubMenuAccordionItem(
                            title = "Data AWAS/AES, Operasi & Kemalangan (GitHub)",
                            valueSummary = "$totalSafetyAlerts lokasi aktif | $pendingAlertContrib sumbangan belum dihantar",
                            expanded = openSafetyRepoSub,
                            onToggle = {
                                openSafetyRepoSub = !openSafetyRepoSub
                                totalSafetyAlerts = MalaysiaSafetyAlertRepository.loadAllActiveAlerts(context).size
                                pendingAlertContrib = MalaysiaSafetyAlertRepository.pendingContributionCount(context)
                            },
                        ) {
                            Text(
                                text = "Koordinat lalai Kamera AWAS/AES JPJ, Zon Operasi Polis & Blackspot Kemalangan dimuatkan secara automatik. Anda boleh menyegerak data terkini atau menghantar koordinat pengesahan ke repo GitHub ajid77/LaluMana.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF065F46),
                                softWrap = true,
                            )
                            FilledTonalButton(
                                enabled = !syncingGitHubAlerts,
                                onClick = {
                                    syncingGitHubAlerts = true
                                    drawerScope.launch {
                                        MalaysiaSafetyAlertRepository.syncLatestFromGitHubIfNeeded(context, force = true)
                                            .onSuccess { cnt ->
                                                totalSafetyAlerts = cnt
                                                onStatusBannerMessage("Berjaya menyegerak $cnt koordinat AWAS/Operasi/Blackspot dari GitHub!")
                                            }
                                            .onFailure {
                                                onStatusBannerMessage("Menggunakan $totalSafetyAlerts koordinat luar talian sedia ada.")
                                            }
                                        syncingGitHubAlerts = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (syncingGitHubAlerts) "Menyegerak dari GitHub..." else "Segerak Data Alert Terkini dari Repo GitHub",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            if (currentGpsLocation != null) {
                                OutlinedTextField(
                                    value = newAlertTitleDraft,
                                    onValueChange = { newAlertTitleDraft = it },
                                    singleLine = true,
                                    label = { Text("Nama Lokasi Alert Semasa (Pilihan)", style = MaterialTheme.typography.labelSmall) },
                                    placeholder = { Text("Cth: Kamera AWAS / Zon Speed Trap", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = newAlertSpeedDraft,
                                    onValueChange = { newAlertSpeedDraft = it.filter(Char::isDigit).take(3) },
                                    singleLine = true,
                                    label = { Text("Had Laju Lokasi Ini (km/j)", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    SafetyAlertCategory.entries.forEach { cat ->
                                        OutlinedButton(
                                            onClick = {
                                                val lim = newAlertSpeedDraft.toIntOrNull()?.takeIf { it in 20..130 }
                                                val brg = if (currentGpsLocation.hasBearing()) currentGpsLocation.bearing.toInt() else 0
                                                MalaysiaSafetyAlertRepository.addUserSafetyAlert(
                                                    context = context,
                                                    category = cat,
                                                    title = newAlertTitleDraft.ifBlank { cat.titleMs },
                                                    roadName = "GPS Semasa",
                                                    latitude = currentGpsLocation.latitude,
                                                    longitude = currentGpsLocation.longitude,
                                                    speedLimitKmh = lim,
                                                    bearingDeg = brg,
                                                )
                                                newAlertTitleDraft = ""
                                                totalSafetyAlerts = MalaysiaSafetyAlertRepository.loadAllActiveAlerts(context).size
                                                pendingAlertContrib = MalaysiaSafetyAlertRepository.pendingContributionCount(context)
                                                onStatusBannerMessage("Lokasi '${cat.shortBadge}' direkodkan pada GPS semasa!")
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("+ ${cat.shortBadge}", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    MalaysiaSafetyAlertRepository.launchSubmitContributionsToGitHubRepo(context)
                                        .onSuccess { onStatusBannerMessage(it) }
                                        .onFailure { onStatusBannerMessage(it.localizedMessage ?: "Tiada rekod baharu") }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Hantar Koordinat Alert & Undian ke Repo GitHub ($pendingAlertContrib)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = true,
                                )
                            }
                        }

                        SubMenuAccordionItem(
                            title = "Pembelajaran Jalan Baru Belum Dipetakan (3-5x)",
                            valueSummary = "$verifiedRoadsTotal laluan aktif ($learnedRoadsTotal jejak tempatan | Had ${requiredRoadPasses}x)",
                            expanded = openUnplottedRoadsSub,
                            onToggle = {
                                openUnplottedRoadsSub = !openUnplottedRoadsSub
                                learnedRoadsTotal = UnplottedRoadLearner.readLocalLearnedRoads(context).size
                                verifiedRoadsTotal = UnplottedRoadLearner.loadAllVerifiedCommunityRoads(context).size
                            },
                        ) {
                            Text(
                                text = "Apabila anda memandu di kawasan jalan baharu / taman belum dipetakan secara konsisten (3 hingga 5 kali), sistem mengesahkan laluan itu ke atas peta aplikasi & membolehkan ia dikongsi kepada semua pengguna.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = true,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(3, 4, 5).forEach { passesOpt ->
                                    val isSel = requiredRoadPasses == passesOpt
                                    Surface(
                                        onClick = {
                                            requiredRoadPasses = passesOpt
                                            UnplottedRoadLearner.setRequiredPasses(context, passesOpt)
                                            verifiedRoadsTotal = UnplottedRoadLearner.loadAllVerifiedCommunityRoads(context).size
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSel) Color(0xFF059669) else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, Color(0xFF059669)),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = "Sah ${passesOpt}x Lalu",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    UnplottedRoadLearner.launchSubmitVerifiedRoadsToGitHub(context)
                                        .onSuccess { onStatusBannerMessage(it) }
                                        .onFailure { onStatusBannerMessage(it.localizedMessage ?: "Belum ada laluan baharu") }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Kongsi Laluan Baru Terbukti ke Repo GitHub", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }

                        var accountInfo by remember { mutableStateOf(SupabaseCommunityReportRepository.currentAccountInfo(context)) }
                        var autoCloudBackup by remember { mutableStateOf(SupabaseCloudBackupRepository.isAutoBackupEnabled(context)) }
                        var lastCloudBackupMs by remember { mutableStateOf(SupabaseCloudBackupRepository.lastBackupEpochMs(context)) }
                        var cloudBusy by remember { mutableStateOf(false) }
                        val cloudScope = rememberCoroutineScope()

                        SubMenuAccordionItem(
                            title = "Akaun Google & Backup Awan",
                            valueSummary = if (accountInfo.isGoogleSignedIn) {
                                "Google: ${accountInfo.email ?: "Aktif"} · Auto-Sync ${if (autoCloudBackup) "ON" else "OFF"}"
                            } else {
                                "Mod Anonymous (Lalai) · Log masuk Google untuk auto-backup"
                            },
                            expanded = openBackupSub,
                            onToggle = { openBackupSub = !openBackupSub },
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (accountInfo.isGoogleSignedIn) Color(0xFFECFDF5) else Color(0xFFF3F4F6),
                                border = BorderStroke(
                                    1.dp,
                                    if (accountInfo.isGoogleSignedIn) Color(0xFF10B981) else Color(0xFFD1D5DB),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (accountInfo.isGoogleSignedIn) {
                                        Text(
                                            text = "Akaun Google: ${accountInfo.displayName ?: accountInfo.email ?: "Aktif"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF065F46),
                                        )
                                        accountInfo.email?.let { mail ->
                                            Text(
                                                text = mail,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF047857),
                                            )
                                        }
                                        val lastLabel = if (lastCloudBackupMs > 0L) {
                                            val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                                                .withZone(ZoneId.systemDefault())
                                            "Backup awan terakhir: ${fmt.format(Instant.ofEpochMilli(lastCloudBackupMs))}"
                                        } else {
                                            "Belum ada backup awan direkodkan."
                                        }
                                        Text(
                                            text = lastLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF374151),
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "Auto-Backup ke Supabase",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF111827),
                                            )
                                            Switch(
                                                checked = autoCloudBackup,
                                                onCheckedChange = { enabled ->
                                                    autoCloudBackup = enabled
                                                    SupabaseCloudBackupRepository.setAutoBackupEnabled(context, enabled)
                                                    if (enabled) {
                                                        SupabaseCloudBackupRepository.scheduleAutoBackup(context, delayMs = 500L)
                                                    }
                                                },
                                            )
                                        }
                                        Button(
                                            enabled = !cloudBusy,
                                            onClick = {
                                                cloudScope.launch {
                                                    cloudBusy = true
                                                    SupabaseCloudBackupRepository.uploadBackup(context)
                                                        .onSuccess {
                                                            lastCloudBackupMs = SupabaseCloudBackupRepository.lastBackupEpochMs(context)
                                                            onStatusBannerMessage(it)
                                                        }
                                                        .onFailure {
                                                            onStatusBannerMessage(it.localizedMessage ?: "Gagal muat naik backup awan.")
                                                        }
                                                    cloudBusy = false
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                if (cloudBusy) "Menyimpan..." else "Backup ke Awan Sekarang",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        OutlinedButton(
                                            enabled = !cloudBusy,
                                            onClick = {
                                                cloudScope.launch {
                                                    cloudBusy = true
                                                    SupabaseCloudBackupRepository.restoreLatestBackup(context)
                                                        .onSuccess { msg ->
                                                            lastCloudBackupMs = SupabaseCloudBackupRepository.lastBackupEpochMs(context)
                                                            onStatusBannerMessage(msg ?: "Backup awan dipulihkan.")
                                                        }
                                                        .onFailure {
                                                            onStatusBannerMessage(it.localizedMessage ?: "Gagal pulih backup awan.")
                                                        }
                                                    cloudBusy = false
                                                }
                                            },
                                            border = BorderStroke(1.2.dp, Color(0xFF1D4ED8)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                "Pulihkan Dari Awan",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF1D4ED8),
                                            )
                                        }
                                        TextButton(
                                            enabled = !cloudBusy,
                                            onClick = {
                                                cloudScope.launch {
                                                    cloudBusy = true
                                                    SupabaseCloudBackupRepository.signOutToAnonymous(context)
                                                        .onSuccess {
                                                            accountInfo = SupabaseCommunityReportRepository.currentAccountInfo(context)
                                                            onStatusBannerMessage(it)
                                                        }
                                                    cloudBusy = false
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                "Log Keluar (Kembali ke Mod Anonymous)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFB91C1C),
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "Mod Semasa: Anonymous (Laporan kekal tanpa nama)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF111827),
                                        )
                                        Text(
                                            text = "Log masuk Google secara pilihan untuk auto-save & restore tetapan, Rumah/Pejabat, tempat kegemaran, serta jurnal perjalanan bila tukar telefon.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF4B5563),
                                            softWrap = true,
                                        )
                                        Button(
                                            enabled = !cloudBusy,
                                            onClick = {
                                                cloudScope.launch {
                                                    cloudBusy = true
                                                    SupabaseCloudBackupRepository.signInWithGoogleAndSync(context)
                                                        .onSuccess {
                                                            accountInfo = SupabaseCommunityReportRepository.currentAccountInfo(context)
                                                            lastCloudBackupMs = SupabaseCloudBackupRepository.lastBackupEpochMs(context)
                                                            onStatusBannerMessage(it)
                                                        }
                                                        .onFailure {
                                                            onStatusBannerMessage(it.localizedMessage ?: "Log masuk Google dibatalkan atau gagal.")
                                                        }
                                                    cloudBusy = false
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                if (cloudBusy) "Menghubungkan Google..." else "Log Masuk Google (Auto-Backup)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color(0xFFE5E7EB))
                            Text(
                                text = "Simpan semua tetapan LaluMana? secara manual (Mod Musafir, Qari Doa, Rumah/Pejabat, Sejarah Carian & Jurnal Perjalanan):",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF374151),
                                softWrap = true,
                            )
                            Button(
                                onClick = onRequestSaveBackupFile,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF065F46)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Simpan Backup ke Storan Telefon (.json)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            FilledTonalButton(
                                onClick = {
                                    SettingsBackupManager.shareBackupFileQuick(context)
                                        .onSuccess { onStatusBannerMessage(it) }
                                        .onFailure { onStatusBannerMessage("Gagal berkongsi backup: ${it.localizedMessage}") }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Kongsi Backup (Google Drive / WhatsApp / Emel)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onRequestRestoreBackupFile,
                                border = BorderStroke(1.2.dp, Color(0xFF1D4ED8)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Restore (Pulihkan) Daripada Fail Backup", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                            }
                        }
                    }

                    // =====================================================
                    // 2. KATEGORI: "Perjalanan"
                    // =====================================================
                    MenuSectionCard(
                        sectionTitle = "Perjalanan",
                        sectionSubtitle = "Mod Musafir, Doa, Audio Amaran & Masjid",
                        expanded = expandPerjalanan,
                        onToggleExpand = { expandPerjalanan = !expandPerjalanan },
                    ) {
                        // Sub-menu 2.1: Tetapan Mod Musafir (Prinsip: Tiada Qasar jika bukan Mod Musafir; Pilihan apabila >= 2 Marhalah)
                        var fridayJumaatOn by remember { mutableStateOf(MusafirTravelPrefs.isFridayJumaatStopPreferred(context)) }
                        var fastingIftarOn by remember { mutableStateOf(MusafirTravelPrefs.isFastingIftarEnabled(context)) }
                        val summaryLabel = if (musafirOptInEnabled || manualMusafirOverride) {
                            "Musafir ON: ${musafirMode.shortTitle} (>= $musafirDistanceKm km)"
                        } else {
                            "Mukim: Solat Tamam Penuh (Qasar OFF)"
                        }

                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenPrayerScheduleDialog()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Lihat Jadual Waktu Solat, Imsak & Waktu Tamat (Zon Semasa)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                softWrap = true,
                            )
                        }

                        SubMenuAccordionItem(
                            title = "Tetapan Solat & Pilihan Mod Musafir",
                            valueSummary = summaryLabel,
                            expanded = openMusafirSub,
                            onToggle = { openMusafirSub = !openMusafirSub },
                        ) {
                            Text(
                                text = "Prinsip Asas: Solat Qasar TIDAK dilaksanakan selagi Mod Musafir dimatikan (lalai: Solat Tamam 4/3/2 rakaat). Apabila perjalanan >= $musafirDistanceKm km (2 Marhalah), pilihan Mod Musafir boleh diaktifkan.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF065F46),
                                softWrap = true,
                            )

                            val parsedMusafirKm = distanceDraft.filter { it.isDigit() }.toIntOrNull()?.coerceIn(40, 300) ?: 81

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Aktifkan Pilihan Mod Musafir (Qasar/Jamak) apabila >= $parsedMusafirKm km",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF064E3B),
                                    modifier = Modifier.weight(1f),
                                    softWrap = true,
                                )
                                Switch(
                                    checked = musafirOptInEnabled,
                                    onCheckedChange = { nextOptIn ->
                                        val targetMode = if (!nextOptIn && !manualMusafirOverride) {
                                            MusafirPrayerMode.MUKIM_TAMAM
                                        } else if (musafirMode == MusafirPrayerMode.MUKIM_TAMAM) {
                                            MusafirPrayerMode.JAMAK_TAKDIM
                                        } else {
                                            musafirMode
                                        }
                                        onUpdateMusafirConfig(targetMode, parsedMusafirKm, manualMusafirOverride, nextOptIn)
                                    },
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val next = (parsedMusafirKm - 1).coerceAtLeast(40)
                                        distanceDraft = next.toString()
                                        onUpdateMusafirConfig(musafirMode, next, manualMusafirOverride, musafirOptInEnabled)
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(34.dp),
                                ) { Text("-", fontWeight = FontWeight.Bold) }

                                OutlinedTextField(
                                    value = distanceDraft,
                                    onValueChange = { raw ->
                                        val clean = raw.filter { it.isDigit() }.take(3)
                                        distanceDraft = clean
                                        clean.toIntOrNull()?.let { v ->
                                            if (v in 40..300) {
                                                onUpdateMusafirConfig(musafirMode, v, manualMusafirOverride, musafirOptInEnabled)
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    label = { Text("Had Jarak 2 Marhalah", style = MaterialTheme.typography.labelSmall) },
                                    suffix = { Text("km") },
                                    modifier = Modifier.weight(1f),
                                )

                                OutlinedButton(
                                    onClick = {
                                        val next = (parsedMusafirKm + 1).coerceAtMost(300)
                                        distanceDraft = next.toString()
                                        onUpdateMusafirConfig(musafirMode, next, manualMusafirOverride, musafirOptInEnabled)
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(34.dp),
                                ) { Text("+", fontWeight = FontWeight.Bold) }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(81, 85, 90).forEach { preset ->
                                    Surface(
                                        onClick = {
                                            distanceDraft = preset.toString()
                                            onUpdateMusafirConfig(musafirMode, preset, manualMusafirOverride, musafirOptInEnabled)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (parsedMusafirKm == preset) Color(0xFF065F46) else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = if (preset == 81) "81 km (JAKIM)" else "$preset km",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (parsedMusafirKm == preset) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                                        )
                                    }
                                }
                            }

                            if (musafirOptInEnabled || manualMusafirOverride) {
                                listOf(
                                    Triple(MusafirPrayerMode.JAMAK_TAKDIM, "Jamak Takdim + Qasar", "Gabung di waktu pertama & Qasar (2+2 / 3+2)"),
                                    Triple(MusafirPrayerMode.JAMAK_TAKHIR, "Jamak Takhir + Qasar", "Tangguh ke waktu kedua & Qasar (tiada henti awal)"),
                                    Triple(MusafirPrayerMode.SOLAT_BIASA, "Ikut Waktu + Qasar", "Singgah setiap waktu masuk dengan Qasar 2 rakaat"),
                                ).forEach { (mItem, mTitle, mDesc) ->
                                    val picked = musafirMode == mItem
                                    Surface(
                                        onClick = { onUpdateMusafirConfig(mItem, parsedMusafirKm, manualMusafirOverride, true) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (picked) Color(0xFFD1FAE5) else Color.White,
                                        border = BorderStroke(1.2.dp, if (picked) Color(0xFF059669) else MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                            Text(mTitle, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF064E3B), softWrap = true)
                                            Text(mDesc, style = MaterialTheme.typography.labelSmall, color = Color(0xFF374151), softWrap = true)
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Mod Outstation (<= 3 hari): Kekal Musafir walaupun jarak lokal < $parsedMusafirKm km",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f),
                                    softWrap = true,
                                )
                                Switch(
                                    checked = manualMusafirOverride,
                                    onCheckedChange = { nextManual ->
                                        val nextMode = if (nextManual && musafirMode == MusafirPrayerMode.MUKIM_TAMAM) {
                                            MusafirPrayerMode.JAMAK_TAKDIM
                                        } else if (!nextManual && !musafirOptInEnabled) {
                                            MusafirPrayerMode.MUKIM_TAMAM
                                        } else musafirMode
                                        onUpdateMusafirConfig(nextMode, parsedMusafirKm, nextManual, musafirOptInEnabled || nextManual)
                                    },
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Hari Jumaat: Utamakan Masjid Jamek Solat Jumaat (tapis surau R&R)",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f),
                                    softWrap = true,
                                )
                                Switch(
                                    checked = fridayJumaatOn,
                                    onCheckedChange = { nextFri ->
                                        fridayJumaatOn = nextFri
                                        MusafirTravelPrefs.setFridayJumaatStopPreferred(context, nextFri)
                                    },
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Mod Puasa / Ramadan: Cadang Hentian Iftar (Makan + Surau) sebelum Maghrib",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f),
                                    softWrap = true,
                                )
                                Switch(
                                    checked = fastingIftarOn,
                                    onCheckedChange = { nextFast ->
                                        fastingIftarOn = nextFast
                                        MusafirTravelPrefs.setFastingIftarEnabled(context, nextFast)
                                    },
                                )
                            }
                        }

                        // Sub-menu 2.2: Kaedah Kekerapan Bacaan Doa
                        SubMenuAccordionItem(
                            title = "Kaedah Kekerapan Bacaan Doa",
                            valueSummary = "${doaSettings.shortBadge()} | ${doaSettings.qari.displayName.substringAfter("Sheikh ").trim()}",
                            expanded = openDoaSub,
                            onToggle = { openDoaSub = !openDoaSub },
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFECFDF5),
                                border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(9.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = DoaKenderaanManager.ARABIC_TEXT,
                                        fontSize = 14.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF064E3B),
                                        softWrap = true,
                                    )
                                    Text(
                                        text = DoaKenderaanManager.RUMI_TEXT,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF047857),
                                        softWrap = true,
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            DoaKenderaanManager.playAuthenticMaleQariOrFallback(
                                                context = context,
                                                qari = doaSettings.qari,
                                                audioAttributes = previewAudioAttrs,
                                                fallbackTts = previewTts,
                                                onComplete = {},
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = "Uji Dengar (${doaSettings.qari.displayName})",
                                            style = MaterialTheme.typography.labelSmall,
                                            softWrap = true,
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Kekerapan Bacaan Doa (tetap dimainkan pada semua mod Audio Amaran):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                softWrap = true,
                            )

                            listOf(
                                DoaTriggerMode.EVERY_START to "1. Setiap kali navigasi bermula",
                                DoaTriggerMode.ONCE_A_DAY to "2. Sehari sekali",
                                DoaTriggerMode.MIN_DISTANCE to "3. Hanya perjalanan melebihi jarak minima",
                            ).forEach { (tMode, tLabel) ->
                                val isPicked = doaSettings.mode == tMode
                                Surface(
                                    onClick = {
                                        onUpdateDoaSettings(doaSettings.copy(mode = tMode))
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isPicked) MaterialTheme.colorScheme.primaryContainer else Color.White,
                                    border = BorderStroke(1.2.dp, if (isPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = tLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal,
                                        softWrap = true,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            }

                            if (doaSettings.mode == DoaTriggerMode.MIN_DISTANCE) {
                                val parsedDoaKm = doaKmDraft.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 500) ?: 15
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val next = (parsedDoaKm - 5).coerceAtLeast(1)
                                            doaKmDraft = next.toString()
                                            onUpdateDoaSettings(doaSettings.copy(minDistanceKm = next))
                                        },
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.size(34.dp),
                                    ) { Text("-", fontWeight = FontWeight.Bold) }

                                    OutlinedTextField(
                                        value = doaKmDraft,
                                        onValueChange = { raw ->
                                            val clean = raw.filter { it.isDigit() }.take(3)
                                            doaKmDraft = clean
                                            clean.toIntOrNull()?.let { v ->
                                                if (v in 1..500) {
                                                    onUpdateDoaSettings(doaSettings.copy(minDistanceKm = v))
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        suffix = { Text("km") },
                                        modifier = Modifier.weight(1f),
                                    )

                                    OutlinedButton(
                                        onClick = {
                                            val next = (parsedDoaKm + 5).coerceAtMost(500)
                                            doaKmDraft = next.toString()
                                            onUpdateDoaSettings(doaSettings.copy(minDistanceKm = next))
                                        },
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.size(34.dp),
                                    ) { Text("+", fontWeight = FontWeight.Bold) }
                                }
                            }

                            Text(
                                text = "Pilihan Suara Qari Lelaki:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                softWrap = true,
                            )

                            FamousMaleQari.entries.forEach { qItem ->
                                val isQari = doaSettings.qari == qItem
                                Surface(
                                    onClick = {
                                        onUpdateDoaSettings(doaSettings.copy(qari = qItem))
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isQari) Color(0xFFD1FAE5) else Color.White,
                                    border = BorderStroke(1.dp, if (isQari) Color(0xFF059669) else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text(
                                            text = qItem.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF064E3B),
                                            softWrap = true,
                                        )
                                        Text(
                                            text = qItem.roleSubtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF4B5563),
                                            softWrap = true,
                                        )
                                    }
                                }
                            }
                        }

                        // Sub-menu 2.3: Audio Amaran = Notifikasi Penuh, Amaran Sahaja, Senyap
                        SubMenuAccordionItem(
                            title = "Audio Amaran",
                            valueSummary = audioMode.titleMs,
                            expanded = openAudioSub,
                            onToggle = { openAudioSub = !openAudioSub },
                        ) {
                            NavAudioMode.entries.forEach { aMode ->
                                val picked = audioMode == aMode
                                Surface(
                                    onClick = { onUpdateAudioMode(aMode) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (picked) MaterialTheme.colorScheme.primaryContainer else Color.White,
                                    border = BorderStroke(1.2.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            text = aMode.titleMs,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            softWrap = true,
                                        )
                                        Text(
                                            text = aMode.subtitleMs,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            softWrap = true,
                                        )
                                    }
                                }
                            }
                        }

                        // Sub-menu 2.4: Pilihan Icon "Masjid Berdekatan" di bawah Box Carian Navigasi
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Ikon \"Masjid Berdekatan\"",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            softWrap = true,
                                        )
                                        Text(
                                            text = "Papar pintasan ikon Masjid Berdekatan di bawah Box Carian Navigasi.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            softWrap = true,
                                        )
                                    }
                                    Switch(
                                        checked = showMosqueIconUnderSearch,
                                        onCheckedChange = onToggleShowMosqueIconUnderSearch,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        onQuickTriggerNearbyMosques()
                                        onDismiss()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Cari Masjid Berdekatan Sekarang",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true,
                                    )
                                }
                            }
                        }

                        SubMenuAccordionItem(
                            title = "Kajian & Emel Ringkasan Perjalanan",
                            valueSummary = "Hari ini: ${todayStudySummary.tripsCount}x | Bulan ini: ${monthStudySummary.tripsCount}x",
                            expanded = openTripStudySub,
                            onToggle = {
                                openTripStudySub = !openTripStudySub
                                todayStudySummary = TripAnalyticsJournal.summarizeToday(context)
                                monthStudySummary = TripAnalyticsJournal.summarizeCurrentMonth(context)
                            },
                        ) {
                            Text(
                                text = "Emelkan infografik perbandingan laluan (.PNG) berserta dataset kajian lengkap (.CSV) bagi perjalanan hari atau bulan ini.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF065F46),
                                softWrap = true,
                            )
                            OutlinedTextField(
                                value = studyEmailDraft,
                                onValueChange = { nextEmail ->
                                    studyEmailDraft = nextEmail
                                    TripAnalyticsJournal.saveRecipientEmail(context, nextEmail)
                                },
                                singleLine = true,
                                label = { Text("Emel Penerima Kajian", style = MaterialTheme.typography.labelSmall) },
                                placeholder = { Text("contoh@emel.com", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFECFDF5),
                                border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = String.format(Locale.US, "Hari Ini: %d perjalanan (%.1f km | Had Laju: %dx)", todayStudySummary.tripsCount, todayStudySummary.totalDistanceKm, todayStudySummary.totalOverspeedCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF064E3B),
                                    )
                                    Text(
                                        text = String.format(Locale.US, "Bulan Ini: %d perjalanan (%.1f km | Had Laju: %dx)", monthStudySummary.tripsCount, monthStudySummary.totalDistanceKm, monthStudySummary.totalOverspeedCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF047857),
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    TripAnalyticsJournal.launchEmailReport(context, studyEmailDraft, isMonthly = false)
                                        .onSuccess { onStatusBannerMessage(it) }
                                        .onFailure { onStatusBannerMessage("Ralat emel: ${it.localizedMessage}") }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Emel Grafik & Data Hari Ini (.PNG + .CSV)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            FilledTonalButton(
                                onClick = {
                                    TripAnalyticsJournal.launchEmailReport(context, studyEmailDraft, isMonthly = true)
                                        .onSuccess { onStatusBannerMessage(it) }
                                        .onFailure { onStatusBannerMessage("Ralat emel: ${it.localizedMessage}") }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Emel Grafik & Data Bulan Ini (.PNG + .CSV)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Sejarah Carian Jalan ($historyCount lokasi)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    Text("Muncul automatik sejurus 1-2 aksara ditaip.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(
                                    enabled = historyCount > 0,
                                    onClick = {
                                        SearchHistoryRepository.clearAll(context)
                                        historyCount = 0
                                        onStatusBannerMessage("Sejarah carian jalan telah dikosongkan.")
                                    },
                                ) {
                                    Text("Padam", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // =====================================================
                    // 3. KATEGORI: "Perihal aplikasi"
                    // =====================================================
                    MenuSectionCard(
                        sectionTitle = "Perihal aplikasi",
                        sectionSubtitle = "Maklumat Pencipta & Sumber Terbuka",
                        expanded = expandPerihal,
                        onToggleExpand = { expandPerihal = !expandPerihal },
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFECFDF5),
                            border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Dicipta oleh : ajid77",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF064E3B),
                                    softWrap = true,
                                )
                                Text(
                                    text = "Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code \"Vela Map\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF1F2937),
                                    softWrap = true,
                                )
                                Text(
                                    text = "Versi: LaluMana? v${BuildConfig.VERSION_NAME} | Lesen GNU GPLv3",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF047857),
                                    fontWeight = FontWeight.SemiBold,
                                    softWrap = true,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Semak Release Baharu GitHub Automatik",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF064E3B),
                                        modifier = Modifier.weight(1f),
                                        softWrap = true,
                                    )
                                    Switch(
                                        checked = autoCheckRelease,
                                        onCheckedChange = { enabled ->
                                            autoCheckRelease = enabled
                                            GitHubReleaseUpdater.setAutoCheckEnabled(context, enabled)
                                        },
                                    )
                                }
                                Button(
                                    enabled = !checkingReleaseNow,
                                    onClick = {
                                        checkingReleaseNow = true
                                        releaseCheckStatus = "Menyemak github.com/ajid77/LaluMana..."
                                        drawerScope.launch {
                                            GitHubReleaseUpdater.checkLatestRelease()
                                                .onSuccess { info ->
                                                    checkingReleaseNow = false
                                                    if (info.isNewerThanInstalled) {
                                                        releaseCheckStatus = "Versi baharu ditemui: ${info.tagName}!"
                                                        onFoundGitHubRelease(info)
                                                    } else {
                                                        releaseCheckStatus = "Anda sudah menggunakan versi terkini (v${BuildConfig.VERSION_NAME} / GitHub: ${info.tagName})."
                                                    }
                                                }
                                                .onFailure { err ->
                                                    checkingReleaseNow = false
                                                    releaseCheckStatus = "Semakan gagal: ${err.localizedMessage ?: "Tiada internet"}"
                                                }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = if (checkingReleaseNow) "Menyemak GitHub..." else "Semak Release Baharu & Muat Turun",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                if (releaseCheckStatus.isNotBlank()) {
                                    Text(releaseCheckStatus, style = MaterialTheme.typography.labelSmall, color = Color(0xFF065F46), softWrap = true)
                                }
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ajid77/LaluMana"))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Buka GitHub (ajid77/LaluMana)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true,
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Petikan Ikonik di bawah skrin menu dengan fon kecil & italic
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    IconicStreetQuoteText(textColor = Color(0xFF064E3B))
                }
            }
        }
    }
}

@Composable
private fun MenuSectionCard(
    sectionTitle: String,
    sectionSubtitle: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.3.dp, if (expanded) Color(0xFF10B981) else MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .background(if (expanded) Color(0xFFECFDF5) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF064E3B),
                        softWrap = true,
                    )
                    Text(
                        text = sectionSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF4B5563),
                        softWrap = true,
                    )
                }
                Text(
                    text = if (expanded) "[-]" else "[+]",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF059669),
                )
            }

            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun SubMenuAccordionItem(
    title: String,
    valueSummary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, if (expanded) Color(0xFF059669) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        softWrap = true,
                    )
                    Text(
                        text = valueSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF065F46),
                        fontWeight = FontWeight.SemiBold,
                        softWrap = true,
                    )
                }
                Text(
                    text = if (expanded) "Tutup" else "Ubah",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF059669),
                )
            }

            if (expanded) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content,
                )
            }
        }
    }
}
