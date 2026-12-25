package my.muslimmaps.places

import android.content.Context
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

enum class PrivatePlaceCategory(
    val id: String,
    val labelMs: String,
) {
    FAMILY_HOME("FAMILY_HOME", "Keluarga / Kampung"),
    LAND_ASSET("LAND_ASSET", "Tanah / Kebun / Aset"),
    WORK_CLIENT("WORK_CLIENT", "Kerja / Klien"),
    SECRET_SPOT("SECRET_SPOT", "Lokasi Khas / Port"),
    OTHER_PRIVATE("OTHER_PRIVATE", "Persendirian Lain");

    companion object {
        fun fromId(id: String?): PrivatePlaceCategory =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OTHER_PRIVATE
    }
}

data class PrivatePlaceEntry(
    val id: String,
    val title: String,
    val note: String,
    val addressLine: String,
    val category: PrivatePlaceCategory,
    val latitude: Double,
    val longitude: Double,
    val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Storan Lokasi Peribadi (Persendirian) pada peranti sahaja:
 * - TIDAK pernah dimuat naik ke Supabase, GitHub atau OpenStreetMap.
 * - Sesuai untuk menyimpan koordinat rumah kampung, kebun, tapak projek atau lokasi persendirian
 *   yang ditanda melalui paparan Satelit / Pin Manual.
 */
object PrivatePlacesRepository {
    const val PREFS_NAME = "lalumana_private_places"
    private const val KEY_PRIVATE_LIST = "private_places_json"
    private const val KEY_SHOW_ON_MAP = "show_private_pins_on_map"
    private const val MAX_PRIVATE = 250

    fun isShowOnMapEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_ON_MAP, true)

    fun setShowOnMapEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_ON_MAP, enabled)
            .apply()
    }

    fun readAll(context: Context): List<PrivatePlaceEntry> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PRIVATE_LIST, null)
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
                        PrivatePlaceEntry(
                            id = o.optString("id").ifBlank { "priv_$i" },
                            title = title,
                            note = o.optString("note", ""),
                            addressLine = o.optString("address", ""),
                            category = PrivatePlaceCategory.fromId(o.optString("cat")),
                            latitude = lat,
                            longitude = lon,
                            createdAtMs = o.optLong("createdMs", 0L),
                        )
                    )
                }
            }.sortedByDescending { it.createdAtMs }
        }.getOrDefault(emptyList())
    }

    fun findMatchingPrivate(context: Context, latitude: Double, longitude: Double): PrivatePlaceEntry? {
        val pt = RoutePoint(latitude, longitude)
        return readAll(context).firstOrNull {
            GeoMath.distanceMeters(pt, RoutePoint(it.latitude, it.longitude)) <= 65.0
        }
    }

    fun addOrUpdate(
        context: Context,
        title: String,
        note: String,
        addressLine: String,
        latitude: Double,
        longitude: Double,
        category: PrivatePlaceCategory = PrivatePlaceCategory.OTHER_PRIVATE,
    ): List<PrivatePlaceEntry> {
        val cleanTitle = title.trim().ifBlank { "Lokasi Peribadi" }
        val current = readAll(context).toMutableList()
        val pt = RoutePoint(latitude, longitude)
        val idx = current.indexOfFirst {
            GeoMath.distanceMeters(pt, RoutePoint(it.latitude, it.longitude)) <= 45.0 ||
                it.title.equals(cleanTitle, ignoreCase = true)
        }
        val entry = if (idx >= 0) {
            val old = current.removeAt(idx)
            old.copy(
                title = cleanTitle,
                note = note.trim().ifBlank { old.note },
                addressLine = addressLine.trim().ifBlank { old.addressLine },
                category = category,
                latitude = latitude,
                longitude = longitude,
            )
        } else {
            PrivatePlaceEntry(
                id = "priv_${UUID.randomUUID().toString().take(8)}",
                title = cleanTitle,
                note = note.trim(),
                addressLine = addressLine.trim(),
                category = category,
                latitude = latitude,
                longitude = longitude,
                createdAtMs = System.currentTimeMillis(),
            )
        }
        val updated = (listOf(entry) + current).take(MAX_PRIVATE)
        saveAll(context, updated)
        return updated
    }

    fun removeById(context: Context, id: String): List<PrivatePlaceEntry> {
        val filtered = readAll(context).filterNot { it.id == id }
        saveAll(context, filtered)
        return filtered
    }

    fun searchPrivate(
        context: Context,
        query: String,
        origin: RoutePoint?,
        limit: Int = 5,
    ): List<Pair<PrivatePlaceEntry, Double?>> {
        val q = query.trim().lowercase(Locale.US)
        val all = readAll(context)
        if (all.isEmpty()) return emptyList()
        if (q.isEmpty()) {
            return all.map { entry ->
                entry to origin?.let { GeoMath.distanceMeters(it, RoutePoint(entry.latitude, entry.longitude)) }
            }.take(limit)
        }
        val tokens = SearchPrecisionRanker.tokenizeQuery(q)
        val filtered = all.filter { p ->
            val combined = "${p.title} ${p.note} ${p.addressLine} ${p.category.labelMs}".lowercase(Locale.US)
            combined.contains(q) || (tokens.isNotEmpty() && tokens.any { tok -> combined.contains(tok) })
        }
        val ranked = SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
            items = filtered,
            origin = origin,
            rawQuery = q,
            extractTitle = { it.title },
            extractSubtitle = { p -> listOfNotNull(p.category.labelMs, p.note.takeIf { it.isNotBlank() }).joinToString(" · ") },
            extractAddress = { it.addressLine },
            extractPoint = { RoutePoint(it.latitude, it.longitude) },
        ).take(limit)
        return ranked.map { p ->
            p to origin?.let { GeoMath.distanceMeters(it, RoutePoint(p.latitude, p.longitude)) }
        }
    }

    fun exportJsonArray(context: Context): JSONArray {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PRIVATE_LIST, "[]")
        return runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    }

    fun importJsonArray(context: Context, arr: JSONArray?) {
        if (arr == null) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRIVATE_LIST, arr.toString())
            .apply()
    }

    private fun saveAll(context: Context, list: List<PrivatePlaceEntry>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("title", p.title)
                    .put("note", p.note)
                    .put("address", p.addressLine)
                    .put("cat", p.category.id)
                    .put("lat", p.latitude)
                    .put("lon", p.longitude)
                    .put("createdMs", p.createdAtMs)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRIVATE_LIST, arr.toString())
            .apply()
    }
}
