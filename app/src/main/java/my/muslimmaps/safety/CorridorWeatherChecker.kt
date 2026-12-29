package my.muslimmaps.safety

import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class WeatherSeverity {
    NONE,
    LIGHT_RAIN,
    HEAVY_STORM,
}

data class WeatherPointSnapshot(
    val precipitationMm: Double,
    val rainMm: Double,
    val weatherCode: Int,
    val severity: WeatherSeverity,
    val temperatureC: Double? = null,
)

/**
 * Pemeriksa Cuaca Hujan Koridor Masa Nyata Tanpa Kunci API:
 * 1. Open-Meteo (`api.open-meteo.com`): menyemak koordinat semasa pemandu, titik +25 km / +50 km
 *    di hadapan laluan aktif, serta koordinat destinasi dalam satu panggilan batch.
 * 2. MET Malaysia (`api.data.gov.my/weather/warning`): menyemak buletin amaran cuaca rasmi terkini
 *    secara tidak menyekat dan selamat-gagal (*fail-safe*).
 */
object CorridorWeatherChecker {
    private const val ACTIVE_ROUTE_REFRESH_MS = 12 * 60_000L
    private const val IDLE_REFRESH_MS = 25 * 60_000L
    private const val FAILURE_RETRY_MS = 2 * 60_000L
    private const val MET_WARNING_REFRESH_MS = 20 * 60_000L
    private const val USER_AGENT = "LaluMana/5.8.0 Android WeatherCheck"

    @Volatile
    var isCurrentlyRainingNearDriver: Boolean = false
        private set

    @Volatile
    var isRainAheadOnRoute: Boolean = false
        private set

    @Volatile
    var driverWeatherSeverity: WeatherSeverity = WeatherSeverity.NONE
        private set

    @Volatile
    var routeAheadWeatherSeverity: WeatherSeverity = WeatherSeverity.NONE
        private set

    @Volatile
    var driverWeatherSummary: String? = null
        private set

    @Volatile
    var destinationWeatherSummary: String? = null
        private set

    @Volatile
    var destinationWeatherSeverity: WeatherSeverity = WeatherSeverity.NONE
        private set

    @Volatile
    var activeMetWarningCount: Int = 0
        private set

    @Volatile
    var latestMetWarningHeadline: String? = null
        private set

    val isRainingInCorridor: Boolean
        get() = isCurrentlyRainingNearDriver || isRainAheadOnRoute

    val isHeavyStormInCorridor: Boolean
        get() = driverWeatherSeverity == WeatherSeverity.HEAVY_STORM ||
            routeAheadWeatherSeverity == WeatherSeverity.HEAVY_STORM

    fun weatherBannerText(isNavigating: Boolean): String? {
        val local = driverWeatherSummary
        val dest = destinationWeatherSummary
        return when {
            isNavigating && !local.isNullOrBlank() && !dest.isNullOrBlank() ->
                "📍 $local  →  🏁 $dest"
            isNavigating && !dest.isNullOrBlank() ->
                "🏁 Destinasi: $dest"
            !local.isNullOrBlank() ->
                "📍 $local"
            else -> null
        }
    }

    @Volatile
    private var lastSuccessMs: Long = 0L

    @Volatile
    private var lastAttemptMs: Long = 0L

    @Volatile
    private var lastDestinationKey: String? = null

    @Volatile
    private var lastMetSuccessMs: Long = 0L

    @Volatile
    private var lastMetAttemptMs: Long = 0L

    private val busy = AtomicBoolean(false)
    private val metBusy = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor()

    fun refreshNonBlockingIfNeeded(
        here: RoutePoint?,
        routeGeometry: List<RoutePoint> = emptyList(),
        startIndex: Int = 0,
        destinationPoint: RoutePoint? = null,
    ) {
        if (here == null) return
        val now = System.currentTimeMillis()
        val hasActiveRoute = routeGeometry.size >= 2 || destinationPoint != null
        val destKey = destinationPoint?.let {
            String.format(Locale.US, "%.3f,%.3f", it.latitude, it.longitude)
        }
        val destinationChanged = destKey != null && destKey != lastDestinationKey
        val minInterval = if (hasActiveRoute) ACTIVE_ROUTE_REFRESH_MS else IDLE_REFRESH_MS
        val dueBySuccess = lastSuccessMs == 0L || (now - lastSuccessMs >= minInterval) || destinationChanged
        val dueAfterFailure = now - lastAttemptMs >= FAILURE_RETRY_MS
        if (dueBySuccess && dueAfterFailure && busy.compareAndSet(false, true)) {
            lastAttemptMs = now
            val aheadPoints = sampleRouteAheadPoints(here, routeGeometry, startIndex)
            val samplePoints = if (destinationPoint != null) {
                aheadPoints + destinationPoint
            } else {
                aheadPoints
            }
            val hasDestSample = destinationPoint != null
            executor.execute {
                try {
                    val latParam = samplePoints.joinToString(",") { String.format(Locale.US, "%.4f", it.latitude) }
                    val lonParam = samplePoints.joinToString(",") { String.format(Locale.US, "%.4f", it.longitude) }
                    val url = "https://api.open-meteo.com/v1/forecast?latitude=$latParam&longitude=$lonParam" +
                        "&current=temperature_2m,precipitation,rain,weather_code&timezone=Asia%2FKuala_Lumpur"
                    val body = fetchJson(url)
                    if (body != null) {
                        val snapshots = parseOpenMeteoResponse(body)
                        if (snapshots.isNotEmpty()) {
                            val driver = snapshots.first()
                            val destSnap = if (hasDestSample && snapshots.size >= 2) snapshots.last() else null
                            val aheadList = if (hasDestSample && snapshots.size >= 2) {
                                snapshots.drop(1).dropLast(1)
                            } else {
                                snapshots.drop(1)
                            }
                            val aheadMax = aheadList.maxByOrNull { it.severity.ordinal }
                            driverWeatherSeverity = driver.severity
                            isCurrentlyRainingNearDriver = driver.severity != WeatherSeverity.NONE
                            routeAheadWeatherSeverity = aheadMax?.severity ?: destSnap?.severity ?: WeatherSeverity.NONE
                            isRainAheadOnRoute = routeAheadWeatherSeverity != WeatherSeverity.NONE
                            driverWeatherSummary = formatWeatherSummary(driver)
                            destinationWeatherSummary = destSnap?.let { formatWeatherSummary(it) }
                            destinationWeatherSeverity = destSnap?.severity ?: WeatherSeverity.NONE
                            lastDestinationKey = destKey
                            lastSuccessMs = System.currentTimeMillis()
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    busy.set(false)
                }
            }
        }

        val metDueBySuccess = lastMetSuccessMs == 0L || (now - lastMetSuccessMs >= MET_WARNING_REFRESH_MS)
        val metDueAfterFailure = now - lastMetAttemptMs >= FAILURE_RETRY_MS
        if (metDueBySuccess && metDueAfterFailure && metBusy.compareAndSet(false, true)) {
            lastMetAttemptMs = now
            executor.execute {
                try {
                    val body = fetchJson("https://api.data.gov.my/weather/warning")
                    if (body != null) {
                        val warnings = parseMetMalaysiaWarningTitles(body)
                        activeMetWarningCount = warnings.size
                        latestMetWarningHeadline = warnings.firstOrNull()
                        lastMetSuccessMs = System.currentTimeMillis()
                    }
                } catch (_: Throwable) {
                } finally {
                    metBusy.set(false)
                }
            }
        }
    }

    internal fun sampleRouteAheadPoints(
        here: RoutePoint,
        routeGeometry: List<RoutePoint>,
        startIndex: Int,
        targetDistancesMeters: DoubleArray = doubleArrayOf(25_000.0, 50_000.0),
    ): List<RoutePoint> {
        val points = mutableListOf(here)
        if (routeGeometry.size < 2 || targetDistancesMeters.isEmpty()) return points

        val safeStart = startIndex.coerceIn(0, routeGeometry.lastIndex)
        var targetIdx = 0
        var accumulated = 0.0
        var prev = here
        for (i in safeStart until routeGeometry.size) {
            val next = routeGeometry[i]
            accumulated += GeoMath.distanceMeters(prev, next)
            while (targetIdx < targetDistancesMeters.size && accumulated >= targetDistancesMeters[targetIdx]) {
                points.add(next)
                targetIdx++
            }
            if (targetIdx >= targetDistancesMeters.size) break
            prev = next
        }
        return points
    }

    internal fun classifyWeatherSeverity(
        precipitationMm: Double,
        rainMm: Double,
        weatherCode: Int,
    ): WeatherSeverity {
        val maxRain = maxOf(precipitationMm, rainMm)
        // WMO codes: 65 (heavy rain), 82 (violent rain showers), 95..99 (thunderstorm)
        if (maxRain >= 5.0 || weatherCode == 65 || weatherCode == 82 || weatherCode in 95..99) {
            return WeatherSeverity.HEAVY_STORM
        }
        // WMO codes: 51..67 (drizzle/rain), 80..81 (rain showers)
        if (maxRain >= 0.2 || weatherCode in 51..67 || weatherCode in 80..81) {
            return WeatherSeverity.LIGHT_RAIN
        }
        return WeatherSeverity.NONE
    }

    internal fun parseOpenMeteoResponse(jsonText: String): List<WeatherPointSnapshot> {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return emptyList()
        val objects = mutableListOf<JSONObject>()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { objects.add(it) }
            }
        } else if (trimmed.startsWith("{")) {
            objects.add(JSONObject(trimmed))
        }
        return objects.mapNotNull { obj ->
            val cur = obj.optJSONObject("current") ?: return@mapNotNull null
            val precip = cur.optDouble("precipitation", 0.0)
            val rain = cur.optDouble("rain", 0.0)
            val wCode = cur.optInt("weather_code", 0)
            val tempC = if (cur.has("temperature_2m") && !cur.isNull("temperature_2m")) {
                cur.optDouble("temperature_2m")
            } else null
            WeatherPointSnapshot(
                precipitationMm = precip,
                rainMm = rain,
                weatherCode = wCode,
                severity = classifyWeatherSeverity(precip, rain, wCode),
                temperatureC = tempC,
            )
        }
    }

    internal fun formatWeatherSummary(snapshot: WeatherPointSnapshot): String {
        val (icon, label) = when {
            snapshot.severity == WeatherSeverity.HEAVY_STORM || snapshot.weatherCode in 95..99 ->
                "⛈️" to "Ribut Petir"
            snapshot.weatherCode == 65 || snapshot.weatherCode == 82 ->
                "🌧️" to "Hujan Lebat"
            snapshot.severity == WeatherSeverity.LIGHT_RAIN || snapshot.weatherCode in 61..67 || snapshot.weatherCode in 80..81 ->
                "🌧️" to "Hujan"
            snapshot.weatherCode in 51..57 ->
                "🌦️" to "Gerimis"
            snapshot.weatherCode == 45 || snapshot.weatherCode == 48 ->
                "🌫️" to "Berkabut"
            snapshot.weatherCode == 3 ->
                "☁️" to "Mendung"
            snapshot.weatherCode in 1..2 ->
                "🌤️" to "Berawan"
            else ->
                "☀️" to "Cerah"
        }
        val tempStr = snapshot.temperatureC?.let { "${Math.round(it)}°C " }.orEmpty()
        return "$icon $tempStr$label".trim()
    }

    internal fun parseMetMalaysiaWarningTitles(jsonText: String): List<String> {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("data") ?: return emptyList()
            else -> return emptyList()
        }
        val titles = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val heading = item.optString("heading_ms").ifBlank {
                item.optString("heading_en").ifBlank {
                    item.optString("warning_issue_title").ifBlank { item.optString("title") }
                }
            }.trim()
            if (heading.isNotBlank()) {
                titles.add(heading)
            }
        }
        return titles
    }

    private fun fetchJson(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4_500
            readTimeout = 5_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }
}
