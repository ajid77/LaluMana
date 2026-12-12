package my.muslimmaps.navigation

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** OSRM route service. The public demo URL is for evaluation only; production needs a managed/self-hosted endpoint. */
class OsrmRoutingRepository(
    private val baseUrl: String = "https://router.project-osrm.org",
) {
    fun route(start: RoutePoint, end: RoutePoint, destinationName: String): RoutePlan {
        return routes(start, end, destinationName).first()
    }

    fun routes(start: RoutePoint, end: RoutePoint, destinationName: String): List<RoutePlan> {
        val url = "$baseUrl/route/v1/driving/${start.longitude},${start.latitude};${end.longitude},${end.latitude}?alternatives=2&steps=true&geometries=geojson&overview=full"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 18_000
        connection.setRequestProperty("User-Agent", "LaluMana/0.3 Android (OpenStreetMap routing)")
        try {
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            if (root.optString("code") != "Ok") error(root.optString("message", "No drivable route was found."))
            val alternatives = root.getJSONArray("routes")
            if (alternatives.length() == 0) error("No drivable route was found.")
            return (0 until alternatives.length()).map { routeIndex ->
            val route = alternatives.getJSONObject(routeIndex)
            val coordinates = route.getJSONObject("geometry").getJSONArray("coordinates")
            val geometry = (0 until coordinates.length()).map { i ->
                val c = coordinates.getJSONArray(i)
                RoutePoint(c.getDouble(1), c.getDouble(0))
            }
            val steps = mutableListOf<RouteStep>()
            val legs = route.getJSONArray("legs")
            for (legIndex in 0 until legs.length()) {
                val legSteps = legs.getJSONObject(legIndex).getJSONArray("steps")
                for (stepIndex in 0 until legSteps.length()) {
                    val item = legSteps.getJSONObject(stepIndex)
                    val maneuver = item.getJSONObject("maneuver")
                    val location = maneuver.getJSONArray("location")
                    val point = RoutePoint(location.getDouble(1), location.getDouble(0))
                    val type = maneuver.optString("type", "continue")
                    val modifier = maneuver.optString("modifier", "")
                    val road = item.optString("name", "").trim()
                    val exit = maneuver.optInt("exit", 0)
                    steps += RouteStep(
                        instruction = instruction(type, modifier, road, exit),
                        road = road,
                        distanceMeters = item.optDouble("distance", 0.0),
                        durationSeconds = item.optDouble("duration", 0.0),
                        maneuver = modifier,
                        point = point,
                    )
                }
            }
            RoutePlan(
                destinationName, end, geometry, steps,
                route.optDouble("distance", 0.0), route.optDouble("duration", 0.0),
            )
            }
        } finally { connection.disconnect() }
    }

    private fun instruction(type: String, modifier: String, road: String, exit: Int): String {
        val destination = road.takeIf(String::isNotBlank)?.let { " onto $it" }.orEmpty()
        return when (type) {
            "depart" -> "Head $modifier$destination".replace("Head $destination", "Start driving$destination")
            "arrive" -> "Arrive at your destination"
            "turn" -> "Turn ${modifier.ifBlank { "ahead" }}$destination"
            "new name", "continue" -> "Continue$destination"
            "merge" -> "Merge ${modifier.ifBlank { "ahead" }}$destination"
            "on ramp" -> "Take the ramp${destination}"
            "off ramp" -> "Take the exit${destination}"
            "fork" -> "Keep ${modifier.ifBlank { "straight" }}$destination"
            "roundabout", "rotary" -> if (exit > 0) "At the roundabout, take exit $exit$destination" else "Enter the roundabout$destination"
            "end of road" -> "At the end of the road, turn ${modifier.ifBlank { "ahead" }}$destination"
            "notification" -> road.ifBlank { "Continue on the route" }
            else -> "Continue$destination"
        }.replace("  ", " ").trim()
    }
}
