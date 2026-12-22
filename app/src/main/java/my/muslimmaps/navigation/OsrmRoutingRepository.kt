package my.muslimmaps.navigation

import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import my.muslimmaps.traffic.GoogleRoutesV2Client

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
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
        if (GoogleRoutesV2Client.isConfigured()) {
            val v2 = runCatching {
                GoogleRoutesV2Client.computeTrafficAwareRoutes(
                    origin = start,
                    destination = end,
                    destinationName = destinationName,
                    computeAlternatives = false,
                ).firstOrNull()
            }.getOrNull()
            if (v2 != null) {
                val analyzed = analyzeMalaysiaPracticality(v2)
                return RouteTrafficSignalRepository.enrichRoutes(listOf(analyzed)).firstOrNull() ?: analyzed
            }
        }
        return requestOsrmRoutes(listOf(start, end), destinationName, alternativesCount = 0).first()
    }

    fun routeThroughWaypoints(
        waypoints: List<RoutePoint>,
        destinationName: String,
    ): RoutePlan? {
        if (waypoints.size < 2) return null
        if (GoogleRoutesV2Client.isConfigured()) {
            val intermediates = if (waypoints.size > 2) waypoints.subList(1, waypoints.lastIndex) else emptyList()
            val v2 = runCatching {
                GoogleRoutesV2Client.computeTrafficAwareRoutes(
                    origin = waypoints.first(),
                    destination = waypoints.last(),
                    destinationName = destinationName,
                    intermediates = intermediates,
                    computeAlternatives = false,
                ).firstOrNull()
            }.getOrNull()
            if (v2 != null) {
                val analyzed = analyzeMalaysiaPracticality(v2)
                return RouteTrafficSignalRepository.enrichRoutes(listOf(analyzed)).firstOrNull() ?: analyzed
            }
        }
        val raw = runCatching {
            requestOsrmRoutes(waypoints, destinationName, alternativesCount = 0).firstOrNull()
        }.getOrNull() ?: runCatching {
            requestValhallaRoutes(waypoints, destinationName, avoidTolls = false, alternates = 0).firstOrNull()
        }.getOrNull() ?: return null
        val analyzed = analyzeMalaysiaPracticality(raw)
        return if (GuidanceState.snapshot.liveTrafficOverlayOn) {
            GoogleLiveTrafficRepository.enrichRoutesWithLiveTraffic(waypoints.first(), waypoints.last(), listOf(analyzed))
                .firstOrNull() ?: analyzed
        } else analyzed
    }

    fun routes(
        start: RoutePoint,
        end: RoutePoint,
        destinationName: String,
        profile: MalaysiaRouteProfile = GuidanceState.snapshot.routeProfile,
    ): List<RoutePlan> {
        val useGoogleV2 = GoogleRoutesV2Client.isConfigured()
        val executor = Executors.newFixedThreadPool(if (useGoogleV2) 6 else 4)
        val googleStdFuture: Future<List<RoutePlan>>? = if (useGoogleV2) {
            executor.submit(Callable {
                runCatching {
                    GoogleRoutesV2Client.computeTrafficAwareRoutes(
                        origin = start,
                        destination = end,
                        destinationName = destinationName,
                        computeAlternatives = true,
                        avoidTolls = false,
                    )
                }.getOrDefault(emptyList())
            })
        } else null
        val googleNoTollFuture: Future<List<RoutePlan>>? = if (useGoogleV2) {
            executor.submit(Callable {
                val straightKm = GeoMath.distanceMeters(start, end) / 1000.0
                if (straightKm >= 4.0 || profile == MalaysiaRouteProfile.SHORTEST_NO_TOLL) {
                    runCatching {
                        GoogleRoutesV2Client.computeTrafficAwareRoutes(
                            origin = start,
                            destination = end,
                            destinationName = destinationName,
                            computeAlternatives = false,
                            avoidTolls = true,
                        )
                    }.getOrDefault(emptyList())
                } else emptyList()
            })
        } else null
        val osrmFuture = executor.submit(Callable {
            runCatching { requestOsrmRoutes(listOf(start, end), destinationName, alternativesCount = 3) }
                .getOrDefault(emptyList())
        })
        val valhallaStdFuture = executor.submit(Callable {
            runCatching { requestValhallaRoutes(listOf(start, end), destinationName, avoidTolls = false, alternates = 2, shortestCosting = false) }
                .getOrDefault(emptyList())
        })
        val valhallaShortestFuture = executor.submit(Callable {
            runCatching { requestValhallaRoutes(listOf(start, end), destinationName, avoidTolls = false, alternates = 0, shortestCosting = true) }
                .getOrDefault(emptyList())
        })
        val valhallaNoTollFuture = executor.submit(Callable {
            val straightKm = GeoMath.distanceMeters(start, end) / 1000.0
            if (straightKm >= 4.0 || profile == MalaysiaRouteProfile.SHORTEST_NO_TOLL) {
                runCatching { requestValhallaRoutes(listOf(start, end), destinationName, avoidTolls = true, alternates = 1, shortestCosting = false) }
                    .getOrDefault(emptyList())
            } else emptyList()
        })

        val googleStd = googleStdFuture?.let { runCatching { it.get(10, TimeUnit.SECONDS) }.getOrDefault(emptyList()) }.orEmpty()
        val googleNoToll = googleNoTollFuture?.let { runCatching { it.get(10, TimeUnit.SECONDS) }.getOrDefault(emptyList()) }.orEmpty()
        val osrmList = runCatching { osrmFuture.get(14, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        val valhallaStd = runCatching { valhallaStdFuture.get(12, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        val valhallaShort = runCatching { valhallaShortestFuture.get(10, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        val valhallaNoToll = runCatching { valhallaNoTollFuture.get(12, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        executor.shutdownNow()

        val merged = mutableListOf<RoutePlan>()
        // Utamakan laluan peka-trafik Google Routes v2 (sudah lengkap dengan trafficSpans & durationInTrafficSeconds!)
        val allCandidates = (googleStd + osrmList + valhallaStd + valhallaShort).map { analyzeMalaysiaPracticality(it) }

        for (candidate in allCandidates) {
            if (merged.none { isSimilarRoute(it, candidate) }) {
                merged += candidate
            }
            if (merged.size >= 5) break
        }

        for (noTollRaw in (googleNoToll + valhallaNoToll)) {
            val taggedNoToll = analyzeMalaysiaPracticality(noTollRaw).copy(routeBadge = "Elak Tol", hasToll = false)
            val dupIdx = merged.indexOfFirst { isSimilarRoute(it, taggedNoToll) }
            if (dupIdx == -1) {
                merged += taggedNoToll
            } else {
                merged[dupIdx] = merged[dupIdx].copy(routeBadge = "Elak Tol", hasToll = false)
            }
        }

        if (merged.isEmpty()) {
            throw IllegalStateException("Tiada laluan pemanduan ditemui ke lokasi ini.")
        }

        if (merged.size == 1) {
            val primary = merged.first()
            tryPerpendicularAlternative(start, end, destinationName, primary)?.let { alt ->
                merged += analyzeMalaysiaPracticality(alt)
            }
        }

        // Best-effort signal lookup supplies markers for whichever route the driver selects.
        val signalEnriched = RouteTrafficSignalRepository.enrichRoutes(merged)
        val trafficEnriched = if (GuidanceState.snapshot.liveTrafficOverlayOn) {
            val needFallbackTraffic = signalEnriched.filter { it.durationInTrafficSeconds == null }
            if (needFallbackTraffic.isEmpty()) {
                signalEnriched
            } else {
                val enrichedFallback = GoogleLiveTrafficRepository.enrichRoutesWithLiveTraffic(start, end, needFallbackTraffic)
                    .associateBy { it.geometry }
                signalEnriched.map { plan ->
                    if (plan.durationInTrafficSeconds != null) plan else (enrichedFallback[plan.geometry] ?: plan)
                }
            }
        } else {
            signalEnriched
        }
        val haveSignalCoverageForAllRoutes = trafficEnriched.all { it.trafficSignalCount != null }

        val minDist = trafficEnriched.minOf { it.distanceMeters }.coerceAtLeast(1.0)
        val minTurns = trafficEnriched.minOf { it.turnCount }
        val minFuel = trafficEnriched.minOf { it.estimatedFuelLitres }

        val ranked = trafficEnriched.sortedBy { p ->
            when (profile) {
                MalaysiaRouteProfile.PRACTICAL_FAST -> {
                    p.effectiveDurationSeconds + (p.crossTrafficRightTurnCount * 28.0) + (p.turnCount * 10.0)
                }
                MalaysiaRouteProfile.ECO_FUEL -> {
                    val jamPenaltyL = ((p.trafficDelaySeconds ?: 0.0) / 600.0) * 0.18
                    (p.estimatedFuelLitres + jamPenaltyL) * 1000.0
                }
                MalaysiaRouteProfile.LOW_INTERSECTIONS -> {
                    (p.turnCount * 180.0) + (p.crossTrafficRightTurnCount * 240.0) +
                        (if (haveSignalCoverageForAllRoutes) (p.trafficSignalCount ?: 0) * 30.0 else 0.0) +
                        p.effectiveDurationSeconds * 0.35
                }
                MalaysiaRouteProfile.SHORTEST_NO_TOLL -> {
                    val tollPenaltyM = if (p.hasToll) 6_500.0 else 0.0
                    p.distanceMeters + tollPenaltyM
                }
            }
        }.take(4)

        return ranked.mapIndexed { idx, plan ->
            val roadSummary = plan.summaryRoad.ifBlank { extractDominantRoad(plan.steps) }
            val badge = when {
                idx == 0 -> when (profile) {
                    MalaysiaRouteProfile.PRACTICAL_FAST -> "Terpantas & Praktikal"
                    MalaysiaRouteProfile.ECO_FUEL -> "Paling Jimat Minyak"
                    MalaysiaRouteProfile.LOW_INTERSECTIONS -> "Kurang Simpang"
                    MalaysiaRouteProfile.SHORTEST_NO_TOLL -> if (!plan.hasToll) "Terdekat (Bebas Tol)" else "Jarak Terdekat"
                }
                !plan.hasToll && ranked.first().hasToll -> "Elak Tol"
                plan.estimatedFuelLitres <= minFuel + 0.03 -> "Jimat Minyak"
                plan.turnCount <= minTurns -> "Kurang Simpang"
                plan.distanceMeters <= minDist * 1.03 -> "Laluan Dekat"
                else -> "Alternatif"
            }
            plan.copy(routeBadge = badge, summaryRoad = roadSummary)
        }
    }

    private fun analyzeMalaysiaPracticality(plan: RoutePlan): RoutePlan {
        var turns = 0
        var crossRightTurns = 0
        for (step in plan.steps) {
            val m = step.maneuver.lowercase(Locale.US)
            val roadLow = step.road.lowercase(Locale.US)
            val isHighwayRamp = m.contains("ramp") || m.contains("merge") || roadLow.startsWith("e")
            val isActualTurn = m in listOf("left", "right", "sharp left", "sharp right", "uturn", "roundabout")
            if (isActualTurn) {
                turns++
                if (!isHighwayRamp && (m == "right" || m == "sharp right" || m == "uturn")) {
                    crossRightTurns++
                }
            }
        }
        val km = plan.distanceMeters / 1000.0
        val avgKmh = if (plan.durationSeconds > 10.0) (km / (plan.durationSeconds / 3600.0)) else 55.0
        val speedFactor = when {
            avgKmh < 30.0 -> 1.28
            avgKmh in 55.0..90.0 -> 0.94
            avgKmh > 105.0 -> 1.12
            else -> 1.0
        }
        val fuelLitres = ((km * 0.068 * speedFactor) + (turns * 0.018)).coerceAtLeast(0.05)
        val fuelStr = String.format(Locale.US, "~%.1fL minyak", fuelLitres)
        val crossNote = if (crossRightTurns == 0) "Tiada lintas arus kanan" else "$crossRightTurns belok lintas arus"
        val pNote = "$turns simpang ($crossNote) | $fuelStr"

        return plan.copy(
            turnCount = turns,
            crossTrafficRightTurnCount = crossRightTurns,
            estimatedFuelLitres = fuelLitres,
            practicalityNote = pNote,
        )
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
        val v2StopPlan = if (GoogleRoutesV2Client.isConfigured()) {
            runCatching {
                GoogleRoutesV2Client.computeTrafficAwareRoutes(
                    origin = start,
                    destination = end,
                    destinationName = destinationName,
                    intermediates = listOf(mosquePoint),
                    computeAlternatives = false,
                    pitstopMosqueName = mosqueName,
                ).firstOrNull()
            }.getOrNull()
        } else null

        val rawPlan = v2StopPlan ?: runCatching {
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
        return if (baseStopPlan.durationInTrafficSeconds != null) {
            baseStopPlan
        } else if (GuidanceState.snapshot.liveTrafficOverlayOn) {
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
        connection.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android (OpenStreetMap routing)")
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
        shortestCosting: Boolean = false,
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
        val autoOpts = JSONObject()
            .put("maneuver_penalty", 12)
            .put("country_crossing_penalty", 2000)
        if (avoidTolls) {
            autoOpts.put("use_tolls", 0.0).put("toll_booth_penalty", 2000)
        }
        if (shortestCosting) {
            autoOpts.put("shortest", true)
        }
        reqJson.put("costing_options", JSONObject().put("auto", autoOpts))

        val encoded = URLEncoder.encode(reqJson.toString(), "UTF-8")
        val url = "$VALHALLA_ENDPOINT?json=$encoded"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 8_500
        conn.readTimeout = 11_000
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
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
