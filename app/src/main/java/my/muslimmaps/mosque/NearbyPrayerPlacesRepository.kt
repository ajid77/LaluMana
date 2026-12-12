package my.muslimmaps.mosque

import android.content.Context
import android.location.Location
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class NearbyPrayerPlace(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Int,
)

/** Nearby mosque/surau lookup using public OpenStreetMap data; it does not need a Google API key. */
class NearbyPrayerPlacesRepository(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("nearby_prayer_places", Context.MODE_PRIVATE)

    suspend fun findNearby(location: Location, radiusMeters: Int = 10_000): List<NearbyPrayerPlace> =
        withContext(Dispatchers.IO) {
            val cachedAt = preferences.getLong("fetched_at", 0L)
            val cacheLat = preferences.getString("latitude", null)?.toDoubleOrNull()
            val cacheLng = preferences.getString("longitude", null)?.toDoubleOrNull()
            val nearbyCache = cacheLat != null && cacheLng != null &&
                distanceMeters(location.latitude, location.longitude, cacheLat, cacheLng) < 700 &&
                System.currentTimeMillis() - cachedAt < CACHE_TTL_MILLIS
            val cachedPlaces = preferences.getString("places", null)?.let(::parseCached)
            val shouldFetch = cachedPlaces == null || System.currentTimeMillis() - cachedAt >= MIN_FETCH_INTERVAL_MILLIS
            val rawPlaces = if (nearbyCache || !shouldFetch) {
                cachedPlaces.orEmpty()
            } else {
                val fetched = fetch(location, radiusMeters)
                preferences.edit()
                    .putString("latitude", location.latitude.toString())
                    .putString("longitude", location.longitude.toString())
                    .putString("places", fetched.toJson())
                    .putLong("fetched_at", System.currentTimeMillis())
                    .apply()
                fetched
            }
            rawPlaces.mapNotNull { place ->
                val distance = distanceMeters(location.latitude, location.longitude, place.latitude, place.longitude)
                if (distance <= radiusMeters) place.copy(distanceMeters = distance.toInt()) else null
            }.sortedBy { it.distanceMeters }.take(20)
        }

    private fun fetch(location: Location, radiusMeters: Int): List<NearbyPrayerPlace> {
        val lat = location.latitude
        val lon = location.longitude
        val query = """
            [out:json][timeout:20];
            (
              nwr["amenity"="place_of_worship"]["religion"~"^(muslim|islam)$"](around:$radiusMeters,$lat,$lon);
              nwr["building"~"^(mosque|masjid)$"](around:$radiusMeters,$lat,$lon);
              nwr["amenity"="place_of_worship"]["name"~"(masjid|surau|mosque)",i](around:$radiusMeters,$lat,$lon);
            );out center tags;
        """.trimIndent()
        val connection = URL(OVERPASS_ENDPOINT).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 12_000
        connection.readTimeout = 25_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "LaluMana/0.2 Android")
        return try {
            val body = "data=" + URLEncoder.encode(query, Charsets.UTF_8.name())
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) error("OpenStreetMap search returned HTTP $status")
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseOverpass(json)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseOverpass(json: String): List<NearbyPrayerPlace> {
        val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        return buildList {
            for (index in 0 until elements.length()) {
                val element = elements.getJSONObject(index)
                val tags = element.optJSONObject("tags") ?: continue
                val center = element.optJSONObject("center")
                val lat = element.optDouble("lat", center?.optDouble("lat") ?: Double.NaN)
                val lon = element.optDouble("lon", center?.optDouble("lon") ?: Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                val name = tags.optString("name:ms").takeIf(String::isNotBlank)
                    ?: tags.optString("name").takeIf(String::isNotBlank)
                    ?: tags.optString("name:en").takeIf(String::isNotBlank)
                    ?: if (tags.optString("building").contains("mosque")) "Masjid" else "Surau / prayer place"
                add(NearbyPrayerPlace("${element.optString("type")}/${element.optLong("id")}", name, lat, lon, 0))
            }
        }.distinctBy { it.id }
    }

    private fun parseCached(json: String): List<NearbyPrayerPlace> = parseOverpass(json)

    private fun List<NearbyPrayerPlace>.toJson(): String {
        val elements = org.json.JSONArray()
        forEach { place ->
            elements.put(JSONObject().put("type", place.id.substringBefore('/'))
                .put("id", place.id.substringAfter('/').toLongOrNull() ?: 0L)
                .put("lat", place.latitude).put("lon", place.longitude)
                .put("tags", JSONObject().put("name", place.name)))
        }
        return JSONObject().put("elements", elements).toString()
    }

    private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 6_371_000.0 * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    private companion object {
        const val OVERPASS_ENDPOINT = "https://overpass-api.de/api/interpreter"
        const val CACHE_TTL_MILLIS = 15 * 60 * 1000L
        const val MIN_FETCH_INTERVAL_MILLIS = 2 * 60 * 1000L
    }
}
