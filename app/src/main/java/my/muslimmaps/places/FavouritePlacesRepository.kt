package my.muslimmaps.places

import android.content.Context
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

enum class FavouriteCategory(
    val id: String,
    val labelMs: String,
    val badgeSymbol: String,
) {
    ROUTINE("ROUTINE", "Rutin Harian", "R"),
    MOSQUE("MOSQUE", "Masjid / Surau", "M"),
    FAMILY("FAMILY", "Keluarga / Rumah", "K"),
    WORK_STUDY("WORK_STUDY", "Kerja / Sekolah", "P"),
    FOOD_SHOP("FOOD_SHOP", "Makan / Kedai", "F");

    companion object {
        fun fromId(id: String?): FavouriteCategory =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ROUTINE
    }
}

data class FavouritePlaceEntry(
    val id: String,
    val title: String,
    val addressLine: String,
    val category: FavouriteCategory,
    val latitude: Double,
    val longitude: Double,
    val visitCount: Int = 1,
    val createdAtMs: Long = System.currentTimeMillis(),
)

object FavouritePlacesRepository {
    const val PREFS_NAME = "lalumana_favourite_places"
    private const val KEY_FAVS = "favourites_json"
    private const val MAX_FAVS = 200

    fun readAll(context: Context): List<FavouritePlaceEntry> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAVS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    val lat = o.optDouble("lat", Double.NaN)
                    val lon = o.optDouble("lon", Double.NaN)
                    if (title.isEmpty() || !lat.isFinite() || !lon.isFinite()) continue
                    add(
                        FavouritePlaceEntry(
                            id = o.optString("id").ifBlank { "fav_$i" },
                            title = title,
                            addressLine = o.optString("address", ""),
                            category = FavouriteCategory.fromId(o.optString("cat")),
                            latitude = lat,
                            longitude = lon,
                            visitCount = o.optInt("visits", 1).coerceAtLeast(1),
                            createdAtMs = o.optLong("createdMs", 0L),
                        )
                    )
                }
            }.sortedWith(compareByDescending<FavouritePlaceEntry> { it.visitCount }.thenByDescending { it.createdAtMs })
        }.getOrDefault(emptyList())
    }

    fun findMatchingFavourite(context: Context, latitude: Double, longitude: Double): FavouritePlaceEntry? {
        val pt = RoutePoint(latitude, longitude)
        return readAll(context).firstOrNull {
            GeoMath.distanceMeters(pt, RoutePoint(it.latitude, it.longitude)) <= 85.0
        }
    }

    fun isRoutineOrFavouriteDestination(context: Context, latitude: Double, longitude: Double): Boolean {
        if (findMatchingFavourite(context, latitude, longitude) != null) return true
        val pt = RoutePoint(latitude, longitude)
        val matchesTopSlots = QuickTagRepository.readAll(context).values.any { tag ->
            val tLat = tag.latitude
            val tLon = tag.longitude
            tag.isConfigured && tLat != null && tLon != null &&
                GeoMath.distanceMeters(pt, RoutePoint(tLat, tLon)) <= 120.0
        }
        if (matchesTopSlots) return true
        return QuickTagRepository.readAllTempatKebiasaan(context).any { tk ->
            GeoMath.distanceMeters(pt, RoutePoint(tk.latitude, tk.longitude)) <= 120.0
        }
    }

    fun addOrUpdate(
        context: Context,
        title: String,
        addressLine: String,
        latitude: Double,
        longitude: Double,
        category: FavouriteCategory = inferCategory(title),
    ): List<FavouritePlaceEntry> {
        val cleanTitle = title.trim().ifBlank { "Lokasi Kesukaan" }
        val current = readAll(context).toMutableList()
        val pt = RoutePoint(latitude, longitude)
        val idx = current.indexOfFirst {
            GeoMath.distanceMeters(pt, RoutePoint(it.latitude, it.longitude)) <= 85.0 ||
                it.title.equals(cleanTitle, ignoreCase = true)
        }
        val entry = if (idx >= 0) {
            val old = current.removeAt(idx)
            old.copy(
                title = cleanTitle,
                addressLine = addressLine.trim().ifBlank { old.addressLine },
                category = category,
                latitude = latitude,
                longitude = longitude,
                visitCount = old.visitCount + 1,
            )
        } else {
            FavouritePlaceEntry(
                id = "fav_${UUID.randomUUID().toString().take(8)}",
                title = cleanTitle,
                addressLine = addressLine.trim(),
                category = category,
                latitude = latitude,
                longitude = longitude,
                visitCount = 1,
                createdAtMs = System.currentTimeMillis(),
            )
        }
        val updated = (listOf(entry) + current).take(MAX_FAVS)
        saveAll(context, updated)
        return updated
    }

    fun incrementVisitIfSaved(context: Context, latitude: Double, longitude: Double) {
        val current = readAll(context).toMutableList()
        val pt = RoutePoint(latitude, longitude)
        val idx = current.indexOfFirst { GeoMath.distanceMeters(pt, RoutePoint(it.latitude, it.longitude)) <= 120.0 }
        if (idx >= 0) {
            val old = current[idx]
            current[idx] = old.copy(visitCount = old.visitCount + 1)
            saveAll(context, current)
        }
    }

    fun removeById(context: Context, id: String): List<FavouritePlaceEntry> {
        val filtered = readAll(context).filterNot { it.id == id }
        saveAll(context, filtered)
        return filtered
    }

    fun readAllSortedByNearest(context: Context, origin: RoutePoint?): List<Pair<FavouritePlaceEntry, Double?>> {
        val all = readAll(context)
        if (origin == null) return all.map { it to null }
        return all.map { fav ->
            fav to GeoMath.distanceMeters(origin, RoutePoint(fav.latitude, fav.longitude))
        }.sortedBy { it.second ?: Double.MAX_VALUE }
    }

    fun searchFavourites(
        context: Context,
        query: String,
        origin: RoutePoint?,
        limit: Int = 8,
    ): List<Pair<FavouritePlaceEntry, Double?>> {
        val q = query.trim().lowercase(Locale.US)
        val all = readAll(context)
        if (all.isEmpty()) return emptyList()
        if (q.isEmpty()) {
            return readAllSortedByNearest(context, origin).take(limit)
        }
        val tokens = SearchPrecisionRanker.tokenizeQuery(q)
        val filtered = all.filter { fav ->
            val combined = "${fav.title} ${fav.addressLine} ${fav.category.labelMs}".lowercase(Locale.US)
            combined.contains(q) || (tokens.isNotEmpty() && tokens.any { tok -> combined.contains(tok) })
        }
        val ranked = SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
            items = filtered,
            origin = origin,
            rawQuery = q,
            extractTitle = { it.title },
            extractSubtitle = { it.category.labelMs },
            extractAddress = { it.addressLine },
            extractPoint = { RoutePoint(it.latitude, it.longitude) },
        ).take(limit)
        return ranked.map { fav ->
            val d = origin?.let { GeoMath.distanceMeters(it, RoutePoint(fav.latitude, fav.longitude)) }
            fav to d
        }
    }

    fun inferCategory(name: String): FavouriteCategory {
        val low = name.lowercase(Locale.US)
        return when {
            low.contains("masjid") || low.contains("surau") || low.contains("musolla") -> FavouriteCategory.MOSQUE
            low.contains("rumah") || low.contains("kampung") || low.contains("ibu") || low.contains("ayah") -> FavouriteCategory.FAMILY
            low.contains("pejabat") || low.contains("sekolah") || low.contains("universiti") || low.contains("kementerian") -> FavouriteCategory.WORK_STUDY
            low.contains("restoran") || low.contains("warung") || low.contains("nasi") || low.contains("cafe") || low.contains("kedai") -> FavouriteCategory.FOOD_SHOP
            else -> FavouriteCategory.ROUTINE
        }
    }

    fun exportJsonArray(context: Context): JSONArray {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAVS, "[]")
        return runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    }

    fun importJsonArray(context: Context, arr: JSONArray?) {
        if (arr == null) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAVS, arr.toString())
            .apply()
    }

    private fun saveAll(context: Context, list: List<FavouritePlaceEntry>) {
        val arr = JSONArray()
        for (f in list) {
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("title", f.title)
                    .put("address", f.addressLine)
                    .put("cat", f.category.id)
                    .put("lat", f.latitude)
                    .put("lon", f.longitude)
                    .put("visits", f.visitCount)
                    .put("createdMs", f.createdAtMs)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAVS, arr.toString())
            .apply()
    }
}
