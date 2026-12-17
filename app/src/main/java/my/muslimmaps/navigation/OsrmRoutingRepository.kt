package my.muslimmaps.navigation

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class OsrmRoutingRepository(
    private val osrmBaseUrls: List<String> = DEFAULT_OSRM_ENDPOINTS,
) {
    fun routes(
        context: Context? = null,
        start: RoutePoint,
        end: RoutePoint,
        destinationName: String,
        profile: MalaysiaRouteProfile = GuidanceState.snapshot.routeProfile,
    ): List<RoutePlan> {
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
            if (straightKm >= 3.5 || profile == MalaysiaRouteProfile.SHORTEST_NO_TOLL) {
                runCatching { requestValhallaRoutes(listOf(start, end), destinationName, avoidTolls = true, alternates = 1) }
                    .getOrDefault(emptyList())
            } else emptyList()
        })

        val osrmList = runCatching { osrmFuture.get(12, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        val valhallaStd = runCatching { valhallaStdFuture.get(10, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        val valhallaNoToll = runCatching { valhallaNoTollFuture.get(10, TimeUnit.SECONDS) }.getOrDefault(emptyList())
        executor.shutdownNow()

        val merged = mutableListOf<RoutePlan>()
        val candidates = (osrmList + valhallaStd).map { applyProfileWeight(it, profile) }

        if (context != null) {
            val learned = HabitualRouteManager.findMatchingCorridor(context, start, end, includeUnqualified = false)
            if (learned != null && learned.viaWaypoints.isNotEmpty()) {
                val learnedWaypoints = listOf(start) + learned.viaWaypoints + listOf(end)
                val learnedPlan = runCatching {
                    requestOsrmRoutes(learnedWaypoints, destinationName, alternativesCount = 0).firstOrNull()
                }.getOrNull()
                if (learnedPlan != null) {
                    merged += learnedPlan.copy(
                        routeBadge = "Corak Pilihan Anda",
                        isHabitualRoutineRoute = true,
                        summaryRoad = learned.summaryRoad.ifBlank { learnedPlan.summaryRoad },
                    )
                }
            }
        }

        for (candidate in candidates) {
            if (merged.none { isSimilarRoute(it, candidate) }) {
                merged += candidate
            }
            if (merged.size >= 4) break
        }

        for (noTollRaw in valhallaNoToll) {
            val taggedNoToll = applyProfileWeight(noTollRaw, profile).copy(
                routeBadge = "Elak Tol",
                hasToll = false,
            )
            val dupIdx = merged.indexOfFirst { isSimilarRoute(it, taggedNoToll) }
            if (dupIdx == -1) {
                merged += taggedNoToll
            } else if (merged[dupIdx].routeBadge != "Corak Pilihan Anda") {
                merged[dupIdx] = merged[dupIdx].copy(routeBadge = "Elak Tol", hasToll = false)
            }
        }

        if (merged.isEmpty()) {
            merged += buildGeometricFallback(start, end, destinationName)
        }

        return merged.mapIndexed { idx, plan ->
            val letter = "Route ${'A' + idx}"
            val badge = when {
                plan.routeBadge == "Corak Pilihan Anda" -> "Corak Pilihan Anda ($letter)"
                plan.routeBadge == "Elak Tol" -> "Elak Tol ($letter)"
                else -> letter
            }
            plan.copy(
                id = "route_${idx}_${plan.id}",
                routeBadge = badge,
            )
        }
    }

    private fun applyProfileWeight(plan: RoutePlan, profile: MalaysiaRouteProfile): RoutePlan {
        val factor = when (profile) {
            MalaysiaRouteProfile.FASTEST_PRACTICAL -> 1.0
            MalaysiaRouteProfile.FUEL_EFFICIENT -> if (plan.hasToll) 1.04 else 0.96
            MalaysiaRouteProfile.FEWER_TURNS -> 0.98
            MalaysiaRouteProfile.SHORTEST_NO_TOLL -> if (plan.hasToll) 1.18 else 0.95
        }
        return plan.copy(effectiveDurationSeconds = (plan.durationSeconds * factor).coerceAtLeast(60.0))
    }

    private fun isSimilarRoute(a: RoutePlan, b: RoutePlan): Boolean {
        val distDiffRatio = kotlin.math.abs(a.distanceMeters - b.distanceMeters) /
            maxOf(a.distanceMeters, b.distanceMeters, 1.0)
        val durDiffRatio = kotlin.math.abs(a.durationSeconds - b.durationSeconds) /
            maxOf(a.durationSeconds, b.durationSeconds, 1.0)
        return distDiffRatio < 0.08 && durDiffRatio < 0.08
    }

    private fun requestOsrmRoutes(
        waypoints: List<RoutePoint>,
        destinationName: String,
        alternativesCount: Int,
    ): List<RoutePlan> {
        val coords = waypoints.joinToString(";") {
            String.format(Locale.US, "%.6f,%.6f", it.longitude, it.latitude)
        }
        val altParam = if (alternativesCount > 0) "&alternatives=$alternativesCount" else ""
        for (base in osrmBaseUrls) {
            val urlStr = "$base/route/v1/driving/$coords?overview=full&geometries=geojson&steps=false$altParam"
            val jsonText = httpGet(urlStr, timeoutMs = 7000) ?: continue
            val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: continue
            if (root.optString("code") != "Ok") continue
            val routesArr = root.optJSONArray("routes") ?: continue
            if (routesArr.length() == 0) continue

            return buildList {
                for (i in 0 until routesArr.length()) {
                    val rObj = routesArr.optJSONObject(i) ?: continue
                    val dist = rObj.optDouble("distance", 0.0)
                    val dur = rObj.optDouble("duration", 0.0)
                    val geom = parseGeoJsonCoordinates(rObj.optJSONObject("geometry"))
                    if (geom.size < 2 || dist <= 10.0) continue
                    val legSummary = rObj.optJSONArray("legs")
                        ?.optJSONObject(0)
                        ?.optString("summary")
                        .orEmpty()
                        .ifBlank { destinationName }
                    add(
                        RoutePlan(
                            id = "osrm_$i",
                            destinationName = destinationName,
                            origin = waypoints.first(),
                            destination = waypoints.last(),
                            geometry = geom,
                            distanceMeters = dist,
                            durationSeconds = dur,
                            effectiveDurationSeconds = dur,
                            summaryRoad = legSummary,
                            routeBadge = "Route ${'A' + i}",
                            hasToll = legSummary.contains("Expressway", ignoreCase = true) ||
                                legSummary.contains("Lebuhraya", ignoreCase = true) ||
                                legSummary.contains("E1", ignoreCase = true) ||
                                legSummary.contains("E2", ignoreCase = true),
                        )
                    )
                }
            }
        }
        return emptyList()
    }

    private fun requestValhallaRoutes(
        waypoints: List<RoutePoint>,
        destinationName: String,
        avoidTolls: Boolean,
        alternates: Int,
    ): List<RoutePlan> {
        val locs = JSONArray()
        for (pt in waypoints) {
            locs.put(JSONObject().put("lat", pt.latitude).put("lon", pt.longitude))
        }
        val costingOpts = JSONObject()
            .put("use_tolls", if (avoidTolls) 0.0 else 0.7)
            .put("use_highways", if (avoidTolls) 0.35 else 0.85)
        val body = JSONObject()
            .put("locations", locs)
            .put("costing", "auto")
            .put("costing_options", JSONObject().put("auto", costingOpts))
        if (alternates > 0) {
            body.put("alternates", alternates)
        }

        val resp = httpPostJson(VALHALLA_ENDPOINT, body.toString(), timeoutMs = 8000) ?: return emptyList()
        val root = runCatching { JSONObject(resp) }.getOrNull() ?: return emptyList()
        val trip = root.optJSONObject("trip") ?: return emptyList()
        val legs = trip.optJSONArray("legs") ?: return emptyList()

        val plans = mutableListOf<RoutePlan>()
        parseValhallaTrip(trip, legs, waypoints.first(), waypoints.last(), destinationName, "valhalla_0", avoidTolls)?.let {
            plans += it
        }
        val altArr = root.optJSONArray("alternates")
        if (altArr != null) {
            for (i in 0 until altArr.length()) {
                val altRoot = altArr.optJSONObject(i) ?: continue
                val altTrip = altRoot.optJSONObject("trip") ?: altRoot
                val altLegs = altTrip.optJSONArray("legs") ?: continue
                parseValhallaTrip(altTrip, altLegs, waypoints.first(), waypoints.last(), destinationName, "valhalla_alt_$i", avoidTolls)?.let {
                    plans += it
                }
            }
        }
        return plans
    }

    private fun parseValhallaTrip(
        trip: JSONObject,
        legs: JSONArray,
        origin: RoutePoint,
        destination: RoutePoint,
        destinationName: String,
        id: String,
        avoidTolls: Boolean,
    ): RoutePlan? {
        val summary = trip.optJSONObject("summary") ?: return null
        val distKm = summary.optDouble("length", 0.0)
        val durSec = summary.optDouble("time", 0.0)
        if (distKm <= 0.02 || durSec <= 5.0) return null

        val pts = mutableListOf<RoutePoint>()
        var roadName = ""
        for (i in 0 until legs.length()) {
            val leg = legs.optJSONObject(i) ?: continue
            val shape = leg.optString("shape", "")
            if (shape.isNotBlank()) {
                pts += decodeValhallaPolyline6(shape)
            }
            val manArr = leg.optJSONArray("maneuvers")
            if (manArr != null && roadName.isBlank()) {
                for (mIdx in 0 until manArr.length()) {
                    val sn = manArr.optJSONObject(mIdx)?.optJSONArray("street_names")?.optString(0).orEmpty()
                    if (sn.isNotBlank()) {
                        roadName = sn
                        break
                    }
                }
            }
        }
        if (pts.size < 2) {
            pts.clear()
            pts.add(origin)
            pts.add(destination)
        }
        val distM = distKm * 1000.0
        return RoutePlan(
            id = id,
            destinationName = destinationName,
            origin = origin,
            destination = destination,
            geometry = pts,
            distanceMeters = distM,
            durationSeconds = durSec,
            effectiveDurationSeconds = durSec,
            summaryRoad = roadName.ifBlank { destinationName },
            routeBadge = if (avoidTolls) "Elak Tol" else "Laluan Alternatif",
            hasToll = !avoidTolls && summary.optBoolean("has_toll", false),
        )
    }

    private fun buildGeometricFallback(start: RoutePoint, end: RoutePoint, destinationName: String): RoutePlan {
        val dist = GeoMath.distanceMeters(start, end).coerceAtLeast(100.0)
        val dur = (dist / 1000.0) * 110.0
        return RoutePlan(
            id = "fallback_direct",
            destinationName = destinationName,
            origin = start,
            destination = end,
            geometry = listOf(start, end),
            distanceMeters = dist,
            durationSeconds = dur,
            effectiveDurationSeconds = dur,
            summaryRoad = destinationName,
            routeBadge = "Route A",
            hasToll = false,
        )
    }

    private fun parseGeoJsonCoordinates(geom: JSONObject?): List<RoutePoint> {
        val coords = geom?.optJSONArray("coordinates") ?: return emptyList()
        return buildList(coords.length()) {
            for (i in 0 until coords.length()) {
                val pair = coords.optJSONArray(i) ?: continue
                if (pair.length() >= 2) {
                    val lon = pair.optDouble(0, Double.NaN)
                    val lat = pair.optDouble(1, Double.NaN)
                    if (!lat.isNaN() && !lon.isNaN()) add(RoutePoint(lat, lon))
                }
            }
        }
    }

    private fun decodeValhallaPolyline6(encoded: String): List<RoutePoint> {
        val poly = ArrayList<RoutePoint>()
        var index = 0
        var lat = 0
        var lon = 0
        while (index < encoded.length) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20 && index < encoded.length)
            val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dLat

            shift = 0
            result = 0
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20 && index < encoded.length)
            val dLon = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lon += dLon

            poly.add(RoutePoint(lat / 1e6, lon / 1e6))
        }
        return poly
    }

    private fun httpGet(urlStr: String, timeoutMs: Int): String? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaluMana-Android/3.5")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        }.getOrNull()
    }

    private fun httpPostJson(urlStr: String, jsonBody: String, timeoutMs: Int): String? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "LaluMana-Android/3.5")
            }
            conn.outputStream.bufferedWriter().use { it.write(jsonBody) }
            conn.inputStream.bufferedReader().use { it.readText() }
        }.getOrNull()
    }

    companion object {
        val DEFAULT_OSRM_ENDPOINTS = listOf(
            "https://router.project-osrm.org",
            "https://routing.openstreetmap.de/routed-car",
        )
        const val VALHALLA_ENDPOINT = "https://valhalla1.openstreetmap.de/route"
    }
}
