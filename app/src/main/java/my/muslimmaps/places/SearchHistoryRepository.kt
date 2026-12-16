package my.muslimmaps.places

import android.content.Context
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class SearchHistoryEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val isMosque: Boolean,
    val lastUsedEpochMs: Long,
    val useCount: Int,
)

object SearchHistoryRepository {
    const val PREFS_NAME = "lalumana_search_history"
    private const val KEY_ITEMS = "history_items_json"
    private const val MAX_ITEMS = 60

    fun readAll(context: Context): List<SearchHistoryEntry> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    val lat = o.optDouble("lat", Double.NaN)
                    val lon = o.optDouble("lon", Double.NaN)
                    if (title.isEmpty() || !lat.isFinite() || !lon.isFinite()) continue
                    add(
                        SearchHistoryEntry(
                            id = o.optString("id").ifBlank { "hist_${title.lowercase(Locale.US).hashCode()}" },
                            title = title,
                            subtitle = o.optString("subtitle", ""),
                            latitude = lat,
                            longitude = lon,
                            isMosque = o.optBoolean("isMosque", false),
                            lastUsedEpochMs = o.optLong("lastUsedMs", 0L),
                            useCount = o.optInt("useCount", 1).coerceAtLeast(1),
                        )
                    )
                }
            }.sortedWith(compareByDescending<SearchHistoryEntry> { it.lastUsedEpochMs }.thenByDescending { it.useCount })
        }.getOrDefault(emptyList())
    }

    fun recordSelection(
        context: Context,
        title: String,
        subtitle: String,
        latitude: Double,
        longitude: Double,
        isMosque: Boolean = false,
    ): List<SearchHistoryEntry> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || cleanTitle == "Pin Pilihan" || cleanTitle == "Pin Geo") {
            return readAll(context)
        }
        val existing = readAll(context).toMutableList()
        val now = System.currentTimeMillis()
        val cleanSub = subtitle.removePrefix("Sejarah Carian | ").removePrefix("Sejarah | ").trim()
        val matchIdx = existing.indexOfFirst {
            it.title.equals(cleanTitle, ignoreCase = true) ||
                GeoMath.distanceMeters(RoutePoint(it.latitude, it.longitude), RoutePoint(latitude, longitude)) < 65.0
        }
        val updatedEntry = if (matchIdx >= 0) {
            val old = existing.removeAt(matchIdx)
            old.copy(
                title = cleanTitle,
                subtitle = cleanSub.ifBlank { old.subtitle },
                latitude = latitude,
                longitude = longitude,
                isMosque = isMosque || old.isMosque,
                lastUsedEpochMs = now,
                useCount = old.useCount + 1,
            )
        } else {
            SearchHistoryEntry(
                id = "hist_${cleanTitle.lowercase(Locale.US).hashCode()}_${(latitude * 1000).toInt()}",
                title = cleanTitle,
                subtitle = cleanSub,
                latitude = latitude,
                longitude = longitude,
                isMosque = isMosque || cleanTitle.contains("masjid", true) || cleanTitle.contains("surau", true),
                lastUsedEpochMs = now,
                useCount = 1,
            )
        }
        val finalItems = (listOf(updatedEntry) + existing).take(MAX_ITEMS)
        saveAll(context, finalItems)
        return finalItems
    }

    fun matchForTyping(
        context: Context,
        typedQuery: String,
        origin: RoutePoint?,
        limit: Int = 8,
    ): List<Pair<SearchHistoryEntry, Double?>> {
        val q = typedQuery.trim().lowercase(Locale.US)
        val all = readAll(context)
        if (all.isEmpty()) return emptyList()
        val tokens = SearchPrecisionRanker.tokenizeQuery(q)

        val candidates = if (q.isEmpty()) {
            all
        } else {
            all.filter { item ->
                val tLow = item.title.lowercase(Locale.US)
                val sLow = item.subtitle.lowercase(Locale.US)
                val wordStarts = tLow.split(" ", ",", "-", "/").any { it.startsWith(q) }
                val directHit = tLow.startsWith(q) || wordStarts || tLow.contains(q) || (q.length >= 2 && sLow.contains(q))
                val partialTokenHit = tokens.isNotEmpty() && tokens.any { tok -> tLow.contains(tok) || sLow.contains(tok) }
                directHit || partialTokenHit
            }
        }

        val ranked = SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
            items = candidates,
            origin = origin,
            rawQuery = q,
            extractTitle = { it.title },
            extractSubtitle = { it.subtitle },
            extractPoint = { RoutePoint(it.latitude, it.longitude) },
        ).take(limit)

        return ranked.map { entry ->
            val dist = origin?.let { GeoMath.distanceMeters(it, RoutePoint(entry.latitude, entry.longitude)) }
            entry to dist
        }
    }

    fun clearAll(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ITEMS)
            .apply()
    }

    fun exportJsonArray(context: Context): JSONArray {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS, "[]")
        return runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    }

    fun importJsonArray(context: Context, arr: JSONArray?) {
        if (arr == null) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }

    private fun saveAll(context: Context, list: List<SearchHistoryEntry>) {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("subtitle", item.subtitle)
                    .put("lat", item.latitude)
                    .put("lon", item.longitude)
                    .put("isMosque", item.isMosque)
                    .put("lastUsedMs", item.lastUsedEpochMs)
                    .put("useCount", item.useCount)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }
}
