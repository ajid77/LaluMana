package my.muslimmaps.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AltRoute
import androidx.compose.material.icons.outlined.CarCrash
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import my.muslimmaps.analytics.TripAnalyticsJournal
import my.muslimmaps.navigation.TripSynopsisReport
import my.muslimmaps.report.RoadHazardSubType
import my.muslimmaps.report.RoadHazardType
import java.util.Locale

private val PastelCreamSurface = Color(0xFFFFFDF7)
private val CrispSlateBorder = Color(0xFF475569)
private val DeepInkText = Color(0xFF0F172A)
private val MutedSlateText = Color(0xFF475569)

@Composable
fun RightAlignedHazardBarsOverlay(
    expandedCategory: RoadHazardType?,
    onToggleCategory: (RoadHazardType) -> Unit,
    onSelectHazard: (RoadHazardType, RoadHazardSubType?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = PastelCreamSurface,
            border = BorderStroke(1.5.dp, CrispSlateBorder),
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pilih Kategori",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = DeepInkText,
                    modifier = Modifier.padding(start = 4.dp, end = 2.dp),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Tutup menu lapor",
                        tint = DeepInkText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        for (category in RoadHazardType.orderedForMenu) {
            val isExpanded = expandedCategory == category
            val hasSub = category.subTypes().isNotEmpty()
            val fillColor = Color(category.pastelFillHex)
            val borderColor = Color(category.pastelBorderHex)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isExpanded && hasSub) {
                    HazardSubBar(
                        category = category,
                        onSelectSub = { sub -> onSelectHazard(category, sub) },
                    )
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = fillColor,
                    border = BorderStroke(if (isExpanded) 2.2.dp else 1.6.dp, borderColor),
                    shadowElevation = 6.dp,
                    modifier = Modifier.clickable {
                        if (hasSub) {
                            onToggleCategory(category)
                        } else {
                            onSelectHazard(category, null)
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CategoryLeadIcon(type = category, tint = borderColor)
                        Text(
                            text = category.titleMs,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (hasSub) {
                            Text(
                                text = if (isExpanded) "‹" else "›",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = borderColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HazardSubBar(
    category: RoadHazardType,
    onSelectSub: (RoadHazardSubType) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PastelCreamSurface,
        border = BorderStroke(1.8.dp, Color(category.pastelBorderHex)),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (sub in category.subTypes()) {
                val tileFill = when (sub) {
                    RoadHazardSubType.HOLE -> Color(0xFFFEF3C7)
                    RoadHazardSubType.OBJECT -> Color(0xFFFFEDD5)
                    RoadHazardSubType.ANIMAL -> Color(0xFFF3E8FF)
                    RoadHazardSubType.SPEED_TRAP_VISIBLE -> Color(0xFFDBEAFE)
                    RoadHazardSubType.SPEED_TRAP_HIDDEN -> Color(0xFFE0E7FF)
                }
                val tileBorder = when (sub) {
                    RoadHazardSubType.HOLE -> Color(0xFFB45309)
                    RoadHazardSubType.OBJECT -> Color(0xFFC2410C)
                    RoadHazardSubType.ANIMAL -> Color(0xFF6D28D9)
                    RoadHazardSubType.SPEED_TRAP_VISIBLE -> Color(0xFF1D4ED8)
                    RoadHazardSubType.SPEED_TRAP_HIDDEN -> Color(0xFF4338CA)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tileFill,
                    border = BorderStroke(1.4.dp, tileBorder),
                    modifier = Modifier.clickable { onSelectSub(sub) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        SubTypeDistinctIcon(sub = sub, tint = tileBorder)
                        Text(
                            text = sub.labelMs,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryLeadIcon(type: RoadHazardType, tint: Color) {
    val icon = when (type) {
        RoadHazardType.ACCIDENT -> Icons.Outlined.CarCrash
        RoadHazardType.VEHICLE_ON_SHOULDER -> Icons.Outlined.DirectionsCar
        RoadHazardType.ROAD_HAZARD_OBSTACLE -> Icons.Outlined.WarningAmber
        RoadHazardType.POLICE_SPEED_TRAP -> Icons.Outlined.Radar
        RoadHazardType.ROAD_CLOSED -> Icons.Outlined.HorizontalRule
        RoadHazardType.NATURAL_DISASTER -> Icons.Outlined.Forest
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(20.dp),
    )
}

@Composable
private fun SubTypeDistinctIcon(sub: RoadHazardSubType, tint: Color) {
    val icon = when (sub) {
        RoadHazardSubType.HOLE -> Icons.Outlined.GpsFixed
        RoadHazardSubType.OBJECT -> Icons.Outlined.WarningAmber
        RoadHazardSubType.ANIMAL -> Icons.Outlined.Pets
        RoadHazardSubType.SPEED_TRAP_VISIBLE -> Icons.Outlined.Visibility
        RoadHazardSubType.SPEED_TRAP_HIDDEN -> Icons.Outlined.VisibilityOff
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(18.dp),
    )
}

@Composable
fun TripSynopsisCompactCard(
    context: Context,
    synopsis: TripSynopsisReport,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var emailInput by remember { mutableStateOf(TripAnalyticsJournal.readRecipientEmail(context)) }
    var showEmailDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = PastelCreamSurface,
            border = BorderStroke(2.dp, CrispSlateBorder),
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFE0F2FE),
                            border = BorderStroke(1.5.dp, Color(0xFF0369A1)),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Flag,
                                    contentDescription = null,
                                    tint = Color(0xFF0369A1),
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Sinopsis Perjalanan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText,
                            )
                            Text(
                                text = "Tiba: ${synopsis.destinationName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Tutup", tint = DeepInkText)
                    }
                }

                val distKm = synopsis.totalDistanceMeters / 1000.0
                val mins = (synopsis.totalElapsedSeconds / 60L).coerceAtLeast(1L)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompactMetricTile(
                        icon = { Icon(Icons.Outlined.Straighten, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp)) },
                        value = String.format(Locale.US, "%.1f km", distKm),
                        label = "Jarak",
                        fill = Color(0xFFDBEAFE),
                        border = Color(0xFF1D4ED8),
                        modifier = Modifier.weight(1f),
                    )
                    CompactMetricTile(
                        icon = { Icon(Icons.Outlined.Timer, null, tint = Color(0xFFC2410C), modifier = Modifier.size(18.dp)) },
                        value = "$mins min",
                        label = "Masa",
                        fill = Color(0xFFFFEDD5),
                        border = Color(0xFFC2410C),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompactMetricTile(
                        icon = { Icon(Icons.Outlined.Speed, null, tint = Color(0xFF0E7490), modifier = Modifier.size(18.dp)) },
                        value = String.format(Locale.US, "%.0f km/j", synopsis.averageSpeedKmh),
                        label = "Purata (Maks ${String.format(Locale.US, "%.0f", synopsis.maxSpeedKmh)})",
                        fill = Color(0xFFE0F7FA),
                        border = Color(0xFF0E7490),
                        modifier = Modifier.weight(1f),
                    )
                    CompactMetricTile(
                        icon = { Icon(Icons.Outlined.Security, null, tint = Color(0xFF6D28D9), modifier = Modifier.size(18.dp)) },
                        value = if (synopsis.speedLimitExceedCount == 0) "Patuh" else "${synopsis.speedLimitExceedCount}x Had Laju",
                        label = "Jam >1m: ${synopsis.zeroSpeedStopsOverOneMinCount}x",
                        fill = Color(0xFFEDE9FE),
                        border = Color(0xFF6D28D9),
                        modifier = Modifier.weight(1f),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.5.dp, Color(0xFF94A3B8)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AltRoute,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Laluan Anda vs Cadangan",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText,
                            )
                        }

                        val maxMin = maxOf(
                            mins.toFloat(),
                            synopsis.benchmarksCompared.maxOfOrNull { (it.durationSeconds / 60.0).toFloat() } ?: 1f,
                            1f,
                        )

                        ComparisonRowBar(
                            title = synopsis.chosenRouteModeLabel,
                            metricsText = String.format(Locale.US, "%d min • %.1f km", mins, distKm),
                            badgeText = if (synopsis.learnedPatternSaved) "Corak Dipelajari" else "Laluan Aktif",
                            ratio = (mins.toFloat() / maxMin).coerceIn(0.15f, 1f),
                            barColor = Color(0xFFD97706),
                            badgeBg = Color(0xFFFEF3C7),
                            badgeFg = Color(0xFF92400E),
                        )

                        for (b in synopsis.benchmarksCompared.take(3)) {
                            val bMin = (b.durationSeconds / 60.0).toInt().coerceAtLeast(1)
                            val bKm = b.distanceMeters / 1000.0
                            ComparisonRowBar(
                                title = "${b.label} (${b.summaryRoad})",
                                metricsText = String.format(Locale.US, "%d min • %.1f km", bMin, bKm),
                                badgeText = b.badgeText,
                                ratio = (bMin.toFloat() / maxMin).coerceIn(0.15f, 1f),
                                barColor = Color(0xFF2563EB),
                                badgeBg = Color(0xFFDBEAFE),
                                badgeFg = Color(0xFF1E40AF),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showEmailDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, Color(0xFF0369A1)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFFE0F2FE),
                            contentColor = Color(0xFF0C4A6E),
                        ),
                        modifier = Modifier.weight(1.25f),
                    ) {
                        Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Emel Grafik & Data",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Button(
                        onClick = onClose,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1E293B),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.weight(0.75f),
                    ) {
                        Text("Selesai", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showEmailDialog) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PastelCreamSurface,
                border = BorderStroke(2.dp, CrispSlateBorder),
                shadowElevation = 18.dp,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Hantar Kajian ke Emel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DeepInkText,
                    )
                    Text(
                        text = "Melampirkan Grafik Infografik (.PNG) dan Dataset (.CSV) secara serentak.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateText,
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        singleLine = true,
                        label = { Text("Alamat Emel Penerima") },
                        placeholder = { Text("nama@contoh.com") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(onClick = { showEmailDialog = false }) {
                            Text("Batal")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                showEmailDialog = false
                                TripAnalyticsJournal.launchDualAttachmentEmail(
                                    context = context,
                                    recipientEmail = emailInput,
                                    latestSynopsis = synopsis,
                                    isMonthly = false,
                                )
                            },
                        ) {
                            Text("Hantar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactMetricTile(
    icon: @Composable () -> Unit,
    value: String,
    label: String,
    fill: Color,
    border: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = fill,
        border = BorderStroke(1.4.dp, border),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                icon()
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = DeepInkText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlateText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ComparisonRowBar(
    title: String,
    metricsText: String,
    badgeText: String,
    ratio: Float,
    barColor: Color,
    badgeBg: Color,
    badgeFg: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = DeepInkText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeBg,
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            text = metricsText,
            style = MaterialTheme.typography.labelSmall,
            color = MutedSlateText,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
        ) {
            drawRoundRect(
                color = Color(0xFFE2E8F0),
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = CornerRadius(8f, 8f),
            )
            drawRoundRect(
                color = barColor,
                topLeft = Offset.Zero,
                size = Size(size.width * ratio.coerceIn(0.08f, 1f), size.height),
                cornerRadius = CornerRadius(8f, 8f),
            )
        }
    }
}
