package my.muslimmaps.ui

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.muslimmaps.navigation.ArrivalConfirmationPrompt
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.LiveTrafficGrade
import my.muslimmaps.navigation.MapVisualTheme
import my.muslimmaps.navigation.SuddenDecelerationAlert
import my.muslimmaps.places.TempatKebiasaanEntry
import my.muslimmaps.prayer.PrayerStatusSummary
import my.muslimmaps.prayer.TimeFormat12h
import my.muslimmaps.analytics.TripAnalyticsJournal
import my.muslimmaps.navigation.TripSynopsisReport
import my.muslimmaps.update.GitHubReleaseInfo
import my.muslimmaps.places.FavouriteCategory
import my.muslimmaps.places.FavouritePlaceEntry
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.places.OsmPrayerPoiContributor
import my.muslimmaps.places.OsmPrayerPoiSubmission
import my.muslimmaps.places.PrayerPoiAccess
import my.muslimmaps.places.PrayerPoiKind
import my.muslimmaps.places.PrivatePlaceCategory
import my.muslimmaps.places.PrivatePlaceEntry
import my.muslimmaps.places.SearchPrecisionRanker
import my.muslimmaps.places.QuickTagSlot
import my.muslimmaps.places.SavedQuickTag
import my.muslimmaps.safety.ApproachingSafetyAlertBanner
import my.muslimmaps.safety.SafetyAlertCategory
import my.muslimmaps.safety.SafetyVerificationPrompt
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ETA_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

fun formatHmsDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return String.format(Locale.US, "%d:%02d:%02d", h, m, s)
}

/**
 * [1] Box Overlay Utama di Start Menu dengan IKON SAHAJA ("Home", "Office", "Tempat Kebiasaan"):
 * - Ketik sekali: terus menuju ke lokasi jika sudah disimpan, atau buka editor alamat jika belum disimpan.
 * - Tekan lama (long-press) atau ketik lencana pensel/+ di bucu atas: edit alamat lokasi bila-bila masa.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickDestinationIconBoxOverlay(
    tags: Map<QuickTagSlot, SavedQuickTag>,
    onTapTag: (SavedQuickTag) -> Unit,
    onEditTag: (SavedQuickTag) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 5.dp,
        shadowElevation = 7.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            QuickTagSlot.entries.forEach { slot ->
                val item = tags[slot] ?: SavedQuickTag(slot, slot.defaultTitle, "", null, null)
                val configured = item.isConfigured
                val accent = when (slot) {
                    QuickTagSlot.HOME -> Color(0xFF059669)
                    QuickTagSlot.OFFICE -> Color(0xFF1D4ED8)
                    QuickTagSlot.FAVORITE -> Color(0xFFD97706)
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .combinedClickable(
                            onClick = { onTapTag(item) },
                            onLongClick = { onEditTag(item) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = if (configured) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(
                            width = if (configured) 1.5.dp else 1.dp,
                            color = if (configured) accent else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            QuickSlotVectorCanvas(
                                slot = slot,
                                tint = if (configured) accent else Color(0xFF6B7280),
                                iconSize = 18.dp,
                            )
                        }
                    }

                    Surface(
                        onClick = { onEditTag(item) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (configured) accent else Color(0xFF374151),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(12.5.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.size(9.dp)) {
                                val w = size.width
                                val h = size.height
                                if (configured) {
                                    drawLine(
                                        color = Color.White,
                                        start = Offset(w * 0.22f, h * 0.78f),
                                        end = Offset(w * 0.78f, h * 0.22f),
                                        strokeWidth = 1.7.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                } else {
                                    drawLine(Color.White, Offset(w * 0.5f, h * 0.18f), Offset(w * 0.5f, h * 0.82f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                                    drawLine(Color.White, Offset(w * 0.18f, h * 0.5f), Offset(w * 0.82f, h * 0.5f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSlotVectorCanvas(
    slot: QuickTagSlot,
    tint: Color,
    iconSize: Dp,
) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val st = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (slot) {
            QuickTagSlot.HOME -> {
                val roof = Path().apply {
                    moveTo(w * 0.12f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.15f)
                    lineTo(w * 0.88f, h * 0.48f)
                }
                val walls = Path().apply {
                    moveTo(w * 0.22f, h * 0.44f)
                    lineTo(w * 0.22f, h * 0.86f)
                    lineTo(w * 0.78f, h * 0.86f)
                    lineTo(w * 0.78f, h * 0.44f)
                }
                val door = Path().apply {
                    moveTo(w * 0.42f, h * 0.86f)
                    lineTo(w * 0.42f, h * 0.60f)
                    lineTo(w * 0.58f, h * 0.60f)
                    lineTo(w * 0.58f, h * 0.86f)
                }
                drawPath(roof, tint, style = st)
                drawPath(walls, tint, style = st)
                drawPath(door, tint, style = st)
            }
            QuickTagSlot.OFFICE -> {
                val bag = Path().apply {
                    moveTo(w * 0.14f, h * 0.34f)
                    lineTo(w * 0.86f, h * 0.34f)
                    lineTo(w * 0.86f, h * 0.84f)
                    lineTo(w * 0.14f, h * 0.84f)
                    close()
                }
                val handle = Path().apply {
                    moveTo(w * 0.36f, h * 0.34f)
                    lineTo(w * 0.36f, h * 0.20f)
                    lineTo(w * 0.64f, h * 0.20f)
                    lineTo(w * 0.64f, h * 0.34f)
                }
                drawPath(bag, tint, style = st)
                drawPath(handle, tint, style = st)
                drawLine(tint, Offset(w * 0.14f, h * 0.56f), Offset(w * 0.86f, h * 0.56f), strokeWidth = 1.8.dp.toPx())
            }
            QuickTagSlot.FAVORITE -> {
                val star = Path().apply {
                    moveTo(w * 0.50f, h * 0.12f)
                    lineTo(w * 0.61f, h * 0.38f)
                    lineTo(w * 0.89f, h * 0.40f)
                    lineTo(w * 0.68f, h * 0.58f)
                    lineTo(w * 0.74f, h * 0.86f)
                    lineTo(w * 0.50f, h * 0.71f)
                    lineTo(w * 0.26f, h * 0.86f)
                    lineTo(w * 0.32f, h * 0.58f)
                    lineTo(w * 0.11f, h * 0.40f)
                    lineTo(w * 0.39f, h * 0.38f)
                    close()
                }
                drawPath(star, tint, style = st)
            }
        }
    }
}

/**
 * [2] Ikon Segi Tiga Kuning ALERT Tanpa Sebarang Bulatan Luar (Pure Frameless Yellow Warning Triangle):
 * Hanya muncul ketika mod navigasi telah bermula sahaja!
 */
@Composable
fun CleanFramelessYellowTriangleAlert(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(54.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(46.dp)) {
            val w = size.width
            val h = size.height

            val shadowTri = Path().apply {
                moveTo(w * 0.50f, h * 0.12f)
                lineTo(w * 0.94f, h * 0.90f)
                lineTo(w * 0.06f, h * 0.90f)
                close()
            }
            drawPath(
                path = shadowTri,
                color = Color.Black.copy(alpha = 0.24f),
                style = Stroke(width = 5.dp.toPx(), join = StrokeJoin.Round),
            )

            val tri = Path().apply {
                moveTo(w * 0.50f, h * 0.09f)
                lineTo(w * 0.92f, h * 0.87f)
                lineTo(w * 0.08f, h * 0.87f)
                close()
            }
            drawPath(path = tri, color = Color(0xFFFFD600))
            drawPath(
                path = tri,
                color = Color(0xFF1F2937),
                style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round),
            )

            drawLine(
                color = Color(0xFF111827),
                start = Offset(w * 0.50f, h * 0.36f),
                end = Offset(w * 0.50f, h * 0.63f),
                strokeWidth = 3.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = Color(0xFF111827),
                radius = 2.1.dp.toPx(),
                center = Offset(w * 0.50f, h * 0.76f),
            )
        }
    }
}

/**
 * [3] Overlay Bawah Semasa Mod Navigasi Bermula:
 * - ETA ketibaan
 * - Jumlah keseluruhan tempoh perjalanan semenjak aplikasi dimulakan (reset apabila aplikasi exit)
 */
@Composable
fun ActiveNavBottomTelemetryBar(
    now: ZonedDateTime,
    remainingDurationSeconds: Long,
    trafficGrade: LiveTrafficGrade?,
    onTriggerArrivalCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val etaTime = remember(now, remainingDurationSeconds) {
        now.plusSeconds(remainingDurationSeconds.coerceAtLeast(0L)).format(ETA_CLOCK_FMT)
    }
    val sessionSeconds = remember(now) {
        ((SystemClock.elapsedRealtime() - GuidanceState.appSessionStartElapsedMs) / 1000L).coerceAtLeast(0L)
    }
    val sessionHms = remember(sessionSeconds) { formatHmsDuration(sessionSeconds) }

    val etaColor = when (trafficGrade) {
        LiveTrafficGrade.HEAVY -> Color(0xFFB71C1C)
        LiveTrafficGrade.MODERATE -> Color(0xFFB45309)
        else -> Color(0xFF065F46)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "ETA Tiba: $etaTime",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = etaColor,
                    softWrap = true,
                )
                Text(
                    text = "Tempoh Sesi Aplikasi: $sessionHms",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1F2937),
                    softWrap = true,
                )
            }

            Surface(
                onClick = onTriggerArrivalCheck,
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFECFDF5),
                border = BorderStroke(1.dp, Color(0xFF10B981)),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val w = size.width
                        val h = size.height
                        val st = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val flag = Path().apply {
                            moveTo(w * 0.22f, h * 0.88f)
                            lineTo(w * 0.22f, h * 0.14f)
                            lineTo(w * 0.82f, h * 0.28f)
                            lineTo(w * 0.22f, h * 0.48f)
                        }
                        drawPath(flag, Color(0xFF059669), style = st)
                    }
                }
            }
        }
    }
}

/**
 * [4] Kad Kecil & Centre Pengesahan Ketibaan v3.5 (Bukan Skrin Penuh, Berbingkai Pastel):
 * - Memaparkan "Anda sudah tiba di lokasi" di tengah peta tanpa menutup pandangan peta sekeliling.
 * - "Belum Lagi": meneruskan kiraan masa, jarak & jejak laluan pemandu.
 * - "Tamat": mengira keseluruhan perjalanan hingga titik ini, mempelajari corak laluan & membuka Sinopsis.
 */
@Composable
fun ArrivalConfirmationOverlayCard(
    prompt: ArrivalConfirmationPrompt,
    onConfirmYes: () -> Unit,
    onNotYet: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 296.dp)
                .fillMaxWidth(0.86f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFFFFDF7),
            border = BorderStroke(1.8.dp, Color(0xFF334155)),
            tonalElevation = 8.dp,
            shadowElevation = 18.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = Color(0xFFE0F2FE),
                        border = BorderStroke(1.2.dp, Color(0xFF0284C7)),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            SynopsisMetricIcon(kind = "FLAG", tint = Color(0xFF0369A1))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Anda sudah tiba di lokasi",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                        )
                        Text(
                            text = prompt.destinationName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF475569),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = onNotYet,
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.3.dp, Color(0xFF2563EB)),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Belum Lagi",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1E40AF),
                            )
                        }
                    }

                    Button(
                        onClick = onConfirmYes,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                    ) {
                        Text(
                            text = "Tamat",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

/**
 * [5] Kad Terapung Kompak Sinopsis Perjalanan v3.5 (Bukan Skrin Penuh, Berbingkai Pastel, Grid 2x2 Berikon,
 *     Bar Visual Perbandingan Laluan Anda vs Cadangan Route A/B/C & Eksport Emel Infografik PNG + CSV).
 */
@Composable
fun TripSynopsisFullModal(
    synopsis: TripSynopsisReport,
    formatDistanceFn: (Double) -> String,
    onSaveDestinationToFavourites: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val localCtx = LocalContext.current
    val actualMin = (synopsis.totalElapsedSeconds / 60L).coerceAtLeast(1L)
    val distLabel = formatDistanceFn(synopsis.totalDistanceMeters)
    val maxDurationSec = remember(synopsis) {
        maxOf(
            synopsis.totalElapsedSeconds,
            synopsis.routeComparisons.maxOfOrNull { it.benchmarkDurationSeconds } ?: synopsis.totalElapsedSeconds,
        ).coerceAtLeast(60L)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 450.dp)
                .fillMaxWidth(0.94f)
                .heightIn(max = 610.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFFFFFDF7),
            border = BorderStroke(2.dp, Color(0xFF334155)),
            tonalElevation = 10.dp,
            shadowElevation = 22.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = Color(0xFFE0F2FE),
                        border = BorderStroke(1.2.dp, Color(0xFF0284C7)),
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            SynopsisMetricIcon(kind = "FLAG", tint = Color(0xFF0369A1))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sinopsis Perjalanan",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                        )
                        Text(
                            text = "Tiba: ${synopsis.destinationName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF475569),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (onSaveDestinationToFavourites != null) {
                        Surface(
                            onClick = onSaveDestinationToFavourites,
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF3C7),
                            border = BorderStroke(1.dp, Color(0xFFD97706)),
                        ) {
                            Text(
                                text = "★ Simpan",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    CompactPastelMetricTile(
                        iconKind = "DISTANCE",
                        bgHex = Color(0xFFE0F2FE),
                        borderHex = Color(0xFF38BDF8),
                        iconTint = Color(0xFF0369A1),
                        bigValue = distLabel,
                        label = "Jarak",
                        modifier = Modifier.weight(1f),
                    )
                    CompactPastelMetricTile(
                        iconKind = "MOVING_TIME",
                        bgHex = Color(0xFFFFEDD5),
                        borderHex = Color(0xFFFB923C),
                        iconTint = Color(0xFFC2410C),
                        bigValue = "$actualMin min",
                        label = "Masa",
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    CompactPastelMetricTile(
                        iconKind = "AVG_SPEED",
                        bgHex = Color(0xFFECFEFF),
                        borderHex = Color(0xFF22D3EE),
                        iconTint = Color(0xFF0E7490),
                        bigValue = String.format(Locale.US, "%.0f km/j", synopsis.averageSpeedKmh),
                        label = String.format(Locale.US, "Purata (Maks %.0f)", synopsis.maxSpeedKmh),
                        modifier = Modifier.weight(1f),
                    )
                    val isCleanSpeed = synopsis.speedLimitExceedCount == 0
                    CompactPastelMetricTile(
                        iconKind = "SHIELD",
                        bgHex = if (isCleanSpeed) Color(0xFFF3E8FF) else Color(0xFFFFE4E6),
                        borderHex = if (isCleanSpeed) Color(0xFFC084FC) else Color(0xFFFB7185),
                        iconTint = if (isCleanSpeed) Color(0xFF6D28D9) else Color(0xFFBE123C),
                        bigValue = if (isCleanSpeed) "Patuh Had Laju" else "Had Laju: ${synopsis.speedLimitExceedCount}x",
                        label = "Jam >1m: ${synopsis.zeroSpeedStopsOverOneMinCount}x • Disiplin",
                        modifier = Modifier.weight(1f),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.2.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            SynopsisMetricIcon(kind = "BRANCH", tint = Color(0xFF334155))
                            Text(
                                text = "Laluan Anda vs Cadangan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A),
                            )
                        }

                        SynopsisRouteComparisonBarRow(
                            title = synopsis.chosenRouteLabel,
                            subMetric = "$actualMin min • $distLabel",
                            badgeText = if (synopsis.patternLearned || synopsis.usedManualCustomPattern) "Corak Dipelajari" else "Dipandu",
                            badgeBg = Color(0xFFFEF3C7),
                            badgeFg = Color(0xFFB45309),
                            barColor = Color(0xFFF59E0B),
                            progress = (synopsis.totalElapsedSeconds.toFloat() / maxDurationSec.toFloat()).coerceIn(0.15f, 1f),
                        )

                        synopsis.routeComparisons.take(4).forEach { cmp ->
                            val bmMin = (cmp.benchmarkDurationSeconds / 60L).coerceAtLeast(1L)
                            val bmDist = formatDistanceFn(cmp.benchmarkDistanceMeters)
                            val deltaBadge = TripAnalyticsJournal.formatComparisonDeltaBadge(cmp)
                            val savedTime = cmp.savedDurationSeconds >= 0L
                            SynopsisRouteComparisonBarRow(
                                title = cmp.label,
                                subMetric = "$bmMin min • $bmDist",
                                badgeText = deltaBadge,
                                badgeBg = if (savedTime) Color(0xFFDCFCE7) else Color(0xFFFFEDD5),
                                badgeFg = if (savedTime) Color(0xFF15803D) else Color(0xFFC2410C),
                                barColor = Color(0xFF60A5FA),
                                progress = (cmp.benchmarkDurationSeconds.toFloat() / maxDurationSec.toFloat()).coerceIn(0.15f, 1f),
                            )
                        }
                    }
                }

                if (synopsis.incidentCountsByTitle.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFF7ED),
                        border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val summaryLine = synopsis.incidentCountsByTitle.entries.joinToString(" • ") { "${it.key} (${it.value})" }
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            SynopsisMetricIcon(kind = "INCIDENT", tint = Color(0xFFC2410C))
                            Text(
                                text = "Insiden dilalui: $summaryLine",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF7C2D12),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Surface(
                        onClick = {
                            TripAnalyticsJournal.launchSingleTripEmailReport(
                                context = localCtx,
                                synopsis = synopsis,
                            )
                        },
                        shape = RoundedCornerShape(13.dp),
                        color = Color(0xFFE0F2FE),
                        border = BorderStroke(1.3.dp, Color(0xFF0284C7)),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(44.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            SynopsisMetricIcon(kind = "EMAIL", tint = Color(0xFF0369A1))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Emel Grafik & Data",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF075985),
                                maxLines = 1,
                            )
                        }
                    }

                    Button(
                        onClick = onClose,
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(44.dp),
                    ) {
                        Text(
                            text = "Selesai",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPastelMetricTile(
    iconKind: String,
    bgHex: Color,
    borderHex: Color,
    iconTint: Color,
    bigValue: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bgHex,
        border = BorderStroke(1.2.dp, borderHex),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SynopsisMetricIcon(kind = iconKind, tint = iconTint)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bigValue,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF475569),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SynopsisRouteComparisonBarRow(
    title: String,
    subMetric: String,
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color,
    barColor: Color,
    progress: Float,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeBg,
            ) {
                Text(
                    text = badgeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = subMetric,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
                modifier = Modifier.widthIn(min = 92.dp),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .background(Color(0xFFE2E8F0), RoundedCornerShape(4.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0.12f, 1f))
                        .fillMaxHeight()
                        .background(barColor, RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

@Composable
private fun SynopsisMetricIcon(kind: String, tint: Color) {
    Canvas(modifier = Modifier.size(19.dp)) {
        val w = size.width
        val h = size.height
        val st = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            "FLAG" -> {
                drawLine(tint, Offset(w * 0.24f, h * 0.14f), Offset(w * 0.24f, h * 0.88f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                val flag = Path().apply {
                    moveTo(w * 0.24f, h * 0.16f)
                    lineTo(w * 0.82f, h * 0.30f)
                    lineTo(w * 0.24f, h * 0.48f)
                    close()
                }
                drawPath(flag, tint, style = st)
            }
            "BRANCH" -> {
                drawLine(tint, Offset(w * 0.28f, h * 0.84f), Offset(w * 0.28f, h * 0.18f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                val br = Path().apply {
                    moveTo(w * 0.28f, h * 0.58f)
                    cubicTo(w * 0.28f, h * 0.40f, w * 0.72f, h * 0.44f, w * 0.72f, h * 0.22f)
                }
                drawPath(br, tint, style = st)
                drawCircle(tint, radius = 2.1.dp.toPx(), center = Offset(w * 0.28f, h * 0.18f))
                drawCircle(tint, radius = 2.1.dp.toPx(), center = Offset(w * 0.72f, h * 0.20f))
            }
            "SHIELD" -> {
                val sh = Path().apply {
                    moveTo(w * 0.50f, h * 0.12f)
                    lineTo(w * 0.84f, h * 0.24f)
                    lineTo(w * 0.78f, h * 0.60f)
                    lineTo(w * 0.50f, h * 0.88f)
                    lineTo(w * 0.22f, h * 0.60f)
                    lineTo(w * 0.16f, h * 0.24f)
                    close()
                }
                drawPath(sh, tint, style = st)
                drawLine(tint, Offset(w * 0.36f, h * 0.50f), Offset(w * 0.46f, h * 0.60f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.46f, h * 0.60f), Offset(w * 0.66f, h * 0.38f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            "EMAIL" -> {
                val env = Path().apply {
                    moveTo(w * 0.12f, h * 0.24f)
                    lineTo(w * 0.88f, h * 0.24f)
                    lineTo(w * 0.88f, h * 0.76f)
                    lineTo(w * 0.12f, h * 0.76f)
                    close()
                }
                drawPath(env, tint, style = st)
                drawLine(tint, Offset(w * 0.14f, h * 0.26f), Offset(w * 0.50f, h * 0.54f), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.86f, h * 0.26f), Offset(w * 0.50f, h * 0.54f), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
            }
            "DISTANCE" -> {
                drawCircle(tint, radius = w * 0.16f, center = Offset(w * 0.28f, h * 0.72f), style = st)
                drawCircle(tint, radius = w * 0.16f, center = Offset(w * 0.72f, h * 0.28f), style = st)
                val curve = Path().apply {
                    moveTo(w * 0.42f, h * 0.70f)
                    cubicTo(w * 0.62f, h * 0.70f, w * 0.38f, h * 0.30f, w * 0.56f, h * 0.30f)
                }
                drawPath(curve, tint, style = st)
            }
            "MOVING_TIME" -> {
                drawCircle(tint, radius = w * 0.38f, style = st)
                drawLine(tint, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.5f, h * 0.26f), strokeWidth = 2.0.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.70f, h * 0.58f), strokeWidth = 2.0.dp.toPx(), cap = StrokeCap.Round)
            }
            "AVG_SPEED" -> {
                drawArc(tint, startAngle = 150f, sweepAngle = 240f, useCenter = false, style = st)
                drawLine(tint, Offset(w * 0.5f, h * 0.58f), Offset(w * 0.72f, h * 0.34f), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
            }
            else -> {
                val tri = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.88f, h * 0.86f)
                    lineTo(w * 0.12f, h * 0.86f)
                    close()
                }
                drawPath(tri, tint, style = st)
            }
        }
    }
}

/**
 * [6] Kredit Rasmi Aplikasi (boleh diketik untuk membuka GitHub ajid77/LaluMana):
 * "Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code "Vela Map""
 */
@Composable
fun CreditsAttributionFooter(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ajid77/LaluMana"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Text(
            text = "Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code \"Vela Map\"",
            style = MaterialTheme.typography.labelSmall,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            softWrap = true,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}


/**
 * [7] Lencana Berkembar HAD LAJU Kawasan + Speedometer Digital "KM/h" (ala Vela Maps 05-navigation):
 * Bertukar merah terang apabila pemandu melebihi had laju kawasan (>= Had + 5 km/j).
 */
@Composable
fun SpeedLimitAndKmhOverlayBadge(
    currentSpeedKmh: Float,
    speedLimitKmh: Int,
    isLimitVerified: Boolean,
    isOverSpeedLimit: Boolean,
    onTapCorrectLimit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val speedInt = currentSpeedKmh.toInt().coerceAtLeast(0)
    val showVerifiedSign = isLimitVerified && speedLimitKmh in 15..130
    val safeLimit = if (showVerifiedSign) speedLimitKmh else 0
    val overNow = showVerifiedSign && (isOverSpeedLimit || (speedInt - safeLimit >= 5))
    val clickableMod = if (onTapCorrectLimit != null) modifier.clickable { onTapCorrectLimit() } else modifier

    Surface(
        modifier = clickableMod,
        shape = RoundedCornerShape(16.dp),
        color = if (overNow) Color(0xFF7F1D1D).copy(alpha = 0.96f) else Color(0xFF111827).copy(alpha = 0.94f),
        border = BorderStroke(2.dp, if (overNow) Color(0xFFFF5252) else Color(0xFF34D399)),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Peraturan Ketat v2.5: Papan tanda HAD LAJU HANYA muncul di jalan yang mempunyai maklumat sah (Verified)!
            if (showVerifiedSign) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(2.4.dp, Color(0xFFD32F2F)),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "HAD",
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1F2937),
                        )
                        Text(
                            text = "LAJU",
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1F2937),
                        )
                        Text(
                            text = safeLimit.toString(),
                            fontSize = 16.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFB71C1C),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 3.dp),
            ) {
                Text(
                    text = speedInt.toString(),
                    fontSize = 24.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (overNow) Color(0xFFFF8A80) else Color.White,
                )
                Text(
                    text = if (overNow) "KM/h (!)" else "KM/h",
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (overNow) Color(0xFFFFCDD2) else Color(0xFFA7F3D0),
                )
            }
        }
    }
}

/**
 * [8] Butang Terapung Gaya Vela Maps:
 * - Penukar Lapisan / Tema Peta OpenStreetMap (Cerah Kontras / Malam Gelap / Klasik 3D)
 * - Butang Khas "Kembali ke Lokasi Semasa" (Recenter Crosshair)
 */
@Composable
fun MapLayerAndRecenterFloatingButtons(
    mapTheme: MapVisualTheme,
    isCameraDetached: Boolean,
    manualPinModeActive: Boolean = false,
    onToggleManualPinMode: (() -> Unit)? = null,
    onCycleMapTheme: () -> Unit,
    onRecenterLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (onToggleManualPinMode != null) {
            Surface(
                onClick = onToggleManualPinMode,
                shape = RoundedCornerShape(23.dp),
                color = if (manualPinModeActive) Color(0xFFD97706) else if (mapTheme.isDark) Color(0xFF1E293B).copy(alpha = 0.95f) else Color.White.copy(alpha = 0.96f),
                border = BorderStroke(1.4.dp, if (manualPinModeActive) Color.White else Color(0xFFD97706)),
                shadowElevation = 7.dp,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(21.dp)) {
                        val w = size.width
                        val h = size.height
                        val tint = if (manualPinModeActive) Color.White else if (mapTheme.isDark) Color(0xFFFDE68A) else Color(0xFFB45309)
                        val st = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        drawCircle(tint, radius = w * 0.27f, center = Offset(w * 0.5f, h * 0.36f), style = st)
                        drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.5f, h * 0.36f))
                        drawLine(tint, Offset(w * 0.31f, h * 0.54f), Offset(w * 0.5f, h * 0.88f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(tint, Offset(w * 0.69f, h * 0.54f), Offset(w * 0.5f, h * 0.88f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
            }
        }
        // Butang Lapisan / Tema Peta OSM
        Surface(
            onClick = onCycleMapTheme,
            shape = RoundedCornerShape(23.dp),
            color = if (mapTheme.isDark) Color(0xFF1E293B).copy(alpha = 0.95f) else Color.White.copy(alpha = 0.96f),
            border = BorderStroke(1.2.dp, Color(0xFF059669)),
            shadowElevation = 7.dp,
            modifier = Modifier.size(46.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(21.dp)) {
                    val w = size.width
                    val h = size.height
                    val tint = if (mapTheme.isDark) Color(0xFFFDE68A) else Color(0xFF1E293B)
                    val st = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val topDiamond = Path().apply {
                        moveTo(w * 0.50f, h * 0.14f)
                        lineTo(w * 0.88f, h * 0.38f)
                        lineTo(w * 0.50f, h * 0.62f)
                        lineTo(w * 0.12f, h * 0.38f)
                        close()
                    }
                    val bottomChevron = Path().apply {
                        moveTo(w * 0.14f, h * 0.60f)
                        lineTo(w * 0.50f, h * 0.84f)
                        lineTo(w * 0.86f, h * 0.60f)
                    }
                    drawPath(topDiamond, tint, style = st)
                    drawPath(bottomChevron, tint, style = st)
                }
            }
        }

        // Butang Khas Kembali Semula ke Lokasi Semasa (Recenter GPS Crosshair)
        Surface(
            onClick = onRecenterLocation,
            shape = RoundedCornerShape(24.dp),
            color = if (isCameraDetached) Color(0xFF2563EB) else Color.White.copy(alpha = 0.96f),
            border = BorderStroke(
                width = if (isCameraDetached) 2.dp else 1.3.dp,
                color = if (isCameraDetached) Color.White else Color(0xFF2563EB),
            ),
            shadowElevation = 8.dp,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val w = size.width
                    val h = size.height
                    val tint = if (isCameraDetached) Color.White else Color(0xFF2563EB)
                    val st = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(tint, radius = w * 0.32f, style = st)
                    drawCircle(tint, radius = w * 0.12f)
                    drawLine(tint, Offset(w * 0.50f, h * 0.06f), Offset(w * 0.50f, h * 0.22f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.50f, h * 0.78f), Offset(w * 0.50f, h * 0.94f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.06f, h * 0.50f), Offset(w * 0.22f, h * 0.50f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.78f, h * 0.50f), Offset(w * 0.94f, h * 0.50f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                }
            }
        }
    }
}

/**
 * [9] Lencana Atribusi OpenStreetMap Kecil & Bersih ala Vela Maps (01-map / 08-map-light)
 */
@Composable
fun OpenStreetMapBadgePill(
    isDarkMap: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (isDarkMap) Color(0xFF0F172A).copy(alpha = 0.76f) else Color.White.copy(alpha = 0.82f),
    ) {
        Text(
            text = "\u00A9 OpenStreetMap",
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isDarkMap) Color(0xFFCBD5E1) else Color(0xFF475569),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}


@Composable
fun GitHubUpdatePromptDialog(
    release: GitHubReleaseInfo,
    onDownloadAutomatically: () -> Unit,
    onBackupSettingsFirst: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Kemas Kini Baharu: ${release.tagName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF064E3B),
                    softWrap = true,
                )
                Text(
                    text = release.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF059669),
                    softWrap = true,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = release.releaseNotes.take(900),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF1F2937),
                    softWrap = true,
                )
                OutlinedButton(
                    onClick = onBackupSettingsFirst,
                    border = BorderStroke(1.dp, Color(0xFF059669)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Simpan Backup Tetapan Dahulu (.json)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF065F46),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDownloadAutomatically,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
            ) {
                Text("Muat Turun Automatik", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Nanti")
            }
        },
    )
}


/**
 * [11] Banner Amaran Awal Kamera AWAS/AES, Zon Operasi Polis & Kawasan Kemalangan (600m - 900m di hadapan)
 */
@Composable
fun ApproachingSafetyAlertOverlayBanner(
    banner: ApproachingSafetyAlertBanner,
    modifier: Modifier = Modifier,
) {
    val bgCol = when (banner.alert.category) {
        SafetyAlertCategory.AWAS_AES -> Color(0xFF991B1B)
        SafetyAlertCategory.POTHOLE -> Color(0xFF7C2D12)
        SafetyAlertCategory.FLOOD_PRONE_RAIN -> Color(0xFF0369A1)
        SafetyAlertCategory.POLICE_OPS_ZONE -> Color(0xFF1E3A8A)
        SafetyAlertCategory.ACCIDENT_BLACKSPOT -> Color(0xFF92400E)
        SafetyAlertCategory.RED_LIGHT_CAMERA -> Color(0xFF6A1B9A)
        SafetyAlertCategory.TRAFFIC_CAMERA -> Color(0xFF1565C0)
    }
    val limText = banner.alert.speedLimitKmh?.let { " | Had $it km/j" }.orEmpty()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bgCol.copy(alpha = 0.95f),
        border = BorderStroke(1.5.dp, Color(0xFFFDE047)),
        shadowElevation = 7.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "${banner.alert.category.shortBadge} (${banner.distanceAheadMeters} m)$limText",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFFef08a),
                softWrap = true,
            )
            Text(
                text = "${banner.alert.title} | Keyakinan Komuniti ${banner.alert.confidencePercent}%",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                softWrap = true,
            )
        }
    }
}

/**
 * [12] Kad Pengesahan Komuniti "Masih Aktif? Ya / Tiada" selepas melalui koordinat AWAS / Operasi / Blackspot
 */
@Composable
fun SafetyAlertVerificationOverlayCard(
    prompt: SafetyVerificationPrompt,
    onVoteYes: () -> Unit,
    onVoteNo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, Color(0xFF38BDF8)),
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sahkan Data Komuniti: ${prompt.alert.category.shortBadge}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF7DD3FC),
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(24.dp),
                ) {
                    Text("Tutup", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                }
            }
            Text(
                text = "${prompt.alert.title} - Adakah amaran/kamera ini masih tepat & wujud di sini?",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                softWrap = true,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onVoteYes,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Ya, Tepat", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onVoteNo,
                    border = BorderStroke(1.2.dp, Color(0xFFF87171)),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Tiada", fontWeight = FontWeight.Bold, color = Color(0xFFFCA5A5))
                }
            }
        }
    }
}

/**
 * [13] Dialog Pembetulan Had Laju Jalan Semasa oleh Pemandu/Penumpang
 */
@Composable
fun SpeedLimitCorrectionDialog(
    currentLimitKmh: Int,
    roadLabel: String,
    onSelectCorrectedLimit: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val speedOptions = listOf(30, 40, 50, 60, 70, 80, 90, 110)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Betulkan Had Laju Jalan Ini",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Jalan: ${roadLabel.ifBlank { "Jalan Semasa" }} (Semasa: $currentLimitKmh km/j). Pilih had laju papan tanda sebenar untuk disimpan & dikongsi ke repo komuniti:",
                    style = MaterialTheme.typography.bodySmall,
                    softWrap = true,
                )
                for (rowChunk in speedOptions.chunked(4)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowChunk.forEach { spd ->
                            val isCur = spd == currentLimitKmh
                            Surface(
                                onClick = { onSelectCorrectedLimit(spd) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isCur) Color(0xFFB91C1C) else Color(0xFFFEE2E2),
                                border = BorderStroke(1.5.dp, Color(0xFFB91C1C)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 10.dp),
                                ) {
                                    Text(
                                        text = "$spd",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isCur) Color.White else Color(0xFF991B1B),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

/**
 * [14] Dialog Koleksi Lokasi "Kesukaan" Tanpa Had (Pilih Destinasi Rutin / Tambah Semasa / Padam)
 */
@Composable
fun FavouritePlacesManagerDialog(
    favourites: List<FavouritePlaceEntry>,
    originPoint: RoutePoint? = null,
    canSaveCurrentPinOrGps: Boolean,
    currentCandidateTitle: String,
    onSelectFavourite: (FavouritePlaceEntry) -> Unit,
    onSaveCurrentWithCustomTitle: (String, FavouriteCategory) -> Unit,
    onDeleteFavourite: (String) -> Unit,
    onDismiss: () -> Unit,
    autoCollapseTrigger: Int = 0,
    onHeightChangedDp: ((Dp) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var addingNew by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var titleDraft by remember(currentCandidateTitle) { mutableStateOf(currentCandidateTitle) }
    var chosenCat by remember { mutableStateOf(FavouritePlacesRepository.inferCategory(currentCandidateTitle)) }

    val sortedFavourites = remember(favourites, originPoint, filterQuery) {
        val q = filterQuery.trim()
        if (q.isEmpty()) {
            if (originPoint == null) favourites
            else favourites.sortedBy { GeoMath.distanceMeters(originPoint, RoutePoint(it.latitude, it.longitude)) }
        } else {
            val tokens = SearchPrecisionRanker.tokenizeQuery(q)
            val matching = favourites.filter { fav ->
                val low = "${fav.title} ${fav.addressLine} ${fav.category.labelMs}".lowercase(Locale.US)
                low.contains(q.lowercase(Locale.US)) || (tokens.isNotEmpty() && tokens.any { low.contains(it) })
            }
            SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
                items = matching,
                origin = originPoint,
                rawQuery = q,
                extractTitle = { it.title },
                extractSubtitle = { it.category.labelMs },
                extractAddress = { it.addressLine },
                extractPoint = { RoutePoint(it.latitude, it.longitude) },
            )
        }
    }

    ResizableMapBottomSheet(
        title = "Koleksi Kesukaan (${favourites.size})",
        modifier = modifier,
        initialPreset = SheetSnapPreset.HALF,
        peekHeightDp = 142.dp,
        autoCollapseTrigger = autoCollapseTrigger,
        onHeightChangedDp = onHeightChangedDp,
        onDismiss = onDismiss,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
                if (canSaveCurrentPinOrGps) {
                    if (!addingNew) {
                        Button(
                            onClick = { addingNew = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("+ Simpan Lokasi Ini ke Kesukaan", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedTextField(
                                    value = titleDraft,
                                    onValueChange = { titleDraft = it },
                                    singleLine = true,
                                    label = { Text("Nama Lokasi Kesukaan") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FavouriteCategory.entries.forEach { cat ->
                                        val sel = chosenCat == cat
                                        Surface(
                                            onClick = { chosenCat = cat },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (sel) Color(0xFFD97706) else Color.White,
                                            border = BorderStroke(1.dp, Color(0xFFD97706)),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp)) {
                                                Text(
                                                    text = cat.badgeSymbol,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (sel) Color.White else Color(0xFF92400E),
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "Kategori: ${chosenCat.labelMs}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF92400E),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        onClick = {
                                            onSaveCurrentWithCustomTitle(titleDraft, chosenCat)
                                            addingNew = false
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Simpan", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(onClick = { addingNew = false }, modifier = Modifier.weight(1f)) {
                                        Text("Batal", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                if (favourites.isNotEmpty()) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        label = { Text("Cari dalam Kesukaan (terdekat dahulu)", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (favourites.isEmpty()) {
                    Text(
                        text = "Tiada lokasi Kesukaan disimpan lagi. Cari mana-mana destinasi atau tekan lama pada peta, kemudian klik 'Simpan ke Kesukaan' untuk menjadikannya lokasi rutin anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF4B5563),
                        softWrap = true,
                    )
                } else if (sortedFavourites.isEmpty()) {
                    Text(
                        text = "Tiada lokasi Kesukaan sepadan dengan '$filterQuery'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF4B5563),
                        softWrap = true,
                    )
                } else {
                    sortedFavourites.forEach { fav ->
                        Surface(
                            onClick = { onSelectFavourite(fav) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${fav.title} [${fav.category.labelMs}]",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        softWrap = true,
                                    )
                                    val distTxt = originPoint?.let { orig ->
                                        val m = GeoMath.distanceMeters(orig, RoutePoint(fav.latitude, fav.longitude))
                                        if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
                                    }
                                    val sub = listOfNotNull(
                                        distTxt,
                                        "Dilawati ${fav.visitCount}x",
                                        fav.addressLine.takeIf { it.isNotBlank() },
                                    ).joinToString(" | ")
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        softWrap = true,
                                    )
                                }
                                TextButton(onClick = { onDeleteFavourite(fav.id) }) {
                                    Text("Padam", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
}


/**
 * [15] Amaran Penurunan Kelajuan Mendadak 500m (daripada kelajuan malar >= 65-70 km/j memasuki Zon Kediaman / Sekolah / Hospital)
 */
@Composable
fun SuddenDeceleration500mOverlayBanner(
    alert: SuddenDecelerationAlert,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFB45309).copy(alpha = 0.96f),
        border = BorderStroke(1.8.dp, Color(0xFFFef08a)),
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "KURANGKAN KELAJUAN (${alert.distanceAheadMeters} m): ${alert.zoneTitle}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFFef08a),
                softWrap = true,
            )
            Text(
                text = "Kelajuan semasa ~${alert.cruisingSpeedKmh} km/j -> Sila perlahankan ke ${alert.targetSpeedKmh} km/j",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                softWrap = true,
            )
        }
    }
}

/**
 * [16] Lencana Zon Perlahan Semasa (Sekolah 30 km/j / Hospital 20 km/j / Kompaun 15 km/j / Kediaman 30 km/j)
 */
@Composable
fun ActiveSlowZoneOverlayPill(
    badgeText: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF7F1D1D).copy(alpha = 0.94f),
        border = BorderStroke(1.3.dp, Color(0xFFFECACA)),
        shadowElevation = 6.dp,
    ) {
        Text(
            text = "AWAS: $badgeText",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFFEF2F2),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}

/**
 * [17] Dialog Senarai "Tempat Kebiasaan" Tanpa Had (Ikon Ke-3 Di Atas Skrin Utama)
 */
@Composable
fun TempatKebiasaanMultiListDialog(
    items: List<TempatKebiasaanEntry>,
    originPoint: RoutePoint? = null,
    onSelectPlace: (TempatKebiasaanEntry) -> Unit,
    onRequestAddNew: () -> Unit,
    onDeletePlace: (String) -> Unit,
    onDismiss: () -> Unit,
    autoCollapseTrigger: Int = 0,
    onHeightChangedDp: ((Dp) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val sorted = remember(items, originPoint) {
        if (originPoint == null) items
        else items.sortedBy { GeoMath.distanceMeters(originPoint, RoutePoint(it.latitude, it.longitude)) }
    }
    ResizableMapBottomSheet(
        title = "Tempat Kebiasaan (${items.size})",
        modifier = modifier,
        initialPreset = SheetSnapPreset.HALF,
        peekHeightDp = 142.dp,
        autoCollapseTrigger = autoCollapseTrigger,
        onHeightChangedDp = onHeightChangedDp,
        onDismiss = onDismiss,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
                Button(
                    onClick = onRequestAddNew,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("+ Tambah Tempat Kebiasaan Baharu", fontWeight = FontWeight.Bold)
                }

                if (sorted.isEmpty()) {
                    Text(
                        text = "Anda boleh menyimpan seberapa banyak Tempat Kebiasaan harian di sini (cth: Sekolah Anak, Masjid Kariah, Rumah Ibu Bapa, Kedai Rutin) dan kesemuanya disimpan dalam Backup Tetapan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true,
                    )
                } else {
                    sorted.forEach { tk ->
                        val distLabel = originPoint?.let { orig ->
                            val m = GeoMath.distanceMeters(orig, RoutePoint(tk.latitude, tk.longitude))
                            if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
                        }
                        Surface(
                            onClick = { onSelectPlace(tk) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tk.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = true,
                                    )
                                    val sub = listOfNotNull(distLabel, tk.addressLine.takeIf { it.isNotBlank() }).joinToString(" | ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            softWrap = true,
                                        )
                                    }
                                }
                                TextButton(onClick = { onDeletePlace(tk.id) }) {
                                    Text("Padam", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
}

/**
 * [18] Dialog Simpan Pin Lokasi Manual (ke Rumah, Pejabat, Tempat Kebiasaan Tanpa Had, atau Kesukaan)
 */
@Composable
fun SavePinDestinationTargetDialog(
    initialTitle: String,
    addressLine: String,
    onSaveToKesukaan: (String) -> Unit,
    onSaveToTempatKebiasaan: (String) -> Unit,
    onSaveToHome: (String) -> Unit,
    onSaveToOffice: (String) -> Unit,
    onSaveToPrivate: ((String, PrivatePlaceCategory) -> Unit)? = null,
    onContributePrayerPoiToOsm: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var customTitle by remember(initialTitle) {
        mutableStateOf(if (initialTitle == "Pin Pilihan") "" else initialTitle)
    }
    var pickedPrivateCat by remember { mutableStateOf(PrivatePlaceCategory.OTHER_PRIVATE) }
    var showPrivateCatChooser by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Simpan atau Sumbang Lokasi Pin", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    singleLine = true,
                    label = { Text("Nama Lokasi") },
                    placeholder = { Text("Cth: Rumah Kampung / Surau R&R / Pejabat") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (addressLine.isNotBlank()) {
                    Text(addressLine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, softWrap = true)
                }
                Button(
                    onClick = { onSaveToTempatKebiasaan(customTitle.ifBlank { initialTitle }) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Simpan ke Tempat Kebiasaan (Ikon Atas)", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onSaveToKesukaan(customTitle.ifBlank { initialTitle }) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Simpan ke Koleksi Kesukaan", fontWeight = FontWeight.Bold)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSaveToHome(customTitle.ifBlank { "Rumah" }) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Set Rumah", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { onSaveToOffice(customTitle.ifBlank { "Pejabat" }) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Set Pejabat", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                }

                if (onSaveToPrivate != null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Button(
                        onClick = {
                            if (showPrivateCatChooser) {
                                onSaveToPrivate(customTitle.ifBlank { initialTitle }, pickedPrivateCat)
                            } else {
                                showPrivateCatChooser = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (showPrivateCatChooser) "Sahkan Simpan Lokasi Peribadi (Peranti Sahaja)" else "Simpan Lokasi Peribadi (Persendirian)",
                            fontWeight = FontWeight.Bold,
                            softWrap = true,
                        )
                    }
                    if (showPrivateCatChooser) {
                        Text(
                            text = "Disimpan setempat di peranti ini sahaja (TIDAK dikongsi ke Supabase atau OpenStreetMap):",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF5B21B6),
                            softWrap = true,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PrivatePlaceCategory.entries.take(3).forEach { cat ->
                                val sel = pickedPrivateCat == cat
                                FilterChip(
                                    selected = sel,
                                    onClick = { pickedPrivateCat = cat },
                                    label = { Text(cat.labelMs.substringBefore(" /"), fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                if (onContributePrayerPoiToOsm != null) {
                    OutlinedButton(
                        onClick = { onContributePrayerPoiToOsm(customTitle.ifBlank { initialTitle }) },
                        border = BorderStroke(1.3.dp, Color(0xFF047857)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Sumbang Surau / Masjid ke OpenStreetMap (Percuma)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF065F46),
                            softWrap = true,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}


/**
 * [19] Pil Ringkas Waktu Solat Semasa / Seterusnya di Skrin Utama Telefon (sebelah Kompas Kiblat - v3.0):
 * - Memaparkan waktu solat aktif beserta waktu tamatnya (Subuh tamat Syuruk + info Imsak; solat wajib lain tamat masuk solat seterusnya).
 * - Ketik sekali untuk membuka Jadual Penuh Waktu Solat JAKIM v3.0.
 */
@Composable
fun MainScreenPrayerStatusPill(
    summary: PrayerStatusSummary?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.2.dp, Color(0xFF059669)),
        tonalElevation = 4.dp,
        shadowElevation = 5.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(0.5.dp),
        ) {
            if (summary == null) {
                Text(
                    text = "Waktu Solat",
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Zon JAKIM",
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                val activeW = summary.activeWindow
                if (activeW != null) {
                    val endStr = TimeFormat12h.format(activeW.endTime)
                    Text(
                        text = "${activeW.name} • ${summary.zone.code}",
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val secondLine = if (activeW.name == "Subuh") {
                        val ims = activeW.imsakTime?.let { TimeFormat12h.format(it) }
                            ?: TimeFormat12h.formatRaw24hClock(summary.today.imsak)
                        "Imsak $ims • Tamat $endStr"
                    } else {
                        "Tamat ${activeW.endBoundaryName} $endStr"
                    }
                    Text(
                        text = secondLine,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    val upN = summary.upcomingName ?: "Zohor"
                    val upT = summary.upcomingTime?.let { TimeFormat12h.format(it) }.orEmpty()
                    Text(
                        text = "$upN $upT",
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subNote = if (upN == "Subuh") {
                        val ims = summary.upcomingImsakTime?.let { TimeFormat12h.format(it) }
                            ?: TimeFormat12h.formatRaw24hClock(summary.today.imsak)
                        "Imsak $ims • ${summary.zone.code}"
                    } else {
                        "Zon ${summary.zone.code}"
                    }
                    Text(
                        text = subNote,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * [20] Dialog Jadual Penuh Waktu Solat Wajib JAKIM (LaluMana? v3.0):
 * - Memaparkan Waktu Mula & Waktu Tamat bagi kesemua 5 Solat Wajib:
 *   1. Subuh: Disertakan info Waktu Imsak, bermula masuk Subuh & TAMAT sejurus masuk waktu Syuruk.
 *   2. Zohor: Bermula masuk Zohor & TAMAT sejurus masuk waktu Asar.
 *   3. Asar: Bermula masuk Asar & TAMAT sejurus masuk waktu Maghrib.
 *   4. Maghrib: Bermula masuk Maghrib & TAMAT sejurus masuk waktu Isyak.
 *   5. Isyak: Bermula masuk Isyak & TAMAT sejurus masuk waktu Subuh keesokan hari.
 */
@Composable
fun JakimFullPrayerScheduleDialog(
    summary: PrayerStatusSummary?,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = summary?.let { "Jadual Waktu Solat (${it.zone.code})" } ?: "Jadual Waktu Solat JAKIM",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (summary != null) {
                    val hijriPart = summary.today.hijriDate.takeIf { it.isNotBlank() }?.let { " • Hijri $it" }.orEmpty()
                    Text(
                        text = "${summary.zone.name}$hijriPart",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true,
                    )
                }
            }
        },
        text = {
            if (summary == null) {
                Text(
                    text = "Sedang mengesan lokasi GPS untuk memuatkan jadual waktu solat JAKIM...",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                val activeName = summary.activeWindow?.name
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Kaedah Waktu Tamat: Semua solat wajib tamat sejurus masuk waktu solat wajib seterusnya, KECUALI Solat Subuh yang tamat sejurus masuk waktu Syuruk.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(9.dp),
                            softWrap = true,
                        )
                    }

                    summary.allTodayWindows.forEach { win ->
                        val isCurrent = win.name == activeName
                        val isUpcoming = !isCurrent && win.name == summary.upcomingName
                        val startStr = TimeFormat12h.format(win.startTime)
                        val endStr = TimeFormat12h.format(win.endTime)

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isCurrent -> Color(0xFF065F46).copy(alpha = 0.16f)
                                isUpcoming -> Color(0xFFD97706).copy(alpha = 0.12f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = if (isCurrent) 1.8.dp else 1.dp,
                                color = when {
                                    isCurrent -> Color(0xFF10B981)
                                    isUpcoming -> Color(0xFFF59E0B)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = win.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (isCurrent) {
                                            val remM = summary.minutesUntilActiveEnd ?: 0L
                                            val remTxt = if (remM >= 60) "${remM / 60}j ${remM % 60}m" else "${remM} min"
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFF059669),
                                            ) {
                                                Text(
                                                    text = "AKTIF • Baki $remTxt",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        } else if (isUpcoming) {
                                            val upM = summary.minutesUntilUpcoming ?: 0L
                                            val upTxt = if (upM >= 60) "${upM / 60}j ${upM % 60}m" else "${upM} min"
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFD97706),
                                            ) {
                                                Text(
                                                    text = "Seterusnya ($upTxt)",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = startStr,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                // Khas Paparan Waktu Subuh: sertakan maklumat Waktu Imsak & Tamat sejurus masuk Syuruk!
                                if (win.name == "Subuh") {
                                    val imsakClock = win.imsakTime?.let { TimeFormat12h.format(it) }
                                        ?: TimeFormat12h.formatRaw24hClock(summary.today.imsak)
                                    Text(
                                        text = "Waktu Imsak: $imsakClock  |  Mula Subuh: $startStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD97706),
                                        softWrap = true,
                                    )
                                    Text(
                                        text = "Waktu Tamat Subuh: $endStr (Sejurus masuk waktu Syuruk)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        softWrap = true,
                                    )
                                } else {
                                    Text(
                                        text = "Mula: $startStr  •  Waktu Tamat: $endStr (Sejurus masuk ${win.endBoundaryName})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        softWrap = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup", fontWeight = FontWeight.Bold)
            }
        },
    )
}

/**
 * [21] Dialog Pengurusan Lokasi Peribadi (Persendirian di Peranti Sahaja - TIDAK dimuat naik ke pelayan)
 */
@Composable
fun PrivatePlacesManagerDialog(
    places: List<PrivatePlaceEntry>,
    originPoint: RoutePoint? = null,
    showOnMap: Boolean,
    onToggleShowOnMap: (Boolean) -> Unit,
    canSaveCurrentPinOrGps: Boolean,
    currentCandidateTitle: String,
    currentCandidateAddress: String,
    onSelectPrivatePlace: (PrivatePlaceEntry) -> Unit,
    onSaveCurrentAsPrivate: (String, String, PrivatePlaceCategory) -> Unit,
    onDeletePrivatePlace: (String) -> Unit,
    onDismiss: () -> Unit,
    autoCollapseTrigger: Int = 0,
    onHeightChangedDp: ((Dp) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var searchFilter by remember { mutableStateOf("") }
    var addMode by remember { mutableStateOf(false) }
    var newTitle by remember(currentCandidateTitle) {
        mutableStateOf(if (currentCandidateTitle == "Pin Pilihan") "" else currentCandidateTitle)
    }
    var newNote by remember { mutableStateOf("") }
    var pickedCat by remember { mutableStateOf(PrivatePlaceCategory.OTHER_PRIVATE) }

    val filtered = remember(places, searchFilter, originPoint) {
        val q = searchFilter.trim().lowercase(Locale.US)
        val base = if (q.isEmpty()) places else places.filter { p ->
            "${p.title} ${p.note} ${p.addressLine} ${p.category.labelMs}".lowercase(Locale.US).contains(q)
        }
        if (originPoint == null) base
        else base.sortedBy { GeoMath.distanceMeters(originPoint, RoutePoint(it.latitude, it.longitude)) }
    }

    ResizableMapBottomSheet(
        title = "Lokasi Peribadi Saya (${places.size})",
        modifier = modifier,
        initialPreset = SheetSnapPreset.HALF,
        peekHeightDp = 148.dp,
        autoCollapseTrigger = autoCollapseTrigger,
        onHeightChangedDp = onHeightChangedDp,
        onDismiss = onDismiss,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF5F3FF),
                border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Papar Pin Peribadi di Peta",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4C1D95),
                        )
                        Text(
                            text = "100% persendirian pada peranti (tidak dihantar ke OSM / Supabase).",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF6D28D9),
                            softWrap = true,
                        )
                    }
                    Switch(checked = showOnMap, onCheckedChange = onToggleShowOnMap)
                }
            }

            if (canSaveCurrentPinOrGps) {
                OutlinedButton(
                    onClick = { addMode = !addMode },
                    border = BorderStroke(1.2.dp, Color(0xFF6D28D9)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (addMode) "Tutup Borang Simpan" else "+ Simpan Pin / GPS Semasa sebagai Lokasi Peribadi",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF5B21B6),
                    )
                }
            }

            if (addMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Color(0xFF8B5CF6)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            singleLine = true,
                            label = { Text("Nama Lokasi Peribadi") },
                            placeholder = { Text("Cth: Kebun Kampung / Rumah Mak / Tapak Kerja") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = newNote,
                            onValueChange = { newNote = it },
                            singleLine = true,
                            label = { Text("Catatan Peribadi (Opsyenal)") },
                            placeholder = { Text("Cth: Pintu pagar hijau / kod akses") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            PrivatePlaceCategory.entries.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { cat ->
                                        val picked = pickedCat == cat
                                        Surface(
                                            onClick = { pickedCat = cat },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (picked) Color(0xFF6D28D9) else Color.White,
                                            border = BorderStroke(1.dp, Color(0xFF8B5CF6)),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = cat.labelMs,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (picked) Color.White else Color(0xFF4C1D95),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        Button(
                            onClick = {
                                onSaveCurrentAsPrivate(
                                    newTitle.ifBlank { "Lokasi Peribadi" },
                                    newNote,
                                    pickedCat,
                                )
                                addMode = false
                                newNote = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Simpan Lokasi Peribadi", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (places.isNotEmpty()) {
                OutlinedTextField(
                    value = searchFilter,
                    onValueChange = { searchFilter = it },
                    singleLine = true,
                    label = { Text("Tapis lokasi peribadi...") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (filtered.isEmpty()) {
                Text(
                    text = "Belum ada lokasi peribadi disimpan. Aktifkan Mod Satelit + Pin Manual di peta untuk menanda koordinat tepat bagi kegunaan peribadi anda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = true,
                )
            } else {
                filtered.forEach { item ->
                    val distLabel = originPoint?.let { orig ->
                        val m = GeoMath.distanceMeters(orig, RoutePoint(item.latitude, item.longitude))
                        if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
                    }
                    Surface(
                        onClick = { onSelectPrivatePlace(item) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF4C1D95),
                                    softWrap = true,
                                )
                                val sub = listOfNotNull(
                                    item.category.labelMs,
                                    distLabel,
                                    item.note.takeIf { it.isNotBlank() },
                                    item.addressLine.takeIf { it.isNotBlank() && item.note.isBlank() },
                                ).joinToString(" | ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    softWrap = true,
                                )
                            }
                            TextButton(onClick = { onDeletePrivatePlace(item.id) }) {
                                Text("Padam", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * [22] Dialog Sumbangan POI Tempat Solat (Masjid, Surau R&R, Surau Pejabat Kerajaan, Musolla)
 * terus ke OpenStreetMap secara percuma melalui OSM Notes API (/api/0.6/notes.json).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContributeOsmPrayerPoiDialog(
    latitude: Double,
    longitude: Double,
    initialName: String,
    initialAddress: String,
    isSatelliteActive: Boolean,
    onSwitchToSatelliteAndPickPin: () -> Unit,
    onSubmittedSuccess: (OsmPrayerPoiSubmission, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedKind by remember { mutableStateOf(PrayerPoiKind.SURAU_RNR) }
    var nameDraft by remember(initialName) {
        mutableStateOf(
            if (initialName == "Pin Pilihan" || initialName == "Pin Geo" || initialName.isBlank()) ""
            else initialName
        )
    }
    var levelDraft by remember { mutableStateOf("") }
    var operatorDraft by remember { mutableStateOf("") }
    var accessChoice by remember { mutableStateOf(PrayerPoiKind.SURAU_RNR.defaultAccess) }
    var is24h by remember { mutableStateOf(PrayerPoiKind.SURAU_RNR.default24h) }
    var hasJumaat by remember { mutableStateOf(PrayerPoiKind.SURAU_RNR.defaultJumaat) }
    var hasFemale by remember { mutableStateOf(true) }
    var hasWudhu by remember { mutableStateOf(true) }
    var isOku by remember { mutableStateOf(false) }
    var hasAircond by remember { mutableStateOf(false) }
    var extraNote by remember(initialAddress) { mutableStateOf(initialAddress) }

    var submitting by remember { mutableStateOf(false) }
    var lastSubmitted by remember { mutableStateOf<OsmPrayerPoiSubmission?>(null) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    val draftSubmission = remember(
        nameDraft, selectedKind, latitude, longitude, levelDraft, operatorDraft,
        accessChoice, is24h, hasJumaat, hasFemale, hasWudhu, isOku, hasAircond, extraNote,
    ) {
        OsmPrayerPoiSubmission(
            id = "",
            name = nameDraft.ifBlank { "${selectedKind.defaultNamePrefix} ..." },
            kind = selectedKind,
            latitude = latitude,
            longitude = longitude,
            level = levelDraft,
            operatorName = operatorDraft,
            access = accessChoice,
            is24Hours = is24h,
            hasFridayJumaat = hasJumaat,
            hasFemaleSpace = hasFemale,
            hasWudhu = hasWudhu,
            isWheelchairFriendly = isOku,
            hasAircond = hasAircond,
            extraNote = extraNote,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Sumbang Surau / Masjid ke OSM",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF064E3B),
                )
                Text(
                    text = String.format(Locale.US, "Koordinat: %.5f, %.5f", latitude, longitude),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isSatelliteActive) {
                    FilledTonalButton(
                        onClick = {
                            onSwitchToSatelliteAndPickPin()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Buka Mod Satelit + Pin Manual untuk Lokasi Tepat",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            softWrap = true,
                        )
                    }
                }

                Text("1. Pilih Jenis Tempat Solat:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PrayerPoiKind.entries.forEach { kind ->
                        val sel = selectedKind == kind
                        FilterChip(
                            selected = sel,
                            onClick = {
                                selectedKind = kind
                                accessChoice = kind.defaultAccess
                                is24h = kind.default24h
                                hasJumaat = kind.defaultJumaat
                            },
                            label = { Text(kind.labelMs, fontSize = 11.sp) },
                        )
                    }
                }

                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    label = { Text("Nama Penuh Surau / Masjid *") },
                    placeholder = { Text("Cth: Surau Aras 2 JPN Putrajaya / Surau R&R Seremban") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = levelDraft,
                        onValueChange = { levelDraft = it },
                        singleLine = true,
                        label = { Text("Aras (Level)") },
                        placeholder = { Text("G / 2 / B1") },
                        modifier = Modifier.weight(0.4f),
                    )
                    OutlinedTextField(
                        value = operatorDraft,
                        onValueChange = { operatorDraft = it },
                        singleLine = true,
                        label = { Text("Bangunan / Agensi") },
                        placeholder = { Text("PLUS / JPN / Petronas") },
                        modifier = Modifier.weight(0.6f),
                    )
                }

                Text("2. Akses Masuk:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    PrayerPoiAccess.entries.forEach { acc ->
                        val sel = accessChoice == acc
                        Surface(
                            onClick = { accessChoice = acc },
                            shape = RoundedCornerShape(8.dp),
                            color = if (sel) Color(0xFF065F46) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = acc.labelMs.substringBefore(" ("),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                            )
                        }
                    }
                }

                Text("3. Kemudahan Tersedia:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(selected = is24h, onClick = { is24h = !is24h }, label = { Text("24 Jam", fontSize = 11.sp) })
                    FilterChip(selected = hasJumaat, onClick = { hasJumaat = !hasJumaat }, label = { Text("Solat Jumaat", fontSize = 11.sp) })
                    FilterChip(selected = hasFemale, onClick = { hasFemale = !hasFemale }, label = { Text("Ruang Wanita", fontSize = 11.sp) })
                    FilterChip(selected = hasWudhu, onClick = { hasWudhu = !hasWudhu }, label = { Text("Wudhu", fontSize = 11.sp) })
                    FilterChip(selected = isOku, onClick = { isOku = !isOku }, label = { Text("Mesra OKU", fontSize = 11.sp) })
                    FilterChip(selected = hasAircond, onClick = { hasAircond = !hasAircond }, label = { Text("Aircond", fontSize = 11.sp) })
                }

                OutlinedTextField(
                    value = extraNote,
                    onValueChange = { extraNote = it },
                    label = { Text("Catatan Panduan / Mercu Tanda") },
                    placeholder = { Text("Cth: Sebelah kafeteria Blok C / berdekatan tandas awam") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFECFDF5),
                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Pratonton Tag OpenStreetMap:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF064E3B),
                        )
                        Text(
                            text = draftSubmission.formatOsmTagsText(),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = Color(0xFF065F46),
                        )
                    }
                }

                feedbackMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (lastSubmitted?.osmNoteId != null) Color(0xFF059669) else Color(0xFFB45309),
                        softWrap = true,
                    )
                }

                if (lastSubmitted != null) {
                    val done = lastSubmitted!!
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { OsmPrayerPoiContributor.openOsmNoteOrEditorInBrowser(context, done) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (done.osmNoteId != null) "Buka Nota #${done.osmNoteId}" else "Buka iD Editor", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { OsmPrayerPoiContributor.launchGitHubPoiIssue(context, done) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Kongsi GitHub", fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        OsmPrayerPoiContributor.copyTagsToClipboard(context, draftSubmission)
                        feedbackMsg = "Tag OSM disalin ke papan keratan!"
                    },
                ) {
                    Text("Salin Tag", fontSize = 12.sp)
                }
                Button(
                    enabled = !submitting && nameDraft.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    onClick = {
                        submitting = true
                        feedbackMsg = "Menghantar Nota POI percuma ke OpenStreetMap..."
                        scope.launch {
                            val res = OsmPrayerPoiContributor.submitAndPublishToOsmNote(
                                context = context,
                                draft = draftSubmission.copy(name = nameDraft.trim()),
                            )
                            submitting = false
                            res.onSuccess { saved ->
                                lastSubmitted = saved
                                val notePart = saved.osmNoteId?.let { "Nota OSM #$it" } ?: "OSM"
                                val okMsg = "Berjaya dihantar ($notePart) & ditambah ke peta tempatan!"
                                feedbackMsg = okMsg
                                onSubmittedSuccess(saved, okMsg)
                            }.onFailure { err ->
                                feedbackMsg = err.localizedMessage ?: "Disimpan di peranti untuk dihantar kemudian."
                            }
                        }
                    },
                ) {
                    Text(if (submitting) "Menghantar..." else "Hantar ke OSM", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )
}
