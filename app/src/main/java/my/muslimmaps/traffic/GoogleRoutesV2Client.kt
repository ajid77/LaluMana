package my.muslimmaps.traffic

import android.content.Context
import my.muslimmaps.LaluManaAppHolder
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.LiveTrafficGrade
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.navigation.RouteStep
import my.muslimmaps.navigation.TrafficCongestionSpan
import my.muslimmaps.places.GoogleHybridSearchEngine
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Integrasi Rasmi Google Routes API v2 (BYOK - TRAFFIC_AWARE_OPTIMAL) untuk LaluMana? v4.4.0:
 * - Menggunakan kunci API Google Cloud yang sama disimpan dalam Tetapan (`GoogleHybridSearchEngine.readGoogleApiKey`)
 *   ATAU kunci opsyenal `GOOGLE_MAPS_API_KEY` melalui `secrets.properties` jika ditetapkan.
 * - Mengira laluan utama & alternatif berasaskan trafik masa nyata (elak jem secara langsung)
 *   dan memetakan `travelAdvisory.speedReadingIntervals` (`NORMAL`, `SLOW`, `TRAFFIC_JAM`)
 *   terus ke jalur warna trafik atas peta OpenMap (Telefon) & Android Auto.
 * - Jika kunci API kosong atau panggilan gagal (luar talian / kuota), enjin secara automatik
 *   jatuh balik (fallback) ke OSRM + Valhalla percuma tanpa mengganggu pemandu.
 */
object GoogleRoutesV2Client {
    private const val COMPUTE_ROUTES_URL = "https://routes.googleapis.com/directions/v2:computeRoutes"

    private const val FIELD_MASK =
        "routes.description," +
            "routes.distanceMeters," +
            "routes.duration," +
            "routes.staticDuration," +
            "routes.routeLabels," +
            "routes.polyline.encodedPolyline," +
            "routes.travelAdvisory.speedReadingIntervals," +
            "routes.travelAdvisory.tollInfo," +
            "routes.legs.distanceMeters," +
            "routes.legs.duration," +
            "routes.legs.staticDuration," +
            "routes.legs.polyline.encodedPolyline," +
            "routes.legs.travelAdvisory.speedReadingIntervals," +
            "routes.legs.steps.distanceMeters," +
            "routes.legs.steps.staticDuration," +
            "routes.legs.steps.startLocation," +
            "routes.legs.steps.endLocation," +
            "routes.legs.steps.navigationInstruction"

    fun readConfiguredApiKey(context: Context? = null): String {
        val ctx = context ?: runCatching { LaluManaAppHolder.appContext }.getOrNull() ?: return ""
        return GoogleHybridSearchEngine.readGoogleApiKey(ctx)
    }

    fun isConfigured(context: Context? = null): Boolean =
        readConfiguredApiKey(context).length >= 20

    /**
     * Meminta laluan peka-trafik masa nyata (`TRAFFIC_AWARE_OPTIMAL`) terus dari Google Routes API v2.
     */
    fun computeTrafficAwareRoutes(
        origin: RoutePoint,
        destination: RoutePoint,
        destinationName: String,
        intermediates: List<RoutePoint> = emptyList(),
        computeAlternatives: Boolean = true,
        avoidTolls: Boolean = false,
        pitstopMosqueName: String? = null,
        apiKeyOverride: String? = null,
    ): List<RoutePlan> {
        val apiKey = (apiKeyOverride ?: readConfiguredApiKey()).trim()
        if (apiKey.length < 20) return emptyList()

        val payload = JSONObject().apply {
            put("origin", buildWaypointJson(origin))
            put("destination", buildWaypointJson(destination))
            if (intermediates.isNotEmpty()) {
                val arr = JSONArray()
                intermediates.forEach { wp -> arr.put(buildWaypointJson(wp)) }
                put("intermediates", arr)
            }
            put("travelMode", "DRIVE")
            put("routingPreference", "TRAFFIC_AWARE_OPTIMAL")
            put("computeAlternativeRoutes", computeAlternatives && intermediates.isEmpty())
            put("polylineQuality", "HIGH_QUALITY")
            put("polylineEncoding", "ENCODED_POLYLINE")
            put("languageCode", "en-US")
            put("units", "METRIC")
            put(
                "routeModifiers",
                JSONObject()
                    .put("avoidTolls", avoidTolls)
                    .put("avoidHighways", false)
                    .put("avoidFerries", false),
            )
            put(
                "extraComputations",
                JSONArray().put("TRAFFIC_ON_POLYLINE"),
            )
        }

        val rawResponse = postComputeRoutes(apiKey, payload.toString()) ?: return emptyList()
        return parseRoutesResponse(
            rawJson = rawResponse,
            destination = destination,
            destinationName = destinationName,
            avoidTollsRequested = avoidTolls,
            pitstopMosqueName = pitstopMosqueName,
        )
    }

    /**
     * Ujian pantas kesahihan kunci Google Routes API v2 dari menu Tetapan.
     */
    fun testApiKeyConnection(apiKey: String, sampleOrigin: RoutePoint?): Result<String> = runCatching {
        val cleanKey = apiKey.trim()
        require(cleanKey.length >= 20) { "Sila masukkan API Key yang sah (bermula AIzaSy...)." }
        val start = sampleOrigin ?: RoutePoint(2.9264, 101.6964) // Putrajaya
        val end = RoutePoint(start.latitude + 0.035, start.longitude + 0.025)
        val plans = computeTrafficAwareRoutes(
            origin = start,
            destination = end,
            destinationName = "Ujian Trafik LaluMana?",
            computeAlternatives = false,
            apiKeyOverride = cleanKey,
        )
        if (plans.isEmpty()) {
            error("Tiada laluan dipulangkan. Pastikan 'Routes API' telah di-Enable & tiada sekatan pakej/IP yang menghalang.")
        }
        val first = plans.first()
        val liveMins = (first.effectiveDurationSeconds / 60.0).toInt().coerceAtLeast(1)
        val spanCnt = first.trafficSpans.size
        "Berjaya! Google Routes API v2 aktif (ETA ujian: $liveMins min, $spanCnt segmen kelajuan trafik masa nyata diterima)."
    }

    private fun buildWaypointJson(pt: RoutePoint): JSONObject =
        JSONObject().put(
            "location",
            JSONObject().put(
                "latLng",
                JSONObject()
                    .put("latitude", pt.latitude)
                    .put("longitude", pt.longitude),
            ),
        )

    private fun postComputeRoutes(apiKey: String, jsonBody: String): String? {
        val conn = (URL(COMPUTE_ROUTES_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 7_000
            readTimeout = 9_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Goog-Api-Key", apiKey)
            setRequestProperty("X-Goog-FieldMask", FIELD_MASK)
            setRequestProperty("User-Agent", "LaluMana/4.4.0 Android (GoogleRoutesV2)")
        }
        return try {
            conn.outputStream.use { os ->
                os.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
            if (conn.responseCode !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
                val msg = runCatching {
                    JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                if (msg.isNotBlank()) {
                    throw IllegalStateException("Google Routes HTTP ${conn.responseCode}: $msg")
                }
                return null
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseRoutesResponse(
        rawJson: String,
        destination: RoutePoint,
        destinationName: String,
        avoidTollsRequested: Boolean,
        pitstopMosqueName: String?,
    ): List<RoutePlan> {
        val root = JSONObject(rawJson)
        val routesArr = root.optJSONArray("routes") ?: return emptyList()
        val out = ArrayList<RoutePlan>(routesArr.length())

        for (i in 0 until routesArr.length()) {
            val routeObj = routesArr.optJSONObject(i) ?: continue
            val encodedPoly = routeObj.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty()
            val geometry = decodePolyline5(encodedPoly)
            if (geometry.size < 2) continue

            val distMeters = routeObj.optDouble("distanceMeters", 0.0).takeIf { it > 0.0 }
                ?: computeTotalPolylineMeters(geometry)
            val liveDurSec = parseProtoDurationSeconds(routeObj.optString("duration"))
            val staticDurSec = parseProtoDurationSeconds(routeObj.optString("staticDuration"))
                ?: liveDurSec
                ?: (distMeters / 16.5)
            val effectiveLiveSec = liveDurSec ?: staticDurSec
            val delaySec = (effectiveLiveSec - staticDurSec).coerceAtLeast(0.0)
            val grade = LiveTrafficGrade.evaluate(staticDurSec, effectiveLiveSec)

            val description = routeObj.optString("description").trim()
            val summaryRoad = if (description.isNotBlank()) "Via $description" else ""

            val steps = parseLegsSteps(
                legsArr = routeObj.optJSONArray("legs"),
                geometry = geometry,
                destinationName = destinationName,
                pitstopMosqueName = pitstopMosqueName,
            )

            val hasToll = if (avoidTollsRequested) {
                false
            } else {
                val tollInfoPresent = routeObj.optJSONObject("travelAdvisory")?.optJSONObject("tollInfo") != null
                val roadSuggestsHighway = Regex("""\bE\d+\b""").containsMatchIn(description) ||
                    steps.any { s ->
                        s.road.startsWith("E") && s.road.drop(1).takeWhile(Char::isDigit).isNotEmpty() ||
                            s.road.contains("Lebuhraya", ignoreCase = true) ||
                            s.road.contains("Tol", ignoreCase = true)
                    }
                tollInfoPresent || roadSuggestsHighway
            }

            val spans = extractTrafficSpans(routeObj, geometry)

            out += RoutePlan(
                destinationName = destinationName,
                destination = destination,
                geometry = geometry,
                steps = steps,
                distanceMeters = distMeters,
                durationSeconds = staticDurSec,
                durationInTrafficSeconds = effectiveLiveSec,
                trafficDelaySeconds = delaySec,
                trafficGrade = grade,
                trafficSpans = spans,
                routeBadge = if (i == 0) "Terpantas (Trafik Live)" else "Alternatif Trafik",
                summaryRoad = summaryRoad,
                hasToll = hasToll,
            )
        }
        return out
    }

    private fun extractTrafficSpans(
        routeObj: JSONObject,
        geometry: List<RoutePoint>,
    ): List<TrafficCongestionSpan> {
        if (geometry.size < 2) return emptyList()

        // Semak route-level travelAdvisory dahulu; jika kosong, cantumkan daripada legs[]
        val topIntervals = routeObj.optJSONObject("travelAdvisory")?.optJSONArray("speedReadingIntervals")
        if (topIntervals != null && topIntervals.length() > 0) {
            return mapIntervalsToFractionSpans(topIntervals, geometry)
        }

        val legs = routeObj.optJSONArray("legs") ?: return emptyList()
        val combinedSpans = ArrayList<TrafficCongestionSpan>()
        val totalRouteMeters = computeTotalPolylineMeters(geometry).coerceAtLeast(1.0)
        var legOffsetMeters = 0.0

        for (l in 0 until legs.length()) {
            val leg = legs.optJSONObject(l) ?: continue
            val legPolyEnc = leg.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty()
            val legGeom = decodePolyline5(legPolyEnc)
            val legMeters = leg.optDouble("distanceMeters", 0.0).takeIf { it > 0.0 }
                ?: computeTotalPolylineMeters(legGeom).coerceAtLeast(1.0)
            val legIntervals = leg.optJSONObject("travelAdvisory")?.optJSONArray("speedReadingIntervals")
            if (legIntervals != null && legGeom.size >= 2) {
                val localSpans = mapIntervalsToFractionSpans(legIntervals, legGeom)
                val legStartFrac = (legOffsetMeters / totalRouteMeters).toFloat().coerceIn(0f, 1f)
                val legShareFrac = (legMeters / totalRouteMeters).toFloat().coerceIn(0f, 1f)
                for (sp in localSpans) {
                    val gs = (legStartFrac + sp.startFraction * legShareFrac).coerceIn(0f, 1f)
                    val ge = (legStartFrac + sp.endFraction * legShareFrac).coerceIn(0f, 1f)
                    if (ge - gs >= 0.002f) {
                        combinedSpans += TrafficCongestionSpan(gs, ge, sp.level)
                    }
                }
            }
            legOffsetMeters += legMeters
        }
        return combinedSpans
    }

    private fun mapIntervalsToFractionSpans(
        intervalsArr: JSONArray,
        geometry: List<RoutePoint>,
    ): List<TrafficCongestionSpan> {
        val cumMeters = DoubleArray(geometry.size)
        for (i in 1 until geometry.size) {
            cumMeters[i] = cumMeters[i - 1] + GeoMath.distanceMeters(geometry[i - 1], geometry[i])
        }
        val totalMeters = cumMeters.last().takeIf { it > 1.0 } ?: return emptyList()
        val lastIdx = geometry.lastIndex

        val out = ArrayList<TrafficCongestionSpan>(intervalsArr.length())
        for (i in 0 until intervalsArr.length()) {
            val item = intervalsArr.optJSONObject(i) ?: continue
            val speedCat = item.optString("speed", "NORMAL").uppercase(Locale.US)
            val level = when (speedCat) {
                "TRAFFIC_JAM" -> 3 // Merah terang (jem teruk)
                "SLOW" -> 2        // Oren / Kuning (trafik perlahan / sesak sederhana)
                "NORMAL" -> 1      // Lancar
                else -> 0
            }
            if (level < 1) continue
            val startIdx = item.optInt("startPolylinePointIndex", 0).coerceIn(0, lastIdx)
            val endIdx = item.optInt("endPolylinePointIndex", startIdx).coerceIn(startIdx, lastIdx)
            if (endIdx <= startIdx) continue

            val sFrac = (cumMeters[startIdx] / totalMeters).toFloat().coerceIn(0f, 1f)
            val eFrac = (cumMeters[endIdx] / totalMeters).toFloat().coerceIn(0f, 1f)
            if (eFrac - sFrac >= 0.0015f) {
                out += TrafficCongestionSpan(sFrac, eFrac, level)
            }
        }
        return mergeAdjacentSameLevelSpans(out)
    }

    private fun mergeAdjacentSameLevelSpans(raw: List<TrafficCongestionSpan>): List<TrafficCongestionSpan> {
        if (raw.size <= 1) return raw
        val sorted = raw.sortedBy { it.startFraction }
        val merged = ArrayList<TrafficCongestionSpan>(sorted.size)
        var cur = sorted.first()
        for (i in 1 until sorted.size) {
            val nxt = sorted[i]
            if (nxt.level == cur.level && (nxt.startFraction - cur.endFraction) <= 0.004f) {
                cur = cur.copy(endFraction = maxOf(cur.endFraction, nxt.endFraction))
            } else {
                merged += cur
                cur = nxt
            }
        }
        merged += cur
        return merged
    }

    private fun parseLegsSteps(
        legsArr: JSONArray?,
        geometry: List<RoutePoint>,
        destinationName: String,
        pitstopMosqueName: String?,
    ): List<RouteStep> {
        if (legsArr == null || legsArr.length() == 0) {
            return listOf(
                RouteStep("Start driving", "", 0.0, 0.0, "depart", geometry.first()),
                RouteStep("Arrive at $destinationName", "", 0.0, 0.0, "arrive", geometry.last()),
            )
        }
        val steps = ArrayList<RouteStep>()
        for (legIdx in 0 until legsArr.length()) {
            val leg = legsArr.optJSONObject(legIdx) ?: continue
            val stepsArr = leg.optJSONArray("steps") ?: continue
            for (sIdx in 0 until stepsArr.length()) {
                val sObj = stepsArr.optJSONObject(sIdx) ?: continue
                val distM = sObj.optDouble("distanceMeters", 0.0)
                val durS = parseProtoDurationSeconds(sObj.optString("staticDuration")) ?: (distM / 14.0)
                val startPt = parseLatLngWrapper(sObj.optJSONObject("startLocation"))
                    ?: geometry.first()
                val navInst = sObj.optJSONObject("navigationInstruction")
                val rawInstr = navInst?.optString("instructions")
                    ?.replace('\n', ' ')
                    ?.replace('\r', ' ')
                    ?.replace(Regex("""\s+"""), " ")
                    ?.trim()
                    .orEmpty()
                val googleManeuver = navInst?.optString("maneuver").orEmpty()
                val mappedManeuver = mapGoogleManeuverToLaluMana(
                    googleManeuver = googleManeuver,
                    isVeryFirstStep = (legIdx == 0 && sIdx == 0),
                )
                val extractedRoad = extractRoadNameFromInstruction(rawInstr)
                val finalInstr = rawInstr.ifBlank {
                    if (legIdx == 0 && sIdx == 0) "Start driving" else "Continue on route"
                }

                steps += RouteStep(
                    instruction = finalInstr,
                    road = extractedRoad,
                    distanceMeters = distM,
                    durationSeconds = durS,
                    maneuver = mappedManeuver,
                    point = startPt,
                )
            }
            // Jika laluan mempunyai hentian solat (leg pertama tamat sebelum leg kedua bermula)
            if (legIdx < legsArr.length() - 1 && !pitstopMosqueName.isNullOrBlank()) {
                val endLegPt = stepsArr.optJSONObject(stepsArr.length() - 1)
                    ?.optJSONObject("endLocation")
                    ?.let(::parseLatLngWrapper)
                if (endLegPt != null) {
                    steps += RouteStep(
                        instruction = "Stop for prayer at $pitstopMosqueName, then continue",
                        road = pitstopMosqueName,
                        distanceMeters = 0.0,
                        durationSeconds = 0.0,
                        maneuver = "continue",
                        point = endLegPt,
                    )
                }
            }
        }

        val endPt = geometry.last()
        if (steps.none { it.maneuver == "arrive" }) {
            steps += RouteStep(
                instruction = "Arrive at $destinationName",
                road = "",
                distanceMeters = 0.0,
                durationSeconds = 0.0,
                maneuver = "arrive",
                point = endPt,
            )
        }
        return steps
    }

    private fun mapGoogleManeuverToLaluMana(
        googleManeuver: String,
        isVeryFirstStep: Boolean,
    ): String {
        if (isVeryFirstStep && (googleManeuver.isBlank() || googleManeuver == "DEPART")) {
            return "depart"
        }
        return when (googleManeuver.uppercase(Locale.US)) {
            "DEPART" -> "depart"
            "TURN_SLIGHT_LEFT", "FORK_LEFT" -> "slight left"
            "TURN_LEFT", "RAMP_LEFT" -> "left"
            "TURN_SHARP_LEFT" -> "sharp left"
            "TURN_SLIGHT_RIGHT", "FORK_RIGHT" -> "slight right"
            "TURN_RIGHT", "RAMP_RIGHT" -> "right"
            "TURN_SHARP_RIGHT" -> "sharp right"
            "UTURN_LEFT", "UTURN_RIGHT" -> "uturn"
            "ROUNDABOUT_LEFT", "ROUNDABOUT_RIGHT" -> "roundabout"
            "MERGE" -> "merge"
            "FERRY", "FERRY_TRAIN" -> "straight"
            "NAME_CHANGE", "STRAIGHT" -> "straight"
            else -> "straight"
        }
    }

    private fun extractRoadNameFromInstruction(instr: String): String {
        if (instr.isBlank()) return ""
        val patterns = listOf(
            Regex("""(?:onto|along|on|toward|towards|via)\s+([^,.]+)""", RegexOption.IGNORE_CASE),
            Regex("""Take\s+(?:exit\s+\S+\s+for\s+)?([^,.]+)""", RegexOption.IGNORE_CASE),
        )
        for (pat in patterns) {
            val m = pat.find(instr)
            val cand = m?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (cand.length in 2..48 && !cand.equals("the ramp", ignoreCase = true) && !cand.equals("the roundabout", ignoreCase = true)) {
                return cand
            }
        }
        return ""
    }

    private fun parseLatLngWrapper(wrapper: JSONObject?): RoutePoint? {
        val ll = wrapper?.optJSONObject("latLng") ?: wrapper ?: return null
        val lat = ll.optDouble("latitude", Double.NaN)
        val lng = ll.optDouble("longitude", Double.NaN)
        return if (lat.isFinite() && lng.isFinite()) RoutePoint(lat, lng) else null
    }

    private fun parseProtoDurationSeconds(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim().removeSuffix("s").removeSuffix("S")
        return clean.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    }

    private fun computeTotalPolylineMeters(pts: List<RoutePoint>): Double {
        var total = 0.0
        for (i in 1 until pts.size) total += GeoMath.distanceMeters(pts[i - 1], pts[i])
        return total
    }

    /**
     * Google Routes API v2 encodedPolyline menggunakan ketepatan standard Google 1e-5 (Polyline5).
     */
    private fun decodePolyline5(encoded: String): List<RoutePoint> {
        if (encoded.isBlank()) return emptyList()
        val poly = ArrayList<RoutePoint>()
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0

        while (index < len) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                if (index >= len) return poly
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dlat

            shift = 0
            result = 0
            do {
                if (index >= len) return poly
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lng += dlng

            poly.add(RoutePoint(lat / 100_000.0, lng / 100_000.0))
        }
        return poly
    }
}
