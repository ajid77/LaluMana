package my.muslimmaps.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class SheetSnapPreset(val labelMs: String) {
    PEEK("Ringkas"),
    HALF("Separuh"),
    EXPANDED("Penuh"),
}

/**
 * Panel Bawah Boleh Laras Naik-Turun Tanpa Menutup Skrin Peta (LaluMana? v3.1.0):
 * - Boleh ditarik bebas ke atas atau ke bawah menggunakan jari pada bar pemegang (drag handle),
 *   atau diketik pada pil saiz ("Ringkas" / "Separuh" / "Penuh") supaya peta 3D di belakang kekal jelas & interaktif.
 * - Menyokong lipatan automatik ke tahap Ringkas apabila pengguna mula menggeser peta (`autoCollapseTrigger`).
 */
@Composable
fun ResizableMapBottomSheet(
    title: String,
    modifier: Modifier = Modifier,
    initialPreset: SheetSnapPreset = SheetSnapPreset.HALF,
    peekHeightDp: Dp = 148.dp,
    halfFraction: Float = 0.43f,
    expandedFraction: Float = 0.74f,
    autoCollapseTrigger: Int = 0,
    onHeightChangedDp: ((Dp) -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    content: @Composable ColumnScope.(isCompactPeek: Boolean) -> Unit,
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenHeightDp = configuration.screenHeightDp.coerceAtLeast(520).dp

    val minDp = peekHeightDp
    val halfDp = (screenHeightDp * halfFraction).coerceIn(minDp + 70.dp, 410.dp)
    val maxDp = (screenHeightDp * expandedFraction).coerceAtLeast(halfDp + 80.dp)

    fun dpForPreset(preset: SheetSnapPreset): Float = when (preset) {
        SheetSnapPreset.PEEK -> minDp.value
        SheetSnapPreset.HALF -> halfDp.value
        SheetSnapPreset.EXPANDED -> maxDp.value
    }

    var targetHeightVal by remember(initialPreset) {
        mutableFloatStateOf(dpForPreset(initialPreset))
    }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(autoCollapseTrigger) {
        if (autoCollapseTrigger > 0 && targetHeightVal > minDp.value + 16f) {
            targetHeightVal = minDp.value
        }
    }

    val animatedHeightDp by animateDpAsState(
        targetValue = targetHeightVal.dp,
        animationSpec = tween(durationMillis = if (isDragging) 0 else 190),
        label = "ResizableBottomSheetHeight",
    )

    LaunchedEffect(animatedHeightDp) {
        onHeightChangedDp?.invoke(animatedHeightDp)
    }

    val activePreset: SheetSnapPreset? = when {
        kotlin.math.abs(targetHeightVal - minDp.value) <= 22f -> SheetSnapPreset.PEEK
        kotlin.math.abs(targetHeightVal - halfDp.value) <= 28f -> SheetSnapPreset.HALF
        kotlin.math.abs(targetHeightVal - maxDp.value) <= 28f -> SheetSnapPreset.EXPANDED
        else -> null
    }
    val isCompactPeek = animatedHeightDp <= minDp + 24.dp

    val dragState = rememberDraggableState { deltaPx ->
        val deltaDp = with(density) { deltaPx.toDp().value }
        // Menarik ke atas (deltaPx negatif) menambah ketinggian; menarik ke bawah mengurangkan ketinggian
        targetHeightVal = (targetHeightVal - deltaDp).coerceIn(minDp.value, maxDp.value)
    }

    Surface(
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .heightIn(min = minDp, max = animatedHeightDp),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            // Zon Pemegang Tarik Naik-Turun (Drag Handle + Tajuk + Butang Saiz Pantas)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStarted = { isDragging = true },
                        onDragStopped = { isDragging = false },
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF059669).copy(alpha = 0.72f))
                        .clickable {
                            val next = when (activePreset) {
                                SheetSnapPreset.PEEK -> SheetSnapPreset.HALF
                                SheetSnapPreset.HALF -> SheetSnapPreset.EXPANDED
                                else -> SheetSnapPreset.PEEK
                            }
                            targetHeightVal = dpForPreset(next)
                        }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SheetSnapPreset.entries.forEach { preset ->
                            val sel = activePreset == preset
                            Surface(
                                onClick = { targetHeightVal = dpForPreset(preset) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) Color(0xFF059669) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (sel) Color(0xFF059669) else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Text(
                                    text = preset.labelMs,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }

                        if (onDismiss != null) {
                            Spacer(Modifier.width(2.dp))
                            Surface(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            ) {
                                Text(
                                    text = "✕",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content(isCompactPeek)
            }
        }
    }
}

/**
 * Bekas Senarai Cadangan Carian Di Bawah Search Bar Dengan Pemegang Tarik Naik-Turun (LaluMana? v3.1.0):
 * - Membolehkan senarai cadangan destinasi / kategori ditarik pendek (sehingga 1 baris ~88dp) atau ditarik panjang (~430dp)
 *   tanpa menutup keseluruhan peta di bawahnya!
 */
@Composable
fun ResizableTopSearchDropdownContainer(
    itemCount: Int,
    autoCollapseTrigger: Int = 0,
    onHideDropdown: () -> Unit,
    modifier: Modifier = Modifier,
    listContent: @Composable (Modifier) -> Unit,
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val maxAllowedDp = (configuration.screenHeightDp * 0.56f).coerceIn(240f, 440f)
    val minAllowedDp = 86f
    val defaultHalfDp = 215f.coerceAtMost(maxAllowedDp)

    var listMaxHeightVal by remember { mutableFloatStateOf(defaultHalfDp) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(autoCollapseTrigger) {
        if (autoCollapseTrigger > 0 && listMaxHeightVal > minAllowedDp + 12f) {
            listMaxHeightVal = minAllowedDp
        }
    }

    val animatedMaxDp by animateDpAsState(
        targetValue = listMaxHeightVal.dp,
        animationSpec = tween(durationMillis = if (isDragging) 0 else 170),
        label = "ResizableDropdownHeight",
    )

    val bottomDragState = rememberDraggableState { deltaPx ->
        val deltaDp = with(density) { deltaPx.toDp().value }
        // Pemegang berada di bawah senarai: tarik ke bawah (+deltaDp) memanjangkan senarai, tolak ke atas (-deltaDp) memendekkan senarai
        listMaxHeightVal = (listMaxHeightVal + deltaDp).coerceIn(minAllowedDp, maxAllowedDp)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        border = BorderStroke(1.2.dp, Color(0xFF10B981).copy(alpha = 0.7f)),
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Bar Atas 2 Baris: Tajuk + Tutup di atas, pil saiz landskap di baris bawah
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Hasil Carian ($itemCount) • Tarik bawah ↕",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )

                    Surface(
                        onClick = onHideDropdown,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = "Tutup",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        "Ringkas" to minAllowedDp,
                        "Separuh" to defaultHalfDp,
                        "Penuh" to maxAllowedDp,
                    ).forEach { (lbl, targetVal) ->
                        val active = kotlin.math.abs(listMaxHeightVal - targetVal) <= 22f
                        Surface(
                            onClick = { listMaxHeightVal = targetVal },
                            shape = RoundedCornerShape(7.dp),
                            color = if (active) Color(0xFF059669) else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = lbl,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Kandungan Senarai (LazyColumn) dengan had ketinggian boleh laras
            listContent(Modifier.heightIn(max = animatedMaxDp))

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Pemegang Tarik Naik-Turun di Bawah Senarai (Bottom Resize Grip)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        state = bottomDragState,
                        orientation = Orientation.Vertical,
                        onDragStarted = { isDragging = true },
                        onDragStopped = { isDragging = false },
                    )
                    .clickable {
                        listMaxHeightVal = when {
                            listMaxHeightVal <= minAllowedDp + 24f -> defaultHalfDp
                            listMaxHeightVal < maxAllowedDp - 30f -> maxAllowedDp
                            else -> minAllowedDp
                        }
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(4.5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF059669).copy(alpha = 0.75f))
                )
            }
        }
    }
}
