package my.muslimmaps.navigation

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** OSRM route service with failover mirrors and rich Malaysian highway/maneuver parsing. */
class OsrmRoutingRepository(
    private val baseUrls: List<String> = DEFAULT_ENDPOINTS,
) {
    constructor(baseUrl: String) : this(listOf(baseUrl))

    fun route(start: RoutePoint, end: RoutePoint, destinationName: String): RoutePlan {
        return requestRoutes(start, end, destinationName, alternativesCount = 0).first()
    }

    fun routes(start: RoutePoint, end: RoutePoint, destinationName: String): List<RoutePlan> {
        return requestRoutes(start, end, destinationName, alternativesCount = 2)
    }

    private fun requestRoutes(
        start: RoutePoint,
        end: RoutePoint,
        destinationName: String,
        alternativesCount: Int,
    ): List<RoutePlan> {
        var lastError: Throwable? = null
        val altParam = if (alternativesCount > 0) "alternatives=$alternativesCount&" else ""
        for (base in baseUrls) {
            val cleanBase = base.trimEnd('/')
            val url = String.format(
                Locale.US,
                "%s/route/v1/driving/%.6f,%.6f;%.6f,%.6f?%ssteps=true&geometries=geojson&overview=full",
                cleanBase,
                start.longitude,
                start.latitude,
                end.longitude,
                end.latitude,
                altParam,
            )
            try {
                return fetchFromUrl(url, end, destinationName)
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw (lastError ?: IllegalStateException("No drivable route was found."))
    }

    private fun fetchFromUrl(url: String, end: RoutePoint, destinationName: String): List<RoutePlan> {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 10_000
        connection.readTimeout = 16_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "LaluMana/0.3.1 Android (OpenStreetMap routing)")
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
                for (legIndex in 0 until legs.length()) {
                    val legSteps = legs.getJSONObject(legIndex).getJSONArray("steps")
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

                        val maneuverToken = when (type) {
                            "arrive" -> "arrive"
                            "depart" -> "depart"
                            "roundabout", "rotary", "roundabout turn" -> "roundabout"
                            "off ramp" -> if (modifier.contains("right")) "off ramp right" else "off ramp left"
                            "on ramp" -> if (modifier.contains("right")) "slight right" else "slight left"
                            "merge" -> "merge"
                            else -> modifier.ifBlank { type.ifBlank { "straight" } }
                        }

                        steps += RouteStep(
                            instruction = instruction(type, modifier, road, exit, destinationName),
                            road = road,
                            distanceMeters = item.optDouble("distance", 0.0),
                            durationSeconds = item.optDouble("duration", 0.0),
                            maneuver = maneuverToken,
                            point = point,
                        )
                    }
                }
                RoutePlan(
                    destinationName = destinationName,
                    destination = end,
                    geometry = geometry,
                    steps = steps,
                    distanceMeters = route.optDouble("distance", 0.0),
                    durationSeconds = route.optDouble("duration", 0.0),
                )
            }
        } finally {
            connection.disconnect()
        }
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
        val DEFAULT_ENDPOINTS = listOf(
            "https://router.project-osrm.org",
            "https://routing.openstreetmap.de/routed-car",
        )
    }
}
