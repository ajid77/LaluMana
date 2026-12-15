package my.muslimmaps.ui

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
import my.muslimmaps.car.CarAutoReadiness
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.DoaSettings
import my.muslimmaps.navigation.DoaTriggerMode
import my.muslimmaps.navigation.FamousMaleQari
import my.muslimmaps.navigation.MapVisualTheme
import my.muslimmaps.navigation.NavAudioMode
import my.muslimmaps.prayer.MusafirPrayerMode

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
        modifier = modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(19.dp)) {
                val w = size.width
                val h = size.height
                val barColor = Color(0xFF064E3B)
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
    mapTheme: MapVisualTheme = MapVisualTheme.VELA_DAY,
    onSelectMapTheme: (MapVisualTheme) -> Unit = {},
    onOpenAndroidAutoSetup: () -> Unit,
    musafirMode: MusafirPrayerMode,
    musafirDistanceKm: Int,
    manualMusafirOverride: Boolean,
    onUpdateMusafirConfig: (MusafirPrayerMode, Int, Boolean) -> Unit,
    doaSettings: DoaSettings,
    onUpdateDoaSettings: (DoaSettings) -> Unit,
    audioMode: NavAudioMode,
    onUpdateAudioMode: (NavAudioMode) -> Unit,
    showMosqueIconUnderSearch: Boolean,
    onToggleShowMosqueIconUnderSearch: (Boolean) -> Unit,
    onQuickTriggerNearbyMosques: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val autoReady = remember { CarAutoReadiness.inspect(context).isReadyForCar }

    // Kawalan kembang/lipat kategori utama & sub-menu supaya tersusun rapi dan tidak berserabut
    var expandTetapan by remember { mutableStateOf(true) }
    var expandPerjalanan by remember { mutableStateOf(true) }
    var expandPerihal by remember { mutableStateOf(false) }

    var openMusafirSub by remember { mutableStateOf(false) }
    var openDoaSub by remember { mutableStateOf(false) }
    var openAudioSub by remember { mutableStateOf(false) }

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
                                text = "v1.3.0 | Navigasi Komuniti & Musafir",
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

                        // Sub-menu 1.2b: Tema Peta OpenStreetMap (Ala Vela Maps)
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
                                    text = "Gaya Peta OpenStreetMap",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = true,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MapVisualTheme.entries.forEach { tOpt ->
                                        val chosen = mapTheme == tOpt
                                        Surface(
                                            onClick = { onSelectMapTheme(tOpt) },
                                            shape = RoundedCornerShape(9.dp),
                                            color = if (chosen) Color(0xFF065F46) else Color.White,
                                            border = BorderStroke(1.dp, if (chosen) Color(0xFF065F46) else Color(0xFFA7F3D0)),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = tOpt.shortBadge.removePrefix("Peta: "),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (chosen) Color.White else Color(0xFF065F46),
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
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
                        // Sub-menu 2.1: Tetapan Mod Musafir - Definisi Jarak, Jamak Takdim, Jamak Takhir, Ikut Waktu
                        SubMenuAccordionItem(
                            title = "Tetapan Mod Musafir",
                            valueSummary = "${musafirMode.shortTitle} (>= ${musafirDistanceKm} km)",
                            expanded = openMusafirSub,
                            onToggle = { openMusafirSub = !openMusafirSub },
                        ) {
                            Text(
                                text = "Definisi Jarak Musafir (2 Marhalah): Perjalanan sehala melebihi jarak minima (>= $musafirDistanceKm km) melayakkan rukhsah solat Jamak & Qasar.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF065F46),
                                softWrap = true,
                            )

                            val parsedMusafirKm = distanceDraft.filter { it.isDigit() }.toIntOrNull()?.coerceIn(40, 300) ?: 81
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val next = (parsedMusafirKm - 1).coerceAtLeast(40)
                                        distanceDraft = next.toString()
                                        onUpdateMusafirConfig(musafirMode, next, manualMusafirOverride)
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
                                                onUpdateMusafirConfig(musafirMode, v, manualMusafirOverride)
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    label = { Text("Jarak 2 Marhalah", style = MaterialTheme.typography.labelSmall) },
                                    suffix = { Text("km") },
                                    modifier = Modifier.weight(1f),
                                )

                                OutlinedButton(
                                    onClick = {
                                        val next = (parsedMusafirKm + 1).coerceAtMost(300)
                                        distanceDraft = next.toString()
                                        onUpdateMusafirConfig(musafirMode, next, manualMusafirOverride)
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
                                            onUpdateMusafirConfig(musafirMode, preset, manualMusafirOverride)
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

                            listOf(
                                Triple(MusafirPrayerMode.JAMAK_TAKDIM, "Jamak Takdim", "Gabung di waktu pertama & Qasar (2+2 / 3+2)"),
                                Triple(MusafirPrayerMode.JAMAK_TAKHIR, "Jamak Takhir", "Tangguh ke waktu kedua & Qasar (tiada henti awal)"),
                                Triple(MusafirPrayerMode.SOLAT_BIASA, "Ikut Waktu", "Singgah mengikut setiap waktu solat masuk"),
                            ).forEach { (mItem, mTitle, mDesc) ->
                                val picked = musafirMode == mItem
                                Surface(
                                    onClick = { onUpdateMusafirConfig(mItem, parsedMusafirKm, manualMusafirOverride) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (picked) Color(0xFFD1FAE5) else Color.White,
                                    border = BorderStroke(1.2.dp, if (picked) Color(0xFF059669) else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                        Text(
                                            text = mTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF064E3B),
                                            softWrap = true,
                                        )
                                        Text(
                                            text = mDesc,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF374151),
                                            softWrap = true,
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Saya sedang Musafir (paksa aktif < $parsedMusafirKm km)",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f),
                                    softWrap = true,
                                )
                                Switch(
                                    checked = manualMusafirOverride,
                                    onCheckedChange = { nextManual ->
                                        onUpdateMusafirConfig(musafirMode, parsedMusafirKm, nextManual)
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
                                    text = "Versi: LaluMana? v1.3.0 | Lesen GNU GPLv3",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF047857),
                                    fontWeight = FontWeight.SemiBold,
                                    softWrap = true,
                                )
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
