package my.muslimmaps.safety

import my.muslimmaps.navigation.RoutePoint
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pemeriksa Cuaca Hujan Koridor Masa Nyata Tanpa Kunci API (Open-Meteo):
 * Menyemak setiap 25 minit sama ada hujan sedang turun pada koordinat pemandu supaya amaran kekal
 * bertanda `WHEN_RAINING` (seperti Zon Banjir Kilat & LPT2 Air Bertakung) dinaikkan keutamaan secara automatik.
 */
object CorridorWeatherChecker {
    @Volatile
    var isCurrentlyRainingNearDriver: Boolean = false
        private set

    @Volatile
    private var lastCheckedMs: Long = 0L
    private val busy = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor()

    fun refreshNonBlockingIfNeeded(here: RoutePoint?) {
        if (here == null) return
        val now = System.currentTimeMillis()
        if (now - lastCheckedMs < 25 * 60_000L) return
        if (!busy.compareAndSet(false, true)) return
        lastCheckedMs = now
        val lat = here.latitude
        val lon = here.longitude
        executor.execute {
            try {
                val url = String.format(
                    Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=precipitation,rain,weather_code&timezone=Asia%%2FKuala_Lumpur",
                    lat,
                    lon,
                )
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4_500
                    readTimeout = 5_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "LaluMana/2.1.0 Android WeatherCheck")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val cur = JSONObject(json).optJSONObject("current")
                        if (cur != null) {
                            val precip = cur.optDouble("precipitation", 0.0)
                            val rain = cur.optDouble("rain", 0.0)
                            val wCode = cur.optInt("weather_code", 0)
                            // WMO codes 51..67 (drizzle/rain), 80..82 (rain showers), 95..99 (thunderstorm)
                            isCurrentlyRainingNearDriver = precip >= 0.2 || rain >= 0.2 || wCode in 51..67 || wCode in 80..82 || wCode in 95..99
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (_: Throwable) {
            } finally {
                busy.set(false)
            }
        }
    }
}
