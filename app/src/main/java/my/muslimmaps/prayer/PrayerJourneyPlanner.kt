package my.muslimmaps.prayer

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.LaluManaAppHolder
import my.muslimmaps.highway.MalaysiaExpresswayRnrRepository
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.OsrmRoutingRepository
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.places.QuickTagRepository
import my.muslimmaps.places.QuickTagSlot
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

enum class MusafirPrayerMode(val id: String, val shortTitle: String, val subtitle: String) {
    MUKIM_TAMAM(
        id = "MUKIM_TAMAM",
        shortTitle = "Solat Tamam (4 Rakaat)",
        subtitle = "Tiada Qasar/Jamak - solat penuh mengikut waktu masuk",
    ),
    JAMAK_TAKDIM(
        id = "JAMAK_TAKDIM",
        shortTitle = "Jamak Takdim + Qasar",
        subtitle = "Gabung di waktu pertama & Qasar (pilihan Musafir)",
    ),
    JAMAK_TAKHIR(
        id = "JAMAK_TAKHIR",
        shortTitle = "Jamak Takhir + Qasar",
        subtitle = "Tangguh ke waktu kedua & Qasar (pilihan Musafir)",
    ),
    SOLAT_BIASA(
        id = "SOLAT_BIASA",
        shortTitle = "Ikut Waktu + Qasar",
        subtitle = "Berhenti ikut setiap waktu solat dengan Qasar 2 rakaat",
    );

    val usesQasarOrJamak: Boolean
        get() = this != MUKIM_TAMAM

    companion object {
        fun fromId(id: String?): MusafirPrayerMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MUKIM_TAMAM
    }
}

object MusafirTravelPrefs {
    private const val PREFS_NAME = "user_settings"
    const val KEY_MUSAFIR_ENABLED = "user_opted_in_musafir_mode"
    const val KEY_FRIDAY_JUMAAT_STOP = "friday_jumaat_masjid_stop"
    const val KEY_FASTING_IFTAR_MODE = "fasting_iftar_intercept_mode"

    fun isMusafirEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_MUSAFIR_ENABLED, false)

    fun setMusafirEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_MUSAFIR_ENABLED, enabled).apply()
    }

    fun isFridayJumaatStopPreferred(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FRIDAY_JUMAAT_STOP, true)

    fun setFridayJumaatStopPreferred(context: Context, preferred: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FRIDAY_JUMAAT_STOP, preferred).apply()
    }

    fun isFastingIftarEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FASTING_IFTAR_MODE, false)

    fun setFastingIftarEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FASTING_IFTAR_MODE, enabled).apply()
    }

    fun isDestinationMastautinHome(context: Context, destLat: Double, destLon: Double): Boolean {
        val homeTag = QuickTagRepository.readAll(context)[QuickTagSlot.HOME] ?: return false
        val hLat = homeTag.latitude ?: return false
        val hLon = homeTag.longitude ?: return false
        return homeTag.isConfigured &&
            GeoMath.distanceMeters(RoutePoint(destLat, destLon), RoutePoint(hLat, hLon)) <= 220.0
    }
}

data class JourneyPrayerAdvice(
    val isTwoMarhalah: Boolean,
    val isMusafirOptionEligible: Boolean,
    val isMusafirActive: Boolean,
    val isFridayWindow: Boolean,
    val isFridayJumaatStopActive: Boolean,
    val isDestinationMastautinHome: Boolean,
    val originZoneCode: String,
    val destinationZoneCode: String,
    val distanceKm: Double,
    val activeMode: MusafirPrayerMode,
    val headlineBadge: String,
    val fiqhGuidanceText: String,
    val recommendedPrayerRoute: RoutePlan?,
    val preferDirectRouteFirst: Boolean,
)

data class LivePrayerOverlayModel(
    val titleLine: String,
    val targetDateTime: ZonedDateTime?,
    val mosqueLine: String,
    val modeBadge: String?,
    val nearbyMosques: List<NearbyPrayerPlace>,
)

/**
 * Perancang Perjalanan Solat & Fiqh Musafir Malaysia (LaluMana? v2.1):
 * PRINSIP ASAS FIQH PENGGUNA:
 * 1. Solat Qasar & Jamak TIDAK AKAN dilaksanakan sama sekali selagi pengguna TIDAK mengaktifkan Mod Musafir!
 *    - Apabila Mod Musafir TIDAK aktif: semua kiraan & panduan adalah Solat Tamam (Penuh 4/3/2 rakaat) selaku Mukim.
 *    - Apabila jarak perjalanan >= had dibenarkan (2 Marhalah / 81 km), Mod Musafir (Qasar / Jamak) ditawarkan sebagai PILIHAN
 *      (Option) yang boleh dihidupkan atau dimatikan oleh pengguna pada bila-bila masa (kerana Qasar adalah rukhsah/pilihan, bukan paksaan).
 *    - Jika pengguna sedang berada di luar kawasan (outstation <= 3 hari penuh), mereka juga boleh mengaktifkan Mod Musafir secara manual.
 * 2. Penilaian 3 Zon JAKIM serentak (Zon Asal -> Zon Hentian Tengah -> Zon Destinasi) + Sandaran Astronomi Luar Talian.
 * 3. Pemilihan Hentian R&R Lebuhraya Sehala (PLUS/LPT/ELITE/Karak) & Penapisan Masjid Jumaat pada Hari Jumaat.
 * 4. Kesedaran Pulang ke Rumah Mastautin (`HOME`): mengingatkan bahawa Qasar/Jamak tamat sebaik tiba di kawasan kediaman tetap.
 */
object PrayerJourneyPlanner {
    const val TWO_MARHALAH_METERS = 81_000.0

    private data class DayScheduleWindows(
        val zone: JakimZone,
        val hijriDate: String,
        val imsak: ZonedDateTime,
        val subuh: ZonedDateTime,
        val syuruk: ZonedDateTime,
        val zohor: ZonedDateTime,
        val asar: ZonedDateTime,
        val maghrib: ZonedDateTime,
        val isyak: ZonedDateTime,
        val nextImsak: ZonedDateTime,
        val nextSubuh: ZonedDateTime,
        val nextSyuruk: ZonedDateTime,
    )

    private data class StopTargetSpec(
        val secondsIntoDrive: Long,
        val routeBadge: String,
        val detailNote: String,
        val headlineBadge: String,
        val fiqhGuidance: String,
        val preferDirectFirst: Boolean,
        val requireFridayJumaatMasjid: Boolean = false,
        val preferFoodForIftar: Boolean = false,
    )

    private fun formatWindowSpan(seconds: Long): String {
        val mins = (seconds.coerceAtLeast(0L) / 60L)
        val h = mins / 60L
        val m = mins % 60L
        return when {
            h > 0L && m > 0L -> "${h} jam ${m} minit"
            h > 0L -> "${h} jam"
            else -> "${m} minit"
        }
    }

    private suspend fun loadScheduleAt(
        pt: RoutePoint,
        now: ZonedDateTime,
        zones: List<JakimZone>,
        zoneResolver: JakimZoneResolver,
        prayerRepo: JakimPrayerTimesRepository,
    ): DayScheduleWindows? {
        val zone = withContext(Dispatchers.Default) {
            zoneResolver.findZone(pt.latitude, pt.longitude, zones)
        } ?: zones.firstOrNull() ?: return null

        val todayDate = now.toLocalDate()
        val today = runCatching { prayerRepo.today(zone, todayDate).day }.getOrNull()
            ?: MalaysiaAstronomicalPrayerFallback.computeForZone(zone, todayDate)
        val tomorrow = runCatching { prayerRepo.today(zone, todayDate.plusDays(1)).day }.getOrNull()
            ?: MalaysiaAstronomicalPrayerFallback.computeForZone(zone, todayDate.plusDays(1))

        fun at(date: LocalDate, clock: String): ZonedDateTime =
            date.atTime(LocalTime.parse(clock)).atZone(PrayerScheduleHelper.MALAYSIA_ZONE)

        return runCatching {
            DayScheduleWindows(
                zone = zone,
                hijriDate = today.hijriDate,
                imsak = at(todayDate, today.imsak),
                subuh = at(todayDate, today.subuh),
                syuruk = at(todayDate, today.syuruk),
                zohor = at(todayDate, today.zohor),
                asar = at(todayDate, today.asar),
                maghrib = at(todayDate, today.maghrib),
                isyak = at(todayDate, today.isyak),
                nextImsak = at(todayDate.plusDays(1), tomorrow.imsak),
                nextSubuh = at(todayDate.plusDays(1), tomorrow.subuh),
                nextSyuruk = at(todayDate.plusDays(1), tomorrow.syuruk),
            )
        }.getOrNull()
    }

    suspend fun evaluateJourney(
        origin: RoutePoint,
        destination: NavigationDestination,
        fastestRoute: RoutePlan,
        selectedMode: MusafirPrayerMode,
        manualMusafirOverride: Boolean,
        musafirOptInForEligibleDistance: Boolean = false,
        musafirThresholdKm: Int = 81,
        now: ZonedDateTime,
        zones: List<JakimZone>,
        zoneResolver: JakimZoneResolver,
        prayerRepo: JakimPrayerTimesRepository,
        mosqueRepo: NearbyPrayerPlacesRepository,
        routingRepo: OsrmRoutingRepository,
    ): JourneyPrayerAdvice {
        val appCtx = LaluManaAppHolder.appContext
        val distKm = fastestRoute.distanceMeters / 1000.0
        val thresholdMeters = musafirThresholdKm.coerceIn(40, 300) * 1000.0
        val isTwoMarhalah = fastestRoute.distanceMeters >= thresholdMeters

        // PRINSIP TERAS: Solat Qasar TIDAK dilaksanakan melainkan pengguna berada dalam Mod Musafir!
        // Jarak >= 2 Marhalah menjadikan Mod Musafir satu PILIHAN (musafirOptInForEligibleDistance), atau paksaan manual outstation.
        val isMusafirActive = (isTwoMarhalah && musafirOptInForEligibleDistance) || manualMusafirOverride
        val effectiveMode = when {
            !isMusafirActive -> MusafirPrayerMode.MUKIM_TAMAM
            selectedMode == MusafirPrayerMode.MUKIM_TAMAM -> MusafirPrayerMode.JAMAK_TAKDIM
            else -> selectedMode
        }

        val totalSec = fastestRoute.effectiveDurationSeconds.toLong().coerceAtLeast(60L)
        val arrival = now.plusSeconds(totalSec)
        val destPt = RoutePoint(destination.latitude, destination.longitude)
        val midPt = interpolatePointOnPolyline(fastestRoute.geometry, 0.5) ?: destPt

        // 3-Titik Penilaian Zon JAKIM (Asal, Koridor Tengah, Destinasi)
        val originSched = loadScheduleAt(origin, now, zones, zoneResolver, prayerRepo)
        val midSched = loadScheduleAt(midPt, now, zones, zoneResolver, prayerRepo) ?: originSched
        val destSched = loadScheduleAt(destPt, now, zones, zoneResolver, prayerRepo) ?: midSched

        val isDestHome = MusafirTravelPrefs.isDestinationMastautinHome(appCtx, destination.latitude, destination.longitude)
        val fridayJumaatPref = MusafirTravelPrefs.isFridayJumaatStopPreferred(appCtx)
        val fastingPref = MusafirTravelPrefs.isFastingIftarEnabled(appCtx)

        if (midSched == null || originSched == null || destSched == null) {
            return JourneyPrayerAdvice(
                isTwoMarhalah = isTwoMarhalah,
                isMusafirOptionEligible = isTwoMarhalah,
                isMusafirActive = isMusafirActive,
                isFridayWindow = false,
                isFridayJumaatStopActive = false,
                isDestinationMastautinHome = isDestHome,
                originZoneCode = "",
                destinationZoneCode = "",
                distanceKm = distKm,
                activeMode = effectiveMode,
                headlineBadge = if (isMusafirActive) "Mod Musafir Aktif (%.0f km)".format(distKm) else "Mod Mukim - Solat Tamam (%.1f km)".format(distKm),
                fiqhGuidanceText = "Menyediakan jadual waktu solat Malaysia...",
                recommendedPrayerRoute = null,
                preferDirectRouteFirst = true,
            )
        }

        val isRamadan = originSched.hijriDate.contains("-09-") || originSched.hijriDate.contains("Ramadan", ignoreCase = true)
        val isFastingActive = isRamadan || fastingPref
        val isFridayZohorCross = now.dayOfWeek == DayOfWeek.FRIDAY &&
            now.isBefore(midSched.zohor.plusMinutes(55)) &&
            arrival.isAfter(midSched.zohor.minusMinutes(15))

        val spec = determineStopSpec(
            now = now,
            arrival = arrival,
            totalSec = totalSec,
            distKm = distKm,
            thresholdKm = musafirThresholdKm,
            isTwoMarhalah = isTwoMarhalah,
            isMusafir = isMusafirActive,
            mode = effectiveMode,
            originSched = originSched,
            midSched = midSched,
            destSched = destSched,
            isFridayWindow = isFridayZohorCross,
            preferFridayJumaatStop = fridayJumaatPref,
            isDestMastautinHome = isDestHome,
            isFastingActive = isFastingActive,
        )

        var prayerPlan: RoutePlan? = null
        if (spec.secondsIntoDrive > 0L && totalSec >= 600L) {
            val fraction = (spec.secondsIntoDrive.toDouble() / totalSec.toDouble()).coerceIn(0.12, 0.88)
            val interceptPt = interpolatePointOnPolyline(fastestRoute.geometry, fraction) ?: midPt
            val isLateNight = now.hour >= 22 || now.hour < 5

            val chosenPitstop = MalaysiaExpresswayRnrRepository.pickBestPracticalPitstop(
                context = appCtx,
                interceptPt = interceptPt,
                routeGeometry = fastestRoute.geometry,
                origin = origin,
                destPt = destPt,
                mosqueRepo = mosqueRepo,
                requireFridayJumaatMasjid = spec.requireFridayJumaatMasjid,
                preferFoodForIftar = spec.preferFoodForIftar,
                isLateNightDrive = isLateNight,
            )

            if (chosenPitstop != null) {
                val extraNote = "${spec.detailNote} di ${chosenPitstop.place.name} [${chosenPitstop.facilitySummary}]"
                prayerPlan = withContext(Dispatchers.IO) {
                    routingRepo.routeViaPrayerStop(
                        start = origin,
                        mosquePoint = RoutePoint(chosenPitstop.place.latitude, chosenPitstop.place.longitude),
                        mosqueName = chosenPitstop.place.name,
                        end = destPt,
                        destinationName = destination.name,
                        badgeLabel = spec.routeBadge,
                        prayerDetailNote = extraNote,
                    )
                }
            }
        }

        return JourneyPrayerAdvice(
            isTwoMarhalah = isTwoMarhalah,
            isMusafirOptionEligible = isTwoMarhalah,
            isMusafirActive = isMusafirActive,
            isFridayWindow = isFridayZohorCross,
            isFridayJumaatStopActive = spec.requireFridayJumaatMasjid,
            isDestinationMastautinHome = isDestHome,
            originZoneCode = originSched.zone.code,
            destinationZoneCode = destSched.zone.code,
            distanceKm = distKm,
            activeMode = effectiveMode,
            headlineBadge = spec.headlineBadge,
            fiqhGuidanceText = spec.fiqhGuidance,
            recommendedPrayerRoute = prayerPlan,
            preferDirectRouteFirst = spec.preferDirectFirst,
        )
    }

    private fun determineStopSpec(
        now: ZonedDateTime,
        arrival: ZonedDateTime,
        totalSec: Long,
        distKm: Double,
        thresholdKm: Int,
        isTwoMarhalah: Boolean,
        isMusafir: Boolean,
        mode: MusafirPrayerMode,
        originSched: DayScheduleWindows,
        midSched: DayScheduleWindows,
        destSched: DayScheduleWindows,
        isFridayWindow: Boolean,
        preferFridayJumaatStop: Boolean,
        isDestMastautinHome: Boolean,
        isFastingActive: Boolean,
    ): StopTargetSpec {
        fun secUntil(t: ZonedDateTime): Long = Duration.between(now, t).seconds
        fun t12(t: ZonedDateTime): String = TimeFormat12h.format(t)

        val zoneShiftNote = if (originSched.zone.code != destSched.zone.code) {
            " [Rentas Zon ${originSched.zone.code} -> ${destSched.zone.code}]"
        } else ""
        val mastautinWarning = if (isMusafir && isDestMastautinHome) {
            " Nota Mastautin: Destinasi ini ialah Rumah Tetap anda - rukhsah Qasar/Jamak hanya sah sepanjang di jalanan & tamat sebaik tiba di rumah."
        } else ""

        // 0. KHAS HARI JUMAAT (11:30 AM - 2:15 PM): Pilihan Singgah Masjid Jumaat (bukan surau R&R!)
        if (isFridayWindow && (!isMusafir || preferFridayJumaatStop)) {
            val stopSec = (secUntil(midSched.zohor) - 900L).coerceIn(300L, (totalSec - 300L).coerceAtLeast(300L))
            return StopTargetSpec(
                secondsIntoDrive = stopSec,
                routeBadge = "Singgah Solat Jumaat",
                detailNote = "Solat Jumaat (Masuk ${t12(midSched.zohor)})",
                headlineBadge = "Hari Jumaat | Masjid Jamek$zoneShiftNote",
                fiqhGuidance = "Hari Jumaat: Laluan Singgah Solat Jumaat memilih Masjid Jamek/Kariah (surau R&R ditapis keluar kerana tidak mendirikan Jumaat).${if (isMusafir) " Jika anda memulakan musafir sebelum Subuh tadi, anda boleh matikan 'Singgah Jumaat' untuk Jamak/Qasar Zohor." else ""}",
                preferDirectFirst = false,
                requireFridayJumaatMasjid = true,
            )
        }

        // 1. Semakan khas SUBUH (Disertakan Waktu Imsak + Waktu Tamat Subuh ialah sejurus masuk Syuruk!)
        val crossesTodaySubuh = now.isBefore(midSched.subuh) && arrival.isAfter(destSched.subuh.plusMinutes(8))
        val crossesNextSubuh = now.isBefore(midSched.nextSubuh) && arrival.isAfter(destSched.nextSubuh.plusMinutes(8))
        val inSubuhNow = !now.isBefore(originSched.subuh) && now.isBefore(originSched.syuruk)
        val inSubuhRiskingSyuruk = inSubuhNow && arrival.isAfter(destSched.syuruk.minusMinutes(10))

        if (crossesTodaySubuh || crossesNextSubuh || inSubuhRiskingSyuruk) {
            val targetImsak = if (crossesNextSubuh) midSched.nextImsak else midSched.imsak
            val targetSubuh = if (crossesNextSubuh) midSched.nextSubuh else midSched.subuh
            val targetSyurukEnd = if (crossesNextSubuh) destSched.nextSyuruk else destSched.syuruk
            val stopSec = if (inSubuhRiskingSyuruk) {
                (secUntil(midSched.syuruk) / 2L).coerceIn(300L, (totalSec * 0.7).toLong().coerceAtLeast(300L))
            } else {
                (secUntil(targetSubuh) + 360L).coerceIn(300L, (totalSec - 300L).coerceAtLeast(300L))
            }
            return StopTargetSpec(
                secondsIntoDrive = stopSec,
                routeBadge = "Singgah Subuh",
                detailNote = "Subuh ${t12(targetSubuh)} (Imsak ${t12(targetImsak)} | Tamat Syuruk ${t12(targetSyurukEnd)})",
                headlineBadge = "Subuh (Imsak ${t12(targetImsak)} • Tamat Syuruk ${t12(targetSyurukEnd)})$zoneShiftNote",
                fiqhGuidance = "Imsak: ${t12(targetImsak)} | Masuk Subuh: ${t12(targetSubuh)} | Tamat Subuh sejurus masuk Syuruk (${t12(targetSyurukEnd)}). Solat Subuh (2 rakaat) wajib ditunaikan sebelum Syuruk & tidak boleh dijamak/diqasar.",
                preferDirectFirst = false,
            )
        }

        // 2. JIKA PENGGUNA TIDAK DALAM MOD MUSAFIR -> WAJIB SOLAT TAMAM (TIADA QASAR SAMA SEKALI!)
        //    Lengkap dengan Peraturan Waktu Tamat v3.0:
        //    - Subuh tamat sejurus masuk Syuruk (berserta info waktu Imsak).
        //    - Solat wajib lain (Zohor, Asar, Maghrib, Isyak) tamat sejurus masuk solat wajib seterusnya.
        if (!isMusafir || mode == MusafirPrayerMode.MUKIM_TAMAM) {
            val eligibleHint = if (isTwoMarhalah) {
                " Jarak perjalanan (%.0f km) melepasi $thresholdKm km - anda boleh mengaktifkan pilihan 'Mod Musafir (Qasar/Jamak)' di atas jika mahu mengambil rukhsah.".format(distKm)
            } else ""

            data class FarduRuleEntry(
                val name: String,
                val startAtMid: ZonedDateTime,
                val endAtDest: ZonedDateTime,
                val endBoundaryLabel: String,
                val rakaatFull: String,
                val imsakTime: ZonedDateTime? = null,
            )

            val farduTimeline = listOf(
                FarduRuleEntry("Subuh", midSched.subuh, destSched.syuruk, "Syuruk", "2 rakaat penuh", midSched.imsak),
                FarduRuleEntry("Zohor", midSched.zohor, destSched.asar, "Asar", "4 rakaat penuh - tiada Qasar"),
                FarduRuleEntry("Asar", midSched.asar, destSched.maghrib, "Maghrib", "4 rakaat penuh - tiada Qasar"),
                FarduRuleEntry("Maghrib", midSched.maghrib, destSched.isyak, "Isyak", "3 rakaat penuh"),
                FarduRuleEntry("Isyak", midSched.isyak, destSched.nextSubuh, "Subuh", "4 rakaat penuh - tiada Qasar"),
                FarduRuleEntry("Subuh", midSched.nextSubuh, destSched.nextSyuruk, "Syuruk", "2 rakaat penuh", midSched.nextImsak),
            )

            // Semak waktu solat wajib yang SEDANG AKTIF sekarang dan waktu tamatnya
            val activeFarduNow = farduTimeline.firstOrNull { !now.isBefore(it.startAtMid) && now.isBefore(it.endAtDest) }
            val activeEndStatusNote = if (activeFarduNow != null) {
                val remToEnd = formatWindowSpan(secUntil(activeFarduNow.endAtDest).coerceAtLeast(60L))
                val imsakPrefix = activeFarduNow.imsakTime?.let { "Imsak ${t12(it)} | " }.orEmpty()
                "Waktu semasa: ${activeFarduNow.name} (${imsakPrefix}Tamat masuk ${activeFarduNow.endBoundaryLabel} ${t12(activeFarduNow.endAtDest)}, baki $remToEnd). "
            } else ""

            val nextEntering = farduTimeline.firstOrNull { it.startAtMid.isAfter(now) }

            if (nextEntering != null && arrival.isAfter(nextEntering.startAtMid.plusMinutes(6))) {
                val pName = nextEntering.name
                val pTime = nextEntering.startAtMid
                val pEnd = nextEntering.endAtDest
                val pEndName = nextEntering.endBoundaryLabel
                val imsakExtra = nextEntering.imsakTime?.let { "Imsak ${t12(it)} | " }.orEmpty()
                val isIftar = isFastingActive && pName == "Maghrib"
                val stopSec = (secUntil(pTime) + if (isIftar) -300L else 360L)
                    .coerceIn(300L, (totalSec - 240L).coerceAtLeast(300L))
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = if (isIftar) "Singgah Iftar & Maghrib" else "Singgah Solat $pName",
                    detailNote = "${if (isIftar) "Berbuka Puasa & " else ""}Solat $pName (${imsakExtra}Mula ${t12(pTime)} • Tamat $pEndName ${t12(pEnd)}, ${nextEntering.rakaatFull})",
                    headlineBadge = "Mod Mukim (Solat Tamam) | $pName (Tamat $pEndName ${t12(pEnd)})",
                    fiqhGuidance = "${activeEndStatusNote}Mod Musafir TIDAK aktif (tiada Qasar). Waktu $pName (${imsakExtra}Mula ${t12(pTime)}, Tamat sejurus masuk $pEndName ${t12(pEnd)}) masuk semasa perjalanan (ETA ${t12(arrival)}) - solat secara Tamam (${nextEntering.rakaatFull}).$eligibleHint",
                    preferDirectFirst = false,
                    preferFoodForIftar = isIftar,
                )
            }

            val optionalMidSec = if (totalSec >= 900L) (totalSec * 0.48).toLong() else 0L
            val nextLabel = nextEntering?.let {
                val ims = it.imsakTime?.let { im -> "Imsak ${t12(im)}, " }.orEmpty()
                "${it.name} (${ims}Mula ${t12(it.startAtMid)}, Tamat masuk ${it.endBoundaryLabel} ${t12(it.endAtDest)})"
            } ?: "waktu seterusnya"
            return StopTargetSpec(
                secondsIntoDrive = optionalMidSec,
                routeBadge = "Singgah Masjid / R&R",
                detailNote = if (activeFarduNow != null) {
                    "Singgah solat ${activeFarduNow.name} Tamam sblm tamat masuk ${activeFarduNow.endBoundaryLabel} (${t12(activeFarduNow.endAtDest)})"
                } else {
                    "Singgah solat Tamam (penuh) di pertengahan jalan"
                },
                headlineBadge = if (activeFarduNow != null) {
                    "${activeFarduNow.name} Aktif (Tamat ${activeFarduNow.endBoundaryLabel} ${t12(activeFarduNow.endAtDest)})"
                } else if (isTwoMarhalah) {
                    "Solat Tamam (Pilihan Musafir Tersedia)"
                } else {
                    "Mod Mukim (%.1f km - Solat Tamam)".format(distKm)
                },
                fiqhGuidance = "${activeEndStatusNote}Mod Musafir TIDAK aktif (Solat Tamam penuh, tiada Qasar). Dijangka tiba (${t12(arrival)}) sebelum masuk $nextLabel.$eligibleHint",
                preferDirectFirst = true,
            )
        }

        // 3. PENGGUNA MENGAKTIFKAN MOD MUSAFIR (QASAR / JAMAK)
        val marhalahTag = if (isTwoMarhalah) "Musafir Aktif (%.0f km)$zoneShiftNote".format(distKm) else "Musafir Outstation (%.0f km)".format(distKm)

        if (mode == MusafirPrayerMode.JAMAK_TAKDIM) {
            val crossesZohor = now.isBefore(originSched.zohor) && arrival.isAfter(destSched.zohor.plusMinutes(10))
            val inZohorWindow = !now.isBefore(originSched.zohor) && now.isBefore(originSched.asar.minusMinutes(10))

            if (crossesZohor) {
                val stopSec = (secUntil(midSched.zohor) + 420L).coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = "Singgah Jamak Takdim",
                    detailNote = "Jamak Takdim & Qasar Zohor + Asar (2+2 rakaat)",
                    headlineBadge = "$marhalahTag | Jamak Takdim",
                    fiqhGuidance = "Singgah sebaik masuk Zohor (${t12(midSched.zohor)}) di R&R/Masjid sehala untuk Jamak Takdim & Qasar Zohor + Asar (2+2 rakaat) sebelum Asar (${t12(midSched.asar)}).$mastautinWarning",
                    preferDirectFirst = false,
                )
            }
            if (inZohorWindow) {
                val secToAsar = secUntil(destSched.asar).coerceAtLeast(60L)
                val spanToAsar = formatWindowSpan(secToAsar)
                val arrivesBeforeAsar = arrival.isBefore(destSched.asar.minusMinutes(15)) && !isDestMastautinHome
                val stopSec = if (totalSec >= 1100L) {
                    minOf((totalSec * 0.42).toLong(), (secToAsar * 0.55).toLong()).coerceAtLeast(360L)
                } else 0L
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = "Singgah Jamak Takdim",
                    detailNote = "Jamak Takdim & Qasar Zohor + Asar (2+2) sblm ${t12(destSched.asar)}",
                    headlineBadge = "$marhalahTag | Jamak Takdim",
                    fiqhGuidance = "Waktu Zohor sedang berjalan (baki $spanToAsar sebelum Asar destinasi ${t12(destSched.asar)}). Selesaikan Jamak Takdim & Qasar (2+2 rakaat) sebelum waktu Zohor tamat.$mastautinWarning",
                    preferDirectFirst = arrivesBeforeAsar,
                )
            }

            val crossesMaghrib = now.isBefore(originSched.maghrib) && arrival.isAfter(destSched.maghrib.plusMinutes(8))
            val inMaghribWindow = !now.isBefore(originSched.maghrib) && now.isBefore(originSched.isyak.minusMinutes(8))

            if (crossesMaghrib) {
                val stopSec = (secUntil(midSched.maghrib) + if (isFastingActive) -240L else 360L)
                    .coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = if (isFastingActive) "Singgah Iftar & Jamak" else "Singgah Jamak Takdim",
                    detailNote = "${if (isFastingActive) "Iftar & " else ""}Jamak Takdim Maghrib (3) + Isyak Qasar (2 rakaat)",
                    headlineBadge = "$marhalahTag | Jamak Takdim",
                    fiqhGuidance = "Singgah sebaik masuk Maghrib (${t12(midSched.maghrib)}) sebelum Isyak (${t12(midSched.isyak)}) untuk${if (isFastingActive) " berbuka puasa &" else ""} Jamak Takdim Maghrib (3) + Isyak Qasar (2).$mastautinWarning",
                    preferDirectFirst = false,
                    preferFoodForIftar = isFastingActive,
                )
            }
            if (inMaghribWindow) {
                val secToIsyak = secUntil(destSched.isyak).coerceAtLeast(60L)
                val spanToIsyak = formatWindowSpan(secToIsyak)
                val arrivesBeforeIsyak = arrival.isBefore(destSched.isyak.minusMinutes(12)) && !isDestMastautinHome
                val stopSec = if (totalSec >= 900L) {
                    minOf((totalSec * 0.38).toLong(), (secToIsyak * 0.55).toLong()).coerceAtLeast(300L)
                } else 0L
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = "Singgah Jamak Takdim",
                    detailNote = "Jamak Takdim Maghrib (3) + Isyak Qasar (2) sblm ${t12(destSched.isyak)}",
                    headlineBadge = "$marhalahTag | Jamak Takdim",
                    fiqhGuidance = "Sekarang waktu Maghrib (baki $spanToIsyak sebelum Isyak destinasi ${t12(destSched.isyak)}). Singgah untuk selesai Jamak Takdim Maghrib (3) + Isyak Qasar (2).$mastautinWarning",
                    preferDirectFirst = arrivesBeforeIsyak,
                )
            }

            val midStop = if (totalSec >= 1500L) (totalSec * 0.48).toLong() else 0L
            return StopTargetSpec(
                secondsIntoDrive = midStop,
                routeBadge = "Singgah R&R / Masjid (Qasar)",
                detailNote = "Hentian pilihan Musafir (Jamak & Qasar)",
                headlineBadge = "$marhalahTag | Pilihan Qasar Aktif",
                fiqhGuidance = "Mod Musafir aktif (ETA ${t12(arrival)}). Laluan terus disyorkan, atau singgah di R&R/Masjid sehala jika belum solat.$mastautinWarning",
                preferDirectFirst = true,
            )
        }

        if (mode == MusafirPrayerMode.JAMAK_TAKHIR) {
            val inZohorOrAsarPair = (!now.isBefore(originSched.zohor) && now.isBefore(destSched.maghrib)) ||
                (now.isBefore(originSched.zohor) && arrival.isAfter(destSched.zohor))

            if (inZohorOrAsarPair) {
                val totalRemainingToMaghribSec = secUntil(destSched.maghrib).coerceAtLeast(60L)
                val fullWindowSpan = formatWindowSpan(totalRemainingToMaghribSec)
                val inZohorNow = !now.isBefore(originSched.zohor) && now.isBefore(originSched.asar)
                val niatReminder = if (inZohorNow || now.isBefore(originSched.zohor)) {
                    "Pasang niat Jamak Takhir sebelum Zohor tamat (${t12(originSched.asar)})."
                } else {
                    "Sekarang dalam waktu kedua (Asar)."
                }

                val arrivesBeforeMaghribSafe = arrival.isBefore(destSched.maghrib.minusMinutes(18)) && !isDestMastautinHome
                if (arrivesBeforeMaghribSafe) {
                    val spare = formatWindowSpan(Duration.between(arrival, destSched.maghrib).seconds.coerceAtLeast(60L))
                    val optionalStop = if (arrival.isAfter(destSched.asar.plusMinutes(30))) {
                        val asarSec = secUntil(midSched.asar).coerceAtLeast(300L)
                        ((asarSec + totalSec) / 2L).coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                    } else 0L

                    return StopTargetSpec(
                        secondsIntoDrive = optionalStop,
                        routeBadge = "Singgah Jamak Takhir (Pilihan)",
                        detailNote = "Pilihan singgah waktu Asar sblm Maghrib (${t12(destSched.maghrib)})",
                        headlineBadge = "$marhalahTag | Jamak Takhir ($fullWindowSpan)",
                        fiqhGuidance = "Mod Jamak Takhir: Tempoh sehingga Maghrib destinasi (${t12(destSched.maghrib)}). $niatReminder Tiba pada ${t12(arrival)} (baki $spare untuk Zohor+Asar Qasar 2+2 di destinasi).",
                        preferDirectFirst = true,
                    )
                } else {
                    val asarEntrySec = secUntil(midSched.asar).coerceAtLeast(300L)
                    val maghribSafeSec = (secUntil(destSched.maghrib) - 1500L).coerceAtLeast(asarEntrySec + 300L)
                    val stopSec = ((asarEntrySec + minOf(totalSec, maghribSafeSec)) / 2L)
                        .coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                    return StopTargetSpec(
                        secondsIntoDrive = stopSec,
                        routeBadge = "Singgah Jamak Takhir (Asar)",
                        detailNote = "Jamak Takhir Zohor + Asar (2+2) sblm Maghrib ${t12(destSched.maghrib)}",
                        headlineBadge = "$marhalahTag | Tamat ${t12(destSched.maghrib)}",
                        fiqhGuidance = "$niatReminder Singgah di R&R/Masjid dalam waktu Asar sebelum Maghrib destinasi (${t12(destSched.maghrib)}).$mastautinWarning",
                        preferDirectFirst = false,
                    )
                }
            }

            val inMaghribOrIsyakPair = (!now.isBefore(originSched.maghrib) && now.isBefore(destSched.nextSubuh)) ||
                (now.isBefore(originSched.maghrib) && arrival.isAfter(destSched.maghrib))

            if (inMaghribOrIsyakPair) {
                val totalRemainingToSubuhSec = secUntil(destSched.nextSubuh).coerceAtLeast(60L)
                val fullNightSpan = formatWindowSpan(totalRemainingToSubuhSec)
                val inMaghribNow = !now.isBefore(originSched.maghrib) && now.isBefore(originSched.isyak)
                val niatReminder = if (inMaghribNow || now.isBefore(originSched.maghrib)) {
                    "Pasang niat Jamak Takhir sebelum Maghrib tamat (${t12(originSched.isyak)})."
                } else {
                    "Sekarang dalam waktu kedua (Isyak)."
                }
                val arrivesBeforeSubuhSafe = arrival.isBefore(destSched.nextSubuh.minusMinutes(25)) && !isDestMastautinHome
                val optionalIsyakStop = if (arrival.isAfter(midSched.isyak.plusMinutes(35)) || isDestMastautinHome) {
                    val isyakStartSec = secUntil(midSched.isyak).coerceAtLeast(300L)
                    ((isyakStartSec + totalSec) / 2L).coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                } else 0L

                return StopTargetSpec(
                    secondsIntoDrive = optionalIsyakStop,
                    routeBadge = if (arrivesBeforeSubuhSafe) "Singgah Jamak Takhir (Pilihan)" else "Singgah Jamak Takhir (Isyak)",
                    detailNote = "Jamak Takhir Maghrib (3) + Isyak Qasar (2) sblm Subuh ${t12(destSched.nextSubuh)}",
                    headlineBadge = "$marhalahTag | Jamak Takhir ($fullNightSpan)",
                    fiqhGuidance = if (arrivesBeforeSubuhSafe) {
                        "Mod Jamak Takhir: Tempoh $fullNightSpan sehingga Subuh destinasi (${t12(destSched.nextSubuh)}). $niatReminder Tiba ${t12(arrival)} untuk Maghrib (3) + Isyak Qasar (2) di destinasi."
                    } else {
                        "$niatReminder Singgah di R&R/Masjid sebelum tiba atau sebelum Subuh destinasi (${t12(destSched.nextSubuh)}).$mastautinWarning"
                    },
                    preferDirectFirst = arrivesBeforeSubuhSafe,
                )
            }
        }

        // 4. Mod Musafir Aktif tetapi pengguna memilih IKUT WAKTU + QASAR (tanpa Jamak)
        val upcomingEntries = listOf(
            "Subuh" to midSched.subuh,
            "Zohor" to midSched.zohor,
            "Asar" to midSched.asar,
            "Maghrib" to midSched.maghrib,
            "Isyak" to midSched.isyak,
            "Subuh" to midSched.nextSubuh,
        )
        val nextEntering = upcomingEntries.firstOrNull { (_, time) -> time.isAfter(now) }
        if (nextEntering != null && arrival.isAfter(nextEntering.second.plusMinutes(6))) {
            val pName = nextEntering.first
            val pTime = nextEntering.second
            val qasarNote = if (pName in listOf("Zohor", "Asar", "Isyak")) " (Qasar 2 rakaat)" else ""
            val stopSec = (secUntil(pTime) + 360L).coerceIn(300L, (totalSec - 240L).coerceAtLeast(300L))
            return StopTargetSpec(
                secondsIntoDrive = stopSec,
                routeBadge = "Singgah $pName (Qasar)",
                detailNote = "Singgah Solat $pName (${t12(pTime)})$qasarNote",
                headlineBadge = "$marhalahTag | Qasar Ikut Waktu",
                fiqhGuidance = "Mod Musafir aktif: Waktu $pName (${t12(pTime)}) masuk semasa memandu. Singgah di R&R/Masjid sehala$qasarNote.$mastautinWarning",
                preferDirectFirst = false,
            )
        }

        val midStop = if (totalSec >= 1200L) (totalSec * 0.48).toLong() else 0L
        return StopTargetSpec(
            secondsIntoDrive = midStop,
            routeBadge = "Singgah R&R / Masjid",
            detailNote = "Hentian pilihan Musafir (Qasar)",
            headlineBadge = "$marhalahTag | Qasar Aktif",
            fiqhGuidance = "Mod Musafir aktif (ETA ${t12(arrival)}). Boleh Qasar 2 rakaat bagi Zohor/Asar/Isyak sepanjang permusafiran.$mastautinWarning",
            preferDirectFirst = true,
        )
    }

    suspend fun evaluateLiveOverlay(
        driverPt: RoutePoint,
        plan: RoutePlan,
        liveRemainingSeconds: Long,
        selectedMode: MusafirPrayerMode,
        manualMusafirOverride: Boolean,
        musafirOptInForEligibleDistance: Boolean = false,
        musafirThresholdKm: Int = 81,
        now: ZonedDateTime,
        zones: List<JakimZone>,
        zoneResolver: JakimZoneResolver,
        prayerRepo: JakimPrayerTimesRepository,
        mosqueRepo: NearbyPrayerPlacesRepository,
    ): LivePrayerOverlayModel? {
        val thresholdMeters = musafirThresholdKm.coerceIn(40, 300) * 1000.0
        val isTwoMarhalah = plan.distanceMeters >= thresholdMeters
        // PRINSIP TERAS: Tiada Qasar sama sekali jika pengguna tidak mengaktifkan Mod Musafir!
        val isMusafir = (isTwoMarhalah && musafirOptInForEligibleDistance) || manualMusafirOverride
        val mode = when {
            !isMusafir -> MusafirPrayerMode.MUKIM_TAMAM
            selectedMode == MusafirPrayerMode.MUKIM_TAMAM -> MusafirPrayerMode.JAMAK_TAKDIM
            else -> selectedMode
        }
        val remSec = if (liveRemainingSeconds > 0L) liveRemainingSeconds else plan.effectiveDurationSeconds.toLong().coerceAtLeast(1L)

        val driverSched = loadScheduleAt(driverPt, now, zones, zoneResolver, prayerRepo) ?: return null
        val destSched = loadScheduleAt(plan.destination, now, zones, zoneResolver, prayerRepo) ?: driverSched
        fun t12(t: ZonedDateTime): String = TimeFormat12h.format(t)

        val upcomingList = listOf(
            "Subuh" to driverSched.subuh,
            "Zohor" to driverSched.zohor,
            "Asar" to driverSched.asar,
            "Maghrib" to driverSched.maghrib,
            "Isyak" to driverSched.isyak,
            "Subuh" to driverSched.nextSubuh,
        )
        val rawNext = upcomingList.firstOrNull { (_, t) -> t.isAfter(now) } ?: return null

        val targetName: String
        val targetTime: ZonedDateTime
        val modeBadge: String?

        val inSubuhNow = !now.isBefore(driverSched.subuh) && now.isBefore(driverSched.syuruk)
        val inSyurukToZohorGap = !now.isBefore(driverSched.syuruk) && now.isBefore(driverSched.zohor)
        val inZohorNow = !now.isBefore(driverSched.zohor) && now.isBefore(driverSched.asar)
        val inAsarNow = !now.isBefore(driverSched.asar) && now.isBefore(driverSched.maghrib)
        val inMaghribNow = !now.isBefore(driverSched.maghrib) && now.isBefore(driverSched.isyak)
        val inIsyakNow = !now.isBefore(driverSched.isyak) && now.isBefore(driverSched.nextSubuh)

        if (inSubuhNow) {
            // Peraturan Khas Subuh: Tamat sejurus masuk Syuruk + papar info Imsak!
            targetName = "Subuh (Imsak ${t12(driverSched.imsak)}) • Tamat Syuruk"
            targetTime = destSched.syuruk
            modeBadge = "Baki Subuh (${driverSched.zone.code})"
        } else if (!isMusafir) {
            if (inSyurukToZohorGap) {
                // Selepas Syuruk, Subuh telah tamat -> paparkan waktu masuk Zohor seterusnya & waktu tamatnya (Asar)
                targetName = "Masuk Zohor (Tamat Asar ${t12(destSched.asar)})"
                targetTime = driverSched.zohor
                modeBadge = "Mukim (${driverSched.zone.code})"
            } else if (inZohorNow) {
                targetName = "Zohor • Tamat Asar"
                targetTime = destSched.asar
                modeBadge = "Mukim Tamam (${driverSched.zone.code})"
            } else if (inAsarNow) {
                targetName = "Asar • Tamat Maghrib"
                targetTime = destSched.maghrib
                modeBadge = "Mukim Tamam (${driverSched.zone.code})"
            } else if (inMaghribNow) {
                targetName = "Maghrib • Tamat Isyak"
                targetTime = destSched.isyak
                modeBadge = "Mukim Tamam (${driverSched.zone.code})"
            } else if (inIsyakNow) {
                targetName = "Isyak • Tamat Subuh (Imsak ${t12(destSched.nextImsak)})"
                targetTime = destSched.nextSubuh
                modeBadge = "Mukim Tamam (${driverSched.zone.code})"
            } else if (rawNext.first == "Subuh") {
                val ims = if (rawNext.second == driverSched.nextSubuh) driverSched.nextImsak else driverSched.imsak
                val syu = if (rawNext.second == driverSched.nextSubuh) destSched.nextSyuruk else destSched.syuruk
                targetName = "Subuh (Imsak ${t12(ims)} • Tamat Syuruk ${t12(syu)})"
                targetTime = rawNext.second
                modeBadge = "Mukim (${driverSched.zone.code})"
            } else {
                targetName = rawNext.first
                targetTime = rawNext.second
                modeBadge = "Mukim (${driverSched.zone.code})"
            }
        } else if (mode == MusafirPrayerMode.JAMAK_TAKHIR && (inZohorNow || inAsarNow)) {
            targetName = "Tamat Jamak Takhir (Maghrib)"
            targetTime = destSched.maghrib
            modeBadge = if (inZohorNow) "Niat sblm ${t12(driverSched.asar)}" else "Zohor+Asar Qasar 2+2"
        } else if (mode == MusafirPrayerMode.JAMAK_TAKHIR && (inMaghribNow || inIsyakNow)) {
            targetName = "Tamat Jamak Takhir (Subuh)"
            targetTime = destSched.nextSubuh
            modeBadge = if (inMaghribNow) "Niat sblm ${t12(driverSched.isyak)}" else "Maghrib+Isyak 3+2"
        } else if (mode == MusafirPrayerMode.JAMAK_TAKDIM && inZohorNow) {
            targetName = "Tamat Jamak Takdim (Asar)"
            targetTime = destSched.asar
            modeBadge = "Zohor+Asar Qasar 2+2"
        } else if (mode == MusafirPrayerMode.JAMAK_TAKDIM && inMaghribNow) {
            targetName = "Tamat Jamak Takdim (Isyak)"
            targetTime = destSched.isyak
            modeBadge = "Maghrib+Isyak 3+2"
        } else if (mode == MusafirPrayerMode.JAMAK_TAKDIM && rawNext.first == "Zohor") {
            targetName = "Masuk Jamak Takdim (Zohor)"
            targetTime = driverSched.zohor
            modeBadge = "Musafir Qasar 2+2"
        } else if (mode == MusafirPrayerMode.JAMAK_TAKDIM && rawNext.first == "Maghrib") {
            targetName = "Masuk Jamak Takdim (Maghrib)"
            targetTime = driverSched.maghrib
            modeBadge = "Musafir 3+2 Qasar"
        } else if (rawNext.first == "Subuh") {
            val ims = if (rawNext.second == driverSched.nextSubuh) driverSched.nextImsak else driverSched.imsak
            val syu = if (rawNext.second == driverSched.nextSubuh) destSched.nextSyuruk else destSched.syuruk
            targetName = "Subuh (Imsak ${t12(ims)} • Tamat Syuruk ${t12(syu)})"
            targetTime = rawNext.second
            modeBadge = "Subuh 2 rakaat"
        } else {
            targetName = rawNext.first
            targetTime = rawNext.second
            modeBadge = if (rawNext.first in listOf("Zohor", "Asar", "Isyak")) "Qasar 2 rakaat" else "Musafir"
        }

        if (plan.isPrayerStopRoute && !plan.prayerStopMosqueName.isNullOrBlank()) {
            return LivePrayerOverlayModel(
                titleLine = "$targetName ${t12(targetTime)}",
                targetDateTime = targetTime,
                mosqueLine = "Singgah: ${plan.prayerStopMosqueName}",
                modeBadge = modeBadge,
                nearbyMosques = emptyList(),
            )
        }

        val secUntilTarget = Duration.between(now, targetTime).seconds.coerceAtLeast(0L)
        if (secUntilTarget >= remSec) {
            val arrivalClock = t12(now.plusSeconds(remSec))
            return LivePrayerOverlayModel(
                titleLine = "$targetName ${t12(targetTime)}",
                targetDateTime = targetTime,
                mosqueLine = "Sempat tiba di ${plan.destinationName} ($arrivalClock)",
                modeBadge = modeBadge,
                nearbyMosques = emptyList(),
            )
        }

        val nearestIdx = if (plan.geometry.isNotEmpty()) {
            plan.geometry.indices.minByOrNull { GeoMath.distanceMeters(driverPt, plan.geometry[it]) } ?: 0
        } else 0
        val remSlice = if (plan.geometry.size > nearestIdx) plan.geometry.subList(nearestIdx, plan.geometry.size) else plan.geometry
        val frac = (secUntilTarget.toDouble() / remSec.toDouble()).coerceIn(0.05, 0.95)
        val interceptPt = interpolatePointOnPolyline(remSlice, frac) ?: plan.destination

        val appCtx = LaluManaAppHolder.appContext
        val rnrOrMosque = MalaysiaExpresswayRnrRepository.pickBestPracticalPitstop(
            context = appCtx,
            interceptPt = interceptPt,
            routeGeometry = remSlice,
            origin = driverPt,
            destPt = plan.destination,
            mosqueRepo = mosqueRepo,
            requireFridayJumaatMasjid = now.dayOfWeek == DayOfWeek.FRIDAY && rawNext.first == "Zohor" && (!isMusafir || MusafirTravelPrefs.isFridayJumaatStopPreferred(appCtx)),
            preferFoodForIftar = MusafirTravelPrefs.isFastingIftarEnabled(appCtx) && rawNext.first == "Maghrib",
            isLateNightDrive = now.hour >= 22 || now.hour < 5,
        )

        val mosqueText = rnrOrMosque?.place?.name ?: "Kawasan ${driverSched.zone.name}"
        return LivePrayerOverlayModel(
            titleLine = "$targetName ${t12(targetTime)}",
            targetDateTime = targetTime,
            mosqueLine = mosqueText,
            modeBadge = modeBadge,
            nearbyMosques = listOfNotNull(rnrOrMosque?.place),
        )
    }

    private fun interpolatePointOnPolyline(geometry: List<RoutePoint>, fraction: Double): RoutePoint? {
        if (geometry.isEmpty()) return null
        if (geometry.size == 1) return geometry.first()
        val clamped = fraction.coerceIn(0.0, 1.0)
        var total = 0.0
        for (i in 0 until geometry.lastIndex) {
            total += GeoMath.distanceMeters(geometry[i], geometry[i + 1])
        }
        if (total <= 1.0) return geometry.last()
        val target = total * clamped
        var walked = 0.0
        for (i in 0 until geometry.lastIndex) {
            val a = geometry[i]
            val b = geometry[i + 1]
            val seg = GeoMath.distanceMeters(a, b)
            if (walked + seg >= target && seg > 0.1) {
                val f = ((target - walked) / seg).coerceIn(0.0, 1.0)
                return RoutePoint(
                    latitude = a.latitude + (b.latitude - a.latitude) * f,
                    longitude = a.longitude + (b.longitude - a.longitude) * f,
                )
            }
            walked += seg
        }
        return geometry.last()
    }
}
