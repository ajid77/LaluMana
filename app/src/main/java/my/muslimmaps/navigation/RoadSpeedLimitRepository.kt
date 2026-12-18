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
import kotlin.math.cos
import kotlin.math.sin

data class SpeedLimitInfo(
    val limitKmh: Int,
    val roadLabel: String,
    val isVerified: Boolean,
    val slowZoneBadge: String? = null,
)

data class AheadSlowZoneDetection(
    val targetLimitKmh: Int,
    val zoneTitleMs: String,
    val distanceAheadMeters: Int,
)

object RoadSpeedLimitRepository {
    private data class CachedCell(
        val limitKmh: Int,
        val roadName: String,
        val isVerified: Boolean,
        val slowZoneBadge: String?,
        val aheadSlowZone: AheadSlowZoneDetection?,
        val fetchedAtMs: Long,
    )

    private val gridCache = ConcurrentHashMap<String, CachedCell>()
    private val inFlightCells = ConcurrentHashMap.newKeySet<String>()
    private val queryExecutor = Executors.newSingleThreadExecutor()
    private val networkBusy = AtomicBoolean(false)
    private val recentCruiseSpeeds = ArrayDeque<Float>(12)

    @Volatile
    private var lastNetworkQueryMs: Long = 0L

    private fun cellKey(lat: Double, lon: Double, bearingBucket: Int): String =
        String.format(Locale.US, "%.3f,%.3f:%d", lat, lon, bearingBucket)

    fun invalidateCacheAt(point: RoutePoint) {
        val prefix = String.format(Locale.US, "%.3f,%.3f", point.latitude, point.longitude)
        gridCache.keys.removeIf { it.startsWith(prefix) }
    }

    fun recordCruiseSpeedSample(speedKmh: Float) {
        if (!speedKmh.isFinite() || speedKmh < 5f) return
        synchronized(recentCruiseSpeeds) {
            if (recentCruiseSpeeds.size >= 10) recentCruiseSpeeds.removeFirst()
            recentCruiseSpeeds.addLast(speedKmh)
        }
    }

    fun currentRollingCruiseKmh(instantSpeedKmh: Float): Float {
        synchronized(recentCruiseSpeeds) {
            if (recentCruiseSpeeds.isEmpty()) return instantSpeedKmh
            return maxOf(recentCruiseSpeeds.average().toFloat(), instantSpeedKmh)
        }
    }

    fun resolveSpeedLimitNonBlocking(
        here: RoutePoint?,
        currentRoadHint: String,
        carBearingDeg: Float? = null,
    ): SpeedLimitInfo {
        val unverifiedFallback = detectKnownSlowZoneFromRoadName(currentRoadHint)
            ?: SpeedLimitInfo(limitKmh = 0, roadLabel = currentRoadHint.trim(), isVerified = false, slowZoneBadge = null)

        if (here == null) return unverifiedFallback

        runCatching {
            val ctx = LaluManaAppHolder.appContext
            MalaysiaSafetyAlertRepository.findSpeedLimitOverride(ctx, here)?.let { ov ->
                return SpeedLimitInfo(
                    limitKmh = ov.limitKmh,
                    roadLabel = ov.roadLabel.ifBlank { currentRoadHint },
                    isVerified = true,
                    slowZoneBadge = null,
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
                    isVerified = true,
                    slowZoneBadge = "Zon Kamera AWAS ${awasNearby.speedLimitKmh} km/j",
                )
            }
        }

        val brgBucket = if (carBearingDeg != null && carBearingDeg.isFinite()) {
            (((carBearingDeg.toInt() % 360) + 360) % 360) / 45
        } else 0
        val key = cellKey(here.latitude, here.longitude, brgBucket)
        val nowMs = System.currentTimeMillis()
        val cached = gridCache[key]
        if (cached != null && nowMs - cached.fetchedAtMs < 12 * 60_000L) {
            return SpeedLimitInfo(
                limitKmh = if (cached.isVerified) cached.limitKmh else 0,
                roadLabel = cached.roadName.ifBlank { currentRoadHint },
                isVerified = cached.isVerified,
                slowZoneBadge = cached.slowZoneBadge,
            )
        }

        triggerBackgroundOverpassVerification(key, here, currentRoadHint, carBearingDeg, nowMs)
        return unverifiedFallback
    }

    fun evaluateSuddenDecelerationAheadNonBlocking(
        here: RoutePoint?,
        instantSpeedKmh: Float,
        carBearingDeg: Float?,
        route: RoutePlan?,
        stepIndex: Int,
    ): SuddenDecelerationAlert? {
        recordCruiseSpeedSample(instantSpeedKmh)
        if (here == null || instantSpeedKmh < 52f) return null
        val cruiseKmh = currentRollingCruiseKmh(instantSpeedKmh)
        if (cruiseKmh < 62f) return null

        if (route != null && route.steps.isNotEmpty()) {
            var accDist = 0.0
            val startIdx = stepIndex.coerceIn(0, route.steps.lastIndex)
            for (idx in startIdx..route.steps.lastIndex) {
                val st = route.steps[idx]
                val d = if (idx == startIdx) GeoMath.distanceMeters(here, st.point) else st.distanceMeters
                accDist += d
                if (accDist > 580.0) break
                val slowFromStep = detectKnownSlowZoneFromRoadName(st.road)
                if (slowFromStep != null && accDist in 110.0..560.0 && (cruiseKmh - slowFromStep.limitKmh) >= 25f) {
                    return SuddenDecelerationAlert(
                        id = (st.road.hashCode().toLong() and 0xFFFFFFFFL),
                        zoneTitle = slowFromStep.slowZoneBadge ?: "Zon Perlahan",
                        targetSpeedKmh = slowFromStep.limitKmh,
                        cruisingSpeedKmh = cruiseKmh.toInt(),
                        distanceAheadMeters = accDist.toInt(),
                    )
                }
            }
        }

        val brgBucket = if (carBearingDeg != null && carBearingDeg.isFinite()) {
            (((carBearingDeg.toInt() % 360) + 360) % 360) / 45
        } else 0
        val cached = gridCache[cellKey(here.latitude, here.longitude, brgBucket)]
        val ahead = cached?.aheadSlowZone
        if (ahead != null && ahead.distanceAheadMeters in 110..560 && (cruiseKmh - ahead.targetLimitKmh) >= 25f) {
            return SuddenDecelerationAlert(
                id = (ahead.zoneTitleMs.hashCode().toLong() and 0xFFFFFFFFL) + ahead.targetLimitKmh,
                zoneTitle = ahead.zoneTitleMs,
                targetSpeedKmh = ahead.targetLimitKmh,
                cruisingSpeedKmh = cruiseKmh.toInt(),
                distanceAheadMeters = ahead.distanceAheadMeters,
            )
        }
        return null
    }

    private fun detectKnownSlowZoneFromRoadName(roadRaw: String): SpeedLimitInfo? {
        val r = roadRaw.trim()
        if (r.isEmpty()) return null
        val low = r.lowercase(Locale.US)
        return when {
            low.contains("hospital") || low.contains("klinik kesihatan") || low.contains("pusat perubatan") ->
                SpeedLimitInfo(20, r, isVerified = true, slowZoneBadge = "Zon Hospital (20 km/j)")
            low.contains("sekolah") || low.contains("sk ") || low.contains("smk ") || low.contains("sjk") || low.contains("tadika") ->
                SpeedLimitInfo(30, r, isVerified = true, slowZoneBadge = "Zon Sekolah (30 km/j)")
            low.contains("lorong ") || low.contains("taman ") || low.contains("kampung ") || low.contains("jalan kediaman") ->
                SpeedLimitInfo(30, r, isVerified = true, slowZoneBadge = "Zon Kediaman (30 km/j)")
            else -> null
        }
    }

    private fun triggerBackgroundOverpassVerification(
        key: String,
        here: RoutePoint,
        roadHint: String,
        carBearingDeg: Float?,
        nowMs: Long,
    ) {
        if (nowMs - lastNetworkQueryMs < 4_800L) return
        if (!inFlightCells.add(key)) return
        if (!networkBusy.compareAndSet(false, true)) {
            inFlightCells.remove(key)
            return
        }
        lastNetworkQueryMs = nowMs
        val lat = here.latitude
        val lon = here.longitude
        queryExecutor.execute {
            try {
                val fetched = fetchVerifiedOsmSpeedAndAheadSlowZones(lat, lon, roadHint, carBearingDeg)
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

    private fun projectPointAhead(origin: RoutePoint, bearingDeg: Float, distanceMeters: Double): RoutePoint {
        val r = 6_371_000.0
        val brgRad = Math.toRadians(bearingDeg.toDouble())
        val lat1 = Math.toRadians(origin.latitude)
        val lon1 = Math.toRadians(origin.longitude)
        val dByR = distanceMeters / r
        val lat2 = kotlin.math.asin(sin(lat1) * cos(dByR) + cos(lat1) * sin(dByR) * cos(brgRad))
        val lon2 = lon1 + kotlin.math.atan2(sin(brgRad) * sin(dByR) * cos(lat1), cos(dByR) - sin(lat1) * sin(lat2))
        return RoutePoint(Math.toDegrees(lat2), Math.toDegrees(lon2))
    }

    private fun parseExplicitNumericOsmMaxSpeed(raw: String?): Int? {
        val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
        if (clean.isEmpty()) return null
        val num = Regex("^(\\d{2,3})(?:\\s*(?:km/h|kmh|kph|mph))?$").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: return null
        val kmh = if (clean.contains("mph")) (num * 1.60934).toInt() else num
        return kmh.takeIf { it in 15..130 }
    }

    private fun fetchVerifiedOsmSpeedAndAheadSlowZones(
        lat: Double,
        lon: Double,
        roadHint: String,
        carBearingDeg: Float?,
    ): CachedCell? {
        val herePt = RoutePoint(lat, lon)
        val ahead450 = if (carBearingDeg != null && carBearingDeg.isFinite()) {
            projectPointAhead(herePt, carBearingDeg, 450.0)
        } else herePt

        val query = String.format(
            Locale.US,
            """
            [out:json][timeout:6];
            (
              way(around:44,%.6f,%.6f)["highway"];
              nwr(around:115,%.6f,%.6f)["amenity"~"^(school|kindergarten|hospital|clinic)$"];
              nwr(around:160,%.6f,%.6f)["amenity"~"^(school|kindergarten|hospital|clinic)$"];
              way(around:130,%.6f,%.6f)["highway"~"^(residential|living_street)$"];
            );
            out center geom tags 24;
            """.trimIndent(),
            lat, lon,
            lat, lon,
            ahead450.latitude, ahead450.longitude,
            ahead450.latitude, ahead450.longitude,
        )

        val conn = (URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 4_500
            readTimeout = 5_800
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LaluMana/3.5.0 Android VerifiedSpeed")
        }
        return try {
            val body = "data=" + URLEncoder.encode(query, "UTF-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val elements = JSONObject(json).optJSONArray("elements") ?: return null

            var bestVerifiedRoadLimit: Int? = null
            var bestRoadScore = -1e9
            var bestRoadName = roadHint
            var currentSlowZoneLimit: Int? = null
            var currentSlowZoneLabel: String? = null
            var aheadSlowCandidate: AheadSlowZoneDetection? = null

            val hintLow = roadHint.trim().lowercase(Locale.US)

            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val amenity = tags.optString("amenity").lowercase(Locale.US)
                val hw = tags.optString("highway").lowercase(Locale.US)
                val rawName = listOf(tags.optString("ref").trim(), tags.optString("name").trim())
                    .filter { it.isNotEmpty() }.distinct().joinToString(" / ")

                val center = el.optJSONObject("center")
                val elLat = el.optDouble("lat", center?.optDouble("lat") ?: Double.NaN)
                val elLon = el.optDouble("lon", center?.optDouble("lon") ?: Double.NaN)

                if (amenity in listOf("school", "kindergarten", "hospital", "clinic")) {
                    val pt = if (elLat.isFinite() && elLon.isFinite()) RoutePoint(elLat, elLon) else continue
                    val distFromHere = GeoMath.distanceMeters(herePt, pt)
                    val zLimit = if (amenity in listOf("hospital", "clinic")) 20 else 30
                    val zTitle = if (amenity in listOf("hospital", "clinic")) {
                        "Zon Hospital${if (rawName.isNotBlank()) ": $rawName" else ""} (20 km/j)"
                    } else {
                        "Zon Sekolah${if (rawName.isNotBlank()) ": $rawName" else ""} (30 km/j)"
                    }

                    if (distFromHere <= 120.0) {
                        if (currentSlowZoneLimit == null || zLimit < currentSlowZoneLimit) {
                            currentSlowZoneLimit = zLimit
                            currentSlowZoneLabel = zTitle
                        }
                    } else if (distFromHere in 140.0..580.0 && carBearingDeg != null && carBearingDeg.isFinite()) {
                        val brgToZone = GeoMath.bearingDegrees(herePt, pt)
                        val angle = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(carBearingDeg.toDouble(), brgToZone))
                        if (angle <= 38.0) {
                            val dInt = distFromHere.toInt()
                            if (aheadSlowCandidate == null || dInt < aheadSlowCandidate.distanceAheadMeters) {
                                aheadSlowCandidate = AheadSlowZoneDetection(zLimit, zTitle, dInt)
                            }
                        }
                    }
                    continue
                }

                if (hw.isEmpty() || hw in listOf("footway", "path", "cycleway", "steps", "pedestrian", "track", "corridor")) continue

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

                val snapHere = if (wayPts.size >= 2) GeoMath.snapToPolyline(herePt, wayPts, 0) else null
                val crossDistHere = snapHere?.crossTrackMeters ?: if (elLat.isFinite() && elLon.isFinite()) {
                    GeoMath.distanceMeters(herePt, RoutePoint(elLat, elLon))
                } else 999.0

                if (crossDistHere > 120.0 && hw in listOf("residential", "living_street") && carBearingDeg != null && carBearingDeg.isFinite()) {
                    val samplePt = wayPts.firstOrNull() ?: if (elLat.isFinite() && elLon.isFinite()) RoutePoint(elLat, elLon) else null
                    if (samplePt != null) {
                        val aheadD = GeoMath.distanceMeters(herePt, samplePt)
                        val angle = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(carBearingDeg.toDouble(), GeoMath.bearingDegrees(herePt, samplePt)))
                        if (aheadD in 150.0..560.0 && angle <= 32.0) {
                            val resLim = if (hw == "living_street") 15 else 30
                            val resTitle = if (hw == "living_street") "Zon Kompaun Perlahan (15 km/j)" else "Kawasan Kediaman${if (rawName.isNotBlank()) " $rawName" else ""} (30 km/j)"
                            if (aheadSlowCandidate == null || aheadD.toInt() < aheadSlowCandidate.distanceAheadMeters) {
                                aheadSlowCandidate = AheadSlowZoneDetection(resLim, resTitle, aheadD.toInt())
                            }
                        }
                    }
                    continue
                }

                if (crossDistHere > 45.0) continue

                val oneway = tags.optString("oneway") in listOf("yes", "1", "true")
                if (snapHere != null && carBearingDeg != null && carBearingDeg.isFinite()) {
                    val fDiff = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(carBearingDeg.toDouble(), snapHere.segmentBearingDegrees.toDouble()))
                    val rDiff = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(carBearingDeg.toDouble(), (snapHere.segmentBearingDegrees + 180.0) % 360.0))
                    val effDiff = if (oneway) fDiff else minOf(fDiff, rDiff)
                    if (effDiff > 32.0) continue
                }

                val explicitMax = parseExplicitNumericOsmMaxSpeed(tags.optString("maxspeed"))
                val verifiedWayLimit: Int? = when {
                    explicitMax != null -> explicitMax
                    hw == "living_street" -> 15
                    hw == "residential" -> 30
                    else -> null
                }

                if (hw == "living_street" && currentSlowZoneLabel == null) {
                    currentSlowZoneLabel = "Zon Kompaun / Kediaman (15 km/j)"
                } else if (hw == "residential" && currentSlowZoneLabel == null) {
                    currentSlowZoneLabel = "Zon Kediaman (30 km/j)"
                }

                var score = 100.0 - crossDistHere * 1.8
                if (explicitMax != null) score += 40.0
                if (hintLow.isNotEmpty() && rawName.lowercase(Locale.US).contains(hintLow.take(7))) score += 30.0

                if (score > bestRoadScore) {
                    bestRoadScore = score
                    bestRoadName = rawName.ifBlank { roadHint }
                    if (verifiedWayLimit != null) {
                        bestVerifiedRoadLimit = verifiedWayLimit
                    }
                }
            }

            val finalVerifiedLimit: Int? = when {
                currentSlowZoneLimit != null && bestVerifiedRoadLimit != null -> minOf(currentSlowZoneLimit, bestVerifiedRoadLimit)
                currentSlowZoneLimit != null -> currentSlowZoneLimit
                else -> bestVerifiedRoadLimit
            }

            CachedCell(
                limitKmh = finalVerifiedLimit ?: 0,
                roadName = bestRoadName,
                isVerified = finalVerifiedLimit != null,
                slowZoneBadge = currentSlowZoneLabel,
                aheadSlowZone = aheadSlowCandidate,
                fetchedAtMs = System.currentTimeMillis(),
            )
        } finally {
            conn.disconnect()
        }
    }
}
