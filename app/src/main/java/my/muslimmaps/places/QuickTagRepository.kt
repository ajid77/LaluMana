package my.muslimmaps.places

import android.content.Context
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class QuickTagSlot(
    val id: String,
    val defaultTitle: String,
    val hintAddress: String,
) {
    HOME("HOME", "Rumah (Home)", "Tetapkan alamat rumah anda"),
    OFFICE("OFFICE", "Pejabat (Office)", "Tetapkan alamat pejabat / tempat kerja"),
    FAVORITE("FAVORITE", "Tempat Kebiasaan", "Senarai lokasi kebiasaan harian tanpa had");

    companion object {
        fun fromId(id: String?): QuickTagSlot =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: HOME
    }
}

data class SavedQuickTag(
    val slot: QuickTagSlot,
    val customLabel: String,
    val addressLine: String,
    val latitude: Double?,
    val longitude: Double?,
) {
    val isConfigured: Boolean
        get() = latitude != null && longitude != null && (latitude != 0.0 || longitude != 0.0)
}

data class TempatKebiasaanEntry(
    val id: String,
    val label: String,
    val addressLine: String,
    val latitude: Double,
    val longitude: Double,
    val useCount: Int = 1,
    val createdAtMs: Long = System.currentTimeMillis(),
)

object QuickTagRepository {
    const val PREFS_NAME = "lalumana_quick_tags"
    private const val KEY_KEBIASAAN_LIST = "tempat_kebiasaan_multi_json"
    private const val KEY_MIGRATED_SINGLE_FAV = "migrated_legacy_fav_v25"

    fun readAll(context: Context): Map<QuickTagSlot, SavedQuickTag> {
        ensureLegacyFavoriteMigrated(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val out = LinkedHashMap<QuickTagSlot, SavedQuickTag>()
        val kebiasaanList = readAllTempatKebiasaan(context)

        for (slot in QuickTagSlot.entries) {
            if (slot == QuickTagSlot.FAVORITE) {
                val top = kebiasaanList.firstOrNull()
                out[slot] = if (top != null) {
                    SavedQuickTag(
                        slot = slot,
                        customLabel = if (kebiasaanList.size > 1) "${top.label} (+${kebiasaanList.size - 1})" else top.label,
                        addressLine = top.addressLine,
                        latitude = top.latitude,
                        longitude = top.longitude,
                    )
                } else {
                    SavedQuickTag(slot, slot.defaultTitle, "", null, null)
                }
                continue
            }

            val raw = prefs.getString("slot_${slot.id}", null)
            val parsed = if (!raw.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(raw)
                    val hasCoords = obj.optBoolean("configured", false)
                    SavedQuickTag(
                        slot = slot,
                        customLabel = obj.optString("label", slot.defaultTitle).ifBlank { slot.defaultTitle },
                        addressLine = obj.optString("address", ""),
                        latitude = if (hasCoords) obj.optDouble("lat") else null,
                        longitude = if (hasCoords) obj.optDouble("lon") else null,
                    )
                }.getOrNull()
            } else null

            out[slot] = parsed ?: SavedQuickTag(
                slot = slot,
                customLabel = slot.defaultTitle,
                addressLine = "",
                latitude = null,
                longitude = null,
            )
        }
        return out
    }

    fun saveTag(
        context: Context,
        slot: QuickTagSlot,
        customLabel: String,
        addressLine: String,
        latitude: Double,
        longitude: Double,
    ): Map<QuickTagSlot, SavedQuickTag> {
        if (slot == QuickTagSlot.FAVORITE) {
            addOrUpdateTempatKebiasaan(
                context = context,
                label = customLabel.trim().ifBlank { "Tempat Kebiasaan" },
                addressLine = addressLine,
                latitude = latitude,
                longitude = longitude,
            )
            return readAll(context)
        }
        val obj = JSONObject()
            .put("configured", true)
            .put("label", customLabel.trim().ifBlank { slot.defaultTitle })
            .put("address", addressLine.trim())
            .put("lat", latitude)
            .put("lon", longitude)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("slot_${slot.id}", obj.toString())
            .apply()
        return readAll(context)
    }

    fun clearTag(context: Context, slot: QuickTagSlot): Map<QuickTagSlot, SavedQuickTag> {
        val ed = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (slot == QuickTagSlot.FAVORITE) {
            ed.remove(KEY_KEBIASAAN_LIST).remove("slot_FAVORITE").apply()
        } else {
            ed.remove("slot_${slot.id}").apply()
        }
        return readAll(context)
    }

    private fun ensureLegacyFavoriteMigrated(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_MIGRATED_SINGLE_FAV, false)) return
        val legacyRaw = prefs.getString("slot_FAVORITE", null)
        if (!legacyRaw.isNullOrBlank()) {
            runCatching {
                val obj = JSONObject(legacyRaw)
                if (obj.optBoolean("configured", false)) {
                    val la = obj.optDouble("lat", Double.NaN)
                    val lo = obj.optDouble("lon", Double.NaN)
                    if (la.isFinite() && lo.isFinite()) {
                        val arr = JSONArray().put(
                            JSONObject()
                                .put("id", "tk_legacy")
                                .put("label", obj.optString("label", "Tempat Kebiasaan").ifBlank { "Tempat Kebiasaan" })
                                .put("address", obj.optString("address", ""))
                                .put("lat", la)
                                .put("lon", lo)
                                .put("useCount", 1)
                                .put("createdMs", System.currentTimeMillis())
                        )
                        prefs.edit().putString(KEY_KEBIASAAN_LIST, arr.toString()).apply()
                    }
                }
            }
        }
        prefs.edit().putBoolean(KEY_MIGRATED_SINGLE_FAV, true).apply()
    }

    fun readAllTempatKebiasaan(context: Context): List<TempatKebiasaanEntry> {
        ensureLegacyFavoriteMigrated(context)
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_KEBIASAAN_LIST, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val lbl = o.optString("label").trim()
                    val la = o.optDouble("lat", Double.NaN)
                    val lo = o.optDouble("lon", Double.NaN)
                    if (lbl.isEmpty() || !la.isFinite() || !lo.isFinite()) continue
                    add(
                        TempatKebiasaanEntry(
                            id = o.optString("id").ifBlank { "tk_$i" },
                            label = lbl,
                            addressLine = o.optString("address", ""),
                            latitude = la,
                            longitude = lo,
                            useCount = o.optInt("useCount", 1).coerceAtLeast(1),
                            createdAtMs = o.optLong("createdMs", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addOrUpdateTempatKebiasaan(
        context: Context,
        label: String,
        addressLine: String,
        latitude: Double,
        longitude: Double,
        existingId: String? = null,
    ): List<TempatKebiasaanEntry> {
        val cleanLabel = label.trim().ifBlank { "Tempat Kebiasaan" }
        val current = readAllTempatKebiasaan(context).toMutableList()
        val pt = RoutePoint(latitude, longitude)
        val idx = current.indexOfFirst {
            (existingId != null && it.id == existingId) ||
                it.label.equals(cleanLabel, ignoreCase = true) ||
                GeoMath.distanceMeters(pt, RoutePoint(it.latitude, it.longitude)) <= 60.0
        }
        val entry = if (idx >= 0) {
            val old = current.removeAt(idx)
            old.copy(
                label = cleanLabel,
                addressLine = addressLine.trim().ifBlank { old.addressLine },
                latitude = latitude,
                longitude = longitude,
                useCount = old.useCount + 1,
            )
        } else {
            TempatKebiasaanEntry(
                id = "tk_${UUID.randomUUID().toString().take(8)}",
                label = cleanLabel,
                addressLine = addressLine.trim(),
                latitude = latitude,
                longitude = longitude,
                useCount = 1,
                createdAtMs = System.currentTimeMillis(),
            )
        }
        val updated = listOf(entry) + current
        saveTempatKebiasaanList(context, updated)
        return updated
    }

    fun removeTempatKebiasaan(context: Context, id: String): List<TempatKebiasaanEntry> {
        val updated = readAllTempatKebiasaan(context).filterNot { it.id == id }
        saveTempatKebiasaanList(context, updated)
        return updated
    }

    private fun saveTempatKebiasaanList(context: Context, list: List<TempatKebiasaanEntry>) {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("label", item.label)
                    .put("address", item.addressLine)
                    .put("lat", item.latitude)
                    .put("lon", item.longitude)
                    .put("useCount", item.useCount)
                    .put("createdMs", item.createdAtMs)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MIGRATED_SINGLE_FAV, true)
            .putString(KEY_KEBIASAAN_LIST, arr.toString())
            .apply()
    }

    fun exportExplicitBackupObject(context: Context): JSONObject {
        val tags = readAll(context)
        val home = tags[QuickTagSlot.HOME]
        val office = tags[QuickTagSlot.OFFICE]
        val out = JSONObject()
        if (home != null && home.isConfigured) {
            out.put("home", JSONObject().put("label", home.customLabel).put("address", home.addressLine).put("lat", home.latitude).put("lon", home.longitude))
        }
        if (office != null && office.isConfigured) {
            out.put("office", JSONObject().put("label", office.customLabel).put("address", office.addressLine).put("lat", office.latitude).put("lon", office.longitude))
        }
        val tkArr = JSONArray()
        readAllTempatKebiasaan(context).forEach { tk ->
            tkArr.put(
                JSONObject()
                    .put("id", tk.id)
                    .put("label", tk.label)
                    .put("address", tk.addressLine)
                    .put("lat", tk.latitude)
                    .put("lon", tk.longitude)
                    .put("useCount", tk.useCount)
                    .put("createdMs", tk.createdAtMs)
            )
        }
        out.put("tempatKebiasaanList", tkArr)
        return out
    }

    fun importExplicitBackupObject(context: Context, obj: JSONObject?) {
        if (obj == null) return
        obj.optJSONObject("home")?.let { h ->
            val la = h.optDouble("lat", Double.NaN)
            val lo = h.optDouble("lon", Double.NaN)
            if (la.isFinite() && lo.isFinite()) {
                saveTag(context, QuickTagSlot.HOME, h.optString("label", "Rumah (Home)"), h.optString("address", ""), la, lo)
            }
        }
        obj.optJSONObject("office")?.let { o ->
            val la = o.optDouble("lat", Double.NaN)
            val lo = o.optDouble("lon", Double.NaN)
            if (la.isFinite() && lo.isFinite()) {
                saveTag(context, QuickTagSlot.OFFICE, o.optString("label", "Pejabat (Office)"), o.optString("address", ""), la, lo)
            }
        }
        obj.optJSONArray("tempatKebiasaanList")?.let { arr ->
            if (arr.length() > 0) {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_MIGRATED_SINGLE_FAV, true)
                    .putString(KEY_KEBIASAAN_LIST, arr.toString())
                    .apply()
            }
        }
    }
}
