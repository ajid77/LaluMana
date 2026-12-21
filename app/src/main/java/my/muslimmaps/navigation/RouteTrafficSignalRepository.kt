package my.muslimmaps.navigation

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Best-effort lookup of mapped OSM traffic signals near route geometry. */
object RouteTrafficSignalRepository {
    private const val MAX_SAMPLES_PER_ROUTE = 48
    private const val QUERY_RADIUS_METERS = 420
    private const val MATCH_RADIUS_METERS = 85.0

    fun enrichRoutes(routes: List<RoutePlan>): List<RoutePlan> {
        val samples = routes.flatMap { route ->
            if (route.geometry.size < 2) emptyList()
            else sample(route.geometry)
        }
        if (samples.isEmpty()) return routes
        val clauses = samples.joinToString("\n") { s ->
            String.format(Locale.US,
                "node(around:%d,%.6f,%.6f)[\"highway\"=\"traffic_signals\"];",
                QUERY_RADIUS_METERS, s.latitude, s.longitude)
        }
        val query = "[out:json][timeout:12];(\n$clauses\n);out body;"
        val nodes = runCatching { fetchNodes(query) }.getOrNull() ?: return routes
        return routes.map { route ->
            val routeNodes = nodes.filter { node ->
                route.geometry.any { GeoMath.distanceMeters(it, node.point) <= MATCH_RADIUS_METERS }
            }.distinctBy { it.id }
            route.copy(trafficSignalCount = routeNodes.size, trafficSignalPoints = routeNodes.map { it.point })
        }
    }

    private fun sample(geometry: List<RoutePoint>): List<RoutePoint> {
        if (geometry.size <= MAX_SAMPLES_PER_ROUTE) return geometry
        val stride = (geometry.lastIndex.toDouble() / (MAX_SAMPLES_PER_ROUTE - 1)).coerceAtLeast(1.0)
        return (0 until MAX_SAMPLES_PER_ROUTE).map { geometry[(it * stride).toInt().coerceIn(0, geometry.lastIndex)] }
    }

    private fun fetchNodes(query: String): List<SignalNode> {
        val conn = (URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 4_500
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LaluMana/3.6.0 RouteSignalEstimate")
        }
        return try {
            conn.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) throw IllegalStateException("Overpass HTTP ${conn.responseCode}")
            val elements = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                .optJSONArray("elements") ?: return emptyList()
            buildList {
                for (i in 0 until elements.length()) {
                    val obj = elements.optJSONObject(i) ?: continue
                    val lat = obj.optDouble("lat", Double.NaN)
                    val lon = obj.optDouble("lon", Double.NaN)
                    if (lat.isFinite() && lon.isFinite()) add(SignalNode(obj.optLong("id"), RoutePoint(lat, lon)))
                }
            }
        } finally { conn.disconnect() }
    }

    private data class SignalNode(val id: Long, val point: RoutePoint)
}
