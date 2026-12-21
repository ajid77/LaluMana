package my.muslimmaps.places

import android.content.Context
import android.location.Address
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

data class HybridPlaceCandidate(
    val id: String,
    val title: String,
    val subtitle: String,
    val fullAddress: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double?,
    val isMosque: Boolean,
    val sourceBadge: String,
)

data class ResolvedSharedMapLink(
    val destination: NavigationDestination?,
    val fallbackSearchQuery: String?,
)

object GoogleHybridSearchEngine {
    private const val PREFS_NAME = "user_settings"
    private const val KEY_GOOGLE_API = "byok_google_places_api_key"
    private const val KEY_USE_NATIVE_GEOCODER = "enable_google_native_geocoder"

    private const val MY_MIN_LAT = 0.80
    private const val MY_MAX_LAT = 7.50
    private const val MY_MIN_LON = 99.50
    private const val MY_MAX_LON = 119.50

    fun readGoogleApiKey(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GOOGLE_API, "")
            .orEmpty()
            .trim()

    fun saveGoogleApiKey(context: Context, apiKey: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GOOGLE_API, apiKey.trim())
            .apply()
    }

    fun isNativeGoogleGeocoderEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_USE_NATIVE_GEOCODER, true)

    fun setNativeGoogleGeocoderEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USE_NATIVE_GEOCODER, enabled)
            .apply()
    }

    suspend fun searchMalaysiaHybrid(
        context: Context,
        query: String,
        origin: RoutePoint?,
        limit: Int = 10,
        maxRadiusMeters: Double? = null,
    ): List<HybridPlaceCandidate> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val collected = ArrayList<HybridPlaceCandidate>()
        val tokens = SearchPrecisionRanker.tokenizeQuery(trimmed)

        val apiKey = readGoogleApiKey(context)
        if (apiKey.length >= 20) {
            collected.addAll(runCatching { queryGooglePlacesApi(trimmed, origin, apiKey, limit) }.getOrDefault(emptyList()))
        }
        if (isNativeGoogleGeocoderEnabled(context) && Geocoder.isPresent()) {
            val primaryNative = runCatching { queryNativeAndroidGeocoder(context, trimmed, origin, limit) }.getOrDefault(emptyList())
            collected.addAll(primaryNative)
            // Jika carian >= 2 patah perkataan tiada hasil penuh dalam Geocoder, fokus cari kata kunci sebahagian secara setempat sekitar GPS!
            if (primaryNative.isEmpty() && tokens.size >= 2) {
                for (partTok in tokens.filter { it.length >= 3 }.take(3)) {
                    val partHits = runCatching { queryNativeAndroidGeocoder(context, partTok, origin, 5) }.getOrDefault(emptyList())
                    collected.addAll(partHits)
                }
            }
        }

        val deduped = collected
            .filterNot { it.title.trim().equals("Malaysia", ignoreCase = true) }
            .distinctBy { "${it.title.lowercase(Locale.US)}|${(it.latitude * 1000).toInt()}|${(it.longitude * 1000).toInt()}" }

        SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
            items = deduped,
            origin = origin,
            rawQuery = trimmed,
            extractTitle = { it.title },
            extractSubtitle = { it.subtitle },
            extractAddress = { it.fullAddress },
            extractPoint = { RoutePoint(it.latitude, it.longitude) },
            maxRadiusMeters = maxRadiusMeters,
        ).take(limit)
    }

    @Suppress("DEPRECATION")
    private fun queryNativeAndroidGeocoder(
        context: Context,
        rawQuery: String,
        origin: RoutePoint?,
        limit: Int,
    ): List<HybridPlaceCandidate> {
        val geocoder = Geocoder(context.applicationContext, Locale("ms", "MY"))
        val queryWithCountry = if (rawQuery.contains("malaysia", ignoreCase = true)) rawQuery else "$rawQuery, Malaysia"

        val tightNearAddresses: List<Address> = if (origin != null) {
            runCatching {
                geocoder.getFromLocationName(
                    rawQuery,
                    limit,
                    (origin.latitude - 0.16).coerceAtLeast(MY_MIN_LAT),
                    (origin.longitude - 0.16).coerceAtLeast(MY_MIN_LON),
                    (origin.latitude + 0.16).coerceAtMost(MY_MAX_LAT),
                    (origin.longitude + 0.16).coerceAtMost(MY_MAX_LON),
                ).orEmpty()
            }.getOrDefault(emptyList())
        } else emptyList()

        val localAddresses: List<Address> = if (origin != null && tightNearAddresses.size < 4) {
            tightNearAddresses + runCatching {
                geocoder.getFromLocationName(
                    queryWithCountry,
                    limit,
                    (origin.latitude - 0.48).coerceAtLeast(MY_MIN_LAT),
                    (origin.longitude - 0.48).coerceAtLeast(MY_MIN_LON),
                    (origin.latitude + 0.48).coerceAtMost(MY_MAX_LAT),
                    (origin.longitude + 0.48).coerceAtMost(MY_MAX_LON),
                ).orEmpty()
            }.getOrDefault(emptyList())
        } else tightNearAddresses

        val nationwideAddresses: List<Address> = if (localAddresses.size < 3) {
            runCatching {
                geocoder.getFromLocationName(queryWithCountry, limit, MY_MIN_LAT, MY_MIN_LON, MY_MAX_LAT, MY_MAX_LON).orEmpty()
            }.getOrDefault(emptyList())
        } else emptyList()

        return (localAddresses + nationwideAddresses).mapNotNull { addr ->
            val lat = addr.latitude
            val lon = addr.longitude
            if (!lat.isFinite() || !lon.isFinite() || lat !in MY_MIN_LAT..MY_MAX_LAT || lon !in MY_MIN_LON..MY_MAX_LON) return@mapNotNull null

            val fullLine = (0..addr.maxAddressLineIndex)
                .mapNotNull { idx -> addr.getAddressLine(idx)?.trim()?.takeIf { it.isNotEmpty() } }
                .joinToString(", ")
            val feature = addr.featureName?.trim().orEmpty()
            val thoroughfare = addr.thoroughfare?.trim().orEmpty()
            val locality = listOfNotNull(addr.subLocality, addr.locality, addr.adminArea)
                .map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ")

            val primaryTitle = when {
                feature.isNotBlank() && feature.any { it.isLetter() } && !feature.equals("Malaysia", true) -> feature
                thoroughfare.isNotBlank() -> thoroughfare
                fullLine.isNotBlank() -> fullLine.substringBefore(",").trim()
                else -> rawQuery
            }
            if (primaryTitle.equals("Malaysia", ignoreCase = true)) return@mapNotNull null
            val sub = locality.ifBlank { fullLine.substringAfter(",", "").trim() }.ifBlank { "Malaysia" }
            val dist = origin?.let { GeoMath.distanceMeters(it, RoutePoint(lat, lon)) }
            val isMosque = isMuslimWorshipName(primaryTitle) || isMuslimWorshipName(fullLine)

            HybridPlaceCandidate(
                id = "gg_${primaryTitle.hashCode()}_${(lat * 10000).toInt()}",
                title = primaryTitle,
                subtitle = "$sub | Google",
                fullAddress = fullLine.ifBlank { "$primaryTitle, $sub" },
                latitude = lat,
                longitude = lon,
                distanceMeters = dist,
                isMosque = isMosque,
                sourceBadge = "Google",
            )
        }
    }

    private fun queryGooglePlacesApi(
        query: String,
        origin: RoutePoint?,
        apiKey: String,
        limit: Int,
    ): List<HybridPlaceCandidate> {
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val locParam = if (origin != null) String.format(Locale.US, "&location=%.5f,%.5f&radius=35000", origin.latitude, origin.longitude) else ""
        val url = "https://maps.googleapis.com/maps/api/place/textsearch/json?query=$encodedQ&region=my&language=ms$locParam&key=${URLEncoder.encode(apiKey, "UTF-8")}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_500
            readTimeout = 7_500
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
        }
        return try {
            if (conn.responseCode !in 200..299) return emptyList()
            val root = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val arr = root.optJSONArray("results") ?: return emptyList()
            buildList {
                for (i in 0 until minOf(arr.length(), limit)) {
                    val item = arr.optJSONObject(i) ?: continue
                    val loc = item.optJSONObject("geometry")?.optJSONObject("location") ?: continue
                    val lat = loc.optDouble("lat", Double.NaN)
                    val lon = loc.optDouble("lng", Double.NaN)
                    val name = item.optString("name").trim()
                    if (name.isEmpty() || !lat.isFinite() || !lon.isFinite()) continue
                    val addr = item.optString("formatted_address").trim()
                    val types = item.optJSONArray("types")?.toString().orEmpty()
                    add(
                        HybridPlaceCandidate(
                            id = "gp_${item.optString("place_id", i.toString())}",
                            title = name,
                            subtitle = "${addr.take(65)} | Google Places",
                            fullAddress = addr.ifBlank { name },
                            latitude = lat,
                            longitude = lon,
                            distanceMeters = origin?.let { GeoMath.distanceMeters(it, RoutePoint(lat, lon)) },
                            isMosque = types.contains("mosque", true) || isMuslimWorshipName(name),
                            sourceBadge = "Google Places",
                        )
                    )
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun resolveSharedGoogleMapsInput(rawInput: String): ResolvedSharedMapLink = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return@withContext ResolvedSharedMapLink(null, null)

        val urlMatch = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE).find(trimmed)?.value
        val labelBeforeUrl = trimmed.substringBefore("http").trim().lines().firstOrNull { it.isNotBlank() }?.trim()
        var expandedUrl = urlMatch ?: trimmed
        if (urlMatch != null && (urlMatch.contains("goo.gl", true) || urlMatch.contains("maps.app", true))) {
            expandedUrl = expandShortRedirectUrl(urlMatch)
        }

        if (expandedUrl.startsWith("google.navigation:", ignoreCase = true)) {
            val qPart = expandedUrl.substringAfter("q=", "").substringBefore("&")
                .let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.trim()
            parseLatLonPair(qPart)?.let { (la, lo) ->
                return@withContext ResolvedSharedMapLink(NavigationDestination(labelBeforeUrl?.ifBlank { null } ?: "Destinasi Google Maps", la, lo), null)
            }
            if (qPart.isNotBlank()) return@withContext ResolvedSharedMapLink(null, qPart)
        }

        val placeSlug = Regex("""/maps/place/([^/?#]+)""", RegexOption.IGNORE_CASE)
            .find(expandedUrl)?.groupValues?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it.replace('+', ' '), "UTF-8") }.getOrDefault(it) }?.trim()
        val queryParam = Regex("""[?&](?:q|query|daddr)=([^&#]+)""", RegexOption.IGNORE_CASE)
            .find(expandedUrl)?.groupValues?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it.replace('+', ' '), "UTF-8") }.getOrDefault(it) }?.trim()

        val bestTitle = listOfNotNull(labelBeforeUrl, placeSlug, queryParam)
            .firstOrNull { it.isNotBlank() && parseLatLonPair(it) == null } ?: "Lokasi Google Maps"

        Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""").find(expandedUrl)?.let { m ->
            val la = m.groupValues[1].toDoubleOrNull()
            val lo = m.groupValues[2].toDoubleOrNull()
            if (la != null && lo != null) return@withContext ResolvedSharedMapLink(NavigationDestination(bestTitle, la, lo), null)
        }
        queryParam?.let { qp ->
            parseLatLonPair(qp)?.let { (la, lo) ->
                return@withContext ResolvedSharedMapLink(NavigationDestination(bestTitle, la, lo), null)
            }
        }
        Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)""").find(expandedUrl)?.let { m ->
            val la = m.groupValues[1].toDoubleOrNull()
            val lo = m.groupValues[2].toDoubleOrNull()
            if (la != null && lo != null) return@withContext ResolvedSharedMapLink(NavigationDestination(bestTitle, la, lo), null)
        }
        parseLatLonPair(trimmed)?.let { (la, lo) ->
            return@withContext ResolvedSharedMapLink(NavigationDestination(bestTitle, la, lo), null)
        }
        val fallback = placeSlug ?: queryParam ?: labelBeforeUrl ?: trimmed.takeIf { !it.startsWith("http", true) }
        ResolvedSharedMapLink(null, fallback)
    }

    fun looksLikeSharedMapLink(text: String): Boolean {
        val low = text.trim().lowercase(Locale.US)
        return low.contains("maps.app.goo.gl") ||
            low.contains("goo.gl/maps") ||
            low.contains("google.com/maps") ||
            low.contains("google.com.my/maps") ||
            low.startsWith("geo:") ||
            low.startsWith("google.navigation:")
    }

    private fun expandShortRedirectUrl(shortUrl: String): String {
        var current = shortUrl
        repeat(6) {
            val stepResult = runCatching {
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 5_500
                    readTimeout = 6_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                    setRequestProperty("Accept-Language", "ms-MY,ms;q=0.9,en;q=0.8")
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        conn.getHeaderField("Location") to null
                    } else if (code in 200..299) {
                        val htmlSnippet = conn.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                            val buf = CharArray(24_000)
                            val n = r.read(buf)
                            if (n > 0) String(buf, 0, n) else ""
                        }
                        null to htmlSnippet
                    } else null to null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()

            val redirectLoc = stepResult?.first
            val bodyHtml = stepResult?.second
            if (!redirectLoc.isNullOrBlank() && redirectLoc != current) {
                current = if (redirectLoc.startsWith("http")) redirectLoc else URL(URL(current), redirectLoc).toString()
            } else {
                if (!bodyHtml.isNullOrBlank()) {
                    // Ekstrak URL penuh Google Maps atau koordinat terbenam dari meta refresh / og:image / canonical / staticmap center
                    Regex("""https?://(?:www\.)?google\.[a-z.]+/maps/[^"'\s<>]+""", RegexOption.IGNORE_CASE)
                        .find(bodyHtml)?.value?.let { foundFull ->
                            return foundFull.replace("&amp;", "&")
                        }
                    Regex("""center=(-?\d+\.\d+)%2C(-?\d+\.\d+)""", RegexOption.IGNORE_CASE)
                        .find(bodyHtml)?.let { cm ->
                            return "$current?q=${cm.groupValues[1]},${cm.groupValues[2]}"
                        }
                    Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""").find(bodyHtml)?.let { dm ->
                        return "$current!3d${dm.groupValues[1]}!4d${dm.groupValues[2]}"
                    }
                }
                return current
            }
        }
        return current
    }

    private fun parseLatLonPair(text: String): Pair<Double, Double>? {
        val m = Regex("""(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{2,3}\.\d{3,})""").find(text) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lon = m.groupValues[2].toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
    }

    private fun isMuslimWorshipName(s: String): Boolean {
        val low = s.lowercase(Locale.US)
        return low.contains("masjid") || low.contains("surau") || low.contains("musolla") || low.contains("mosque")
    }
}
