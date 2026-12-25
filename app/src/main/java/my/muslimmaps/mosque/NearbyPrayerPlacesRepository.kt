package my.muslimmaps.mosque

import android.content.Context
import android.location.Location
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.offline.MalaysiaOfflineMapManager
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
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

class NearbyPrayerPlacesRepository(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("nearby_prayer_places", Context.MODE_PRIVATE)

    suspend fun findNearby(
        location: Location,
        radiusMeters: Int = 12_000,
        forceRefresh: Boolean = false,
    ): List<NearbyPrayerPlace> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cachedAt = preferences.getLong("fetched_at", 0L)
        val cacheLat = preferences.getString("latitude", null)?.toDoubleOrNull()
        val cacheLng = preferences.getString("longitude", null)?.toDoubleOrNull()
        val movedMeters = if (cacheLat != null && cacheLng != null) {
            distanceMeters(location.latitude, location.longitude, cacheLat, cacheLng)
        } else Double.MAX_VALUE

        val nearbyCache = !forceRefresh && movedMeters < 700.0 && (now - cachedAt) < CACHE_TTL_MILLIS
        val cachedPlaces = preferences.getString("places", null)?.let(::parseCached)
        val throttled = !forceRefresh && cachedPlaces != null && movedMeters < 2_000.0 && (now - cachedAt) < MIN_FETCH_INTERVAL_MILLIS

        val offlinePlaces = MalaysiaOfflineMapManager.findNearbyOfflineMosques(
            context = appContext,
            lat = location.latitude,
            lon = location.longitude,
            radiusMeters = radiusMeters,
            limit = 40,
        )

        val onlinePlaces = if (nearbyCache || throttled) {
            cachedPlaces.orEmpty()
        } else {
            val fetched = runCatching { fetchWithFailover(location.latitude, location.longitude, radiusMeters) }
                .getOrElse { cachedPlaces.orEmpty() }
            if (fetched.isNotEmpty()) {
                MalaysiaOfflineMapManager.mergeAndPersistOfflineMosques(appContext, fetched)
                preferences.edit()
                    .putString("latitude", location.latitude.toString())
                    .putString("longitude", location.longitude.toString())
                    .putString("places", fetched.toJson())
                    .putLong("fetched_at", now)
                    .apply()
            }
            fetched
        }

        (onlinePlaces + offlinePlaces)
            .mapNotNull { place ->
                val distance = distanceMeters(location.latitude, location.longitude, place.latitude, place.longitude)
                if (distance <= radiusMeters) place.copy(distanceMeters = distance.toInt()) else null
            }
            .distinctBy { "${it.name.lowercase(Locale.US)}|${(it.latitude * 1000).toInt()}" }
            .sortedBy { it.distanceMeters }
            .take(28)
    }

    suspend fun findAroundPoint(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int = 9_500,
        limit: Int = 5,
    ): List<NearbyPrayerPlace> = withContext(Dispatchers.IO) {
        val key = String.format(Locale.US, "%.2f,%.2f:%d", latitude, longitude, radiusMeters)
        val now = System.currentTimeMillis()
        pointMemoryCache[key]?.takeIf { now - it.first < CACHE_TTL_MILLIS }?.let { cached ->
            return@withContext cached.second.take(limit)
        }

        val offlinePlaces = MalaysiaOfflineMapManager.findNearbyOfflineMosques(
            context = appContext,
            lat = latitude,
            lon = longitude,
            radiusMeters = radiusMeters,
            limit = 20,
        )
        val fetched = runCatching { fetchWithFailover(latitude, longitude, radiusMeters) }.getOrDefault(emptyList())
        if (fetched.isNotEmpty()) {
            MalaysiaOfflineMapManager.mergeAndPersistOfflineMosques(appContext, fetched)
        }

        val ranked = (fetched + offlinePlaces)
            .mapNotNull { place ->
                val dist = distanceMeters(latitude, longitude, place.latitude, place.longitude)
                if (dist <= radiusMeters) place.copy(distanceMeters = dist.toInt()) else null
            }
            .distinctBy { "${it.name.lowercase(Locale.US)}|${(it.latitude * 1000).toInt()}" }
            .sortedBy { it.distanceMeters }

        if (ranked.isNotEmpty()) {
            if (pointMemoryCache.size > 40) pointMemoryCache.clear()
            pointMemoryCache[key] = now to ranked
        }
        ranked.take(limit)
    }

    private fun fetchWithFailover(lat: Double, lon: Double, radiusMeters: Int): List<NearbyPrayerPlace> {
        var lastError: Throwable? = null
        for (endpoint in OVERPASS_ENDPOINTS) {
            try {
                return fetchFromEndpoint(endpoint, lat, lon, radiusMeters)
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw (lastError ?: IllegalStateException("Carian OpenStreetMap gagal"))
    }

    private fun fetchFromEndpoint(endpoint: String, lat: Double, lon: Double, radiusMeters: Int): List<NearbyPrayerPlace> {
        val query = """
            [out:json][timeout:18];
            (
              nwr["amenity"="place_of_worship"]["religion"~"^(muslim|islam)$",i](around:$radiusMeters,$lat,$lon);
              nwr["building"~"^(mosque|masjid|surau|musolla|musholla|musola|balaisah)$",i](around:$radiusMeters,$lat,$lon);
              nwr["amenity"="place_of_worship"]["name"~"(masjid|surau|mosque|musolla|musholla|musola|balaisah|madrasah)",i](around:$radiusMeters,$lat,$lon);
              nwr["amenity"="prayer_room"](around:$radiusMeters,$lat,$lon);
              nwr["name"~"^(masjid|surau|musolla|musholla|musola|balaisah) ",i](around:$radiusMeters,$lat,$lon);
            );out center tags;
        """.trimIndent()

        val connection = URL(endpoint).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 9_000
        connection.readTimeout = 18_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "LaluMana/1.4.0 Android")
        return try {
            val body = "data=" + URLEncoder.encode(query, Charsets.UTF_8.name())
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) error("OpenStreetMap HTTP $status")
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
                val religion = tags.optString("religion").lowercase(Locale.US)
                if (religion.isNotEmpty() && religion !in listOf("muslim", "islam")) continue
                val center = element.optJSONObject("center")
                val lat = element.optDouble("lat", center?.optDouble("lat") ?: Double.NaN)
                val lon = element.optDouble("lon", center?.optDouble("lon") ?: Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                val name = tags.optString("name:ms").takeIf(String::isNotBlank)
                    ?: tags.optString("name").takeIf(String::isNotBlank)
                    ?: tags.optString("alt_name").takeIf(String::isNotBlank)
                    ?: tags.optString("name:en").takeIf(String::isNotBlank)
                    ?: if (tags.optString("building").contains("mosque", ignoreCase = true)) "Masjid" else "Surau / Musolla"
                add(NearbyPrayerPlace("${element.optString("type")}/${element.optLong("id")}", name.trim(), lat, lon, 0))
            }
        }.distinctBy { it.id }
    }

    private fun parseCached(json: String): List<NearbyPrayerPlace> = parseOverpass(json)

    private fun List<NearbyPrayerPlace>.toJson(): String {
        val elements = JSONArray()
        forEach { place ->
            elements.put(
                JSONObject()
                    .put("type", place.id.substringBefore('/'))
                    .put("id", place.id.substringAfter('/').toLongOrNull() ?: 0L)
                    .put("lat", place.latitude)
                    .put("lon", place.longitude)
                    .put("tags", JSONObject().put("name", place.name))
            )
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
        val OVERPASS_ENDPOINTS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
        )
        const val CACHE_TTL_MILLIS = 15 * 60 * 1000L
        const val MIN_FETCH_INTERVAL_MILLIS = 2 * 60 * 1000L
        val pointMemoryCache = ConcurrentHashMap<String, Pair<Long, List<NearbyPrayerPlace>>>()
    }
}
