package my.muslimmaps.report

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class RoadHazardType(
    val id: String,
    val titleMs: String,
    val subtitleMs: String,
    val badgeColorHex: String,
    val ttlMinutes: Int,
    val requiresMandatoryReroute: Boolean,
    val priorityRank: Int,
) {
    ROAD_CLOSED(
        id = "ROAD_CLOSED",
        titleMs = "Jalan Tutup",
        subtitleMs = "Laluan ditutup sepenuhnya / lencongan wajib",
        badgeColorHex = "#B71C1C",
        ttlMinutes = 360,
        requiresMandatoryReroute = true,
        priorityRank = 1,
    ),
    LANDSLIDE(
        id = "LANDSLIDE",
        titleMs = "Tanah Runtuh",
        subtitleMs = "Cerun runtuh menghalang jalan raya",
        badgeColorHex = "#6D4C41",
        ttlMinutes = 360,
        requiresMandatoryReroute = true,
        priorityRank = 2,
    ),
    FLOOD(
        id = "FLOOD",
        titleMs = "Banjir",
        subtitleMs = "Air naik / banjir kilat di atas jalan",
        badgeColorHex = "#0277BD",
        ttlMinutes = 240,
        requiresMandatoryReroute = true,
        priorityRank = 3,
    ),
    ACCIDENT(
        id = "ACCIDENT",
        titleMs = "Kemalangan",
        subtitleMs = "Kemalangan kenderaan / lorong terhalang",
        badgeColorHex = "#D84315",
        ttlMinutes = 120,
        requiresMandatoryReroute = false,
        priorityRank = 4,
    ),
    POLICE_SPEED_TRAP(
        id = "POLICE_SPEED_TRAP",
        titleMs = "Polis Speed Trap",
        subtitleMs = "Perangkap had laju / sekatan jalan raya",
        badgeColorHex = "#1565C0",
        ttlMinutes = 90,
        requiresMandatoryReroute = false,
        priorityRank = 5,
    ),
    OBJECT_ON_ROAD(
        id = "OBJECT_ON_ROAD",
        titleMs = "Objek di Jalanan",
        subtitleMs = "Tayar pecah, kayu, batu atau serpihan bahaya",
        badgeColorHex = "#EF6C00",
        ttlMinutes = 90,
        requiresMandatoryReroute = false,
        priorityRank = 6,
    ),
    DEAD_ANIMAL(
        id = "DEAD_ANIMAL",
        titleMs = "Haiwan Mati",
        subtitleMs = "Bangkai haiwan di atas lorong memandu",
        badgeColorHex = "#5D4037",
        ttlMinutes = 90,
        requiresMandatoryReroute = false,
        priorityRank = 7,
    ),
    GHOST(
        id = "GHOST",
        titleMs = "Hantu",
        subtitleMs = "Kawasan sunyi / penampakan misteri waktu malam",
        badgeColorHex = "#6A1B9A",
        ttlMinutes = 60,
        requiresMandatoryReroute = false,
        priorityRank = 8,
    );

    companion object {
        val orderedByPriority: List<RoadHazardType>
            get() = entries.sortedBy { it.priorityRank }

        fun fromRawType(raw: String?): RoadHazardType {
            if (raw.isNullOrBlank()) return OBJECT_ON_ROAD
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.titleMs.equals(raw, ignoreCase = true) }
                ?.let { return it }
            val lower = raw.lowercase()
            return when {
                "tutup" in lower || "closure" in lower -> ROAD_CLOSED
                "runtuh" in lower || "landslide" in lower -> LANDSLIDE
                "banjir" in lower || "flood" in lower -> FLOOD
                "kemalangan" in lower || "crash" in lower || "accident" in lower -> ACCIDENT
                "polis" in lower || "speed" in lower || "trap" in lower -> POLICE_SPEED_TRAP
                "haiwan" in lower || "animal" in lower -> DEAD_ANIMAL
                "hantu" in lower || "ghost" in lower -> GHOST
                else -> OBJECT_ON_ROAD
            }
        }
    }
}

data class CommunityRoadReport(
    val id: String,
    val hazardType: RoadHazardType,
    val latitude: Double,
    val longitude: Double,
    val createdAt: Long,
    val expiresAt: Long,
    val reporterTag: String = "Komuniti LaluMana?",
)

object CommunityHazardRepository {
    private const val PREFS_NAME = "community_traffic"
    private const val KEY_REPORTS = "reports_json"

    fun readActiveReports(context: Context): List<CommunityRoadReport> {
        val now = System.currentTimeMillis()
        val rawJson = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REPORTS, "[]") ?: "[]"

        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val expires = obj.optLong("expires", 0L)
                    if (expires <= now) continue
                    val typeStr = obj.optString("hazardId").ifBlank { obj.optString("type") }
                    add(
                        CommunityRoadReport(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            hazardType = RoadHazardType.fromRawType(typeStr),
                            latitude = obj.optDouble("lat", 0.0),
                            longitude = obj.optDouble("lon", 0.0),
                            createdAt = obj.optLong("created", now),
                            expiresAt = expires,
                            reporterTag = obj.optString("reporter", "Komuniti LaluMana?"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun submitReport(
        context: Context,
        hazardType: RoadHazardType,
        latitude: Double,
        longitude: Double,
    ): List<CommunityRoadReport> {
        val now = System.currentTimeMillis()
        val ttlMs = hazardType.ttlMinutes * 60_000L
        val fresh = CommunityRoadReport(
            id = UUID.randomUUID().toString(),
            hazardType = hazardType,
            latitude = latitude,
            longitude = longitude,
            createdAt = now,
            expiresAt = now + ttlMs,
            reporterTag = "Pemandu LaluMana?",
        )
        val updated = readActiveReports(context).filter { it.expiresAt > now } + fresh
        saveReports(context, updated)
        return updated
    }

    fun saveReports(context: Context, reports: List<CommunityRoadReport>) {
        val now = System.currentTimeMillis()
        val active = reports.filter { it.expiresAt > now }
        val array = JSONArray()
        active.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("hazardId", item.hazardType.id)
                    .put("type", item.hazardType.titleMs)
                    .put("lat", item.latitude)
                    .put("lon", item.longitude)
                    .put("created", item.createdAt)
                    .put("expires", item.expiresAt)
                    .put("reporter", item.reporterTag)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REPORTS, array.toString())
            .apply()
    }
}
