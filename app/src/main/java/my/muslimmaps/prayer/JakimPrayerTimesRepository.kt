package my.muslimmaps.prayer

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

data class JakimZone(
    val code: String,
    val state: String,
    val name: String,
) {
    val label: String get() = "$code · $name"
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

object JakimZoneCatalog {
    fun read(context: Context): List<JakimZone> {
        val json = context.assets.open("jakim_zones.json").bufferedReader().use { it.readText() }
        val array = org.json.JSONArray(json)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            JakimZone(
                code = item.getString("code"),
                state = item.getString("state"),
                name = item.getString("name"),
            )
        }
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
            } catch (networkError: Exception) {
                Triple(cachedResponse ?: throw networkError, cachedAt, true)
            }

            val days = parseDays(result.first)
            val day = days.firstOrNull { it.parsedDate == date }
                ?: throw IllegalStateException("JAKIM did not return a timetable entry for $date")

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
        val MALAYSIA_ZONE: ZoneId = ZoneId.of("Asia/Kuala_Lumpur")
        const val CACHE_TTL_MILLIS = 12 * 60 * 60 * 1000L
        val MALAY_MONTHS = mapOf(
            "jan" to Month.JANUARY, "feb" to Month.FEBRUARY, "mac" to Month.MARCH,
            "apr" to Month.APRIL, "mei" to Month.MAY, "jun" to Month.JUNE,
            "jul" to Month.JULY, "ogo" to Month.AUGUST, "sep" to Month.SEPTEMBER,
            "okt" to Month.OCTOBER, "nov" to Month.NOVEMBER, "dis" to Month.DECEMBER,
        )
    }
}
