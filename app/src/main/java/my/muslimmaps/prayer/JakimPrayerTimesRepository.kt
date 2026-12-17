package my.muslimmaps.prayer

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime

data class JakimZone(
    val code: String,
    val state: String,
    val name: String,
) {
    val label: String get() = "$code | $name"
}

data class PrayerDay(
    val date: String,
    val hijriDate: String,
    val imsak: String,
    val subuh: String,
    val syuruk: String,
    val dhuha: String,
    val zohor: String,
    val asar: String,
    val maghrib: String,
    val isyak: String,
)

data class LoadedPrayerDay(
    val zone: JakimZone,
    val day: PrayerDay,
    val fetchedAtMillis: Long,
    val isCached: Boolean,
)

/**
 * Maklumat Lengkap Tempoh Solat Wajib (Mula & Tamat Waktu + Info Imsak bagi Subuh - LaluMana? v3.0):
 * - Subuh: Bermula Subuh -> Tamat sejurus masuk Syuruk (disertakan maklumat waktu Imsak).
 * - Zohor: Bermula Zohor -> Tamat sejurus masuk Asar.
 * - Asar: Bermula Asar -> Tamat sejurus masuk Maghrib.
 * - Maghrib: Bermula Maghrib -> Tamat sejurus masuk Isyak.
 * - Isyak: Bermula Isyak -> Tamat sejurus masuk Subuh keesokan hari.
 */
data class FarduPrayerWindow(
    val name: String,
    val startTime: ZonedDateTime,
    val endTime: ZonedDateTime,
    val endBoundaryName: String,
    val imsakTime: ZonedDateTime? = null,
)

data class PrayerStatusSummary(
    val zone: JakimZone,
    val today: PrayerDay,
    val tomorrow: PrayerDay?,
    val activeWindow: FarduPrayerWindow?,
    val minutesUntilActiveEnd: Long?,
    val upcomingName: String?,
    val upcomingTime: ZonedDateTime?,
    val upcomingEndTime: ZonedDateTime?,
    val upcomingEndBoundaryName: String?,
    val upcomingImsakTime: ZonedDateTime?,
    val minutesUntilUpcoming: Long?,
    val allTodayWindows: List<FarduPrayerWindow>,
)

object JakimZoneCatalog {
    @Volatile
    private var cachedZones: List<JakimZone>? = null

    fun read(context: Context): List<JakimZone> {
        cachedZones?.let { return it }
        return synchronized(this) {
            cachedZones?.let { return@synchronized it }
            val json = context.applicationContext.assets.open("jakim_zones.json").bufferedReader().use { it.readText() }
            val array = JSONArray(json)
            val list = List(array.length()) { index ->
                val item = array.getJSONObject(index)
                JakimZone(
                    code = item.getString("code"),
                    state = item.getString("state"),
                    name = item.getString("name"),
                )
            }
            cachedZones = list
            list
        }
    }
}

object PrayerScheduleHelper {
    val MALAYSIA_ZONE: ZoneId = ZoneId.of("Asia/Kuala_Lumpur")

    fun buildDailyFarduWindows(
        today: PrayerDay,
        tomorrow: PrayerDay?,
        date: LocalDate = LocalDate.now(MALAYSIA_ZONE),
    ): List<FarduPrayerWindow> {
        fun at(d: LocalDate, clock: String): ZonedDateTime =
            d.atTime(LocalTime.parse(clock)).atZone(MALAYSIA_ZONE)

        val nextSubuhClock = tomorrow?.subuh ?: today.subuh
        val imsakZdt = runCatching { at(date, today.imsak) }.getOrNull()
        val subuhZdt = at(date, today.subuh)
        val syurukZdt = at(date, today.syuruk)
        val zohorZdt = at(date, today.zohor)
        val asarZdt = at(date, today.asar)
        val maghribZdt = at(date, today.maghrib)
        val isyakZdt = at(date, today.isyak)
        val nextSubuhZdt = at(date.plusDays(1), nextSubuhClock)

        return listOf(
            FarduPrayerWindow(
                name = "Subuh",
                startTime = subuhZdt,
                endTime = syurukZdt,
                endBoundaryName = "Syuruk",
                imsakTime = imsakZdt,
            ),
            FarduPrayerWindow(
                name = "Zohor",
                startTime = zohorZdt,
                endTime = asarZdt,
                endBoundaryName = "Asar",
            ),
            FarduPrayerWindow(
                name = "Asar",
                startTime = asarZdt,
                endTime = maghribZdt,
                endBoundaryName = "Maghrib",
            ),
            FarduPrayerWindow(
                name = "Maghrib",
                startTime = maghribZdt,
                endTime = isyakZdt,
                endBoundaryName = "Isyak",
            ),
            FarduPrayerWindow(
                name = "Isyak",
                startTime = isyakZdt,
                endTime = nextSubuhZdt,
                endBoundaryName = "Subuh",
            ),
        )
    }

    /**
     * Mengesan waktu solat wajib yang SEDANG AKTIF sekarang (termasuk lewat malam selepas tengah malam sebelum Subuh,
     * serta memastikan selepas Syuruk hingga Zohor TIADA solat wajib aktif kerana Subuh telah tamat sejurus masuk Syuruk!).
     */
    fun findActiveFarduWindow(
        yesterday: PrayerDay?,
        today: PrayerDay,
        tomorrow: PrayerDay?,
        date: LocalDate = LocalDate.now(MALAYSIA_ZONE),
        now: ZonedDateTime = ZonedDateTime.now(MALAYSIA_ZONE),
    ): FarduPrayerWindow? {
        fun at(d: LocalDate, clock: String): ZonedDateTime =
            d.atTime(LocalTime.parse(clock)).atZone(MALAYSIA_ZONE)

        val todaySubuh = runCatching { at(date, today.subuh) }.getOrNull()
        // Selepas tengah malam tetapi masih sebelum Subuh hari ini -> masih dalam tempoh waktu Isyak semalam (tamat apabila masuk Subuh)
        if (todaySubuh != null && now.isBefore(todaySubuh)) {
            val prevIsyakClock = yesterday?.isyak ?: today.isyak
            val prevIsyakStart = runCatching { at(date.minusDays(1), prevIsyakClock) }.getOrNull()
            if (prevIsyakStart != null) {
                return FarduPrayerWindow(
                    name = "Isyak",
                    startTime = prevIsyakStart,
                    endTime = todaySubuh,
                    endBoundaryName = "Subuh",
                )
            }
        }

        val windows = runCatching { buildDailyFarduWindows(today, tomorrow, date) }.getOrDefault(emptyList())
        // Nota: Di antara Syuruk dan Zohor, tiada window yang aktif (Subuh tamat tepat pada Syuruk!)
        return windows.firstOrNull { w -> !now.isBefore(w.startTime) && now.isBefore(w.endTime) }
    }

    fun nextPrayerWindow(
        today: PrayerDay,
        tomorrow: PrayerDay?,
        date: LocalDate = LocalDate.now(MALAYSIA_ZONE),
        now: ZonedDateTime = ZonedDateTime.now(MALAYSIA_ZONE),
    ): FarduPrayerWindow? {
        val windows = runCatching { buildDailyFarduWindows(today, tomorrow, date) }.getOrDefault(emptyList())
        windows.firstOrNull { it.startTime.isAfter(now) }?.let { return it }

        val tmr = tomorrow ?: return null
        return runCatching {
            val dNext = date.plusDays(1)
            FarduPrayerWindow(
                name = "Subuh",
                startTime = dNext.atTime(LocalTime.parse(tmr.subuh)).atZone(MALAYSIA_ZONE),
                endTime = dNext.atTime(LocalTime.parse(tmr.syuruk)).atZone(MALAYSIA_ZONE),
                endBoundaryName = "Syuruk",
                imsakTime = dNext.atTime(LocalTime.parse(tmr.imsak)).atZone(MALAYSIA_ZONE),
            )
        }.getOrNull()
    }

    fun nextPrayerTime(
        today: PrayerDay,
        tomorrow: PrayerDay?,
        date: LocalDate = LocalDate.now(MALAYSIA_ZONE),
        now: ZonedDateTime = ZonedDateTime.now(MALAYSIA_ZONE),
    ): Pair<String, ZonedDateTime>? {
        val w = nextPrayerWindow(today, tomorrow, date, now) ?: return null
        return w.name to w.startTime
    }

    suspend fun resolveForCoordinate(
        context: Context,
        latitude: Double,
        longitude: Double,
    ): PrayerStatusSummary? = withContext(Dispatchers.Default) {
        val zones = JakimZoneCatalog.read(context)
        val zone = JakimZoneResolver(context).findZone(latitude, longitude, zones) ?: return@withContext null
        val repo = JakimPrayerTimesRepository(context)
        val now = ZonedDateTime.now(MALAYSIA_ZONE)
        val date = now.toLocalDate()
        val todayLoaded = runCatching { repo.today(zone, date) }.getOrNull() ?: return@withContext null
        val tomorrowLoaded = runCatching { repo.today(zone, date.plusDays(1)) }.getOrNull()
        val yesterdayLoaded = runCatching { repo.today(zone, date.minusDays(1)) }.getOrNull()

        val allWindows = runCatching { buildDailyFarduWindows(todayLoaded.day, tomorrowLoaded?.day, date) }.getOrDefault(emptyList())
        val activeWin = findActiveFarduWindow(yesterdayLoaded?.day, todayLoaded.day, tomorrowLoaded?.day, date, now)
        val minsToActiveEnd = activeWin?.let { Duration.between(now, it.endTime).toMinutes().coerceAtLeast(0L) }
        val nextWin = nextPrayerWindow(todayLoaded.day, tomorrowLoaded?.day, date, now)
        val minsToNext = nextWin?.startTime?.let { Duration.between(now, it).toMinutes().coerceAtLeast(0L) }

        PrayerStatusSummary(
            zone = zone,
            today = todayLoaded.day,
            tomorrow = tomorrowLoaded?.day,
            activeWindow = activeWin,
            minutesUntilActiveEnd = minsToActiveEnd,
            upcomingName = nextWin?.name,
            upcomingTime = nextWin?.startTime,
            upcomingEndTime = nextWin?.endTime,
            upcomingEndBoundaryName = nextWin?.endBoundaryName,
            upcomingImsakTime = nextWin?.imsakTime,
            minutesUntilUpcoming = minsToNext,
            allTodayWindows = allWindows,
        )
    }
}

/** Reads the official JAKIM monthly timetable and keeps its last good response on this device. */
class JakimPrayerTimesRepository(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("jakim_prayer_cache", Context.MODE_PRIVATE)

    suspend fun today(zone: JakimZone, date: LocalDate = LocalDate.now(MALAYSIA_ZONE)): LoadedPrayerDay =
        withContext(Dispatchers.IO) {
            val cacheKey = "month_${zone.code}_${date.year}_${date.monthValue}"
            val fetchedAtKey = "fetched_at_${zone.code}_${date.year}_${date.monthValue}"
            val cachedResponse = preferences.getString(cacheKey, null)
            val cachedAt = preferences.getLong(fetchedAtKey, 0L)
            val result = try {
                if (cachedResponse != null && System.currentTimeMillis() - cachedAt < CACHE_TTL_MILLIS) {
                    Triple(cachedResponse, cachedAt, true)
                } else {
                    val response = fetchOfficialMonth(zone.code)
                    val fetchedAt = System.currentTimeMillis()
                    preferences.edit()
                        .putString(cacheKey, response)
                        .putLong(fetchedAtKey, fetchedAt)
                        .apply()
                    Triple(response, fetchedAt, false)
                }
            } catch (_: Exception) {
                if (cachedResponse != null) {
                    Triple(cachedResponse, cachedAt, true)
                } else {
                    val astroDay = MalaysiaAstronomicalPrayerFallback.computeForZone(zone, date)
                    return@withContext LoadedPrayerDay(zone, astroDay, System.currentTimeMillis(), isCached = true)
                }
            }

            val day = runCatching {
                parseDays(result.first).firstOrNull { it.parsedDate == date }
            }.getOrNull() ?: MalaysiaAstronomicalPrayerFallback.computeForZone(zone, date)

            LoadedPrayerDay(zone, day, result.second, result.third)
        }

    private fun fetchOfficialMonth(zone: String): String {
        val connection = URL(
            "https://www.e-solat.gov.my/index.php?r=esolatApi/takwimsolat&period=month&zone=$zone",
        ).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 12_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "LaluMana/3.1.0 Android")
        return try {
            val status = connection.responseCode
            if (status !in 200..299) error("JAKIM e-Solat returned HTTP $status")
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseDays(response: String): List<PrayerDay> {
        val rows = JSONObject(response).optJSONArray("prayerTime")
            ?: throw IllegalStateException("JAKIM e-Solat response has no prayerTime list")
        if (rows.length() == 0) throw IllegalStateException("JAKIM e-Solat returned an empty timetable")

        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            PrayerDay(
                date = row.getString("date"),
                hijriDate = row.optString("hijri"),
                imsak = row.getString("imsak").toClock(),
                subuh = row.getString("fajr").toClock(),
                syuruk = row.getString("syuruk").toClock(),
                dhuha = row.getString("dhuha").toClock(),
                zohor = row.getString("dhuhr").toClock(),
                asar = row.getString("asr").toClock(),
                maghrib = row.getString("maghrib").toClock(),
                isyak = row.getString("isha").toClock(),
            )
        }
    }

    private val PrayerDay.parsedDate: LocalDate
        get() {
            val pieces = date.split('-')
            require(pieces.size == 3) { "Unexpected JAKIM date: $date" }
            val day = pieces[0].toInt()
            val month = MALAY_MONTHS[pieces[1].lowercase()]
                ?: throw IllegalStateException("Unknown JAKIM month name in date: $date")
            return LocalDate.of(pieces[2].toInt(), month.value, day)
        }

    private fun String.toClock(): String = substringBeforeLast(":")

    private companion object {
        val MALAYSIA_ZONE: ZoneId = PrayerScheduleHelper.MALAYSIA_ZONE
        const val CACHE_TTL_MILLIS = 12 * 60 * 60 * 1000L
        val MALAY_MONTHS = mapOf(
            "jan" to Month.JANUARY, "feb" to Month.FEBRUARY, "mac" to Month.MARCH,
            "apr" to Month.APRIL, "mei" to Month.MAY, "jun" to Month.JUNE,
            "jul" to Month.JULY, "ogo" to Month.AUGUST, "sep" to Month.SEPTEMBER,
            "okt" to Month.OCTOBER, "nov" to Month.NOVEMBER, "dis" to Month.DECEMBER,
        )
    }
}
