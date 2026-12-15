package my.muslimmaps.navigation

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class SpeedLimitInfo(
    val limitKmh: Int,
    val roadLabel: String,
    val fromOsmTag: Boolean,
)

object RoadSpeedLimitRepository {
    private data class CachedCell(
        val limitKmh: Int,
        val roadName: String,
        val fromOsmTag: Boolean,
        val fetchedAtMs: Long,
    )

    private val gridCache = ConcurrentHashMap<String, CachedCell>()
    private val inFlightCells = ConcurrentHashMap.newKeySet<String>()
    private val queryExecutor = Executors.newSingleThreadExecutor()
    private val networkBusy = AtomicBoolean(false)

    @Volatile
    private var lastNetworkQueryMs: Long = 0L

    private fun cellKey(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.3f,%.3f", lat, lon)

    fun resolveSpeedLimitNonBlocking(
        here: RoutePoint?,
        currentRoadHint: String,
    ): SpeedLimitInfo {
        val fallback = inferMalaysiaStatutoryLimit(currentRoadHint)
        if (here == null) return fallback

        val key = cellKey(here.latitude, here.longitude)
        val nowMs = System.currentTimeMillis()
        val cached = gridCache[key]
        if (cached != null && nowMs - cached.fetchedAtMs < 15 * 60_000L) {
            return SpeedLimitInfo(
                limitKmh = cached.limitKmh,
                roadLabel = cached.roadName.ifBlank { fallback.roadLabel },
                fromOsmTag = cached.fromOsmTag,
            )
        }

        if (nowMs - lastNetworkQueryMs >= 5_500L && inFlightCells.add(key) && networkBusy.compareAndSet(false, true)) {
            lastNetworkQueryMs = nowMs
            val lat = here.latitude
            val lon = here.longitude
            val hintCopy = currentRoadHint
            queryExecutor.execute {
                try {
                    val fetched = fetchOsmWaySpeedLimit(lat, lon, hintCopy)
                    if (fetched != null) {
                        if (gridCache.size > 240) gridCache.clear()
                        gridCache[key] = fetched
                    }
                } catch (_: Throwable) {
                } finally {
                    inFlightCells.remove(key)
                    networkBusy.set(false)
                }
            }
        }

        return fallback
    }

    fun inferMalaysiaStatutoryLimit(roadNameRaw: String, highwayClass: String = ""): SpeedLimitInfo {
        val r = roadNameRaw.trim()
        val rLow = r.lowercase(Locale.US)
        val hw = highwayClass.lowercase(Locale.US)

        if (rLow.contains("sekolah") || hw == "living_street") {
            return SpeedLimitInfo(35, r.ifBlank { "Zon Perlahan" }, false)
        }
        if (rLow.contains("plaza tol") || hw.contains("_link")) {
            return SpeedLimitInfo(60, r.ifBlank { "Susur / Tol" }, false)
        }
        val isExpresswayCode = Regex("\\bE\\d{1,2}\\b").containsMatchIn(r)
        if (hw == "motorway" || isExpresswayCode || rLow.contains("lebuhraya") || rLow.contains("expressway") || rLow.contains("plus")) {
            val urbanHighway = listOf("ldp", "duke", "akleh", "besraya", "npe", "sprint", "smart", "kerinchi", "sungai besi", "mrr2", "kesas")
                .any { rLow.contains(it) }
            return SpeedLimitInfo(if (urbanHighway) 90 else 110, r.ifBlank { "Lebuhraya" }, false)
        }
        if (hw == "trunk" || Regex("\\bFT\\s*\\d+\\b", RegexOption.IGNORE_CASE).containsMatchIn(r) ||
            rLow.contains("lebuh ") || rLow.contains("persiaran") || rLow.contains("persekutuan")
        ) {
            return SpeedLimitInfo(80, r.ifBlank { "Jalan Persekutuan / Persiaran" }, false)
        }
        if (hw == "primary" || rLow.contains("jalan utama") || rLow.contains("bypass") || rLow.contains("pintasan")) {
            return SpeedLimitInfo(80, r.ifBlank { "Jalan Utama" }, false)
        }
        if (hw == "secondary") {
            return SpeedLimitInfo(70, r.ifBlank { "Jalan Sekunder" }, false)
        }
        if (hw == "residential" || rLow.contains("lorong") || rLow.contains("taman") || rLow.contains("presint") || rLow.contains("jalan p")) {
            return SpeedLimitInfo(50, r.ifBlank { "Kawasan Kediaman" }, false)
        }
        if (hw == "tertiary" || r.isNotEmpty()) {
            return SpeedLimitInfo(60, r.ifBlank { "Jalan Bandaran" }, false)
        }
        return SpeedLimitInfo(60, "Jalan Semasa", false)
    }

    private fun parseOsmMaxSpeedTag(raw: String?): Int? {
        val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
        if (clean.isEmpty()) return null
        if (clean.contains("my:motorway")) return 110
        if (clean.contains("my:trunk") || clean.contains("my:rural")) return 90
        if (clean.contains("my:urban")) return 60
        val num = Regex("(\\d{2,3})").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        val kmh = if (clean.contains("mph")) (num * 1.60934).toInt() else num
        return kmh.takeIf { it in 20..130 }
    }

    private fun fetchOsmWaySpeedLimit(lat: Double, lon: Double, roadHint: String): CachedCell? {
        val query = String.format(
            Locale.US,
            "[out:json][timeout:5];way(around:45,%.6f,%.6f)[\"highway\"];out tags 4;",
            lat,
            lon,
        )
        val conn = (URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 4_500
            readTimeout = 5_500
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LaluMana/1.2.0 Android")
        }
        return try {
            val body = "data=" + URLEncoder.encode(query, "UTF-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val elements = JSONObject(json).optJSONArray("elements") ?: return null
            if (elements.length() == 0) return null

            var bestLimit: Int? = null
            var bestName = ""
            var bestFromTag = false
            var bestHw = ""

            for (i in 0 until elements.length()) {
                val tags = elements.getJSONObject(i).optJSONObject("tags") ?: continue
                val hw = tags.optString("highway")
                if (hw in listOf("footway", "path", "cycleway", "steps", "pedestrian", "service")) continue
                val name = listOf(tags.optString("ref").trim(), tags.optString("name").trim())
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(" / ")
                val parsedMax = parseOsmMaxSpeedTag(tags.optString("maxspeed"))
                if (parsedMax != null) {
                    bestLimit = parsedMax
                    bestName = name.ifBlank { roadHint }
                    bestFromTag = true
                    break
                }
                if (bestHw.isEmpty()) {
                    bestHw = hw
                    bestName = name.ifBlank { roadHint }
                }
            }

            val finalLimit = bestLimit ?: inferMalaysiaStatutoryLimit(bestName.ifBlank { roadHint }, bestHw).limitKmh
            CachedCell(
                limitKmh = finalLimit,
                roadName = bestName.ifBlank { roadHint },
                fromOsmTag = bestFromTag,
                fetchedAtMs = System.currentTimeMillis(),
            )
        } finally {
            conn.disconnect()
        }
    }
}
