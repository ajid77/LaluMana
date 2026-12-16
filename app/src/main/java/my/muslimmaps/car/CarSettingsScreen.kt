package my.muslimmaps.car

import android.content.Context
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.DoaTriggerMode
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.NavAudioMode
import my.muslimmaps.prayer.MusafirPrayerMode
import my.muslimmaps.prayer.MusafirTravelPrefs
import my.muslimmaps.traffic.GoogleLiveTrafficRepository

/**
 * Skrin Tetapan & Mod Perjalanan Islamik untuk Android Auto (Trafik, Audio, Mod Musafir, Doa, Solat, Lapor).
 */
internal class CarSettingsScreen(
    carContext: CarContext,
    private val mapRenderer: CarMapRenderer,
) : Screen(carContext) {

    private val prefs by lazy { carContext.getSharedPreferences("user_settings", Context.MODE_PRIVATE) }

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(this, "Tetapan & Mod Musafir") {
        val snap = GuidanceState.snapshot
        val musafirMode = MusafirPrayerMode.fromId(prefs.getString("musafir_prayer_mode", snap.musafirModeId))
        val musafirKm = prefs.getInt("musafir_threshold_km", 81).coerceIn(40, 300)
        val doaSettings = DoaKenderaanManager.readSettings(carContext)

        val rows = listOf(
            Row.Builder()
                .setTitle("Profil Laluan: ${snap.routeProfile.titleMs}")
                .addText(snap.routeProfile.subtitleMs)
                .setOnClickListener {
                    val nextProf = GuidanceState.cycleRouteProfile(carContext)
                    CarToast.makeText(carContext, "Profil Laluan: ${nextProf.titleMs}", CarToast.LENGTH_SHORT).show()
                    invalidate()
                }
                .build(),
            Row.Builder()
                .setTitle("Mod Malam & Peta: ${snap.uiDarkMode.shortBadge} (${snap.mapTheme.shortBadge})")
                .addText("Ketik untuk tukar Cerah Kontras / Malam Gelap / Klasik 3D")
                .setOnClickListener {
                    val nextDark = GuidanceState.cycleUiDarkMode(carContext)
                    mapRenderer.renderSnapshot(GuidanceState.snapshot)
                    CarToast.makeText(carContext, nextDark.titleMs, CarToast.LENGTH_SHORT).show()
                    invalidate()
                }
                .build(),
            Row.Builder()
                .setTitle("Trafik Live: ${if (snap.liveTrafficOverlayOn) "ON" else "OFF"}")
                .addText("Ketik untuk hidup atau matikan jalur kesesakan jalan raya")
                .setImage(
                    if (snap.liveTrafficOverlayOn) CarIconFactory.trafficOnIcon else CarIconFactory.trafficOffIcon,
                    Row.IMAGE_TYPE_ICON,
                )
                .setOnClickListener {
                    val next = !GuidanceState.snapshot.liveTrafficOverlayOn
                    GoogleLiveTrafficRepository.setEnabled(carContext, next)
                    mapRenderer.renderSnapshot(GuidanceState.snapshot)
                    invalidate()
                }
                .build(),
            Row.Builder()
                .setTitle("Audio: ${snap.audioMode.titleMs}")
                .addText(snap.audioMode.subtitleMs)
                .setImage(
                    when (snap.audioMode) {
                        NavAudioMode.FULL -> CarIconFactory.voiceOnIcon
                        NavAudioMode.ALERTS_ONLY -> CarIconFactory.voiceAlertsOnlyIcon
                        NavAudioMode.SILENT -> CarIconFactory.voiceMutedIcon
                    },
                    Row.IMAGE_TYPE_ICON,
                )
                .setOnClickListener {
                    val next = GuidanceState.cycleAudioMode(carContext)
                    CarToast.makeText(carContext, "Audio: ${next.titleMs}", CarToast.LENGTH_SHORT).show()
                    invalidate()
                }
                .build(),
            Row.Builder()
                .setTitle(
                    if (MusafirTravelPrefs.isMusafirEnabled(carContext)) {
                        "Mod Musafir Aktif: ${musafirMode.shortTitle}"
                    } else {
                        "Mod Solat: Mukim / Tamam (Qasar OFF)"
                    }
                )
                .addText("Pilihan Qasar/Jamak hanya apabila Mod Musafir diaktifkan (>= $musafirKm km)")
                .setImage(CarIconFactory.mosqueIcon, Row.IMAGE_TYPE_ICON)
                .setOnClickListener {
                    val currentlyOn = MusafirTravelPrefs.isMusafirEnabled(carContext)
                    if (!currentlyOn) {
                        MusafirTravelPrefs.setMusafirEnabled(carContext, true)
                        val startMode = MusafirPrayerMode.JAMAK_TAKDIM
                        prefs.edit().putString("musafir_prayer_mode", startMode.id).apply()
                        GuidanceState.setMusafirMode(startMode.id)
                        CarToast.makeText(carContext, "Mod Musafir Diaktifkan: ${startMode.shortTitle}", CarToast.LENGTH_SHORT).show()
                    } else {
                        val next = when (musafirMode) {
                            MusafirPrayerMode.JAMAK_TAKDIM -> MusafirPrayerMode.JAMAK_TAKHIR
                            MusafirPrayerMode.JAMAK_TAKHIR -> MusafirPrayerMode.SOLAT_BIASA
                            MusafirPrayerMode.SOLAT_BIASA, MusafirPrayerMode.MUKIM_TAMAM -> MusafirPrayerMode.MUKIM_TAMAM
                        }
                        if (next == MusafirPrayerMode.MUKIM_TAMAM) {
                            MusafirTravelPrefs.setMusafirEnabled(carContext, false)
                            prefs.edit().putString("musafir_prayer_mode", next.id).putBoolean("manual_musafir_override", false).apply()
                            GuidanceState.setMusafirMode(next.id)
                            CarToast.makeText(carContext, "Mod Musafir Dimatikan (Solat Tamam)", CarToast.LENGTH_SHORT).show()
                        } else {
                            prefs.edit().putString("musafir_prayer_mode", next.id).apply()
                            GuidanceState.setMusafirMode(next.id)
                            CarToast.makeText(carContext, "Mod Musafir: ${next.shortTitle}", CarToast.LENGTH_SHORT).show()
                        }
                    }
                    mapRenderer.renderSnapshot(GuidanceState.snapshot)
                    invalidate()
                }
                .build(),
            Row.Builder()
                .setTitle("Kekerapan Doa: ${doaSettings.shortBadge()}")
                .addText("Qari: ${doaSettings.qari.displayName}")
                .setOnClickListener {
                    val nextMode = when (doaSettings.mode) {
                        DoaTriggerMode.EVERY_START -> DoaTriggerMode.ONCE_A_DAY
                        DoaTriggerMode.ONCE_A_DAY -> DoaTriggerMode.MIN_DISTANCE
                        else -> DoaTriggerMode.EVERY_START
                    }
                    val updated = doaSettings.copy(mode = nextMode)
                    DoaKenderaanManager.saveSettings(carContext, updated)
                    CarToast.makeText(carContext, "Doa: ${updated.shortBadge()}", CarToast.LENGTH_SHORT).show()
                    invalidate()
                }
                .build(),
            Row.Builder()
                .setTitle("Waktu Solat JAKIM")
                .addText("Semak jadual 5 waktu solat & kiraan detik zon semasa")
                .setImage(CarIconFactory.prayerClockIcon, Row.IMAGE_TYPE_ICON)
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(PrayerTimesCarScreen(carContext, mapRenderer))
                }
                .build(),
            Row.Builder()
                .setTitle("Lapor Insiden Jalanan")
                .addText("Jalan Tutup, Banjir, Kemalangan, Speed Trap & lain-lain")
                .setImage(CarIconFactory.warningTriangleIcon, Row.IMAGE_TYPE_ICON)
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(ReportHazardCarScreen(carContext, mapRenderer))
                }
                .build(),
        )

        val itemList = ItemList.Builder()
        rows.take(carContext.safeListLimit(6)).forEach { itemList.addItem(it) }

        ListTemplate.Builder()
            .setTitle("Tetapan & Mod Musafir")
            .setHeaderAction(Action.BACK)
            .setSingleList(itemList.build())
            .build()
    }
}
