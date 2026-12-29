package my.muslimmaps

import android.Manifest
import android.content.Context
import android.location.Location
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.offline.MalaysiaOfflineMapManager
import my.muslimmaps.places.FavouriteCategory
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.places.GoogleHybridSearchEngine
import my.muslimmaps.places.MalaysiaOfflineGazetteer
import my.muslimmaps.places.PrivatePlacesRepository
import my.muslimmaps.places.SearchPrecisionRanker
import my.muslimmaps.prayer.JakimPrayerTimesRepository
import my.muslimmaps.prayer.JakimZone
import my.muslimmaps.prayer.JakimZoneResolver
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.prayer.TimeFormat12h
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val reverseAreaCache = ConcurrentHashMap<String, String>()

internal suspend fun computePrayerInterceptForecast(
    driverOrigin: RoutePoint,
    target: NavigationDestination,
    plan: RoutePlan?,
    liveRemainingSeconds: Long,
    nowZdt: ZonedDateTime,
    zones: List<JakimZone>,
    zoneResolver: JakimZoneResolver,
    prayerRepo: JakimPrayerTimesRepository,
    mosqueRepo: NearbyPrayerPlacesRepository,
): PrayerInterceptForecast? {
    val targetPt = RoutePoint(target.latitude, target.longitude)
    val date = nowZdt.toLocalDate()

    suspend fun resolveUpcomingAt(pt: RoutePoint): Triple<JakimZone, String, ZonedDateTime>? {
        val z = withContext(Dispatchers.Default) {
            zoneResolver.findZone(pt.latitude, pt.longitude, zones)
        } ?: zones.firstOrNull() ?: return null
        val todayDay = runCatching { prayerRepo.today(z, date).day }.getOrNull() ?: return null
        val tomorrowDay = runCatching { prayerRepo.today(z, date.plusDays(1)).day }.getOrNull()
        val next = PrayerScheduleHelper.nextPrayerTime(todayDay, tomorrowDay, date, nowZdt) ?: return null
        return Triple(z, next.first, next.second)
    }

    val originPrayer = resolveUpcomingAt(driverOrigin) ?: return null
    val initialSecondsUntilPrayer = Duration.between(nowZdt, originPrayer.third).seconds.coerceAtLeast(0L)

    val nearestGeomIdx = if (plan != null && plan.geometry.isNotEmpty()) {
        plan.geometry.indices.minByOrNull { idx -> haversineMeters(driverOrigin, plan.geometry[idx]) } ?: 0
    } else 0

    val remainingRouteMeters = if (plan != null && plan.geometry.size >= 2) {
        remainingPolylineDistance(driverOrigin, plan.geometry, nearestGeomIdx)
    } else {
        (haversineMeters(driverOrigin, targetPt) * 1.32f).toDouble()
    }

    val totalTravelSeconds = when {
        liveRemainingSeconds > 0L -> liveRemainingSeconds
        plan != null && plan.distanceMeters > 1.0 ->
            (plan.durationSeconds * (remainingRouteMeters / plan.distanceMeters)).toLong().coerceAtLeast(1L)
        plan != null && plan.durationSeconds > 0.0 -> plan.durationSeconds.toLong()
        else -> (remainingRouteMeters / 19.5).toLong().coerceAtLeast(1L)
    }

    val destPrayer = resolveUpcomingAt(targetPt) ?: originPrayer
    val destSecondsUntilPrayer = Duration.between(nowZdt, destPrayer.third).seconds.coerceAtLeast(0L)

    val arrivesBeforePrayer = initialSecondsUntilPrayer >= totalTravelSeconds &&
        destSecondsUntilPrayer >= totalTravelSeconds

    val finalZone: JakimZone
    val finalPrayerName: String
    val finalPrayerTime: ZonedDateTime
    val finalInterceptPoint: RoutePoint
    val areaLabel: String

    if (arrivesBeforePrayer) {
        finalZone = destPrayer.first
        finalPrayerName = destPrayer.second
        finalPrayerTime = destPrayer.third
        finalInterceptPoint = targetPt
        areaLabel = target.name
    } else {
        val firstPassPoint = interpolatePointAlongRoute(
            driverOrigin = driverOrigin,
            targetPt = targetPt,
            plan = plan,
            nearestGeomIdx = nearestGeomIdx,
            remainingMeters = remainingRouteMeters,
            secondsIntoDrive = initialSecondsUntilPrayer,
            totalTravelSeconds = totalTravelSeconds,
        )
        val midPrayer = resolveUpcomingAt(firstPassPoint) ?: originPrayer
        val midSecondsUntilPrayer = Duration.between(nowZdt, midPrayer.third).seconds.coerceAtLeast(0L)

        if (midSecondsUntilPrayer >= totalTravelSeconds) {
            finalZone = destPrayer.first
            finalPrayerName = destPrayer.second
            finalPrayerTime = destPrayer.third
            finalInterceptPoint = targetPt
            areaLabel = target.name
        } else {
            finalZone = midPrayer.first
            finalPrayerName = midPrayer.second
            finalPrayerTime = midPrayer.third
            finalInterceptPoint = interpolatePointAlongRoute(
                driverOrigin = driverOrigin,
                targetPt = targetPt,
                plan = plan,
                nearestGeomIdx = nearestGeomIdx,
                remainingMeters = remainingRouteMeters,
                secondsIntoDrive = midSecondsUntilPrayer,
                totalTravelSeconds = totalTravelSeconds,
            )
            val fallbackRoad = findNearestStepRoad(plan, finalInterceptPoint)
            areaLabel = withContext(Dispatchers.IO) {
                resolveReverseAreaName(finalInterceptPoint.latitude, finalInterceptPoint.longitude)
            } ?: fallbackRoad ?: finalZone.name
        }
    }

    val minsLeft = Duration.between(nowZdt, finalPrayerTime).toMinutes().coerceAtLeast(0L)

    var mosques = mosqueRepo.findAroundPoint(
        latitude = finalInterceptPoint.latitude,
        longitude = finalInterceptPoint.longitude,
        radiusMeters = 8_000,
        limit = 3,
    )
    if (mosques.size < 2) {
        val wider = mosqueRepo.findAroundPoint(
            latitude = finalInterceptPoint.latitude,
            longitude = finalInterceptPoint.longitude,
            radiusMeters = 16_000,
            limit = 3,
        )
        if (wider.size > mosques.size) mosques = wider
    }

    return PrayerInterceptForecast(
        prayerName = finalPrayerName,
        prayerClock = TimeFormat12h.format(finalPrayerTime),
        prayerDateTime = finalPrayerTime,
        zoneCode = finalZone.code,
        minutesUntilPrayer = minsLeft,
        arrivesBeforePrayer = finalInterceptPoint == targetPt && minsLeft * 60L >= totalTravelSeconds - 30L,
        estimatedAreaLabel = areaLabel,
        interceptPoint = finalInterceptPoint,
        nearbyMosques = mosques.take(3),
        loading = false,
    )
}

internal fun remainingPolylineDistance(
    here: RoutePoint,
    geometry: List<RoutePoint>,
    nearestIdx: Int,
): Double {
    if (geometry.isEmpty()) return 0.0
    val start = nearestIdx.coerceIn(geometry.indices)
    var total = haversineMeters(here, geometry[start]).toDouble()
    for (i in start until geometry.lastIndex) {
        total += haversineMeters(geometry[i], geometry[i + 1]).toDouble()
    }
    return total
}

internal fun interpolatePointAlongRoute(
    driverOrigin: RoutePoint,
    targetPt: RoutePoint,
    plan: RoutePlan?,
    nearestGeomIdx: Int,
    remainingMeters: Double,
    secondsIntoDrive: Long,
    totalTravelSeconds: Long,
): RoutePoint {
    if (secondsIntoDrive <= 0L) return driverOrigin
    if (totalTravelSeconds <= 0L || secondsIntoDrive >= totalTravelSeconds) return targetPt

    val fraction = (secondsIntoDrive.toDouble() / totalTravelSeconds.toDouble()).coerceIn(0.0, 1.0)
    val geometry = plan?.geometry
    if (geometry.isNullOrEmpty() || geometry.size < 2) {
        return RoutePoint(
            latitude = driverOrigin.latitude + (targetPt.latitude - driverOrigin.latitude) * fraction,
            longitude = driverOrigin.longitude + (targetPt.longitude - driverOrigin.longitude) * fraction,
        )
    }

    val steps = plan.steps
    if (steps.size >= 2 && nearestGeomIdx <= 2) {
        val totalStepSec = steps.sumOf { it.durationSeconds }
        if (totalStepSec > 1.0) {
            val targetStepSec = totalStepSec * fraction
            var accSec = 0.0
            for (i in 0 until steps.lastIndex) {
                val segDur = steps[i].durationSeconds.coerceAtLeast(0.0)
                if (accSec + segDur >= targetStepSec && segDur > 0.0) {
                    val localFrac = ((targetStepSec - accSec) / segDur).coerceIn(0.0, 1.0)
                    val a = steps[i].point
                    val b = steps[i + 1].point
                    val approx = RoutePoint(
                        latitude = a.latitude + (b.latitude - a.latitude) * localFrac,
                        longitude = a.longitude + (b.longitude - a.longitude) * localFrac,
                    )
                    return geometry.minByOrNull { pt -> haversineMeters(approx, pt) } ?: approx
                }
                accSec += segDur
            }
        }
    }

    val targetDistMeters = remainingMeters * fraction
    val startIdx = nearestGeomIdx.coerceIn(geometry.indices)
    var walked = 0.0
    var prevPt = driverOrigin
    for (i in startIdx..geometry.lastIndex) {
        val nextPt = geometry[i]
        val segLen = haversineMeters(prevPt, nextPt).toDouble()
        if (walked + segLen >= targetDistMeters && segLen > 0.1) {
            val segFrac = ((targetDistMeters - walked) / segLen).coerceIn(0.0, 1.0)
            return RoutePoint(
                latitude = prevPt.latitude + (nextPt.latitude - prevPt.latitude) * segFrac,
                longitude = prevPt.longitude + (nextPt.longitude - prevPt.longitude) * segFrac,
            )
        }
        walked += segLen
        prevPt = nextPt
    }
    return geometry.last()
}

internal fun findNearestStepRoad(plan: RoutePlan?, pt: RoutePoint): String? {
    val steps = plan?.steps?.filter { it.road.isNotBlank() } ?: return null
    return steps.minByOrNull { haversineMeters(it.point, pt) }?.road
}

internal fun resolveReverseAreaName(lat: Double, lon: Double): String? {
    val cacheKey = String.format(Locale.US, "%.2f,%.2f", lat, lon)
    reverseAreaCache[cacheKey]?.let { return it }

    val url = String.format(
        Locale.US,
        "https://nominatim.openstreetmap.org/reverse?lat=%.5f&lon=%.5f&zoom=13&format=json&addressdetails=1",
        lat,
        lon,
    )
    val body = requestNominatimJson(url) ?: return null
    val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
    val addr = obj.optJSONObject("address") ?: return null

    val primary = listOf("town", "suburb", "city_district", "municipality", "village", "city", "county")
        .map { addr.optString(it).trim() }
        .firstOrNull { it.isNotEmpty() }
    val state = addr.optString("state").trim()

    val label = when {
        !primary.isNullOrBlank() && state.isNotBlank() && !primary.equals(state, ignoreCase = true) ->
            "$primary, ${shortenStateName(state)}"
        !primary.isNullOrBlank() -> primary
        obj.optString("name").isNotBlank() -> obj.optString("name").trim()
        else -> null
    }
    if (!label.isNullOrBlank()) {
        if (reverseAreaCache.size > 64) reverseAreaCache.clear()
        reverseAreaCache[cacheKey] = label
    }
    return label
}

internal fun shortenStateName(state: String): String = when {
    state.contains("Negeri Sembilan", ignoreCase = true) -> "N. Sembilan"
    state.contains("Kuala Lumpur", ignoreCase = true) -> "KL"
    state.contains("Pulau Pinang", ignoreCase = true) || state.contains("Penang", ignoreCase = true) -> "P. Pinang"
    state.contains("Terengganu", ignoreCase = true) -> "Terengganu"
    else -> state.replace("Wilayah Persekutuan ", "", ignoreCase = true).trim()
}

internal fun fetchOpenMapPlaceDetails(
    fallbackTitle: String,
    lat: Double,
    lon: Double,
    osmType: String?,
    osmId: Long?,
): SelectedPlaceInfo? {
    val osmPrefix = when (osmType?.lowercase()) {
        "node", "n" -> "N"
        "way", "w" -> "W"
        "relation", "r" -> "R"
        else -> null
    }

    var baseInfo: SelectedPlaceInfo? = null
    if (osmPrefix != null && osmId != null && osmId > 0L) {
        val lookupUrl = "https://nominatim.openstreetmap.org/lookup?osm_ids=$osmPrefix$osmId&format=json&addressdetails=1&extratags=1&namedetails=1"
        requestNominatimJson(lookupUrl)?.let { body ->
            val arr = runCatching { JSONArray(body) }.getOrNull()
            if (arr != null && arr.length() > 0) {
                baseInfo = parseNominatimPlaceDetail(arr.getJSONObject(0), fallbackTitle, lat, lon)
            }
        }
    }

    if (baseInfo == null) {
        val reverseUrl = String.format(
            Locale.US,
            "https://nominatim.openstreetmap.org/reverse?lat=%.6f&lon=%.6f&zoom=18&format=json&addressdetails=1&extratags=1&namedetails=1",
            lat,
            lon,
        )
        requestNominatimJson(reverseUrl)?.let { body ->
            val obj = runCatching { JSONObject(body) }.getOrNull()
            if (obj != null && !obj.has("error")) {
                baseInfo = parseNominatimPlaceDetail(obj, fallbackTitle, lat, lon)
            }
        }
    }

    val effectiveType = baseInfo?.osmType ?: osmType
    val effectiveId = baseInfo?.osmId ?: osmId
    val overpassTags = runCatching { fetchOverpassElementTags(effectiveType, effectiveId, lat, lon) }.getOrNull()

    return if (overpassTags != null) {
        mergeWithOverpassTags(
            base = baseInfo ?: SelectedPlaceInfo(
                title = fallbackTitle,
                categoryLabel = "Lokasi Peta",
                fullAddress = "",
                latitude = lat,
                longitude = lon,
                osmType = effectiveType,
                osmId = effectiveId,
            ),
            tags = overpassTags,
        )
    } else {
        baseInfo
    }
}

private fun fetchOverpassElementTags(
    osmType: String?,
    osmId: Long?,
    lat: Double,
    lon: Double,
): JSONObject? {
    val cleanType = osmType?.lowercase()?.takeIf { it in listOf("node", "way", "relation") }
    val query = if (cleanType != null && osmId != null && osmId > 0L) {
        "[out:json][timeout:8];$cleanType($osmId);out tags;"
    } else {
        String.format(Locale.US, "[out:json][timeout:8];nwr(around:30,%.6f,%.6f)['name'];out tags 1;", lat, lon)
    }
    val conn = URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection
    conn.requestMethod = "POST"
    conn.connectTimeout = 6000
    conn.readTimeout = 8000
    conn.doOutput = true
    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
    conn.setRequestProperty("Accept", "application/json")
    conn.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
    return try {
        val body = "data=" + URLEncoder.encode(query, Charsets.UTF_8.name())
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val elements = JSONObject(json).optJSONArray("elements") ?: return null
        if (elements.length() == 0) null else elements.getJSONObject(0).optJSONObject("tags")
    } finally {
        conn.disconnect()
    }
}

private fun mergeWithOverpassTags(base: SelectedPlaceInfo, tags: JSONObject): SelectedPlaceInfo {
    val operator = tags.optString("operator").trim()
    val brand = tags.optString("brand").trim()
    val altName = tags.optString("alt_name").trim()
    val opLabel = listOfNotNull(
        brand.takeIf { it.isNotEmpty() && !it.equals(base.title, ignoreCase = true) }?.let { "Jenama: $it" },
        operator.takeIf { it.isNotEmpty() && !it.equals(brand, ignoreCase = true) }?.let { "Pengendali: $it" },
        altName.takeIf { it.isNotEmpty() && brand.isEmpty() && operator.isEmpty() }?.let { "Juga dikenali: $it" },
    ).joinToString(" | ").ifBlank { base.operatorOrBrand }

    val levelParts = buildList {
        tags.optString("level").trim().takeIf { it.isNotEmpty() }?.let { add("Aras $it") }
        tags.optString("building:levels").trim().takeIf { it.isNotEmpty() }?.let { add("$it tingkat") }
        tags.optString("capacity").trim().takeIf { it.isNotEmpty() }?.let { add("Kapasiti $it") }
    }.joinToString(" | ").ifBlank { base.levelInfo }

    val facilities = extractFacilitiesSummary(tags).ifBlank { base.facilitiesSummary }
    val hours = base.openingHours ?: tags.optString("opening_hours").takeIf { it.isNotBlank() }
    val phone = base.phone
        ?: tags.optString("phone").takeIf { it.isNotBlank() }
        ?: tags.optString("contact:phone").takeIf { it.isNotBlank() }
    val website = base.website
        ?: tags.optString("website").takeIf { it.isNotBlank() }
        ?: tags.optString("contact:website").takeIf { it.isNotBlank() }
    val desc = base.descriptionNote
        ?: tags.optString("description:ms").takeIf { it.isNotBlank() }
        ?: tags.optString("description").takeIf { it.isNotBlank() }

    return base.copy(
        operatorOrBrand = opLabel,
        levelInfo = levelParts,
        facilitiesSummary = facilities,
        openingHours = hours,
        phone = phone,
        website = website,
        descriptionNote = desc,
    )
}

private fun extractFacilitiesSummary(tags: JSONObject?): String {
    if (tags == null) return ""
    val items = buildList {
        if (tags.optString("diet:halal") in listOf("yes", "only")) add("Halal")
        if (tags.optString("wudu") == "yes") add("Tempat wuduk")
        if (tags.optString("air_conditioning") == "yes") add("Berhawa dingin")
        if (tags.optString("wheelchair") in listOf("yes", "limited")) add("Mesra OKU")
        if (tags.optString("internet_access") in listOf("wlan", "yes", "wifi")) add("Wi-Fi")
        if (tags.optString("toilets") == "yes" || tags.optString("toilets:wheelchair") == "yes") add("Tandas")
        if (tags.optString("parking").isNotBlank() && tags.optString("parking") != "no") add("Parkir")
        if (tags.optString("fee") == "no") add("Akses percuma")
        tags.optString("denomination").takeIf { it.isNotBlank() }?.let {
            add(it.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) })
        }
    }
    return items.distinct().joinToString(" | ")
}

private fun requestNominatimJson(url: String): String? {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 7000
    conn.readTimeout = 7000
    conn.setRequestProperty("Accept", "application/json")
    conn.setRequestProperty("Accept-Language", "ms,en")
    conn.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
    return try {
        if (conn.responseCode !in 200..299) null
        else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        conn.disconnect()
    }
}

private fun parseNominatimPlaceDetail(
    item: JSONObject,
    fallbackTitle: String,
    lat: Double,
    lon: Double,
): SelectedPlaceInfo {
    val namedetails = item.optJSONObject("namedetails")
    val resolvedName = namedetails?.optString("name:ms")?.takeIf { it.isNotBlank() }
        ?: item.optString("name").takeIf { it.isNotBlank() }
        ?: namedetails?.optString("name")?.takeIf { it.isNotBlank() }
        ?: fallbackTitle

    val display = item.optString("display_name", "")
    val fullAddress = display.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals(resolvedName, ignoreCase = true) }
        .joinToString(", ")

    val osmClass = item.optString("class", item.optString("category", ""))
    val osmValue = item.optString("type", "")
    val categoryLabel = formatOsmCategory(osmClass, osmValue, resolvedName)

    val extratags = item.optJSONObject("extratags")
    val openingHours = extratags?.optString("opening_hours")?.takeIf { it.isNotBlank() }
    val phone = (extratags?.optString("phone")?.takeIf { it.isNotBlank() }
        ?: extratags?.optString("contact:phone")?.takeIf { it.isNotBlank() })
    val website = (extratags?.optString("website")?.takeIf { it.isNotBlank() }
        ?: extratags?.optString("contact:website")?.takeIf { it.isNotBlank() })

    val operator = extratags?.optString("operator")?.trim().orEmpty()
    val brand = extratags?.optString("brand")?.trim().orEmpty()
    val opOrBrand = listOfNotNull(
        brand.takeIf { it.isNotEmpty() && !it.equals(resolvedName, ignoreCase = true) }?.let { "Jenama: $it" },
        operator.takeIf { it.isNotEmpty() && !it.equals(brand, ignoreCase = true) }?.let { "Pengendali: $it" },
    ).joinToString(" | ").takeIf { it.isNotBlank() }

    val levelParts = buildList {
        extratags?.optString("level")?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Aras $it") }
        extratags?.optString("building:levels")?.trim()?.takeIf { it.isNotEmpty() }?.let { add("$it tingkat") }
        extratags?.optString("capacity")?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Kapasiti $it") }
    }.joinToString(" | ").takeIf { it.isNotBlank() }

    val facilities = extractFacilitiesSummary(extratags).takeIf { it.isNotBlank() }
    val desc = (extratags?.optString("description:ms")?.takeIf { it.isNotBlank() }
        ?: extratags?.optString("description")?.takeIf { it.isNotBlank() })

    val rawOsmType = item.optString("osm_type").lowercase().takeIf { it in listOf("node", "way", "relation") }
    val rawOsmId = item.optLong("osm_id", 0L).takeIf { it > 0L }

    return SelectedPlaceInfo(
        title = resolvedName,
        categoryLabel = categoryLabel,
        fullAddress = fullAddress,
        latitude = lat,
        longitude = lon,
        osmType = rawOsmType,
        osmId = rawOsmId,
        operatorOrBrand = opOrBrand,
        facilitiesSummary = facilities,
        levelInfo = levelParts,
        openingHours = openingHours,
        phone = phone,
        website = website,
        descriptionNote = desc,
        loadingDetails = false,
    )
}

internal fun formatOsmCategory(osmClass: String, osmValue: String, title: String): String {
    val c = osmClass.lowercase()
    val v = osmValue.lowercase()
    if (v == "place_of_worship" || title.contains("masjid", ignoreCase = true) || title.contains("surau", ignoreCase = true)) {
        return "Masjid / Tempat Ibadat"
    }
    return when {
        v in listOf("mall", "department_store", "supermarket") -> "Pusat Beli-Belah"
        c == "shop" -> "Kedai / Perniagaan"
        v in listOf("hotel", "motel", "guest_house", "hostel") -> "Hotel / Penginapan"
        c == "tourism" -> "Tarikan Pelancong"
        v in listOf("hospital", "clinic", "doctors", "pharmacy") -> "Hospital / Kesihatan"
        v in listOf("school", "university", "college", "kindergarten") -> "Institusi Pendidikan"
        v in listOf("restaurant", "cafe", "fast_food", "food_court") -> "Makan & Minum"
        v in listOf("fuel", "charging_station") -> "Stesen Minyak / Pengecas"
        v in listOf("station", "halt", "subway_entrance", "bus_station") || c == "railway" -> "Stesen Pengangkutan"
        c == "aeroway" || v == "aerodrome" -> "Lapangan Terbang"
        c == "leisure" || v == "park" -> "Taman & Rekreasi"
        c == "office" || v == "commercial" -> "Pejabat / Komersial"
        c == "building" -> "Bangunan"
        c == "highway" -> "Jalan Raya"
        v in listOf("suburb", "neighbourhood", "residential", "city", "town", "village") -> "Kawasan / Petempatan"
        v.isNotBlank() -> v.replace('_', ' ').replaceFirstChar { it.titlecase(Locale.getDefault()) }
        else -> "Lokasi Peta"
    }
}

internal suspend fun fetchAutocompleteSuggestions(
    query: String,
    origin: Location?,
    maxRadiusMeters: Double? = null,
): List<PlaceSuggestion> = coroutineScope {
    val originPt = origin?.let { RoutePoint(it.latitude, it.longitude) }
    val tokens = SearchPrecisionRanker.tokenizeQuery(query)

    val offlineMosqueHits = MalaysiaOfflineMapManager.searchOfflineMosquesByText(
        context = LaluManaAppHolder.appContext,
        query = query,
        origin = originPt,
        limit = 10,
    ).map { m ->
        PlaceSuggestion(
            id = "offm_${m.id}",
            title = m.name,
            subtitle = "Masjid / Surau Offline OSM Malaysia",
            latitude = m.latitude,
            longitude = m.longitude,
            distanceMeters = if (originPt != null) m.distanceMeters.toDouble() else null,
            isMosque = true,
            categoryLabel = "Masjid / Surau Offline OSM",
            fullAddress = "${m.name}, Malaysia",
        )
    }

    val offlineFallback = MalaysiaOfflineGazetteer.search(query, originPt, limit = 8).map { (place, distM) ->
        PlaceSuggestion(
            id = "off_${place.name.hashCode()}",
            title = place.name,
            subtitle = place.stateArea,
            latitude = place.latitude,
            longitude = place.longitude,
            distanceMeters = distM,
            isMosque = place.isMosque,
            categoryLabel = if (place.isMosque) "Masjid Utama Malaysia" else "Bandar / Lokasi Malaysia",
            fullAddress = "${place.name}, ${place.stateArea}, Malaysia",
        )
    }

    val favMatches = FavouritePlacesRepository.searchFavourites(LaluManaAppHolder.appContext, query, originPt, limit = 6).map { (fav, distM) ->
        PlaceSuggestion(
            id = fav.id,
            title = fav.title,
            subtitle = "Kesukaan (${fav.category.labelMs})",
            latitude = fav.latitude,
            longitude = fav.longitude,
            distanceMeters = distM,
            isMosque = fav.category == FavouriteCategory.MOSQUE,
            categoryLabel = "Lokasi Kesukaan",
            fullAddress = fav.addressLine,
        )
    }

    val privateMatches = PrivatePlacesRepository.searchPrivate(LaluManaAppHolder.appContext, query, originPt, limit = 5).map { (priv, distM) ->
        PlaceSuggestion(
            id = priv.id,
            title = priv.title,
            subtitle = listOfNotNull("Peribadi (${priv.category.labelMs})", priv.note.takeIf { it.isNotBlank() }).joinToString(" | "),
            latitude = priv.latitude,
            longitude = priv.longitude,
            distanceMeters = distM,
            isMosque = false,
            categoryLabel = "Lokasi Peribadi",
            fullAddress = priv.addressLine,
        )
    }

    val overpassPoiDeferred = async {
        runCatching { SearchPrecisionRanker.fetchNearbyOverpassPoisIfApplicable(query, originPt, limit = 22, maxRadiusMeters = maxRadiusMeters) }
            .getOrDefault(emptyList())
            .map { hit ->
                PlaceSuggestion(
                    id = hit.id,
                    title = hit.title,
                    subtitle = hit.subtitle,
                    latitude = hit.latitude,
                    longitude = hit.longitude,
                    distanceMeters = hit.distanceMeters,
                    isMosque = hit.isMosque,
                    osmType = hit.osmType,
                    osmId = hit.osmId,
                    categoryLabel = hit.categoryLabel,
                    fullAddress = hit.fullAddress,
                )
            }
    }

    val googleDeferred = async {
        runCatching { GoogleHybridSearchEngine.searchMalaysiaHybrid(LaluManaAppHolder.appContext, query, originPt, limit = 10, maxRadiusMeters = maxRadiusMeters) }
            .getOrDefault(emptyList())
            .map { g ->
                PlaceSuggestion(
                    id = g.id,
                    title = g.title,
                    subtitle = g.subtitle,
                    latitude = g.latitude,
                    longitude = g.longitude,
                    distanceMeters = g.distanceMeters,
                    isMosque = g.isMosque,
                    categoryLabel = g.sourceBadge,
                    fullAddress = g.fullAddress,
                )
            }
    }

    val nominatimDeferred = async {
        val exact = runCatching { queryNominatimSuggestions(query, origin, strictLocalOnly = maxRadiusMeters != null) }.getOrDefault(emptyList())
        if (exact.size >= 4 || tokens.size < 2) {
            exact
        } else {
            val partials = ArrayList<PlaceSuggestion>()
            for (tok in tokens.filter { it.length >= 3 }.take(3)) {
                partials.addAll(runCatching { queryNominatimSuggestions(tok, origin, strictLocalOnly = maxRadiusMeters != null) }.getOrDefault(emptyList()))
            }
            exact + partials
        }
    }

    val photonDeferred = async {
        val exact = runCatching { queryPhotonSuggestions(query, origin) }.getOrDefault(emptyList())
        if (exact.size >= 4 || tokens.size < 2) {
            exact
        } else {
            val partials = ArrayList<PlaceSuggestion>()
            for (tok in tokens.filter { it.length >= 3 }.take(3)) {
                partials.addAll(runCatching { queryPhotonSuggestions(tok, origin) }.getOrDefault(emptyList()))
            }
            exact + partials
        }
    }

    val allCombined = mergeSuggestions(
        primary = overpassPoiDeferred.await() + privateMatches + favMatches + offlineMosqueHits,
        secondary = googleDeferred.await() + nominatimDeferred.await() + photonDeferred.await() + offlineFallback,
        maxPool = 60,
    )
    rankSuggestionsByNearestGeolocation(allCombined, originPt, query, maxRadiusMeters = maxRadiusMeters).take(16)
}

internal fun rankSuggestionsByNearestGeolocation(
    items: List<PlaceSuggestion>,
    origin: RoutePoint?,
    queryText: String,
    maxRadiusMeters: Double? = null,
): List<PlaceSuggestion> {
    if (items.isEmpty()) return items
    val withUpdatedDist = items.map { item ->
        val computedDist = origin?.let {
            haversineMeters(it, RoutePoint(item.latitude, item.longitude)).toDouble()
        } ?: item.distanceMeters
        item.copy(distanceMeters = computedDist)
    }
    return SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
        items = withUpdatedDist,
        origin = origin,
        rawQuery = queryText,
        extractTitle = { it.title },
        extractSubtitle = { it.subtitle },
        extractAddress = { it.fullAddress.orEmpty() },
        extractCategory = { it.categoryLabel.orEmpty() },
        extractPoint = { RoutePoint(it.latitude, it.longitude) },
        maxRadiusMeters = maxRadiusMeters,
    ).take(16)
}

internal fun queryNominatimSuggestions(
    query: String,
    origin: Location?,
    strictLocalOnly: Boolean = false,
): List<PlaceSuggestion> {
    if (origin != null) {
        val localBounded = queryNominatimUrl(query, origin, boundedLocal = true)
        if (strictLocalOnly || localBounded.size >= 4) return localBounded
        return localBounded + queryNominatimUrl(query, origin, boundedLocal = false)
    }
    return queryNominatimUrl(query, null, boundedLocal = false)
}

private fun queryNominatimUrl(query: String, origin: Location?, boundedLocal: Boolean): List<PlaceSuggestion> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val bboxParam = if (origin != null) {
        val span = if (boundedLocal) 0.27 else 0.75
        val minLon = (origin.longitude - span).coerceAtLeast(99.5)
        val maxLon = (origin.longitude + span).coerceAtMost(119.5)
        val minLat = (origin.latitude - span).coerceAtLeast(0.8)
        val maxLat = (origin.latitude + span).coerceAtMost(7.5)
        val boundedFlag = if (boundedLocal) "&bounded=1" else ""
        String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f%s", minLon, maxLat, maxLon, minLat, boundedFlag)
    } else ""
    val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&addressdetails=1&extratags=1&limit=14&countrycodes=my$bboxParam"
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 7000
    connection.readTimeout = 7000
    connection.setRequestProperty("Accept", "application/json")
    connection.setRequestProperty("Accept-Language", "ms,en")
    connection.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
    return try {
        if (connection.responseCode !in 200..299) return emptyList()
        val arr = JSONArray(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val lat = item.optString("lat").toDoubleOrNull() ?: continue
                val lon = item.optString("lon").toDoubleOrNull() ?: continue
                val display = item.optString("display_name", query)
                val segments = display.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val rawName = item.optString("name").trim()
                val title = when {
                    rawName.isNotEmpty() -> rawName
                    segments.size >= 2 && segments[0].all { it.isDigit() || it == '/' || it == '-' } ->
                        "${segments[0]}, ${segments[1]}"
                    segments.isNotEmpty() -> segments[0]
                    else -> query
                }
                val subtitle = segments
                    .filterNot { it.equals(title, ignoreCase = true) || it.equals("Malaysia", ignoreCase = true) }
                    .filterNot { it.length == 5 && it.all(Char::isDigit) }
                    .take(3)
                    .joinToString(", ")
                val fullAddr = segments
                    .filterNot { it.equals(title, ignoreCase = true) }
                    .joinToString(", ")
                val dist = origin?.let {
                    haversineMeters(RoutePoint(it.latitude, it.longitude), RoutePoint(lat, lon)).toDouble()
                }
                val osmClass = item.optString("class")
                val osmValue = item.optString("type")
                val isMosque = osmValue.equals("place_of_worship", ignoreCase = true) ||
                    title.contains("masjid", ignoreCase = true) ||
                    title.contains("surau", ignoreCase = true)
                val osmType = item.optString("osm_type").lowercase().takeIf { it in listOf("node", "way", "relation") }
                val osmId = item.optLong("osm_id", 0L).takeIf { it > 0L }
                val extratags = item.optJSONObject("extratags")

                add(
                    PlaceSuggestion(
                        id = "nom_${item.optLong("place_id", i.toLong())}",
                        title = title,
                        subtitle = subtitle,
                        latitude = lat,
                        longitude = lon,
                        distanceMeters = dist,
                        isMosque = isMosque,
                        osmType = osmType,
                        osmId = osmId,
                        categoryLabel = formatOsmCategory(osmClass, osmValue, title),
                        fullAddress = fullAddr,
                        openingHours = extratags?.optString("opening_hours")?.takeIf { it.isNotBlank() },
                        phone = extratags?.optString("phone")?.takeIf { it.isNotBlank() }
                            ?: extratags?.optString("contact:phone")?.takeIf { it.isNotBlank() },
                        website = extratags?.optString("website")?.takeIf { it.isNotBlank() }
                            ?: extratags?.optString("contact:website")?.takeIf { it.isNotBlank() },
                    )
                )
            }
        }
    } finally {
        connection.disconnect()
    }
}

internal fun queryPhotonSuggestions(query: String, origin: Location?): List<PlaceSuggestion> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val bias = origin?.let {
        String.format(Locale.US, "&lat=%.5f&lon=%.5f", it.latitude, it.longitude)
    }.orEmpty()
    val url = "https://photon.komoot.io/api/?q=$encoded&limit=8&bbox=99.5,0.8,119.5,7.5$bias"
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 6000
    connection.readTimeout = 6000
    connection.setRequestProperty("Accept", "application/json")
    connection.setRequestProperty("User-Agent", "LaluMana/4.0.0 Android")
    return try {
        if (connection.responseCode !in 200..299) return emptyList()
        val root = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        val features = root.optJSONArray("features") ?: return emptyList()
        buildList {
            for (i in 0 until features.length()) {
                val feat = features.getJSONObject(i)
                val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue

                val props = feat.optJSONObject("properties") ?: continue
                val countryCode = props.optString("countrycode")
                if (countryCode.isNotEmpty() && !countryCode.equals("MY", ignoreCase = true)) continue

                val name = props.optString("name").trim()
                val house = props.optString("housenumber").trim()
                val street = props.optString("street").trim()
                val postcode = props.optString("postcode").trim()
                val district = props.optString("district").trim().ifEmpty { props.optString("locality").trim() }
                val city = props.optString("city").trim()
                val state = props.optString("state").trim()

                val streetLabel = listOf(house, street).filter { it.isNotEmpty() }.joinToString(" ")
                val title = name.ifEmpty { streetLabel.ifEmpty { district.ifEmpty { city } } }
                if (title.isEmpty()) continue

                val subtitleParts = listOf(streetLabel, district, city, state)
                    .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
                    .distinct()
                    .take(3)
                val fullAddressParts = listOf(streetLabel, district, postcode, city, state)
                    .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
                    .distinct()
                val dist = origin?.let {
                    haversineMeters(RoutePoint(it.latitude, it.longitude), RoutePoint(lat, lon)).toDouble()
                }
                val osmKey = props.optString("osm_key")
                val osmVal = props.optString("osm_value")
                val osmTypeFull = when (props.optString("osm_type").uppercase()) {
                    "N" -> "node"
                    "W" -> "way"
                    "R" -> "relation"
                    else -> null
                }
                val osmId = props.optLong("osm_id", 0L).takeIf { it > 0L }
                val isMosque = osmVal.equals("place_of_worship", ignoreCase = true) ||
                    title.contains("masjid", ignoreCase = true) ||
                    title.contains("surau", ignoreCase = true)
                add(
                    PlaceSuggestion(
                        id = "pho_${osmId ?: i}_$i",
                        title = title,
                        subtitle = subtitleParts.joinToString(", "),
                        latitude = lat,
                        longitude = lon,
                        distanceMeters = dist,
                        isMosque = isMosque,
                        osmType = osmTypeFull,
                        osmId = osmId,
                        categoryLabel = formatOsmCategory(osmKey, osmVal, title),
                        fullAddress = fullAddressParts.joinToString(", "),
                    )
                )
            }
        }
    } finally {
        connection.disconnect()
    }
}

internal fun mergeSuggestions(
    primary: List<PlaceSuggestion>,
    secondary: List<PlaceSuggestion>,
    maxPool: Int = 48,
): List<PlaceSuggestion> {
    val result = ArrayList<PlaceSuggestion>(maxPool)
    for (candidate in (primary + secondary)) {
        if (candidate.title.trim().equals("Malaysia", ignoreCase = true)) continue
        val isDuplicate = result.any { existing ->
            existing.title.equals(candidate.title, ignoreCase = true) &&
                haversineMeters(
                    RoutePoint(existing.latitude, existing.longitude),
                    RoutePoint(candidate.latitude, candidate.longitude),
                ) < 220f
        }
        if (!isDuplicate) {
            result.add(candidate)
            if (result.size >= maxPool) break
        }
    }
    return result
}

internal fun haversineMeters(a: RoutePoint, b: RoutePoint): Float {
    val radius = 6_371_000.0
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val deltaLat = lat2 - lat1
    val deltaLon = Math.toRadians(b.longitude - a.longitude)
    val h = kotlin.math.sin(deltaLat / 2) * kotlin.math.sin(deltaLat / 2) +
        kotlin.math.cos(lat1) * kotlin.math.cos(lat2) * kotlin.math.sin(deltaLon / 2) * kotlin.math.sin(deltaLon / 2)
    return (2 * radius * kotlin.math.asin(kotlin.math.sqrt(h))).toFloat()
}

internal fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m" else "%.1f km".format(meters / 1000.0)

internal fun formatDuration(seconds: Double): String {
    val minutes = (seconds / 60).toInt().coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} hr ${minutes % 60} min"
}

internal fun hasLocation(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

internal fun lastLocation(context: Context): Location? = runCatching {
    if (!hasLocation(context)) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
    listOf("gps", "network", "passive").mapNotNull(manager::getLastKnownLocation).maxByOrNull { it.time }
}.getOrNull()
