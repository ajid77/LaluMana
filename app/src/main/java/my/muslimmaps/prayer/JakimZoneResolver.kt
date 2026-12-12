package my.muslimmaps.prayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/** Offline GPS-to-JAKIM-zone lookup using bundled boundary data, cached once per app process. */
class JakimZoneResolver(context: Context) {
    private val appContext = context.applicationContext

    fun findZone(latitude: Double, longitude: Double, zones: List<JakimZone> = JakimZoneCatalog.read(appContext)): JakimZone? {
        val allBoundaries = loadBoundaries(appContext)
        val match = allBoundaries.firstOrNull { boundary ->
            latitude in boundary.minLat..boundary.maxLat &&
                longitude in boundary.minLng..boundary.maxLng &&
                boundary.contains(latitude, longitude)
        } ?: return null
        return zones.firstOrNull { it.code == match.zoneCode }
    }

    private data class GeoPoint(val latitude: Double, val longitude: Double)

    private class ZoneBoundary(
        val zoneCode: String,
        private val rings: List<List<GeoPoint>>,
        outer: List<GeoPoint>,
    ) {
        val minLat = outer.minOf { it.latitude }
        val maxLat = outer.maxOf { it.latitude }
        val minLng = outer.minOf { it.longitude }
        val maxLng = outer.maxOf { it.longitude }

        fun contains(latitude: Double, longitude: Double): Boolean =
            inRing(latitude, longitude, rings.first()) && rings.drop(1).none { inRing(latitude, longitude, it) }

        private fun inRing(latitude: Double, longitude: Double, ring: List<GeoPoint>): Boolean {
            var inside = false
            var j = ring.lastIndex
            for (i in ring.indices) {
                val a = ring[i]
                val b = ring[j]
                if (isOnSegment(latitude, longitude, a, b)) return true
                val crosses = (a.latitude > latitude) != (b.latitude > latitude) &&
                    longitude < (b.longitude - a.longitude) * (latitude - a.latitude) /
                    (b.latitude - a.latitude) + a.longitude
                if (crosses) inside = !inside
                j = i
            }
            return inside
        }

        private fun isOnSegment(lat: Double, lng: Double, a: GeoPoint, b: GeoPoint): Boolean {
            val cross = (lng - a.longitude) * (b.latitude - a.latitude) -
                (lat - a.latitude) * (b.longitude - a.longitude)
            if (kotlin.math.abs(cross) > 1e-9) return false
            return lng in (min(a.longitude, b.longitude) - 1e-9)..(max(a.longitude, b.longitude) + 1e-9) &&
                lat in (min(a.latitude, b.latitude) - 1e-9)..(max(a.latitude, b.latitude) + 1e-9)
        }
    }

    companion object {
        @Volatile
        private var cachedBoundaries: List<ZoneBoundary>? = null

        private fun loadBoundaries(appContext: Context): List<ZoneBoundary> {
            cachedBoundaries?.let { return it }
            return synchronized(this) {
                cachedBoundaries?.let { return@synchronized it }
                val mapping = appContext.assets.open("jakim_zone_mapping.json").bufferedReader().use { it.readText() }
                val zonesByShape = JSONObject(mapping)
                val collection = appContext.assets.open("jakim_zone_boundaries.geojson").bufferedReader().use { it.readText() }
                val features = JSONObject(collection).getJSONArray("features")
                val parsed = buildList {
                    for (i in 0 until features.length()) {
                        val feature = features.getJSONObject(i)
                        val properties = feature.getJSONObject("properties")
                        val shapeName = properties.optString("shapeName")
                        val zoneCode = zonesByShape.optJSONObject(shapeName)?.optString("zone") ?: continue
                        val geometry = feature.getJSONObject("geometry")
                        val polygons = geometry.getJSONArray("coordinates")
                        val isSinglePolygon = geometry.getString("type") == "Polygon"
                        val polygonCount = if (isSinglePolygon) 1 else polygons.length()
                        for (polygonIndex in 0 until polygonCount) {
                            val rings = if (isSinglePolygon) polygons else polygons.getJSONArray(polygonIndex)
                            if (rings.length() == 0) continue
                            val parsedRings = (0 until rings.length()).map { ringIndex ->
                                parseRing(rings.getJSONArray(ringIndex))
                            }
                            val outer = parsedRings.firstOrNull()?.takeIf { it.size >= 3 } ?: continue
                            add(ZoneBoundary(zoneCode, parsedRings, outer))
                        }
                    }
                }
                cachedBoundaries = parsed
                parsed
            }
        }

        private fun parseRing(coordinates: JSONArray): List<GeoPoint> = List(coordinates.length()) { index ->
            val position = coordinates.getJSONArray(index)
            GeoPoint(position.getDouble(1), position.getDouble(0))
        }
    }
}
