package my.muslimmaps.places

import android.content.Context
import org.json.JSONObject

enum class QuickTagSlot(
    val id: String,
    val defaultTitle: String,
    val hintAddress: String,
) {
    HOME("HOME", "Rumah (Home)", "Tetapkan alamat rumah anda"),
    OFFICE("OFFICE", "Pejabat (Office)", "Tetapkan alamat pejabat / tempat kerja"),
    FAVORITE("FAVORITE", "Tempat Kebiasaan", "Tetapkan lokasi yang sering dituju");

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

object QuickTagRepository {
    private const val PREFS_NAME = "lalumana_quick_tags"

    fun readAll(context: Context): Map<QuickTagSlot, SavedQuickTag> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val out = LinkedHashMap<QuickTagSlot, SavedQuickTag>()
        for (slot in QuickTagSlot.entries) {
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
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("slot_${slot.id}")
            .apply()
        return readAll(context)
    }
}
