package my.muslimmaps.report

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class RoadHazardSubType(
    val id: String,
    val labelMs: String,
    val ttlMinutesOverride: Int? = null,
    val permanentUntilRepaired: Boolean = false,
) {
    HOLE(
        id = "HOLE",
        labelMs = "Lubang",
        ttlMinutesOverride = null,
        permanentUntilRepaired = true,
    ),
    OBJECT(
        id = "OBJECT",
        labelMs = "Objek",
        ttlMinutesOverride = 90,
        permanentUntilRepaired = false,
    ),
    ANIMAL(
        id = "ANIMAL",
        labelMs = "Haiwan",
        ttlMinutesOverride = 90,
        permanentUntilRepaired = false,
    ),
    SPEED_TRAP_VISIBLE(
        id = "SPEED_TRAP_VISIBLE",
        labelMs = "Nyata",
        ttlMinutesOverride = 90,
        permanentUntilRepaired = false,
    ),
    SPEED_TRAP_HIDDEN(
        id = "SPEED_TRAP_HIDDEN",
        labelMs = "Menyorok",
        ttlMinutesOverride = 90,
        permanentUntilRepaired = false,
    ),
}

enum class RoadHazardType(
    val id: String,
    val titleMs: String,
    val subtitleMs: String,
    val pastelFillHex: Long,
    val pastelBorderHex: Long,
    val ttlMinutes: Int,
    val requiresMandatoryReroute: Boolean,
    val menuOrder: Int,
) {
    ACCIDENT(
        id = "ACCIDENT",
        titleMs = "Kemalangan",
        subtitleMs = "Kemalangan / lorong terhalang",
        pastelFillHex = 0xFFFFEDD5,
        pastelBorderHex = 0xFFC2410C,
        ttlMinutes = 120,
        requiresMandatoryReroute = false,
        menuOrder = 1,
    ),
    VEHICLE_ON_SHOULDER(
        id = "VEHICLE_ON_SHOULDER",
        titleMs = "Kenderaan di Bahu Jalan",
        subtitleMs = "Kereta rosak / berhenti di lorong kecemasan",
        pastelFillHex = 0xFFFEF3C7,
        pastelBorderHex = 0xFFB45309,
        ttlMinutes = 60,
        requiresMandatoryReroute = false,
        menuOrder = 2,
    ),
    ROAD_HAZARD_OBSTACLE(
        id = "ROAD_HAZARD_OBSTACLE",
        titleMs = "Jalan Rosak / Halangan",
        subtitleMs = "Lubang, Objek, Haiwan",
        pastelFillHex = 0xFFFFF7ED,
        pastelBorderHex = 0xFF9A3412,
        ttlMinutes = 90,
        requiresMandatoryReroute = false,
        menuOrder = 3,
    ),
    POLICE_SPEED_TRAP(
        id = "POLICE_SPEED_TRAP",
        titleMs = "Polis Speed Trap",
        subtitleMs = "Nyata & Menyorok",
        pastelFillHex = 0xFFE0F2FE,
        pastelBorderHex = 0xFF1D4ED8,
        ttlMinutes = 90,
        requiresMandatoryReroute = false,
        menuOrder = 4,
    ),
    ROAD_CLOSED(
        id = "ROAD_CLOSED",
        titleMs = "Jalan Tutup",
        subtitleMs = "Laluan ditutup (Jarang berlaku)",
        pastelFillHex = 0xFFFFE4E6,
        pastelBorderHex = 0xFFBE123C,
        ttlMinutes = 360,
        requiresMandatoryReroute = true,
        menuOrder = 5,
    ),
    NATURAL_DISASTER(
        id = "NATURAL_DISASTER",
        titleMs = "Bencana Alam",
        subtitleMs = "Banjir / tanah runtuh (Jarang berlaku)",
        pastelFillHex = 0xFFE0F7FA,
        pastelBorderHex = 0xFF0E7490,
        ttlMinutes = 360,
        requiresMandatoryReroute = true,
        menuOrder = 6,
    );

    fun subTypes(): List<RoadHazardSubType> = when (this) {
        ROAD_HAZARD_OBSTACLE -> listOf(
            RoadHazardSubType.HOLE,
            RoadHazardSubType.OBJECT,
            RoadHazardSubType.ANIMAL,
        )
        POLICE_SPEED_TRAP -> listOf(
            RoadHazardSubType.SPEED_TRAP_VISIBLE,
            RoadHazardSubType.SPEED_TRAP_HIDDEN,
        )
        else -> emptyList()
    }

    companion object {
        val orderedForMenu: List<RoadHazardType>
            get() = entries.sortedBy { it.menuOrder }

        fun fromRawType(raw: String?): RoadHazardType? {
            if (raw.isNullOrBlank()) return null
            val upper = raw.trim().uppercase()
            if (upper == "GHOST" || upper == "HANTU") return null
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.titleMs.equals(raw, ignoreCase = true) }
                ?.let { return it }
            val lower = raw.lowercase()
            return when {
                "tutup" in lower || "closed" in lower -> ROAD_CLOSED
                "banjir" in lower || "runtuh" in lower || "bencana" in lower || "disaster" in lower -> NATURAL_DISASTER
                "bahu" in lower || "shoulder" in lower -> VEHICLE_ON_SHOULDER
                "kemalangan" in lower || "accident" in lower -> ACCIDENT
                "polis" in lower || "speed" in lower || "trap" in lower -> POLICE_SPEED_TRAP
                "lubang" in lower || "besi" in lower || "objek" in lower || "haiwan" in lower || "hazard" in lower -> ROAD_HAZARD_OBSTACLE
                else -> ROAD_HAZARD_OBSTACLE
            }
        }
    }
}

data class CommunityRoadReport(
    val id: String,
    val hazardType: RoadHazardType,
    val subType: RoadHazardSubType?,
    val latitude: Double,
    val longitude: Double,
    val createdAt: Long,
    val expiresAt: Long,
)

object CommunityHazardRepository {
    private const val PREFS_NAME = "community_traffic_v35"
    private const val KEY_REPORTS = "reports_json"

    fun submitReport(
        context: Context,
        hazardType: RoadHazardType,
        subType: RoadHazardSubType?,
        latitude: Double,
        longitude: Double,
    ): CommunityRoadReport {
        val now = System.currentTimeMillis()
        val ttlMin = subType?.ttlMinutesOverride ?: hazardType.ttlMinutes
        val expires = if (subType?.permanentUntilRepaired == true) {
            now + (365L * 24L * 3600_000L)
        } else {
            now + (ttlMin * 60_000L)
        }
        val fresh = CommunityRoadReport(
            id = UUID.randomUUID().toString(),
            hazardType = hazardType,
            subType = subType,
            latitude = latitude,
            longitude = longitude,
            createdAt = now,
            expiresAt = expires,
        )
        val existing = readActiveReports(context).toMutableList().apply { add(0, fresh) }
        saveReports(context, existing.take(100))
        return fresh
    }

    fun readActiveReports(context: Context): List<CommunityRoadReport> {
        val now = System.currentTimeMillis()
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REPORTS, "[]")
            .orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val exp = o.optLong("expires", 0L)
                    if (exp <= now) continue
                    val type = RoadHazardType.fromRawType(o.optString("hazardId")) ?: continue
                    val subId = o.optString("subTypeId", "")
                    val sub = RoadHazardSubType.entries.firstOrNull { it.id == subId }
                    add(
                        CommunityRoadReport(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            hazardType = type,
                            subType = sub,
                            latitude = o.optDouble("lat", 0.0),
                            longitude = o.optDouble("lon", 0.0),
                            createdAt = o.optLong("created", now),
                            expiresAt = exp,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveReports(context: Context, reports: List<CommunityRoadReport>) {
        val arr = JSONArray()
        for (r in reports) {
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("hazardId", r.hazardType.id)
                    .put("subTypeId", r.subType?.id ?: "")
                    .put("lat", r.latitude)
                    .put("lon", r.longitude)
                    .put("created", r.createdAt)
                    .put("expires", r.expiresAt)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REPORTS, arr.toString())
            .apply()
    }
}
