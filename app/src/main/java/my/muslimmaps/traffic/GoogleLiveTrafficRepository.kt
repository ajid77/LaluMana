package my.muslimmaps.traffic

import android.content.Context
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.LiveTrafficGrade
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.navigation.TrafficCongestionSpan
import org.json.JSONArray
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.random.Random

object GoogleLiveTrafficRepository {
    private const val PREFS_NAME = "lalumana_traffic_prefs"
    private const val KEY_TRAFFIC_ENABLED = "live_traffic_overlay_enabled"

    const val TRAFFIC_TILE_URL: String =
        "https://www.google.com/maps/vt/pb=!1m4!1m3!1i{z}!2i{x}!3i{y}!2m9!1e2!2straffic!3i999999" +
            "!4m2!1sincidents!2s1!4m2!1sincidents_text!2s1!3m8!2sen!3smy!5e1105!12m4!1e68!2m2!1sset!2sRoadmap!4e0!5m1!1e0"

    private const val SESSION_WARM_URL = "https://www.google.com/maps?hl=en&gl=my"
    private const val DIRECTIONS_ENDPOINT = "https://www.google.com/maps/preview/directions?authuser=0&hl=en&gl=my"
    private const val MAPS_REFERER = "https://www.google.com/maps/"

    private const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    private const val SEC_CH_UA = "\"Chromium\";v=\"134\", \"Not:A-Brand\";v=\"24\", \"Google Chrome\";v=\"134\""

    private const val DIRECTIONS_PB_TEMPLATE =
        "!1m4!3m2!3d{OLAT}!4d{OLNG}!6e2!1m4!3m2!3d{DLAT}!4d{DLNG}!6e2" +
            "!3m12!1m3!1d24960.741896132306!2d101.686855!3d3.139003!2m3!1f0.0!2f0.0!3f0.0" +
            "!3m2!1i1920!2i945!4f13.1!6m56!1m5!18b1!30b1!31m1!1b1!34e1!2m4!5m1!6e2!20e3!39b1!6m27!32i1" +
            "!49b1!63m0!66b1!85b1!114b1!149b1!206b1!209b1!212b1!216b1!222b1!223b1!232b1!234b1!235b1" +
            "!244b1!246b1!250b1!253b1!260b1!266b1!270b1!273b1!279b1!281b1!291m0!10b1!12b1!13b1!14b1" +
            "!16b1!17m1!3e1!20m5!1e0!2e3!5e2!6b1!14b1!46m1!1b0!96b1!99b1!15i10142!20m28!1m6!1m2" +
            "!1i0!2i0!2m2!1i530!2i945!1m6!1m2!1i1870!2i0!2m2!1i1920!2i945!1m6!1m2!1i0!2i0!2m2!1i1920" +
            "!2i20!1m6!1m2!1i0!2i925!2m2!1i1920!2i945!27b1!40i783!47m2!8b1!10e2"

    private val DIRECTIONS_VIEW_REGEX = Regex("(!3m12!1m3!1d)[0-9.]+(!2d)-?[0-9.]+(!3d)-?[0-9.]+")
    private val DEST_GROUP_LITERAL = "!1m4!3m2!3d{DLAT}!4d{DLNG}!6e2"

    @Volatile
    private var sessionWarmed = false
    private val warmLock = Any()

    data class GoogleTrafficCandidate(
        val polyline: List<RoutePoint>,
        val distanceMeters: Double,
        val typicalDurationSeconds: Double,
        val liveDurationInTrafficSeconds: Double?,
        val rawSpansMeters: List<Triple<Int, Double, Double>>,
        val summaryText: String,
    )

    fun initAndReadEnabled(context: Context): Boolean {
        val enabled = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_TRAFFIC_ENABLED, true)
        GuidanceState.setLiveTrafficOverlay(enabled)
        return enabled
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TRAFFIC_ENABLED, enabled)
            .apply()
        GuidanceState.setLiveTrafficOverlay(enabled)
    }

    fun enrichRoutesWithLiveTraffic(
        origin: RoutePoint,
        destination: RoutePoint,
        plans: List<RoutePlan>,
    ): List<RoutePlan> {
        if (plans.isEmpty()) return plans
        val directCandidates = runCatching {
            fetchGoogleTrafficCandidates(origin, destination, emptyList())
        }.getOrDefault(emptyList())

        return plans.map { plan ->
            val candidatesForPlan = if (plan.isPrayerStopRoute && plan.prayerStopPoint != null) {
                runCatching {
                    fetchGoogleTrafficCandidates(origin, destination, listOf(plan.prayerStopPoint))
                }.getOrDefault(emptyList()).ifEmpty { directCandidates }
            } else {
                directCandidates
            }

            val matched = matchBestCandidate(plan, candidatesForPlan) ?: return@map plan
            applyTrafficToPlan(plan, matched)
        }
    }

    data class TrafficRecheckResult(
        val upgradedPlan: RoutePlan,
        val candidateDetours: List<RoutePlan> = emptyList(),
    )

    private fun computeMeterBasedProgressFraction(
        geometry: List<RoutePoint>,
        nearestIdx: Int,
    ): Float {
        if (geometry.size < 2) return 0f
        val clampedIdx = nearestIdx.coerceIn(0, geometry.lastIndex)
        var totalMeters = 0.0
        var traveledMeters = 0.0
        for (i in 1 until geometry.size) {
            val seg = GeoMath.distanceMeters(geometry[i - 1], geometry[i])
            totalMeters += seg
            if (i <= clampedIdx) {
                traveledMeters += seg
            }
        }
        if (totalMeters <= 1.0) return 0f
        return (traveledMeters / totalMeters).toFloat().coerceIn(0f, 0.98f)
    }

    fun recheckActiveRouteTraffic(here: RoutePoint, activePlan: RoutePlan): RoutePlan? =
        recheckActiveRouteTrafficWithDetours(here, activePlan)?.upgradedPlan

    fun recheckActiveRouteTrafficWithDetours(
        here: RoutePoint,
        activePlan: RoutePlan,
    ): TrafficRecheckResult? {
        val waypoints = listOfNotNull(activePlan.prayerStopPoint?.takeIf {
            activePlan.isPrayerStopRoute && GeoMath.distanceMeters(here, it) > 250.0
        })

        val nearestIdx = if (activePlan.geometry.isNotEmpty()) {
            activePlan.geometry.indices.minByOrNull { GeoMath.distanceMeters(here, activePlan.geometry[it]) } ?: 0
        } else 0
        val aheadSlice = if (nearestIdx < activePlan.geometry.size - 1) {
            activePlan.geometry.subList(nearestIdx, activePlan.geometry.size)
        } else activePlan.geometry

        val traveledFrac = computeMeterBasedProgressFraction(activePlan.geometry, nearestIdx)
        val remFrac = (1f - traveledFrac).coerceAtLeast(0.02f)

        // 1. Jika Google Routes API v2 (BYOK) dikonfigurasi: satu panggilan sahaja untuk trafik aktif + calon lencongan!
        if (GoogleRoutesV2Client.isConfigured()) {
            val v2Plans = runCatching {
                GoogleRoutesV2Client.computeTrafficAwareRoutes(
                    origin = here,
                    destination = activePlan.destination,
                    destinationName = activePlan.destinationName,
                    intermediates = waypoints,
                    computeAlternatives = waypoints.isEmpty(),
                    avoidTolls = !activePlan.hasToll && activePlan.routeBadge.contains("Elak Tol", ignoreCase = true),
                    pitstopMosqueName = activePlan.prayerStopMosqueName,
                )
            }.getOrDefault(emptyList())

            if (v2Plans.isNotEmpty()) {
                val bestV2 = v2Plans.minByOrNull { cand ->
                    averageSampleDistanceMeters(aheadSlice, cand.geometry)
                }
                if (bestV2 != null) {
                    val liveAheadSec = bestV2.effectiveDurationSeconds
                    val scaledFullTrafficSec =
                        if (remFrac > 0.05f) liveAheadSec / remFrac.toDouble() else activePlan.effectiveDurationSeconds
                    val mappedSpans = bestV2.trafficSpans.mapNotNull { sp ->
                        if (sp.level < 2) return@mapNotNull null
                        val globalS = (traveledFrac + sp.startFraction * remFrac).coerceIn(0f, 1f)
                        val globalE = (traveledFrac + sp.endFraction * remFrac).coerceIn(0f, 1f)
                        if (globalE - globalS < 0.002f) null else TrafficCongestionSpan(globalS, globalE, sp.level)
                    }
                    val upgraded = activePlan.copy(
                        durationInTrafficSeconds = scaledFullTrafficSec,
                        trafficDelaySeconds = bestV2.trafficDelaySeconds,
                        trafficGrade = bestV2.trafficGrade,
                        trafficSpans = mappedSpans,
                    )
                    val otherDetours = v2Plans
                        .filter { it !== bestV2 }
                        .sortedBy { it.effectiveDurationSeconds }
                    return TrafficRecheckResult(
                        upgradedPlan = upgraded,
                        candidateDetours = otherDetours,
                    )
                }
            }
        }

        // 2. Fallback tanpa API Key
        val candidates = runCatching {
            fetchGoogleTrafficCandidates(here, activePlan.destination, waypoints)
        }.getOrDefault(emptyList())
        if (candidates.isEmpty()) return null

        val best = candidates.minByOrNull { cand ->
            averageSampleDistanceMeters(aheadSlice, cand.polyline)
        } ?: return null

        val liveAheadSec = best.liveDurationInTrafficSeconds ?: return null
        val typicalAheadSec = best.typicalDurationSeconds.coerceAtLeast(1.0)
        val grade = LiveTrafficGrade.evaluate(typicalAheadSec, liveAheadSec)
        val delayAhead = (liveAheadSec - typicalAheadSec).coerceAtLeast(0.0)

        val remTotalMeters = best.distanceMeters.coerceAtLeast(1.0)
        val mappedSpans = best.rawSpansMeters.mapNotNull { (lvl, startM, lenM) ->
            if (lenM <= 0.0 || lvl < 1) return@mapNotNull null
            val localS = (startM / remTotalMeters).toFloat().coerceIn(0f, 1f)
            val localE = ((startM + lenM) / remTotalMeters).toFloat().coerceIn(0f, 1f)
            val globalS = (traveledFrac + localS * remFrac).coerceIn(0f, 1f)
            val globalE = (traveledFrac + localE * remFrac).coerceIn(0f, 1f)
            if (globalE - globalS < 0.003f) null else TrafficCongestionSpan(globalS, globalE, lvl)
        }

        val scaledFullTrafficSec =
            if (remFrac > 0.05f) liveAheadSec / remFrac.toDouble() else activePlan.effectiveDurationSeconds
        val upgraded = activePlan.copy(
            durationInTrafficSeconds = scaledFullTrafficSec,
            trafficDelaySeconds = delayAhead,
            trafficGrade = grade,
            trafficSpans = mappedSpans,
        )
        return TrafficRecheckResult(upgradedPlan = upgraded, candidateDetours = emptyList())
    }

    fun buildCongestionFeatureCollection(
        geometry: List<RoutePoint>,
        spans: List<TrafficCongestionSpan>,
        traveledFraction: Float = 0f,
    ): FeatureCollection {
        if (geometry.size < 2 || spans.isEmpty()) {
            return FeatureCollection.fromFeatures(emptyArray())
        }
        val cumMeters = DoubleArray(geometry.size)
        for (i in 1 until geometry.size) {
            cumMeters[i] = cumMeters[i - 1] + GeoMath.distanceMeters(geometry[i - 1], geometry[i])
        }
        val totalMeters = cumMeters.last().takeIf { it > 1.0 } ?: return FeatureCollection.fromFeatures(emptyArray())

        val features = ArrayList<Feature>(spans.size)
        for (span in spans) {
            // Biarkan trafik lancar (level 1) kekal warna laluan asal (Biru / Zamrud); tindih Oren & Merah untuk sesak sahaja!
            if (span.level < 2) continue
            val sFrac = maxOf(span.startFraction, traveledFraction).coerceIn(0f, 1f)
            val eFrac = span.endFraction.coerceIn(0f, 1f)
            if (eFrac - sFrac < 0.002f) continue

            val startM = sFrac * totalMeters
            val endM = eFrac * totalMeters
            val slicePts = slicePolylineByMeters(geometry, cumMeters, startM, endM)
            if (slicePts.size >= 2) {
                val colorHex = when {
                    span.level == 2 -> "#F97316" // Trafik Perlahan / Sederhana (Oren Terang)
                    span.level == 3 -> "#DC2626" // Trafik Sesak / Jam (Merah Terang)
                    else -> "#991B1B"            // Sesak Sangat Teruk (Merah Gelap)
                }
                val line = LineString.fromLngLats(slicePts.map { Point.fromLngLat(it.longitude, it.latitude) })
                features += Feature.fromGeometry(line).apply {
                    addStringProperty("trafficColor", colorHex)
                    addNumberProperty("level", span.level)
                }
            }
        }
        return FeatureCollection.fromFeatures(features.toTypedArray())
    }

    private fun slicePolylineByMeters(
        geometry: List<RoutePoint>,
        cumMeters: DoubleArray,
        startM: Double,
        endM: Double,
    ): List<RoutePoint> {
        if (endM <= startM || geometry.size < 2) return emptyList()
        val out = ArrayList<RoutePoint>()
        out += interpolateAtMeters(geometry, cumMeters, startM)
        for (i in 1 until geometry.lastIndex) {
            if (cumMeters[i] > startM && cumMeters[i] < endM) {
                out += geometry[i]
            }
        }
        out += interpolateAtMeters(geometry, cumMeters, endM)
        return out
    }

    private fun interpolateAtMeters(
        geometry: List<RoutePoint>,
        cumMeters: DoubleArray,
        targetM: Double,
    ): RoutePoint {
        if (targetM <= 0.0) return geometry.first()
        if (targetM >= cumMeters.last()) return geometry.last()
        var hi = cumMeters.binarySearch(targetM)
        if (hi >= 0) return geometry[hi]
        hi = (-hi - 1).coerceIn(1, geometry.lastIndex)
        val lo = hi - 1
        val segLen = (cumMeters[hi] - cumMeters[lo]).coerceAtLeast(1e-6)
        val f = ((targetM - cumMeters[lo]) / segLen).coerceIn(0.0, 1.0)
        val a = geometry[lo]
        val b = geometry[hi]
        return RoutePoint(
            latitude = a.latitude + (b.latitude - a.latitude) * f,
            longitude = a.longitude + (b.longitude - a.longitude) * f,
        )
    }

    private fun matchBestCandidate(
        plan: RoutePlan,
        candidates: List<GoogleTrafficCandidate>,
    ): GoogleTrafficCandidate? {
        if (candidates.isEmpty() || plan.geometry.size < 2) return null
        return candidates
            .map { cand -> cand to averageSampleDistanceMeters(plan.geometry, cand.polyline) }
            .filter { (cand, avgDist) ->
                val lenRatio = kotlin.math.abs(cand.distanceMeters - plan.distanceMeters) / plan.distanceMeters.coerceAtLeast(1.0)
                avgDist < 1_400.0 && lenRatio < 0.22
            }
            .minByOrNull { it.second }
            ?.first
    }

    private fun applyTrafficToPlan(plan: RoutePlan, cand: GoogleTrafficCandidate): RoutePlan {
        val liveSec = cand.liveDurationInTrafficSeconds
        val typicalSec = cand.typicalDurationSeconds.takeIf { it > 0.0 } ?: plan.durationSeconds
        val grade = LiveTrafficGrade.evaluate(typicalSec, liveSec)
        val delaySec = if (liveSec != null) (liveSec - typicalSec).coerceAtLeast(0.0) else null

        val denomMeters = cand.distanceMeters.takeIf { it > 1.0 } ?: plan.distanceMeters.coerceAtLeast(1.0)
        val spans = cand.rawSpansMeters.mapNotNull { (lvl, startM, lenM) ->
            if (lenM <= 0.0 || lvl < 1) return@mapNotNull null
            val s = (startM / denomMeters).toFloat().coerceIn(0f, 1f)
            val e = ((startM + lenM) / denomMeters).toFloat().coerceIn(0f, 1f)
            if (e - s < 0.002f) null else TrafficCongestionSpan(s, e, lvl)
        }.sortedBy { it.startFraction }

        return plan.copy(
            durationInTrafficSeconds = liveSec ?: plan.durationInTrafficSeconds,
            trafficDelaySeconds = delaySec,
            trafficGrade = grade,
            trafficSpans = spans,
        )
    }

    private fun averageSampleDistanceMeters(a: List<RoutePoint>, b: List<RoutePoint>): Double {
        if (a.isEmpty() || b.isEmpty()) return Double.MAX_VALUE
        val aStep = (a.size / 16).coerceAtLeast(1)
        val bStep = (b.size / 50).coerceAtLeast(1)
        var sum = 0.0
        var count = 0
        for (i in a.indices step aStep) {
            val ptA = a[i]
            var nearest = Double.MAX_VALUE
            for (j in b.indices step bStep) {
                val d = GeoMath.distanceMeters(ptA, b[j])
                if (d < nearest) nearest = d
            }
            sum += nearest
            count++
        }
        return if (count > 0) sum / count else Double.MAX_VALUE
    }

    private fun ensureSessionCookies() {
        if (sessionWarmed) return
        synchronized(warmLock) {
            if (sessionWarmed) return
            if (CookieHandler.getDefault() == null) {
                val manager = CookieManager(null, CookiePolicy.ACCEPT_ALL)
                runCatching {
                    val uri = URI("https://www.google.com")
                    manager.cookieStore.add(uri, HttpCookie("CONSENT", "YES+").apply { path = "/"; domain = ".google.com" })
                    manager.cookieStore.add(uri, HttpCookie("SOCS", "CAISHAgBEhJnd3NfMjAyNDA2MTAtMF9SQzIaAmVuIAEaBgiAo_KzBg").apply { path = "/"; domain = ".google.com" })
                }
                CookieHandler.setDefault(manager)
            }
            runCatching {
                val conn = (URL(SESSION_WARM_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    applyChromeHeaders(isXhr = false)
                }
                try {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }
            sessionWarmed = true
        }
    }

    private fun HttpURLConnection.applyChromeHeaders(isXhr: Boolean) {
        setRequestProperty("User-Agent", CHROME_UA)
        setRequestProperty("Accept", if (isXhr) "*/*" else "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        setRequestProperty("Accept-Language", "ms-MY,ms;q=0.9,en-US;q=0.8,en;q=0.7")
        setRequestProperty("Sec-CH-UA", SEC_CH_UA)
        setRequestProperty("Sec-CH-UA-Mobile", "?0")
        setRequestProperty("Sec-CH-UA-Platform", "\"Windows\"")
        setRequestProperty("Sec-Fetch-Dest", if (isXhr) "empty" else "document")
        setRequestProperty("Sec-Fetch-Mode", if (isXhr) "cors" else "navigate")
        setRequestProperty("Sec-Fetch-Site", if (isXhr) "same-origin" else "none")
        if (isXhr) {
            setRequestProperty("Referer", MAPS_REFERER)
            setRequestProperty("Downlink", "10")
            setRequestProperty("RTT", "50")
        }
    }

    private fun fetchGoogleTrafficCandidates(
        origin: RoutePoint,
        destination: RoutePoint,
        waypoints: List<RoutePoint>,
    ): List<GoogleTrafficCandidate> {
        ensureSessionCookies()
        val pb = buildDirectionsPb(origin, destination, waypoints)
        val encodedPb = URLEncoder.encode(pb, "UTF-8")
        val url = "$DIRECTIONS_ENDPOINT&pb=$encodedPb"

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_500
            readTimeout = 8_500
            applyChromeHeaders(isXhr = true)
        }
        return try {
            if (conn.responseCode !in 200..299) return emptyList()
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseDirectionsReply(raw)
        } finally {
            conn.disconnect()
        }
    }

    private fun buildDirectionsPb(
        origin: RoutePoint,
        destination: RoutePoint,
        waypoints: List<RoutePoint>,
    ): String {
        val allPts = buildList {
            add(origin)
            addAll(waypoints)
            add(destination)
        }
        var pb = fitDirectionsViewport(DIRECTIONS_PB_TEMPLATE, allPts)
        if (waypoints.isNotEmpty()) {
            val idx = pb.indexOf(DEST_GROUP_LITERAL)
            if (idx >= 0) {
                val wpGroup = waypoints.joinToString("") { pt ->
                    String.format(Locale.US, "!1m4!3m2!3d%.6f!4d%.6f!6e2", pt.latitude, pt.longitude)
                }
                pb = pb.substring(0, idx) + wpGroup + pb.substring(idx)
            }
        }
        return pb
            .replace("{OLAT}", String.format(Locale.US, "%.6f", origin.latitude))
            .replace("{OLNG}", String.format(Locale.US, "%.6f", origin.longitude))
            .replace("{DLAT}", String.format(Locale.US, "%.6f", destination.latitude))
            .replace("{DLNG}", String.format(Locale.US, "%.6f", destination.longitude))
    }

    private fun fitDirectionsViewport(pb: String, points: List<RoutePoint>): String {
        if (points.isEmpty()) return pb
        val m = DIRECTIONS_VIEW_REGEX.find(pb) ?: return pb
        val s = points.minOf { it.latitude }
        val n = points.maxOf { it.latitude }
        val w = points.minOf { it.longitude }
        val e = points.maxOf { it.longitude }
        val lat = (s + n) / 2.0
        val lng = (w + e) / 2.0
        val spanM = max((n - s) * 111_320.0, (e - w) * 111_320.0 * cos(Math.toRadians(lat)))
        val jittered = max(spanM * 1.35, 1_500.0) * (1.0 + (Random.nextDouble() - 0.5) * 0.004)
        return pb.replaceRange(
            m.range,
            "${m.groupValues[1]}$jittered${m.groupValues[2]}$lng${m.groupValues[3]}$lat",
        )
    }

    private fun stripXssiGuard(body: String): String {
        val guards = listOf(")]}'\n", ")]}',\n", ")]}'", ")]}", "while(1);", "for(;;);")
        for (g in guards) {
            if (body.startsWith(g)) {
                return body.substring(g.length).trimStart('\n', '\r', ' ')
            }
        }
        return body.trimStart()
    }

    private fun parseDirectionsReply(rawBody: String): List<GoogleTrafficCandidate> {
        val cleaned = stripXssiGuard(rawBody)
        if (!cleaned.startsWith("[")) return emptyList()
        val root = JSONArray(cleaned)
        val routesArr = root.atArr(0, 1) ?: return emptyList()
        val geomsArr = root.atArr(0, 7)

        val result = ArrayList<GoogleTrafficCandidate>(routesArr.length())
        for (i in 0 until routesArr.length()) {
            val routeNode = routesArr.optJSONArray(i) ?: continue
            val summary = routeNode.optJSONArray(0) ?: continue
            val distanceM = summary.atDouble(2, 0) ?: continue
            val typicalSec = summary.atDouble(3, 0) ?: continue
            val trafficSec = summary.atDouble(10, 0, 0)
            val summaryLabel = summary.optString(1, "")

            val decodedPoly = decodeE7DeltaGeometry(geomsArr?.optJSONArray(i))
            val fallbackPoly = listOfNotNull(
                coordAt(summary.atArr(7, 3, 2)),
                coordAt(summary.atArr(7, 3, 3)),
            )
            val polyline = if (decodedPoly.size >= 2) decodedPoly else fallbackPoly
            if (polyline.size < 2) continue

            val rawSpans = ArrayList<Triple<Int, Double, Double>>()
            val spansArr = routeNode.atArr(3, 5, 0)
            if (spansArr != null) {
                for (k in 0 until spansArr.length()) {
                    val s = spansArr.optJSONArray(k) ?: continue
                    val lvl = s.optInt(0, 0)
                    val startM = s.optDouble(1, Double.NaN)
                    val lenM = s.optDouble(2, Double.NaN)
                    if (lvl >= 1 && startM.isFinite() && lenM.isFinite() && lenM > 0.0) {
                        rawSpans += Triple(lvl, startM, lenM)
                    }
                }
            }

            result += GoogleTrafficCandidate(
                polyline = polyline,
                distanceMeters = distanceM,
                typicalDurationSeconds = typicalSec,
                liveDurationInTrafficSeconds = trafficSec,
                rawSpansMeters = rawSpans,
                summaryText = summaryLabel,
            )
        }
        return result
    }

    private fun decodeE7DeltaGeometry(node: JSONArray?): List<RoutePoint> {
        if (node == null) return emptyList()
        val latDeltas = node.optJSONArray(0) ?: return emptyList()
        val lngDeltas = node.optJSONArray(1) ?: return emptyList()
        if (latDeltas.length() != lngDeltas.length() || latDeltas.length() < 2) return emptyList()

        val out = ArrayList<RoutePoint>(latDeltas.length())
        var la = 0L
        var ln = 0L
        for (i in 0 until latDeltas.length()) {
            la += latDeltas.optLong(i, 0L)
            ln += lngDeltas.optLong(i, 0L)
            out += RoutePoint(la / 1e7, ln / 1e7)
        }
        return out
    }

    private fun coordAt(arr: JSONArray?): RoutePoint? {
        if (arr == null) return null
        val lat = arr.optDouble(2, Double.NaN)
        val lng = arr.optDouble(3, Double.NaN)
        return if (lat.isFinite() && lng.isFinite()) RoutePoint(lat, lng) else null
    }

    private fun JSONArray.atArr(vararg path: Int): JSONArray? {
        var cur: JSONArray? = this
        for (idx in path) {
            cur = cur?.optJSONArray(idx) ?: return null
        }
        return cur
    }

    private fun JSONArray.atDouble(vararg path: Int): Double? {
        if (path.isEmpty()) return null
        var cur: JSONArray? = this
        for (i in 0 until path.lastIndex) {
            cur = cur?.optJSONArray(path[i]) ?: return null
        }
        val v = cur?.optDouble(path.last(), Double.NaN) ?: Double.NaN
        return if (v.isFinite()) v else null
    }
}
