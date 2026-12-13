package my.muslimmaps.navigation

import my.muslimmaps.traffic.GoogleLiveTrafficRepository

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.cos

/**
 * Multi-route engine for LaluMana?:
 * Combines OSRM alternatives, Valhalla OpenStreetMap (alternates + Elak Tol),
 * geometric fallback, and Kaedah C multi-waypoint Mosque Pitstop routing ("Laluan Singgah Solat").
 */
class OsrmRoutingRepository(
    private val baseUrls: List<String> = DEFAULT_ENDPOINTS,
) {
    constructor(baseUrl: String) : this(listOf(baseUrl))

    fun route(start: RoutePoint, end: RoutePoint, destinationName: String): RoutePlan {
        return requestOsrmRoutes(listOf(start, end), destinationName, alternativesCount = 0).first()
    }

    fun routes(start: RoutePoint, end: RoutePoint, destinationName: String): List<RoutePlan> {
        val executor = Executors.newFixedThreadPool(3)
        val osrmFuture = executor.submit(Callable {
            runCatching { requestOsrmRoutes(listOf(start, end), destinationName, alternativesCount = 3) }
                .getOrDefault(emptyList())
        })
        val valhallaStdFuture = executor.submit(Callable {
            runCatching { requestValhallaRoutes(listOf(start, end), destinationName, avoidTolls = false, alternates = 2) }
                .getOrDefault(emptyList())
        })
        val valhallaNoTollFuture = executor.submit(Callable {
            val straightKm = GeoMath.distanceMeters(start, end) / 1000.0
            if (straightKm >= 6.0) {
                runCatching { requestValhallaRoutes(listOf(start, end), destinationName, avoidTolls = true, alternates = 0) }
                    .getOrDefault(emptyList())
            } else emptyList()
        })

        val osrmList = runCatching { osrmFuture.get(14, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        val valhallaStd = runCatching { valhallaStdFuture.get(12, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        val valhallaNoToll = runCatching { valhallaNoTollFuture.get(12, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        executor.shutdownNow()

        val merged = mutableListOf<RoutePlan>()

        val allPrimary = (osrmList + valhallaStd).sortedBy { it.durationSeconds }
        for (candidate in allPrimary) {
            if (merged.none { isSimilarRoute(it, candidate) }) {
                merged += candidate
            }
            if (merged.size >= 3) break
        }

        for (noToll in valhallaNoToll) {
            val taggedNoToll = noToll.copy(routeBadge = "Elak Tol", hasToll = false)
            val dupIdx = merged.indexOfFirst { isSimilarRoute(it, taggedNoToll) }
            if (dupIdx == -1) {
                merged += taggedNoToll
            } else if (dupIdx > 0) {
                merged[dupIdx] = merged[dupIdx].copy(routeBadge = "Elak Tol", hasToll = false)
            }
        }

        if (merged.isEmpty()) {
            throw IllegalStateException("Tiada laluan pemanduan ditemui ke lokasi ini.")
        }

        if (merged.size == 1) {
            val primary = merged.first()
            tryPerpendicularAlternative(start, end, destinationName, primary)?.let { alt ->
                merged += alt
            }
        }

        val sorted = merged.sortedBy { it.durationSeconds }.take(3).mapIndexed { idx, plan ->
            val roadSummary = plan.summaryRoad.ifBlank { extractDominantRoad(plan.steps) }
            val badge = when {
                idx == 0 -> "Terpantas"
                plan.routeBadge == "Elak Tol" -> "Elak Tol"
                !plan.hasToll && merged.first().hasToll -> "Elak Tol"
                else -> "Alternatif"
            }
            plan.copy(routeBadge = badge, summaryRoad = roadSummary)
        }
        return if (GuidanceState.snapshot.liveTrafficOverlayOn) {
            GoogleLiveTrafficRepository.enrichRoutesWithLiveTraffic(start, end, sorted)
        } else {
            sorted
        }
    }

    fun routeViaPrayerStop(
        start: RoutePoint,
        mosquePoint: RoutePoint,
        mosqueName: String,
        end: RoutePoint,
        destinationName: String,
        badgeLabel: String,
        prayerDetailNote: String,
    ): RoutePlan? {
        val waypoints = listOf(start, mosquePoint, end)
        val rawPlan = runCatching {
            requestOsrmRoutes(waypoints, destinationName, alternativesCount = 0, pitstopName = mosqueName).firstOrNull()
        }.getOrNull() ?: runCatching {
            requestValhallaRoutes(waypoints, destinationName, avoidTolls = false, alternates = 0, pitstopName = mosqueName).firstOrNull()
        }.getOrNull() ?: return null

        val roadSummary = "Via $mosqueName"
        val baseStopPlan = rawPlan.copy(
            routeBadge = badgeLabel,
            summaryRoad = roadSummary,
            isPrayerStopRoute = true,
            prayerStopMosqueName = mosqueName,
            prayerStopPoint = mosquePoint,
            prayerStopDetail = prayerDetailNote,
        )
        return if (GuidanceState.snapshot.liveTrafficOverlayOn) {
            GoogleLiveTrafficRepository.enrichRoutesWithLiveTraffic(start, end, listOf(baseStopPlan)).firstOrNull() ?: baseStopPlan
        } else {
            baseStopPlan
        }
    }

    private fun tryPerpendicularAlternative(
        start: RoutePoint,
        end: RoutePoint,
        destinationName: String,
        primary: RoutePlan,
    ): RoutePlan? {
        val straightMeters = GeoMath.distanceMeters(start, end)
        if (straightMeters < 1_800.0 || straightMeters > 350_000.0) return null

        val midLat = (start.latitude + end.latitude) / 2.0
        val midLon = (start.longitude + end.longitude) / 2.0
        val cosLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.2)
        val dLat = end.latitude - start.latitude
        val dLonScaled = (end.longitude - start.longitude) * cosLat
        val norm = kotlin.math.hypot(dLat, dLonScaled).takeIf { it > 1e-6 } ?: return null

        val offsetDeg = (straightMeters / 111_000.0 * 0.16).coerceIn(0.007, 0.12)
        val perpLat = -dLonScaled / norm * offsetDeg
        val perpLon = (dLat / norm * offsetDeg) / cosLat

        for (sign in listOf(1.0, -1.0)) {
            val via = RoutePoint(midLat + perpLat * sign, midLon + perpLon * sign)
            val candidate = runCatching {
                requestOsrmRoutes(listOf(start, via, end), destinationName, alternativesCount = 0).firstOrNull()
            }.getOrNull() ?: continue

            val hasUturnLoop = candidate.steps.any { it.maneuver.contains("uturn", ignoreCase = true) }
            val reasonableTime = candidate.durationSeconds <= primary.durationSeconds * 1.50 + 300.0
            if (!hasUturnLoop && reasonableTime && !isSimilarRoute(primary, candidate)) {
                return candidate.copy(
                    routeBadge = "Alternatif",
                    summaryRoad = extractDominantRoad(candidate.steps),
                )
            }
        }
        return null
    }

    private fun isSimilarRoute(a: RoutePlan, b: RoutePlan): Boolean {
        if (a.geometry.isEmpty() || b.geometry.isEmpty()) return false
        val distDiffRatio = kotlin.math.abs(a.distanceMeters - b.distanceMeters) / a.distanceMeters.coerceAtLeast(1.0)
        val durDiffRatio = kotlin.math.abs(a.durationSeconds - b.durationSeconds) / a.durationSeconds.coerceAtLeast(1.0)
        if (distDiffRatio < 0.025 && durDiffRatio < 0.025) return true

        val sampleStep = (b.geometry.size / 18).coerceAtLeast(1)
        var sampled = 0
        var closeMatches = 0
        val aStep = (a.geometry.size / 60).coerceAtLeast(1)
        for (i in b.geometry.indices step sampleStep) {
            sampled++
            val ptB = b.geometry[i]
            var near = false
            for (j in a.geometry.indices step aStep) {
                if (GeoMath.distanceMeters(ptB, a.geometry[j]) < 240.0) {
                    near = true
                    break
                }
            }
            if (near) closeMatches++
        }
        val overlap = if (sampled > 0) closeMatches.toDouble() / sampled.toDouble() else 0.0
        return overlap >= 0.84
    }

    private fun requestOsrmRoutes(
        points: List<RoutePoint>,
        destinationName: String,
        alternativesCount: Int,
        pitstopName: String? = null,
    ): List<RoutePlan> {
        var lastError: Throwable? = null
        val coordsPath = points.joinToString(";") { pt ->
            String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
        }
        val altParam = if (alternativesCount > 0 && points.size == 2) "alternatives=$alternativesCount&" else ""
        for (base in baseUrls) {
            val cleanBase = base.trimEnd('/')
            val url = "$cleanBase/route/v1/driving/$coordsPath?${altParam}steps=true&geometries=geojson&overview=full"
            try {
                return fetchOsrmUrl(url, points.last(), destinationName, pitstopName)
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw (lastError ?: IllegalStateException("No drivable route was found."))
    }

    private fun fetchOsrmUrl(
        url: String,
        end: RoutePoint,
        destinationName: String,
        pitstopName: String?,
    ): List<RoutePlan> {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 9_000
        connection.readTimeout = 14_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "LaluMana/0.4.0 Android (OpenStreetMap routing)")
        try {
            val status = connection.responseCode
            if (status !in 200..299) error("Routing service HTTP $status")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(body)
            if (root.optString("code") != "Ok") {
                error(root.optString("message", "No drivable route was found."))
            }
            val alternatives = root.optJSONArray("routes")
            if (alternatives == null || alternatives.length() == 0) {
                error("No drivable route was found.")
            }
            return (0 until alternatives.length()).map { routeIndex ->
                val route = alternatives.getJSONObject(routeIndex)
                val coordinates = route.getJSONObject("geometry").getJSONArray("coordinates")
                val geometry = ArrayList<RoutePoint>(coordinates.length())
                for (i in 0 until coordinates.length()) {
                    val c = coordinates.getJSONArray(i)
                    geometry.add(RoutePoint(c.getDouble(1), c.getDouble(0)))
                }

                val steps = mutableListOf<RouteStep>()
                val legs = route.getJSONArray("legs")
                var detectedToll = false

                for (legIndex in 0 until legs.length()) {
                    val legSteps = legs.getJSONObject(legIndex).getJSONArray("steps")
                    val isFinalLeg = legIndex == legs.length() - 1
                    val legTargetLabel = if (!isFinalLeg && !pitstopName.isNullOrBlank()) {
                        pitstopName
                    } else {
                        destinationName
                    }

                    for (stepIndex in 0 until legSteps.length()) {
                        val item = legSteps.getJSONObject(stepIndex)
                        val maneuver = item.optJSONObject("maneuver")
                        val location = maneuver?.optJSONArray("location")
                        val point = if (location != null && location.length() >= 2) {
                            RoutePoint(location.getDouble(1), location.getDouble(0))
                        } else {
                            geometry.lastOrNull() ?: end
                        }
                        val type = maneuver?.optString("type", "continue").orEmpty()
                        val modifier = maneuver?.optString("modifier", "").orEmpty()
                        val exit = maneuver?.optInt("exit", 0) ?: 0
                        val roadName = item.optString("name", "").trim()
                        val roadRef = item.optString("ref", "").trim()
                        val road = when {
                            roadRef.isNotEmpty() && roadName.isNotEmpty() && !roadName.contains(roadRef) -> "$roadRef / $roadName"
                            roadName.isNotEmpty() -> roadName
                            else -> roadRef
                        }
                        if (roadRef.startsWith("E", ignoreCase = true) && roadRef.drop(1).any { it.isDigit() }) {
                            detectedToll = true
                        }

                        val isMidWaypointArrive = type == "arrive" && !isFinalLeg
                        val maneuverToken = when {
                            isMidWaypointArrive -> "straight"
                            type == "arrive" -> "arrive"
                            type == "depart" -> "depart"
                            type in listOf("roundabout", "rotary", "roundabout turn") -> "roundabout"
                            type == "off ramp" -> if (modifier.contains("right")) "off ramp right" else "off ramp left"
                            type == "on ramp" -> if (modifier.contains("right")) "slight right" else "slight left"
                            type == "merge" -> "merge"
                            else -> modifier.ifBlank { type.ifBlank { "straight" } }
                        }

                        val stepInstruction = if (isMidWaypointArrive && !pitstopName.isNullOrBlank()) {
                            "Singgah solat di $pitstopName"
                        } else {
                            instruction(type, modifier, road, exit, legTargetLabel)
                        }

                        steps += RouteStep(
                            instruction = stepInstruction,
                            road = if (isMidWaypointArrive && !pitstopName.isNullOrBlank()) pitstopName else road,
                            distanceMeters = item.optDouble("distance", 0.0),
                            durationSeconds = item.optDouble("duration", 0.0),
                            maneuver = maneuverToken,
                            point = point,
                        )
                    }
                }

                val summary = extractDominantRoad(steps)
                RoutePlan(
                    destinationName = destinationName,
                    destination = end,
                    geometry = geometry,
                    steps = steps,
                    distanceMeters = route.optDouble("distance", 0.0),
                    durationSeconds = route.optDouble("duration", 0.0),
                    summaryRoad = summary,
                    hasToll = detectedToll,
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun requestValhallaRoutes(
        points: List<RoutePoint>,
        destinationName: String,
        avoidTolls: Boolean,
        alternates: Int,
        pitstopName: String? = null,
    ): List<RoutePlan> {
        val locationsArr = JSONArray()
        points.forEach { pt ->
            locationsArr.put(
                JSONObject()
                    .put("lat", pt.latitude)
                    .put("lon", pt.longitude)
                    .put("type", "break")
            )
        }
        val reqJson = JSONObject()
            .put("locations", locationsArr)
            .put("costing", "auto")
            .put("directions_options", JSONObject().put("units", "kilometers").put("language", "en-US"))

        if (alternates > 0 && points.size == 2) {
            reqJson.put("alternates", alternates)
        }
        if (avoidTolls) {
            reqJson.put(
                "costing_options",
                JSONObject().put(
                    "auto",
                    JSONObject()
                        .put("use_tolls", 0.0)
                        .put("toll_booth_penalty", 2000)
                )
            )
        }

        val encoded = URLEncoder.encode(reqJson.toString(), "UTF-8")
        val url = "$VALHALLA_ENDPOINT?json=$encoded"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 8_500
        conn.readTimeout = 11_000
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "LaluMana/0.4.0 Android")
        try {
            if (conn.responseCode !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(body)
            val plans = mutableListOf<RoutePlan>()
            root.optJSONObject("trip")?.let { trip ->
                parseValhallaTrip(trip, points.last(), destinationName, pitstopName, avoidTolls)?.let { plans += it }
            }
            val alts = root.optJSONArray("alternates")
            if (alts != null) {
                for (i in 0 until alts.length()) {
                    val altTrip = alts.optJSONObject(i)?.optJSONObject("trip") ?: continue
                    parseValhallaTrip(altTrip, points.last(), destinationName, pitstopName, avoidTolls)?.let { plans += it }
                }
            }
            return plans
        } finally {
            conn.disconnect()
        }
    }

    private fun parseValhallaTrip(
        trip: JSONObject,
        end: RoutePoint,
        destinationName: String,
        pitstopName: String?,
        avoidTollsRequested: Boolean,
    ): RoutePlan? {
        val legs = trip.optJSONArray("legs") ?: return null
        if (legs.length() == 0) return null

        val allGeometry = ArrayList<RoutePoint>()
        val allSteps = mutableListOf<RouteStep>()
        var totalKm = 0.0
        var totalSec = 0.0
        var hasToll = trip.optJSONObject("summary")?.optBoolean("has_toll", false) ?: false

        for (legIdx in 0 until legs.length()) {
            val leg = legs.getJSONObject(legIdx)
            val isFinalLeg = legIdx == legs.length() - 1
            val legSummary = leg.optJSONObject("summary")
            totalKm += legSummary?.optDouble("length", 0.0) ?: 0.0
            totalSec += legSummary?.optDouble("time", 0.0) ?: 0.0
            if (legSummary?.optBoolean("has_toll", false) == true) hasToll = true

            val decodedLeg = decodePolyline6(leg.optString("shape", ""))
            if (allGeometry.isNotEmpty() && decodedLeg.isNotEmpty()) {
                allGeometry.addAll(decodedLeg.drop(1))
            } else {
                allGeometry.addAll(decodedLeg)
            }

            val maneuvers = leg.optJSONArray("maneuvers") ?: continue
            for (mIdx in 0 until maneuvers.length()) {
                val m = maneuvers.getJSONObject(mIdx)
                val mType = m.optInt("type", 0)
                val beginIdx = m.optInt("begin_shape_index", 0)
                val pt = decodedLeg.getOrNull(beginIdx.coerceIn(0, (decodedLeg.size - 1).coerceAtLeast(0)))
                    ?: allGeometry.lastOrNull() ?: end

                val streetArr = m.optJSONArray("street_names") ?: m.optJSONArray("begin_street_names")
                val streets = buildList {
                    if (streetArr != null) {
                        for (s in 0 until streetArr.length().coerceAtMost(2)) {
                            streetArr.optString(s).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                        }
                    }
                }.distinct().joinToString(" / ")

                if (streets.startsWith("E") && streets.drop(1).take(2).any { it.isDigit() }) {
                    hasToll = true
                }

                val rawInst = m.optString("instruction", "").trim().trimEnd('.')
                val isMidArrive = (mType in 5..7) && !isFinalLeg
                val token = when {
                    isMidArrive -> "straight"
                    mType in 2..4 -> "depart"
                    mType in 5..7 -> "arrive"
                    mType == 10 || mType == 19 || mType == 24 -> "slight right"
                    mType == 11 -> "right"
                    mType == 12 -> "sharp right"
                    mType == 13 || mType == 14 -> "uturn"
                    mType == 15 -> "sharp left"
                    mType == 16 -> "left"
                    mType == 17 || mType == 20 || mType == 25 -> "slight left"
                    mType == 21 -> "off ramp right"
                    mType == 22 -> "off ramp left"
                    mType == 26 -> "merge"
                    mType == 27 || mType == 28 -> "roundabout"
                    else -> "straight"
                }

                val finalInst = when {
                    isMidArrive && !pitstopName.isNullOrBlank() -> "Singgah solat di $pitstopName"
                    mType in 5..7 && destinationName.isNotBlank() -> "Arrive at $destinationName"
                    rawInst.isNotEmpty() -> rawInst
                    streets.isNotEmpty() -> "Continue along $streets"
                    else -> "Continue straight"
                }

                allSteps += RouteStep(
                    instruction = finalInst,
                    road = if (isMidArrive && !pitstopName.isNullOrBlank()) pitstopName else streets,
                    distanceMeters = m.optDouble("length", 0.0) * 1000.0,
                    durationSeconds = m.optDouble("time", 0.0),
                    maneuver = token,
                    point = pt,
                )
            }
        }

        if (allGeometry.size < 2) return null
        return RoutePlan(
            destinationName = destinationName,
            destination = end,
            geometry = allGeometry,
            steps = allSteps,
            distanceMeters = totalKm * 1000.0,
            durationSeconds = totalSec,
            routeBadge = if (avoidTollsRequested) "Elak Tol" else "Alternatif",
            summaryRoad = extractDominantRoad(allSteps),
            hasToll = if (avoidTollsRequested) false else hasToll,
        )
    }

    private fun decodePolyline6(encoded: String): List<RoutePoint> {
        if (encoded.isEmpty()) return emptyList()
        val poly = ArrayList<RoutePoint>(encoded.length / 4)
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

            poly.add(RoutePoint(lat / 1_000_000.0, lng / 1_000_000.0))
        }
        return poly
    }

    private fun extractDominantRoad(steps: List<RouteStep>): String {
        val totals = LinkedHashMap<String, Double>()
        for (step in steps) {
            val clean = step.road.trim()
            if (clean.length < 2) continue
            totals[clean] = (totals[clean] ?: 0.0) + step.distanceMeters
        }
        val top = totals.entries.sortedByDescending { it.value }.take(2).map { it.key }
        return if (top.isEmpty()) "" else "Via ${top[0]}"
    }

    private fun instruction(
        type: String,
        modifier: String,
        road: String,
        exit: Int,
        destinationName: String,
    ): String {
        val onto = road.takeIf(String::isNotBlank)?.let { " onto $it" }.orEmpty()
        return when (type) {
            "depart" -> if (road.isNotBlank()) "Head along $road" else "Start driving"
            "arrive" -> if (destinationName.isNotBlank()) "Arrive at $destinationName" else "Arrive at your destination"
            "roundabout", "rotary", "roundabout turn" ->
                if (exit > 0) "At the roundabout, take exit $exit$onto" else "Enter the roundabout$onto"
            "off ramp" -> "Take exit${if (modifier.isNotBlank()) " $modifier" else ""}$onto"
            "on ramp" -> "Take the ramp$onto"
            "merge" -> "Merge$onto"
            "fork" -> "Keep ${modifier.ifBlank { "straight" }}$onto"
            "end of road" -> "At end of road, turn ${modifier.ifBlank { "ahead" }}$onto"
            "new name", "continue" -> if (road.isNotBlank()) "Continue onto $road" else "Continue straight"
            "notification" -> road.ifBlank { "Continue on the route" }
            else -> when (modifier) {
                "uturn" -> "Make a U-turn$onto"
                "sharp left" -> "Turn sharp left$onto"
                "left" -> "Turn left$onto"
                "slight left" -> "Keep slight left$onto"
                "sharp right" -> "Turn sharp right$onto"
                "right" -> "Turn right$onto"
                "slight right" -> "Keep slight right$onto"
                else -> if (road.isNotBlank()) "Continue along $road" else "Continue straight"
            }
        }.replace("  ", " ").trim()
    }

    companion object {
        private const val VALHALLA_ENDPOINT = "https://valhalla1.openstreetmap.de/route"
        val DEFAULT_ENDPOINTS = listOf(
            "https://router.project-osrm.org",
            "https://routing.openstreetmap.de/routed-car",
        )
    }
}
