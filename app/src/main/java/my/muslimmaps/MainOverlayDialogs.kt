package my.muslimmaps

import android.location.Location
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.car.CarAutoReadiness
import my.muslimmaps.highway.UpcomingHighwayRnrBanner
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.places.QuickTagSlot
import my.muslimmaps.places.SavedQuickTag
import my.muslimmaps.prayer.LivePrayerOverlayModel
import my.muslimmaps.report.HazardSubOption
import my.muslimmaps.report.RoadHazardType
import my.muslimmaps.ui.ResizableMapBottomSheet
import my.muslimmaps.ui.SheetSnapPreset
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale

@Composable
internal fun UpcomingHighwayRnrOverlayCard(
    banner: UpcomingHighwayRnrBanner,
    onTapSinggah: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF064E3B).copy(alpha = 0.90f),
        border = BorderStroke(1.dp, Color(0xFF34D399)),
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "🛣️ ${banner.stop.name} · ${banner.formattedDistanceLabel()} (${banner.facilityBadge})",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFECFDF5),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Surface(
                onClick = onTapSinggah,
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF10B981),
            ) {
                Text(
                    text = "Singgah",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF022C22),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
internal fun HazardBadgeIcon(
    hazard: RoadHazardType,
    tintColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = tintColor,
        modifier = Modifier.size(30.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(18.dp)) {
                val w = size.width
                val h = size.height
                val st = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                when (hazard) {
                    RoadHazardType.ACCIDENT -> {
                        drawLine(Color.White, Offset(w * 0.20f, h * 0.22f), Offset(w * 0.80f, h * 0.78f), strokeWidth = 2.3.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.80f, h * 0.22f), Offset(w * 0.20f, h * 0.78f), strokeWidth = 2.3.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(Color.White, radius = w * 0.41f, style = st)
                    }
                    RoadHazardType.VEHICLE_ON_SHOULDER -> {
                        val car = Path().apply {
                            moveTo(w * 0.16f, h * 0.56f)
                            lineTo(w * 0.26f, h * 0.36f)
                            lineTo(w * 0.74f, h * 0.36f)
                            lineTo(w * 0.84f, h * 0.56f)
                            lineTo(w * 0.84f, h * 0.76f)
                            lineTo(w * 0.16f, h * 0.76f)
                            close()
                        }
                        drawPath(car, Color.White, style = st)
                        drawLine(Color.White, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.90f, h * 0.12f), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.10f, h * 0.12f), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
                    }
                    RoadHazardType.ROAD_HAZARD_OBSTACLE -> {
                        val tri = Path().apply {
                            moveTo(w * 0.50f, h * 0.12f)
                            lineTo(w * 0.88f, h * 0.84f)
                            lineTo(w * 0.12f, h * 0.84f)
                            close()
                        }
                        drawPath(tri, Color.White, style = st)
                        drawLine(Color.White, Offset(w * 0.50f, h * 0.38f), Offset(w * 0.50f, h * 0.60f), strokeWidth = 2.1.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(Color.White, radius = 1.4.dp.toPx(), center = Offset(w * 0.50f, h * 0.73f))
                    }
                    RoadHazardType.POLICE_SPEED_TRAP -> {
                        val shield = Path().apply {
                            moveTo(w * 0.50f, h * 0.10f)
                            lineTo(w * 0.86f, h * 0.25f)
                            lineTo(w * 0.80f, h * 0.62f)
                            lineTo(w * 0.50f, h * 0.90f)
                            lineTo(w * 0.20f, h * 0.62f)
                            lineTo(w * 0.14f, h * 0.25f)
                            close()
                        }
                        drawPath(shield, Color.White, style = st)
                        drawCircle(Color.White, radius = 2.3.dp.toPx(), center = Offset(w * 0.50f, h * 0.48f))
                    }
                    RoadHazardType.ROAD_CLOSED -> {
                        drawCircle(Color.White, radius = w * 0.41f, style = st)
                        drawLine(Color.White, Offset(w * 0.22f, h * 0.50f), Offset(w * 0.78f, h * 0.50f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    }
                    RoadHazardType.NATURAL_DISASTER -> {
                        val slope = Path().apply {
                            moveTo(w * 0.14f, h * 0.54f)
                            lineTo(w * 0.36f, h * 0.18f)
                            lineTo(w * 0.60f, h * 0.54f)
                        }
                        drawPath(slope, Color.White, style = st)
                        for (rowY in listOf(0.68f, 0.84f)) {
                            val wave = Path().apply {
                                moveTo(w * 0.12f, h * rowY)
                                cubicTo(w * 0.32f, h * (rowY - 0.12f), w * 0.52f, h * (rowY + 0.12f), w * 0.88f, h * rowY)
                            }
                            drawPath(wave, Color.White, style = st)
                        }
                    }
                    RoadHazardType.ROAD_WORKS -> {
                        val cone = Path().apply {
                            moveTo(w * 0.50f, h * 0.15f)
                            lineTo(w * 0.78f, h * 0.82f)
                            lineTo(w * 0.22f, h * 0.82f)
                            close()
                        }
                        drawPath(cone, Color.White, style = st)
                        drawLine(Color.White, Offset(w * 0.36f, h * 0.60f), Offset(w * 0.64f, h * 0.60f), strokeWidth = 2.dp.toPx())
                    }
                }
            }
        }
    }
}

@Composable
internal fun HazardSubOptionMiniIcon(
    sub: HazardSubOption,
    tint: Color,
) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val st = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (sub) {
            HazardSubOption.POTHOLE -> {
                val p = Path().apply {
                    moveTo(w * 0.10f, h * 0.54f)
                    lineTo(w * 0.30f, h * 0.78f)
                    lineTo(w * 0.52f, h * 0.62f)
                    lineTo(w * 0.72f, h * 0.80f)
                    lineTo(w * 0.90f, h * 0.54f)
                }
                drawPath(p, tint, style = st)
            }
            HazardSubOption.OBJECT -> {
                drawCircle(tint, radius = w * 0.38f, style = st)
                drawCircle(tint, radius = w * 0.14f, style = st)
            }
            HazardSubOption.ANIMAL -> {
                drawCircle(tint, radius = w * 0.22f, center = Offset(w * 0.50f, h * 0.64f))
                for (cx in listOf(0.24f, 0.42f, 0.58f, 0.76f)) {
                    drawCircle(tint, radius = w * 0.09f, center = Offset(w * cx, h * 0.32f))
                }
            }
            HazardSubOption.POLICE_VISIBLE -> {
                drawArc(tint, startAngle = 195f, sweepAngle = 150f, useCenter = false, style = st)
                drawArc(tint, startAngle = 15f, sweepAngle = 150f, useCenter = false, style = st)
                drawCircle(tint, radius = w * 0.15f, center = Offset(w * 0.50f, h * 0.50f))
            }
            HazardSubOption.POLICE_HIDDEN -> {
                drawArc(tint, startAngle = 195f, sweepAngle = 150f, useCenter = false, style = st)
                drawLine(tint, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.84f, h * 0.16f), strokeWidth = 2.0.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(tint, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.50f), style = st)
            }
        }
    }
}

@Composable
internal fun AndroidAutoReadinessDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(CarAutoReadiness.inspect(context)) }

    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = CarAutoReadiness.inspect(context)
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Pengaktifan Penuh Android Auto Malaysia",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                softWrap = true,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (status.isReadyForCar) Color(0xFFECFDF5) else Color(0xFFFFFBEB),
                    border = BorderStroke(
                        1.4.dp,
                        if (status.isReadyForCar) Color(0xFF10B981) else Color(0xFFF59E0B),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (status.isReadyForCar) {
                                "STATUS: SEDIA UNTUK SKRIN KERETA ANDROID AUTO"
                            } else {
                                "STATUS: PERLU PENDAFTARAN PEMASANG PLAY STORE"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (status.isReadyForCar) Color(0xFF065F46) else Color(0xFFB45309),
                            softWrap = true,
                        )
                        val gmsStatus = when {
                            status.playServicesIsSystem -> "Sistem Rasmi (OK)"
                            status.playServicesInstalled -> "Sandboxed"
                            else -> "Tiada"
                        }
                        val autoStatus = if (status.androidAutoInstalled) "Dipasang (OK)" else "Tidak ditemui"
                        val bgLocStatus = if (status.backgroundLocationGranted) "Sepanjang Masa (OK)" else "Perlu 'Allow all the time'"
                        val batStatus = if (status.batteryUnrestricted) "Tiada Sekatan (OK)" else "Perlu 'Unrestricted'"
                        val instPkg = status.installingPackage ?: "sideload biasa"
                        val initPkg = status.initiatingPackage ?: "sideload biasa"

                        Text(text = "1. Google Play Services: $gmsStatus", style = MaterialTheme.typography.bodySmall, softWrap = true)
                        Text(text = "2. Aplikasi Android Auto: $autoStatus", style = MaterialTheme.typography.bodySmall, softWrap = true)
                        Text(text = "3. GPS Latar Belakang: $bgLocStatus", style = MaterialTheme.typography.bodySmall, softWrap = true)
                        Text(text = "4. Optimasi Bateri: $batStatus", style = MaterialTheme.typography.bodySmall, softWrap = true)
                        Text(text = "5. Pemasang (Installer): $instPkg / $initPkg", style = MaterialTheme.typography.bodySmall, softWrap = true)
                    }
                }

                Text(
                    text = "Panduan Pantas Pengguna Malaysia (Proton / Perodua / Honda / Toyota / Player Android):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF065F46),
                    softWrap = true,
                )
                Text(
                    text = "- Langkah A: Benarkan Bateri 'Tiada Sekatan' & Lokasi 'Sepanjang Masa' supaya peta kereta terus bergerak apabila skrin telefon terkunci.",
                    style = MaterialTheme.typography.bodySmall,
                    softWrap = true,
                )
                Text(
                    text = "- Langkah B: Android Auto menyembunyikan aplikasi navigasi luar Play Store melainkan dipasang melalui King Installer dengan kod pakej 'com.android.vending'. Tekan butang Kongsi APK di bawah (kod 'com.android.vending' disalin automatik ke clipboard anda!).",
                    style = MaterialTheme.typography.bodySmall,
                    softWrap = true,
                )
                Text(
                    text = "- Langkah C: Dalam Tetapan Android Auto -> ketik Version 10 kali -> Developer settings -> aktifkan 'Unknown sources' & set Application Mode ke 'Developer', kemudian Force Stop Android Auto sekali.",
                    style = MaterialTheme.typography.bodySmall,
                    softWrap = true,
                )

                if (!status.batteryUnrestricted) {
                    FilledTonalButton(
                        onClick = { CarAutoReadiness.requestUnrestrictedBattery(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("1. Benarkan Bateri Tanpa Sekatan (Wajib Kereta)", softWrap = true)
                    }
                }

                if (!status.backgroundLocationGranted) {
                    FilledTonalButton(
                        onClick = { CarAutoReadiness.openAppDetailsSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("2. Set Lokasi 'Allow All The Time'", softWrap = true)
                    }
                }

                Button(
                    onClick = { CarAutoReadiness.shareInstalledApkForKingInstaller(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Kongsi APK ke King Installer (Salin com.android.vending)",
                        fontWeight = FontWeight.Bold,
                        softWrap = true,
                    )
                }

                if (!status.kingInstallerPresent) {
                    OutlinedButton(
                        onClick = { CarAutoReadiness.openKingInstallerDownloadPage(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Muat Turun King Installer (GitHub Rasmi)", softWrap = true)
                    }
                }

                OutlinedButton(
                    onClick = { CarAutoReadiness.openAndroidAutoSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Buka Tetapan Android Auto Telefon", softWrap = true)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Selesai", fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
internal fun QuickTagAddressEditorDialog(
    initialTag: SavedQuickTag,
    currentGpsLocation: Location?,
    currentSelectedDestination: NavigationDestination?,
    currentSelectedAddress: String,
    onDismiss: () -> Unit,
    onSave: (QuickTagSlot, String, String, Double, Double) -> Unit,
    onClear: (QuickTagSlot) -> Unit,
    autoCollapseTrigger: Int = 0,
    onHeightChangedDp: ((androidx.compose.ui.unit.Dp) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var labelText by remember(initialTag) { mutableStateOf(initialTag.customLabel) }
    var searchAddressText by remember(initialTag) { mutableStateOf(initialTag.addressLine) }
    var pickedLat by remember(initialTag) { mutableStateOf(initialTag.latitude) }
    var pickedLon by remember(initialTag) { mutableStateOf(initialTag.longitude) }
    var searchResults by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    ResizableMapBottomSheet(
        title = "Tetapkan ${initialTag.slot.defaultTitle}",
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
            OutlinedTextField(
                value = labelText,
                onValueChange = { labelText = it },
                label = { Text("Nama Paparan Lokasi", softWrap = true) },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = searchAddressText,
                onValueChange = { next ->
                    searchAddressText = next
                    if (next.trim().length >= 3) {
                        scope.launch {
                            delay(350)
                            isSearching = true
                            searchResults = runCatching {
                                withContext(Dispatchers.IO) {
                                    fetchAutocompleteSuggestions(next.trim(), currentGpsLocation)
                                }
                            }.getOrDefault(emptyList()).take(5)
                            isSearching = false
                        }
                    } else {
                        searchResults = emptyList()
                    }
                },
                label = { Text("Cari atau Edit Alamat Malaysia", softWrap = true) },
                placeholder = { Text(initialTag.slot.hintAddress, softWrap = true) },
                modifier = Modifier.fillMaxWidth(),
            )

            if (isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            searchResults.forEach { cand ->
                Surface(
                    onClick = {
                        searchAddressText = cand.fullAddress ?: cand.subtitle.ifBlank { cand.title }
                        if (labelText == initialTag.slot.defaultTitle || labelText.isBlank()) {
                            labelText = cand.title
                        }
                        pickedLat = cand.latitude
                        pickedLon = cand.longitude
                        searchResults = emptyList()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(cand.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, softWrap = true)
                        val qtDist = cand.distanceMeters?.let { formatDistance(it) }
                        val qtSub = listOfNotNull(qtDist, cand.subtitle.takeIf { it.isNotBlank() }).joinToString(" | ")
                        if (qtSub.isNotBlank()) {
                            Text(qtSub, style = MaterialTheme.typography.labelSmall, softWrap = true)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (currentGpsLocation != null) {
                    OutlinedButton(
                        onClick = {
                            pickedLat = currentGpsLocation.latitude
                            pickedLon = currentGpsLocation.longitude
                            if (searchAddressText.isBlank()) {
                                searchAddressText = String.format(
                                    Locale.US,
                                    "Lokasi GPS Semasa (%.5f, %.5f)",
                                    currentGpsLocation.latitude,
                                    currentGpsLocation.longitude,
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Guna GPS Semasa", style = MaterialTheme.typography.labelSmall, softWrap = true)
                    }
                }
                if (currentSelectedDestination != null) {
                    OutlinedButton(
                        onClick = {
                            pickedLat = currentSelectedDestination.latitude
                            pickedLon = currentSelectedDestination.longitude
                            labelText = currentSelectedDestination.name
                            searchAddressText = currentSelectedAddress.ifBlank { currentSelectedDestination.name }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Guna Pin Peta", style = MaterialTheme.typography.labelSmall, softWrap = true)
                    }
                }
            }

            if (pickedLat != null && pickedLon != null) {
                Text(
                    text = String.format(Locale.US, "Koordinat tersimpan: %.5f, %.5f", pickedLat, pickedLon),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF059669),
                    fontWeight = FontWeight.SemiBold,
                    softWrap = true,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (initialTag.isConfigured) {
                    OutlinedButton(
                        onClick = { onClear(initialTag.slot) },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    ) {
                        Text("Padam", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.42f),
                ) {
                    Text("Batal", softWrap = true)
                }
                Button(
                    enabled = pickedLat != null && pickedLon != null,
                    onClick = {
                        val lat = pickedLat ?: return@Button
                        val lon = pickedLon ?: return@Button
                        onSave(
                            initialTag.slot,
                            labelText.ifBlank { initialTag.slot.defaultTitle },
                            searchAddressText,
                            lat,
                            lon,
                        )
                    },
                    modifier = Modifier.weight(0.58f),
                ) {
                    Text("Simpan Alamat", fontWeight = FontWeight.Bold, softWrap = true)
                }
            }
        }
    }
}

@Composable
internal fun PrayerInterceptTextOverlay(
    overlay: LivePrayerOverlayModel?,
    now: ZonedDateTime,
    isDarkMap: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val halo = Shadow(
        color = if (isDarkMap) Color(0xFF020617) else Color.White,
        offset = Offset.Zero,
        blurRadius = 11f,
    )

    if (overlay == null) {
        Row(
            modifier = Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppVectorIcons.moonStar,
                contentDescription = null,
                tint = Color(0xFF065F46),
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "Mengira waktu solat & lokasi masjid...",
                color = Color(0xFF065F46),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = halo,
                ),
                softWrap = true,
            )
        }
        return
    }

    val remainingSeconds = overlay.targetDateTime?.let {
        Duration.between(now, it).seconds.coerceAtLeast(0L)
    } ?: 0L

    val hours = remainingSeconds / 3600L
    val minutes = (remainingSeconds % 3600L) / 60L
    val seconds = remainingSeconds % 60L
    val etaHms = String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)

    val statusColor = when {
        remainingSeconds <= 900L -> if (isDarkMap) Color(0xFFFCA5A5) else Color(0xFFB71C1C)
        remainingSeconds <= 2100L -> if (isDarkMap) Color(0xFFFDE68A) else Color(0xFFB45309)
        else -> if (isDarkMap) Color(0xFF6EE7B7) else Color(0xFF065F46)
    }
    val mosqueLineColor = if (isDarkMap) Color(0xFF93C5FD) else Color(0xFF1E3A8A)

    Column(
        modifier = Modifier
            .padding(top = 2.dp)
            .let { base -> if (onClick != null) base.clickable { onClick() } else base },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppVectorIcons.moonStar,
                contentDescription = "Waktu solat seterusnya",
                tint = statusColor,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = ": ${overlay.titleLine}",
                color = statusColor,
                fontSize = 12.5.sp,
                lineHeight = 15.sp,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = halo,
                ),
                softWrap = true,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppVectorIcons.clock,
                contentDescription = "ETA solat seterusnya",
                tint = statusColor,
                modifier = Modifier.size(15.dp),
            )
            val badgePart = overlay.modeBadge?.let { " ($it)" }.orEmpty()
            Text(
                text = ": $etaHms$badgePart",
                color = statusColor,
                fontSize = 12.2.sp,
                lineHeight = 15.sp,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = halo,
                ),
                softWrap = true,
            )
        }

        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppVectorIcons.mosque,
                contentDescription = "Masjid sepanjang perjalanan",
                tint = mosqueLineColor,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(15.dp),
            )
            Text(
                text = ": ${overlay.mosqueLine}",
                color = mosqueLineColor,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = halo,
                ),
                softWrap = true,
            )
        }
    }
}
