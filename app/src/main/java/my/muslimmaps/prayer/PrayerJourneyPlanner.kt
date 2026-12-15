package my.muslimmaps.prayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.OsrmRoutingRepository
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

enum class MusafirPrayerMode(val id: String, val shortTitle: String, val subtitle: String) {
    JAMAK_TAKDIM(
        id = "JAMAK_TAKDIM",
        shortTitle = "Jamak Takdim + Qasar",
        subtitle = "Gabung di waktu pertama (tamat sblm waktu kedua masuk)",
    ),
    JAMAK_TAKHIR(
        id = "JAMAK_TAKHIR",
        shortTitle = "Jamak Takhir + Qasar",
        subtitle = "Tangguh ke waktu kedua (tempoh penuh hingga tamat waktu kedua)",
    ),
    SOLAT_BIASA(
        id = "SOLAT_BIASA",
        shortTitle = "Ikut Waktu / Qasar",
        subtitle = "Berhenti mengikut setiap waktu solat yang masuk",
    );

    companion object {
        fun fromId(id: String?): MusafirPrayerMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: JAMAK_TAKDIM
    }
}

data class JourneyPrayerAdvice(
    val isTwoMarhalah: Boolean,
    val isMusafirActive: Boolean,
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

object PrayerJourneyPlanner {
    const val TWO_MARHALAH_METERS = 81_000.0

    private data class DayScheduleWindows(
        val zone: JakimZone,
        val subuh: ZonedDateTime,
        val syuruk: ZonedDateTime,
        val zohor: ZonedDateTime,
        val asar: ZonedDateTime,
        val maghrib: ZonedDateTime,
        val isyak: ZonedDateTime,
        val nextSubuh: ZonedDateTime,
    )

    private data class StopTargetSpec(
        val secondsIntoDrive: Long,
        val routeBadge: String,
        val detailNote: String,
        val headlineBadge: String,
        val fiqhGuidance: String,
        val preferDirectFirst: Boolean,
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
        val today = runCatching { prayerRepo.today(zone, todayDate).day }.getOrNull() ?: return null
        val tomorrow = runCatching { prayerRepo.today(zone, todayDate.plusDays(1)).day }.getOrNull()

        fun at(date: LocalDate, clock: String): ZonedDateTime =
            date.atTime(LocalTime.parse(clock)).atZone(PrayerScheduleHelper.MALAYSIA_ZONE)

        return runCatching {
            val nextSubuhClock = tomorrow?.subuh ?: today.subuh
            DayScheduleWindows(
                zone = zone,
                subuh = at(todayDate, today.subuh),
                syuruk = at(todayDate, today.syuruk),
                zohor = at(todayDate, today.zohor),
                asar = at(todayDate, today.asar),
                maghrib = at(todayDate, today.maghrib),
                isyak = at(todayDate, today.isyak),
                nextSubuh = at(todayDate.plusDays(1), nextSubuhClock),
            )
        }.getOrNull()
    }

    suspend fun evaluateJourney(
        origin: RoutePoint,
        destination: NavigationDestination,
        fastestRoute: RoutePlan,
        selectedMode: MusafirPrayerMode,
        manualMusafirOverride: Boolean,
        musafirThresholdKm: Int = 81,
        now: ZonedDateTime,
        zones: List<JakimZone>,
        zoneResolver: JakimZoneResolver,
        prayerRepo: JakimPrayerTimesRepository,
        mosqueRepo: NearbyPrayerPlacesRepository,
        routingRepo: OsrmRoutingRepository,
    ): JourneyPrayerAdvice {
        val distKm = fastestRoute.distanceMeters / 1000.0
        val thresholdMeters = musafirThresholdKm.coerceIn(40, 300) * 1000.0
        val isTwoMarhalah = fastestRoute.distanceMeters >= thresholdMeters
        val isMusafir = isTwoMarhalah || manualMusafirOverride
        val effectiveMode = if (isMusafir) selectedMode else MusafirPrayerMode.SOLAT_BIASA

        val totalSec = fastestRoute.effectiveDurationSeconds.toLong().coerceAtLeast(60L)
        val arrival = now.plusSeconds(totalSec)
        val midPt = interpolatePointOnPolyline(fastestRoute.geometry, 0.5) ?: RoutePoint(destination.latitude, destination.longitude)

        val sched = loadScheduleAt(midPt, now, zones, zoneResolver, prayerRepo)
            ?: loadScheduleAt(origin, now, zones, zoneResolver, prayerRepo)

        if (sched == null) {
            return JourneyPrayerAdvice(
                isTwoMarhalah = isTwoMarhalah,
                isMusafirActive = isMusafir,
                distanceKm = distKm,
                activeMode = effectiveMode,
                headlineBadge = if (isTwoMarhalah) "Musafir >= 2 Marhalah (%.0f km)".format(distKm) else "Perjalanan %.1f km".format(distKm),
                fiqhGuidanceText = "Jadual waktu solat luar talian sedang dimuatkan.",
                recommendedPrayerRoute = null,
                preferDirectRouteFirst = true,
            )
        }

        val spec = determineStopSpec(
            now = now,
            arrival = arrival,
            totalSec = totalSec,
            distKm = distKm,
            isTwoMarhalah = isTwoMarhalah,
            isMusafir = isMusafir,
            mode = effectiveMode,
            s = sched,
        )

        var prayerPlan: RoutePlan? = null
        if (spec.secondsIntoDrive > 0L && totalSec >= 600L) {
            val fraction = (spec.secondsIntoDrive.toDouble() / totalSec.toDouble()).coerceIn(0.12, 0.88)
            val interceptPt = interpolatePointOnPolyline(fastestRoute.geometry, fraction) ?: midPt
            val chosenMosque = pickBestCorridorMosque(
                interceptPt = interceptPt,
                routeGeometry = fastestRoute.geometry,
                origin = origin,
                destPt = RoutePoint(destination.latitude, destination.longitude),
                mosqueRepo = mosqueRepo,
            )
            if (chosenMosque != null) {
                prayerPlan = withContext(Dispatchers.IO) {
                    routingRepo.routeViaPrayerStop(
                        start = origin,
                        mosquePoint = RoutePoint(chosenMosque.latitude, chosenMosque.longitude),
                        mosqueName = chosenMosque.name,
                        end = RoutePoint(destination.latitude, destination.longitude),
                        destinationName = destination.name,
                        badgeLabel = spec.routeBadge,
                        prayerDetailNote = "${spec.detailNote} di ${chosenMosque.name}",
                    )
                }
            }
        }

        return JourneyPrayerAdvice(
            isTwoMarhalah = isTwoMarhalah,
            isMusafirActive = isMusafir,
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
        isTwoMarhalah: Boolean,
        isMusafir: Boolean,
        mode: MusafirPrayerMode,
        s: DayScheduleWindows,
    ): StopTargetSpec {
        fun secUntil(t: ZonedDateTime): Long = Duration.between(now, t).seconds
        fun t12(t: ZonedDateTime): String = TimeFormat12h.format(t)
        val marhalahTag = if (isTwoMarhalah) "Musafir >= 2 Marhalah (%.0f km)".format(distKm) else "Musafir Aktif (%.0f km)".format(distKm)

        // 1. Semakan khas SUBUH
        val crossesTodaySubuh = now.isBefore(s.subuh) && arrival.isAfter(s.subuh.plusMinutes(10))
        val crossesNextSubuh = now.isBefore(s.nextSubuh) && arrival.isAfter(s.nextSubuh.plusMinutes(10))
        val inSubuhRiskingSyuruk = !now.isBefore(s.subuh) && now.isBefore(s.syuruk.minusMinutes(12)) &&
            arrival.isAfter(s.syuruk.minusMinutes(10))

        if (crossesTodaySubuh || crossesNextSubuh || inSubuhRiskingSyuruk) {
            val targetSubuh = if (crossesNextSubuh) s.nextSubuh else s.subuh
            val stopSec = if (inSubuhRiskingSyuruk) {
                (secUntil(s.syuruk) / 2L).coerceIn(300L, (totalSec * 0.7).toLong().coerceAtLeast(300L))
            } else {
                (secUntil(targetSubuh) + 360L).coerceIn(300L, (totalSec - 300L).coerceAtLeast(300L))
            }
            return StopTargetSpec(
                secondsIntoDrive = stopSec,
                routeBadge = "Singgah Subuh",
                detailNote = "Singgah Solat Subuh (${t12(targetSubuh)}, 2 rakaat)",
                headlineBadge = if (isMusafir) "$marhalahTag | Subuh Wajib Tunai" else "Laluan Singgah Subuh",
                fiqhGuidance = "Solat Subuh (${t12(targetSubuh)}) tidak boleh dijamak atau diqasar. Laluan Singgah Subuh disediakan sebelum Syuruk (${t12(s.syuruk)}).",
                preferDirectFirst = false,
            )
        }

        // 2. Mod JAMAK TAKDIM + QASAR
        if (isMusafir && mode == MusafirPrayerMode.JAMAK_TAKDIM) {
            val crossesZohor = now.isBefore(s.zohor) && arrival.isAfter(s.zohor.plusMinutes(10))
            val inZohorWindow = !now.isBefore(s.zohor) && now.isBefore(s.asar.minusMinutes(10))

            if (crossesZohor) {
                val stopSec = (secUntil(s.zohor) + 420L).coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = "Singgah Jamak Takdim",
                    detailNote = "Jamak Takdim & Qasar Zohor + Asar (2+2 rakaat)",
                    headlineBadge = "$marhalahTag | Jamak Takdim",
                    fiqhGuidance = "Singgah sebaik masuk Zohor (${t12(s.zohor)}) untuk Jamak Takdim & Qasar Zohor + Asar (2+2 rakaat) sebelum tamat waktu Zohor (${t12(s.asar)}). Anda tidak perlu berhenti lagi pada waktu Asar.",
                    preferDirectFirst = false,
                )
            }
            if (inZohorWindow) {
                val secToAsar = secUntil(s.asar).coerceAtLeast(60L)
                val spanToAsar = formatWindowSpan(secToAsar)
                val arrivesBeforeAsar = arrival.isBefore(s.asar.minusMinutes(15))
                val stopSec = if (totalSec >= 1200L) {
                    minOf((totalSec * 0.42).toLong(), (secToAsar * 0.55).toLong()).coerceAtLeast(360L)
                } else 0L
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = "Singgah Jamak Takdim",
                    detailNote = "Jamak Takdim & Qasar Zohor + Asar (2+2) sblm ${t12(s.asar)}",
                    headlineBadge = "$marhalahTag | Jamak Takdim",
                    fiqhGuidance = if (arrivesBeforeAsar) {
                        "Sekarang waktu Zohor (baki $spanToAsar sebelum Asar ${t12(s.asar)}). Anda dijangka tiba pada ${t12(arrival)} dan sempat menunaikan Jamak Takdim (2+2) di destinasi atau singgah awal."
                    } else {
                        "Sekarang waktu Zohor (baki $spanToAsar sebelum tamat waktu Jamak Takdim pada Asar ${t12(s.asar)}). Singgah awal di masjid sepanjang jalan untuk selesai Zohor + Asar (2+2 rakaat)."
                    },
                    preferDirectFirst = arrivesBeforeAsar,
                )
            }

            val crossesMaghrib = now.isBefore(s.maghrib) && arrival.isAfter(s.maghrib.plusMinutes(8))
            val inMaghribWindow = !now.isBefore(s.maghrib) && now.isBefore(s.isyak.minusMinutes(8))

            if (crossesMaghrib) {
                val stopSec = (secUntil(s.maghrib) + 360L).coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = "Singgah Jamak Takdim",
                    detailNote = "Jamak Takdim Maghrib (3) + Isyak Qasar (2 rakaat)",
                    headlineBadge = "$marhalahTag | Jamak Takdim",
                    fiqhGuidance = "Singgah sebaik masuk Maghrib (${t12(s.maghrib)}) sebelum Isyak (${t12(s.isyak)}) untuk Jamak Takdim Maghrib (3) + Isyak Qasar (2). Pemanduan malam selepas itu lancar tanpa henti.",
                    preferDirectFirst = false,
                )
            }
            if (inMaghribWindow) {
                val secToIsyak = secUntil(s.isyak).coerceAtLeast(60L)
                val spanToIsyak = formatWindowSpan(secToIsyak)
                val arrivesBeforeIsyak = arrival.isBefore(s.isyak.minusMinutes(12))
                val stopSec = if (totalSec >= 900L) {
                    minOf((totalSec * 0.38).toLong(), (secToIsyak * 0.55).toLong()).coerceAtLeast(300L)
                } else 0L
                return StopTargetSpec(
                    secondsIntoDrive = stopSec,
                    routeBadge = "Singgah Jamak Takdim",
                    detailNote = "Jamak Takdim Maghrib (3) + Isyak Qasar (2) sblm ${t12(s.isyak)}",
                    headlineBadge = "$marhalahTag | Jamak Takdim",
                    fiqhGuidance = "Sekarang waktu Maghrib (baki $spanToIsyak sebelum Isyak ${t12(s.isyak)}). Singgah sebelum ${t12(s.isyak)} untuk selesai Jamak Takdim Maghrib (3) + Isyak Qasar (2).",
                    preferDirectFirst = arrivesBeforeIsyak,
                )
            }

            val midStop = if (totalSec >= 1500L) (totalSec * 0.48).toLong() else 0L
            return StopTargetSpec(
                secondsIntoDrive = midStop,
                routeBadge = "Singgah Jamak / Qasar",
                detailNote = "Hentian pilihan Musafir (Jamak & Qasar)",
                headlineBadge = "$marhalahTag | Layak Qasar",
                fiqhGuidance = "Tiada waktu pertama baharu yang menghalang perjalanan ini (ETA ${t12(arrival)}). Laluan terus disyorkan, atau pilih Laluan Singgah Masjid jika belum solat.",
                preferDirectFirst = true,
            )
        }

        // 3. Mod JAMAK TAKHIR + QASAR (End-of-Time penuh sehingga tamat waktu kedua: Maghrib bagi Zohor+Asar, Subuh bagi Maghrib+Isyak)
        if (isMusafir && mode == MusafirPrayerMode.JAMAK_TAKHIR) {
            val inZohorOrAsarPair = (!now.isBefore(s.zohor) && now.isBefore(s.maghrib)) ||
                (now.isBefore(s.zohor) && arrival.isAfter(s.zohor))

            if (inZohorOrAsarPair) {
                val totalRemainingToMaghribSec = secUntil(s.maghrib).coerceAtLeast(60L)
                val fullWindowSpan = formatWindowSpan(totalRemainingToMaghribSec)
                val inZohorNow = !now.isBefore(s.zohor) && now.isBefore(s.asar)
                val niatReminder = if (inZohorNow || now.isBefore(s.zohor)) {
                    "Pasang niat Jamak Takhir sebelum Zohor tamat (${t12(s.asar)})."
                } else {
                    "Sekarang dalam waktu kedua (Asar)."
                }

                val arrivesBeforeMaghribSafe = arrival.isBefore(s.maghrib.minusMinutes(18))
                if (arrivesBeforeMaghribSafe) {
                    val spareBeforeMaghrib = formatWindowSpan(Duration.between(arrival, s.maghrib).seconds.coerceAtLeast(60L))
                    val optionalAsarStop = if (arrival.isAfter(s.asar.plusMinutes(30))) {
                        val asarStartDriveSec = secUntil(s.asar).coerceAtLeast(300L)
                        ((asarStartDriveSec + totalSec) / 2L).coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                    } else 0L

                    return StopTargetSpec(
                        secondsIntoDrive = optionalAsarStop,
                        routeBadge = "Singgah Jamak Takhir (Pilihan)",
                        detailNote = "Pilihan singgah waktu Asar sblm Maghrib (${t12(s.maghrib)})",
                        headlineBadge = "$marhalahTag | Jamak Takhir ($fullWindowSpan)",
                        fiqhGuidance = "Mod Jamak Takhir: Anda mempunyai tempoh keseluruhan $fullWindowSpan sehingga masuk Maghrib (${t12(s.maghrib)}). $niatReminder Dijangka tiba pada ${t12(arrival)} (masih berbaki $spareBeforeMaghrib untuk solat Zohor+Asar 2+2 di destinasi tanpa perlu berhenti di jalan).",
                        preferDirectFirst = true,
                    )
                } else {
                    val asarEntrySec = secUntil(s.asar).coerceAtLeast(300L)
                    val maghribSafeSec = (secUntil(s.maghrib) - 1500L).coerceAtLeast(asarEntrySec + 300L)
                    val stopSec = ((asarEntrySec + minOf(totalSec, maghribSafeSec)) / 2L)
                        .coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                    return StopTargetSpec(
                        secondsIntoDrive = stopSec,
                        routeBadge = "Singgah Jamak Takhir (Asar)",
                        detailNote = "Jamak Takhir Zohor + Asar (2+2) sblm Maghrib ${t12(s.maghrib)}",
                        headlineBadge = "$marhalahTag | Tamat Waktu ${t12(s.maghrib)}",
                        fiqhGuidance = "Tempoh Jamak Takhir Zohor+Asar berbaki $fullWindowSpan sehingga Maghrib (${t12(s.maghrib)}), tetapi ETA (${t12(arrival)}) melepasi Maghrib. $niatReminder Singgah dalam waktu Asar (${t12(s.asar)} - ${t12(s.maghrib)}) sebelum waktu tamat.",
                        preferDirectFirst = false,
                    )
                }
            }

            val inMaghribOrIsyakPair = (!now.isBefore(s.maghrib) && now.isBefore(s.nextSubuh)) ||
                (now.isBefore(s.maghrib) && arrival.isAfter(s.maghrib))

            if (inMaghribOrIsyakPair) {
                val totalRemainingToSubuhSec = secUntil(s.nextSubuh).coerceAtLeast(60L)
                val fullNightSpan = formatWindowSpan(totalRemainingToSubuhSec)
                val inMaghribNow = !now.isBefore(s.maghrib) && now.isBefore(s.isyak)
                val niatReminder = if (inMaghribNow || now.isBefore(s.maghrib)) {
                    "Pasang niat Jamak Takhir sebelum Maghrib tamat (${t12(s.isyak)})."
                } else {
                    "Sekarang dalam waktu kedua (Isyak)."
                }
                val arrivesBeforeSubuhSafe = arrival.isBefore(s.nextSubuh.minusMinutes(25))
                val optionalIsyakStop = if (arrival.isAfter(s.isyak.plusMinutes(35))) {
                    val isyakStartSec = secUntil(s.isyak).coerceAtLeast(300L)
                    ((isyakStartSec + totalSec) / 2L).coerceIn(360L, (totalSec - 300L).coerceAtLeast(360L))
                } else 0L

                return StopTargetSpec(
                    secondsIntoDrive = optionalIsyakStop,
                    routeBadge = if (arrivesBeforeSubuhSafe) "Singgah Jamak Takhir (Pilihan)" else "Singgah Jamak Takhir (Isyak)",
                    detailNote = "Jamak Takhir Maghrib (3) + Isyak Qasar (2) sblm Subuh ${t12(s.nextSubuh)}",
                    headlineBadge = "$marhalahTag | Jamak Takhir ($fullNightSpan)",
                    fiqhGuidance = if (arrivesBeforeSubuhSafe) {
                        "Mod Jamak Takhir: Anda mempunyai tempoh keseluruhan $fullNightSpan sehingga Subuh (${t12(s.nextSubuh)}). $niatReminder Dijangka tiba pada ${t12(arrival)} dan sempat solat Maghrib (3) + Isyak Qasar (2) di destinasi."
                    } else {
                        "Tempoh Jamak Takhir Maghrib+Isyak berbaki $fullNightSpan sehingga Subuh (${t12(s.nextSubuh)}), tetapi ETA (${t12(arrival)}) melepasi Subuh. $niatReminder Singgah dalam waktu Isyak sebelum Subuh masuk."
                    },
                    preferDirectFirst = arrivesBeforeSubuhSafe,
                )
            }

            val midStop = if (totalSec >= 1800L) (totalSec * 0.5).toLong() else 0L
            return StopTargetSpec(
                secondsIntoDrive = midStop,
                routeBadge = "Singgah Jamak / Qasar",
                detailNote = "Hentian pilihan Musafir (Qasar)",
                headlineBadge = "$marhalahTag | Jamak Takhir",
                fiqhGuidance = "Laluan terus disyorkan tanpa perlu berhenti awal (ETA ${t12(arrival)}). Boleh Qasar (2 rakaat bagi Zohor/Asar/Isyak).",
                preferDirectFirst = true,
            )
        }

        // 4. Mod SOLAT BIASA / MUKIM
        val upcomingEntries = listOf(
            "Subuh" to s.subuh,
            "Zohor" to s.zohor,
            "Asar" to s.asar,
            "Maghrib" to s.maghrib,
            "Isyak" to s.isyak,
            "Subuh" to s.nextSubuh,
        )
        val nextEntering = upcomingEntries.firstOrNull { (_, time) -> time.isAfter(now) }

        if (nextEntering != null && arrival.isAfter(nextEntering.second.plusMinutes(6))) {
            val pName = nextEntering.first
            val pTime = nextEntering.second
            val qasarNote = if (isMusafir && pName in listOf("Zohor", "Asar", "Isyak")) " (Qasar 2 rakaat)" else ""
            val stopSec = (secUntil(pTime) + 360L).coerceIn(300L, (totalSec - 240L).coerceAtLeast(300L))
            return StopTargetSpec(
                secondsIntoDrive = stopSec,
                routeBadge = "Singgah Solat $pName",
                detailNote = "Singgah Solat $pName (${t12(pTime)})$qasarNote",
                headlineBadge = if (isMusafir) "$marhalahTag | Qasar" else "Mukim (< 2 Marhalah) | Singgah $pName",
                fiqhGuidance = "Waktu $pName (${t12(pTime)}) dijangka masuk semasa memandu (ETA ${t12(arrival)}). Pilih Laluan Singgah Solat untuk berhenti di masjid sepanjang jalan$qasarNote.",
                preferDirectFirst = false,
            )
        }

        val optionalMidSec = if (totalSec >= 720L) (totalSec * 0.48).toLong() else 0L
        val nextLabel = nextEntering?.let { "${it.first} (${t12(it.second)})" } ?: "waktu seterusnya"
        return StopTargetSpec(
            secondsIntoDrive = optionalMidSec,
            routeBadge = "Singgah Masjid",
            detailNote = "Singgah solat semasa di pertengahan laluan",
            headlineBadge = if (isMusafir) "$marhalahTag | Tiba Sblm Waktu" else "Perjalanan %.1f km (< 2 Marhalah)".format(distKm),
            fiqhGuidance = "Dijangka tiba (${t12(arrival)}) sebelum masuk $nextLabel. Laluan Singgah Masjid turut disediakan jika anda belum menunaikan solat waktu semasa.",
            preferDirectFirst = true,
        )
    }

    suspend fun evaluateLiveOverlay(
        driverPt: RoutePoint,
        plan: RoutePlan,
        liveRemainingSeconds: Long,
        selectedMode: MusafirPrayerMode,
        manualMusafirOverride: Boolean,
        musafirThresholdKm: Int = 81,
        now: ZonedDateTime,
        zones: List<JakimZone>,
        zoneResolver: JakimZoneResolver,
        prayerRepo: JakimPrayerTimesRepository,
        mosqueRepo: NearbyPrayerPlacesRepository,
    ): LivePrayerOverlayModel? {
        val thresholdMeters = musafirThresholdKm.coerceIn(40, 300) * 1000.0
        val isMusafir = plan.distanceMeters >= thresholdMeters || manualMusafirOverride
        val mode = if (isMusafir) selectedMode else MusafirPrayerMode.SOLAT_BIASA
        val remSec = if (liveRemainingSeconds > 0L) liveRemainingSeconds else plan.effectiveDurationSeconds.toLong().coerceAtLeast(1L)

        val sched = loadScheduleAt(driverPt, now, zones, zoneResolver, prayerRepo) ?: return null
        fun t12(t: ZonedDateTime): String = TimeFormat12h.format(t)

        val upcomingList = listOf(
            "Subuh" to sched.subuh,
            "Zohor" to sched.zohor,
            "Asar" to sched.asar,
            "Maghrib" to sched.maghrib,
            "Isyak" to sched.isyak,
            "Subuh" to sched.nextSubuh,
        )
        val rawNext = upcomingList.firstOrNull { (_, t) -> t.isAfter(now) } ?: return null

        val targetName: String
        val targetTime: ZonedDateTime
        val modeBadge: String?

        val inZohorNow = !now.isBefore(sched.zohor) && now.isBefore(sched.asar)
        val inAsarNow = !now.isBefore(sched.asar) && now.isBefore(sched.maghrib)
        val inMaghribNow = !now.isBefore(sched.maghrib) && now.isBefore(sched.isyak)
        val inIsyakNow = !now.isBefore(sched.isyak) && now.isBefore(sched.nextSubuh)

        if (isMusafir && mode == MusafirPrayerMode.JAMAK_TAKHIR && (inZohorNow || inAsarNow)) {
            targetName = "Tamat Jamak Takhir (Maghrib)"
            targetTime = sched.maghrib
            modeBadge = if (inZohorNow) "Niat sblm ${t12(sched.asar)}" else "Zohor+Asar 2+2"
        } else if (isMusafir && mode == MusafirPrayerMode.JAMAK_TAKHIR && (inMaghribNow || inIsyakNow)) {
            targetName = "Tamat Jamak Takhir (Subuh)"
            targetTime = sched.nextSubuh
            modeBadge = if (inMaghribNow) "Niat sblm ${t12(sched.isyak)}" else "Maghrib+Isyak 3+2"
        } else if (isMusafir && mode == MusafirPrayerMode.JAMAK_TAKDIM && inZohorNow) {
            targetName = "Tamat Jamak Takdim (Asar)"
            targetTime = sched.asar
            modeBadge = "Zohor+Asar 2+2"
        } else if (isMusafir && mode == MusafirPrayerMode.JAMAK_TAKDIM && inMaghribNow) {
            targetName = "Tamat Jamak Takdim (Isyak)"
            targetTime = sched.isyak
            modeBadge = "Maghrib+Isyak 3+2"
        } else if (isMusafir && mode == MusafirPrayerMode.JAMAK_TAKDIM && rawNext.first == "Zohor") {
            targetName = "Masuk Jamak Takdim (Zohor)"
            targetTime = sched.zohor
            modeBadge = "Qasar 2+2"
        } else if (isMusafir && mode == MusafirPrayerMode.JAMAK_TAKDIM && rawNext.first == "Maghrib") {
            targetName = "Masuk Jamak Takdim (Maghrib)"
            targetTime = sched.maghrib
            modeBadge = "3 + 2 Qasar"
        } else {
            targetName = rawNext.first
            targetTime = rawNext.second
            modeBadge = if (isMusafir && rawNext.first in listOf("Zohor", "Asar", "Isyak")) "Qasar 2 rakaat" else null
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

        var mosques = mosqueRepo.findAroundPoint(interceptPt.latitude, interceptPt.longitude, radiusMeters = 8_500, limit = 5)
        if (mosques.isEmpty()) {
            mosques = mosqueRepo.findAroundPoint(interceptPt.latitude, interceptPt.longitude, radiusMeters = 16_000, limit = 5)
        }
        val bestMosque = mosques.minByOrNull { m ->
            minDistanceToPolyline(RoutePoint(m.latitude, m.longitude), remSlice)
        }

        val mosqueText = bestMosque?.name ?: "Kawasan ${sched.zone.name}"
        return LivePrayerOverlayModel(
            titleLine = "$targetName ${t12(targetTime)}",
            targetDateTime = targetTime,
            mosqueLine = mosqueText,
            modeBadge = modeBadge,
            nearbyMosques = mosques.take(3),
        )
    }

    private suspend fun pickBestCorridorMosque(
        interceptPt: RoutePoint,
        routeGeometry: List<RoutePoint>,
        origin: RoutePoint,
        destPt: RoutePoint,
        mosqueRepo: NearbyPrayerPlacesRepository,
    ): NearbyPrayerPlace? {
        var candidates = mosqueRepo.findAroundPoint(
            latitude = interceptPt.latitude,
            longitude = interceptPt.longitude,
            radiusMeters = 9_000,
            limit = 10,
        )
        if (candidates.isEmpty()) {
            candidates = mosqueRepo.findAroundPoint(
                latitude = interceptPt.latitude,
                longitude = interceptPt.longitude,
                radiusMeters = 16_500,
                limit = 10,
            )
        }
        val filtered = candidates.filter { m ->
            val pt = RoutePoint(m.latitude, m.longitude)
            GeoMath.distanceMeters(pt, origin) > 600.0 && GeoMath.distanceMeters(pt, destPt) > 600.0
        }.ifEmpty { candidates }

        return filtered.minByOrNull { m ->
            val pt = RoutePoint(m.latitude, m.longitude)
            val distToCorridor = minDistanceToPolyline(pt, routeGeometry)
            val distToIntercept = GeoMath.distanceMeters(pt, interceptPt)
            distToCorridor * 1.85 + distToIntercept * 0.35
        }
    }

    private fun minDistanceToPolyline(pt: RoutePoint, geometry: List<RoutePoint>): Double {
        if (geometry.isEmpty()) return 0.0
        val step = (geometry.size / 80).coerceAtLeast(1)
        var best = Double.MAX_VALUE
        for (i in geometry.indices step step) {
            val d = GeoMath.distanceMeters(pt, geometry[i])
            if (d < best) best = d
        }
        return best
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
