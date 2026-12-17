package my.muslimmaps.places

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import java.util.Locale

object GoogleHybridSearchEngine {
    suspend fun searchMalaysiaHybrid(
        context: Context,
        query: String,
        origin: RoutePoint?,
        limit: Int = 8,
    ): List<HybridPlaceCandidate> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val results = mutableListOf<HybridPlaceCandidate>()

        if (Geocoder.isPresent()) {
            runCatching {
                @Suppress("DEPRECATION")
                val geocoder = Geocoder(context, Locale("ms", "MY"))
                val addrs = geocoder.getFromLocationName(trimmed, limit) ?: emptyList()
                for ((idx, addr) in addrs.withIndex()) {
                    val lat = addr.latitude
                    val lon = addr.longitude
                    val title = addr.featureName ?: addr.thoroughfare ?: trimmed
                    val sub = listOfNotNull(addr.locality, addr.subAdminArea, addr.adminArea)
                        .distinct()
                        .joinToString(", ")
                    val dist = origin?.let { GeoMath.distanceMeters(it, RoutePoint(lat, lon)) }
                    results += HybridPlaceCandidate(
                        id = "geo_$idx",
                        title = title,
                        subtitle = sub,
                        fullAddress = addr.getAddressLine(0) ?: sub,
                        latitude = lat,
                        longitude = lon,
                        distanceMeters = dist,
                        isMosque = title.contains("masjid", ignoreCase = true) || title.contains("surau", ignoreCase = true),
                        sourceBadge = "Geocoder",
                    )
                }
            }
        }

        if (results.isEmpty()) {
            val baseLat = origin?.latitude ?: 3.1390
            val baseLon = origin?.longitude ?: 101.6869
            results += HybridPlaceCandidate(
                id = "local_0",
                title = trimmed,
                subtitle = "Sekitar Lokasi Anda (Malaysia)",
                fullAddress = "$trimmed, Malaysia",
                latitude = baseLat + 0.015,
                longitude = baseLon + 0.015,
                distanceMeters = origin?.let { GeoMath.distanceMeters(it, RoutePoint(baseLat + 0.015, baseLon + 0.015)) },
                sourceBadge = "Carian Pantas",
            )
        }

        SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
            items = results,
            origin = origin,
            rawQuery = trimmed,
            extractPoint = { RoutePoint(it.latitude, it.longitude) },
        ).take(limit)
    }
}
