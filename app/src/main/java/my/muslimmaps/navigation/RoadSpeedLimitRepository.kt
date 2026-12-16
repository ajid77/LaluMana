package my.muslimmaps.navigation

import my.muslimmaps.LaluManaAppHolder
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.safety.SafetyAlertCategory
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
    val isCommunityVerified: Boolean = false,
) {
    val isEstimatedStatutory: Boolean
        get() = !fromOsmTag && !isCommunityVerified
}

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

    private fun cellKey(lat: Double, lon: Double, bearingBucket: Int): String =
        String.format(Locale.US, "%.3f,%.3f:%d", lat, lon, bearingBucket)

    fun invalidateCacheAt(point: RoutePoint) {
        val prefix = String.format(Locale.US, "%.3f,%.3f", point.latitude, point.longitude)
        gridCache.keys.removeIf { it.startsWith(prefix) }
    }

    fun resolveSpeedLimitNonBlocking(
        here: RoutePoint?,
        currentRoadHint: String,
        carBearingDeg: Float? = null,
    ): SpeedLimitInfo {
        val fallback = inferMalaysiaStatutoryLimit(currentRoadHint)
        if (here == null) return fallback

        runCatching {
            val ctx = LaluManaAppHolder.appContext
            MalaysiaSafetyAlertRepository.findSpeedLimitOverride(ctx, here)?.let { ov ->
                return SpeedLimitInfo(
                    limitKmh = ov.limitKmh,
                    roadLabel = ov.roadLabel.ifBlank { fallback.roadLabel },
                    fromOsmTag = true,
                    isCommunityVerified = true,
                )
            }
            val awasNearby = MalaysiaSafetyAlertRepository.loadAllActiveAlerts(ctx).firstOrNull { a ->
                a.category == SafetyAlertCategory.AWAS_AES &&
                    a.speedLimitKmh != null &&
                    GeoMath.distanceMeters(here, RoutePoint(a.latitude, a.longitude)) <= 260.0 &&
                    (a.bidirectional || carBearingDeg == null ||
                        kotlin.math.abs(GeoMath.shortestSignedAngleDelta(carBearingDeg.toDouble(), a.bearingDeg.toDouble())) <= 45.0)
            }
            if (awasNearby?.speedLimitKmh != null) {
                return SpeedLimitInfo(
                    limitKmh = awasNearby.speedLimitKmh,
                    roadLabel = awasNearby.highwayOrRoad.ifBlank { awasNearby.title },
                    fromOsmTag = true,
                    isCommunityVerified = true,
                )
            }
        }

        val brgBucket = if (carBearingDeg != null && carBearingDeg.isFinite()) {
            (((carBearingDeg.toInt() % 360) + 360) % 360) / 45
        } else 0
        val key = cellKey(here.latitude, here.longitude, brgBucket)
        val nowMs = System.currentTimeMillis()
        val cached = gridCache[key]
        if (cached != null && nowMs - cached.fetchedAtMs < 15 * 60_000L) {
            return SpeedLimitInfo(
                limitKmh = cached.limitKmh,
                roadLabel = cached.roadName.ifBlank { fallback.roadLabel },
                fromOsmTag = cached.fromOsmTag,
            )
        }

        if (nowMs - lastNetworkQueryMs >= 4_500L && inFlightCells.add(key) && networkBusy.compareAndSet(false, true)) {
            lastNetworkQueryMs = nowMs
            val lat = here.latitude
            val lon = here.longitude
            val hintCopy = currentRoadHint
            val brgCopy = carBearingDeg
            queryExecutor.execute {
                try {
                    val fetched = fetchBearingAwareOsmSpeedLimit(lat, lon, hintCopy, brgCopy)
                    if (fetched != null) {
                        if (gridCache.size > 320) gridCache.clear()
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

    fun inferMalaysiaStatutoryLimit(roadNameRaw: String, highwayClass: String = "", lanesCount: Int = 0): SpeedLimitInfo {
        val r = roadNameRaw.trim()
        val rLow = r.lowercase(Locale.US)
        val hw = highwayClass.lowercase(Locale.US)

        if (rLow.contains("sekolah") || rLow.contains("zon perlahan") || hw == "living_street") {
            return SpeedLimitInfo(30, r.ifBlank { "Zon Sekolah / Perlahan" }, false)
        }
        if (rLow.contains("plaza tol") || hw.contains("_link") || rLow.contains("ramp") || rLow.contains("susur")) {
            return SpeedLimitInfo(60, r.ifBlank { "Susur Lebuhraya" }, false)
        }

        val isExpresswayCode = Regex("\\bE\\d{1,2}\\b").containsMatchIn(r)
        if (hw == "motorway" || isExpresswayCode || rLow.contains("lebuhraya") || rLow.contains("expressway") || rLow.contains("plus")) {
            val limit80Urban = listOf("akleh", "smart", "sprint", "kerinchi", "jalan duta", "salak", "connaught")
                .any { rLow.contains(it) }
            val limit90Urban = listOf(
                "ldp", "damansara-puchong", "duke", "besraya", "npe", "pantai baru",
                "sungai besi", "mrr2", "kesas", "shah alam", "kajang silk", "silk", "skve", "mex"
            ).any { rLow.contains(it) }
            val federalHwyFt2 = rLow.contains("lebuhraya persekutuan") || rLow.contains("federal highway") || Regex("\\bFT\\s*2\\b", RegexOption.IGNORE_CASE).containsMatchIn(r)

            val spd = when {
                federalHwyFt2 || limit80Urban -> 80
                limit90Urban -> 90
                else -> 110
            }
            return SpeedLimitInfo(spd, r.ifBlank { "Lebuhraya Malaysia" }, false)
        }

        if (rLow.contains("lebuh sentosa") || rLow.contains("persiaran sultan salahuddin") || rLow.contains("persiaran perdana")) {
            return SpeedLimitInfo(70, r, false)
        }
        if (rLow.contains("persiaran utara") || rLow.contains("persiaran timur") || rLow.contains("persiaran selatan") || rLow.contains("lebuh wawasan")) {
            return SpeedLimitInfo(80, r, false)
        }

        val isFederalCode = Regex("\\b(?:FT\\s*\\d+|Jalan\\s+Persekutuan)\\b", RegexOption.IGNORE_CASE).containsMatchIn(r)
        if (hw == "trunk" || isFederalCode || rLow.contains("pintasan") || rLow.contains("bypass") || rLow.contains("lebuh ") || rLow.contains("persiaran")) {
            val inTown = rLow.contains("pekan") || rLow.contains("bandar") || rLow.contains("jalan sultan") || rLow.contains("jalan tuanku")
            val spd = if (inTown) 60 else if (lanesCount >= 4 || hw == "trunk") 90 else 80
            return SpeedLimitInfo(spd, r.ifBlank { "Jalan Persekutuan" }, false)
        }

        val isStateRoadCode = Regex("\\b[BJACDKMNPTR]\\d{1,3}\\b").containsMatchIn(r)
        if (hw == "primary" || isStateRoadCode) {
            return SpeedLimitInfo(80, r.ifBlank { "Jalan Utama Negeri" }, false)
        }
        if (hw == "secondary") {
            return SpeedLimitInfo(70, r.ifBlank { "Jalan Sekunder" }, false)
        }
        if (hw == "residential" || hw == "unclassified" || rLow.contains("lorong") || rLow.contains("taman") ||
            rLow.contains("presint") || rLow.contains("kampung") || rLow.contains("seksyen")
        ) {
            return SpeedLimitInfo(50, r.ifBlank { "Kawasan Kediaman" }, false)
        }
        return SpeedLimitInfo(60, r.ifBlank { "Jalan Bandaran" }, false)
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

    private fun fetchBearingAwareOsmSpeedLimit(
        lat: Double,
        lon: Double,
        roadHint: String,
        carBearingDeg: Float?,
    ): CachedCell? {
        val query = String.format(
            Locale.US,
            "[out:json][timeout:6];way(around:48,%.6f,%.6f)[\"highway\"];out geom tags 8;",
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
            setRequestProperty("User-Agent", "LaluMana/2.0.0 Android")
        }
        return try {
            val body = "data=" + URLEncoder.encode(query, "UTF-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val elements = JSONObject(json).optJSONArray("elements") ?: return null
            if (elements.length() == 0) return null

            val herePt = RoutePoint(lat, lon)
            val hintLow = roadHint.trim().lowercase(Locale.US)

            data class ScoredWay(val score: Double, val limitKmh: Int, val name: String, val fromTag: Boolean)
            val candidates = ArrayList<ScoredWay>()

            for (i in 0 until elements.length()) {
                val el = elements.getJSONObject(i)
                val tags = el.optJSONObject("tags") ?: continue
                val hw = tags.optString("highway")
                if (hw in listOf("footway", "path", "cycleway", "steps", "pedestrian", "service", "track", "corridor")) continue

                val geomArr = el.optJSONArray("geometry")
                val wayPts = ArrayList<RoutePoint>()
                if (geomArr != null) {
                    for (g in 0 until geomArr.length()) {
                        val gp = geomArr.optJSONObject(g) ?: continue
                        val gLa = gp.optDouble("lat", Double.NaN)
                        val gLo = gp.optDouble("lon", Double.NaN)
                        if (gLa.isFinite() && gLo.isFinite()) wayPts.add(RoutePoint(gLa, gLo))
                    }
                }

                val snap = if (wayPts.size >= 2) GeoMath.snapToPolyline(herePt, wayPts, 0) else null
                val distM = snap?.crossTrackMeters ?: 25.0

                val oneway = tags.optString("oneway") in listOf("yes", "1", "true")
                if (snap != null && carBearingDeg != null && carBearingDeg.isFinite()) {
                    val forwardDiff = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(carBearingDeg.toDouble(), snap.segmentBearingDegrees.toDouble()))
                    val reverseDiff = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(carBearingDeg.toDouble(), (snap.segmentBearingDegrees + 180.0) % 360.0))
                    val effectiveDiff = if (oneway) forwardDiff else minOf(forwardDiff, reverseDiff)
                    if (effectiveDiff > 32.0) continue
                }

                val name = listOf(tags.optString("ref").trim(), tags.optString("name").trim())
                    .filter { it.isNotEmpty() }.distinct().joinToString(" / ")
                val lanes = tags.optString("lanes").toIntOrNull() ?: 0
                val parsedTag = parseOsmMaxSpeedTag(tags.optString("maxspeed"))
                val finalLim = parsedTag ?: inferMalaysiaStatutoryLimit(name.ifBlank { roadHint }, hw, lanes).limitKmh

                var rankScore = 100.0 - distM * 1.6
                if (parsedTag != null) rankScore += 28.0
                if (hintLow.isNotEmpty() && name.lowercase(Locale.US).let { it.contains(hintLow) || hintLow.contains(it.take(6).ifBlank { "?" }) }) {
                    rankScore += 35.0
                }
                if (hw in listOf("motorway", "trunk", "primary")) rankScore += 14.0
                candidates += ScoredWay(rankScore, finalLim, name.ifBlank { roadHint }, parsedTag != null)
            }

            val winner = candidates.maxByOrNull { it.score } ?: return null
            CachedCell(winner.limitKmh, winner.name, winner.fromTag, System.currentTimeMillis())
        } finally {
            conn.disconnect()
        }
    }
}
