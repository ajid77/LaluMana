package my.muslimmaps.places

import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import java.util.Locale

data class HybridPlaceCandidate(
    val id: String,
    val title: String,
    val subtitle: String,
    val fullAddress: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double?,
    val isMosque: Boolean = false,
    val sourceBadge: String = "OSM",
)

object SearchPrecisionRanker {
    private val STOP_TOKENS = setOf("di", "ke", "dan", "atau", "the", "of", "in", "at", "my", "malaysia")

    fun tokenizeQuery(rawQuery: String): List<String> {
        return rawQuery
            .lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_TOKENS }
            .distinct()
    }

    fun <T> rankByKeywordAndNearestCoordinate(
        items: List<T>,
        origin: RoutePoint?,
        rawQuery: String,
        extractPoint: (T) -> RoutePoint,
    ): List<T> {
        val tokens = tokenizeQuery(rawQuery)
        if (origin == null) return items
        return items.sortedBy { item ->
            val d = GeoMath.distanceMeters(origin, extractPoint(item))
            if (tokens.isEmpty()) d else d * 0.95
        }
    }
}
