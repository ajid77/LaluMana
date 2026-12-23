package my.muslimmaps.report

import android.content.Context
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.safety.SafetyAlertCategory
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

enum class HazardSubOption(
    val id: String,
    val shortTitleMs: String,
    val fullTitleMs: String,
    val badgeColorHex: String,
    val ttlMinutes: Int,
    val isPermanentUntilFixed: Boolean = false,
) {
    POTHOLE(
        id = "POTHOLE",
        shortTitleMs = "Lubang",
        fullTitleMs = "Jalan Rosak: Lubang / Mendap",
        badgeColorHex = "#9A3412",
        ttlMinutes = 720,
        isPermanentUntilFixed = true,
    ),
    OBJECT(
        id = "OBJECT",
        shortTitleMs = "Objek",
        fullTitleMs = "Halangan: Objek di Jalanan",
        badgeColorHex = "#C2410C",
        ttlMinutes = 90,
        isPermanentUntilFixed = false,
    ),
    ANIMAL(
        id = "ANIMAL",
        shortTitleMs = "Haiwan",
        fullTitleMs = "Halangan: Haiwan di Jalanan",
        badgeColorHex = "#78350F",
        ttlMinutes = 90,
        isPermanentUntilFixed = false,
    ),
    POLICE_VISIBLE(
        id = "POLICE_VISIBLE",
        shortTitleMs = "Nyata",
        fullTitleMs = "Polis Speed Trap (Nyata)",
        badgeColorHex = "#1D4ED8",
        ttlMinutes = 90,
        isPermanentUntilFixed = false,
    ),
    POLICE_HIDDEN(
        id = "POLICE_HIDDEN",
        shortTitleMs = "Menyorok",
        fullTitleMs = "Polis Speed Trap (Menyorok)",
        badgeColorHex = "#4338CA",
        ttlMinutes = 90,
        isPermanentUntilFixed = false,
    );

    companion object {
        fun fromIdOrNull(raw: String?): HazardSubOption? {
            if (raw.isNullOrBlank()) return null
            entries.firstOrNull {
                it.id.equals(raw, ignoreCase = true) ||
                    it.shortTitleMs.equals(raw, ignoreCase = true) ||
                    it.fullTitleMs.equals(raw, ignoreCase = true)
            }?.let { return it }
            val low = raw.lowercase(Locale.US)
            return when {
                "lubang" in low || "pothole" in low || "mendap" in low || "besi" in low -> POTHOLE
                "haiwan" in low || "animal" in low -> ANIMAL
                "objek" in low || "object" in low || "tayar" in low -> OBJECT
                "sorok" in low || "sembunyi" in low || "hidden" in low -> POLICE_HIDDEN
                "nyata" in low || "visible" in low -> POLICE_VISIBLE
                else -> null
            }
        }
    }
}

enum class RoadHazardType(
    val id: String,
    val titleMs: String,
    val subtitleMs: String,
    val badgeColorHex: String,
    val pastelSurfaceHex: String,
    val pastelBorderHex: String,
    val ttlMinutes: Int,
    val requiresMandatoryReroute: Boolean,
    val menuOrder: Int,
    val priorityRank: Int,
) {
    ACCIDENT(
        id = "ACCIDENT",
        titleMs = "Kemalangan",
        subtitleMs = "Kemalangan kenderaan / lorong terhalang",
        badgeColorHex = "#D97706",
        pastelSurfaceHex = "#FFF1E6",
        pastelBorderHex = "#C2410C",
        ttlMinutes = 120,
        requiresMandatoryReroute = false,
        menuOrder = 1,
        priorityRank = 3,
    ),
    VEHICLE_ON_SHOULDER(
        id = "VEHICLE_ON_SHOULDER",
        titleMs = "Kenderaan di Bahu Jalan",
        subtitleMs = "Kereta rosak / berhenti di lorong kecemasan",
        badgeColorHex = "#B45309",
        pastelSurfaceHex = "#FEF3C7",
        pastelBorderHex = "#B45309",
        ttlMinutes = 60,
        requiresMandatoryReroute = false,
        menuOrder = 2,
        priorityRank = 4,
    ),
    ROAD_HAZARD_OBSTACLE(
        id = "ROAD_HAZARD_OBSTACLE",
        titleMs = "Jalan Rosak / Halangan",
        subtitleMs = "Lubang (kekal), objek atau haiwan di lorong",
        badgeColorHex = "#C2410C",
        pastelSurfaceHex = "#FFF7ED",
        pastelBorderHex = "#9A3412",
        ttlMinutes = 90,
        requiresMandatoryReroute = false,
        menuOrder = 3,
        priorityRank = 5,
    ),
    POLICE_SPEED_TRAP(
        id = "POLICE_SPEED_TRAP",
        titleMs = "Polis Speed Trap",
        subtitleMs = "Nyata (kelihatan jelas) atau Menyorok (terlindung)",
        badgeColorHex = "#1D4ED8",
        pastelSurfaceHex = "#EFF6FF",
        pastelBorderHex = "#1E40AF",
        ttlMinutes = 90,
        requiresMandatoryReroute = false,
        menuOrder = 4,
        priorityRank = 6,
    ),
    ROAD_CLOSED(
        id = "ROAD_CLOSED",
        titleMs = "Jalan Tutup",
        subtitleMs = "Laluan ditutup sepenuhnya / lencongan wajib",
        badgeColorHex = "#B91C1C",
        pastelSurfaceHex = "#FFE4E6",
        pastelBorderHex = "#BE123C",
        ttlMinutes = 360,
        requiresMandatoryReroute = true,
        menuOrder = 5,
        priorityRank = 1,
    ),
    NATURAL_DISASTER(
        id = "NATURAL_DISASTER",
        titleMs = "Bencana Alam",
        subtitleMs = "Banjir kilat, tanah runtuh atau pokok tumbang",
        badgeColorHex = "#0369A1",
        pastelSurfaceHex = "#E0F2FE",
        pastelBorderHex = "#0369A1",
        ttlMinutes = 360,
        requiresMandatoryReroute = true,
        menuOrder = 6,
        priorityRank = 2,
    ),
    ROAD_WORKS(
        id = "ROAD_WORKS",
        titleMs = "Kerja Pembaikan Jalan",
        subtitleMs = "Kerja penyelenggaraan atau pembaikan sedang dijalankan",
        badgeColorHex = "#7C3AED",
        pastelSurfaceHex = "#F3E8FF",
        pastelBorderHex = "#7E22CE",
        ttlMinutes = 240,
        requiresMandatoryReroute = false,
        menuOrder = 7,
        priorityRank = 7,
    );

    val subOptions: List<HazardSubOption>
        get() = when (this) {
            ROAD_HAZARD_OBSTACLE -> listOf(
                HazardSubOption.POTHOLE,
                HazardSubOption.OBJECT,
                HazardSubOption.ANIMAL,
            )
            POLICE_SPEED_TRAP -> listOf(
                HazardSubOption.POLICE_VISIBLE,
                HazardSubOption.POLICE_HIDDEN,
            )
            else -> emptyList()
        }

    companion object {
        val orderedForMenu: List<RoadHazardType>
            get() = entries.sortedBy { it.menuOrder }

        val orderedByPriority: List<RoadHazardType>
            get() = orderedForMenu

        fun isRemovedLegacyType(raw: String?): Boolean {
            if (raw.isNullOrBlank()) return false
            val low = raw.lowercase(Locale.US)
            return "ghost" in low || "hantu" in low
        }

        fun fromRawType(raw: String?): RoadHazardType {
            if (raw.isNullOrBlank()) return ROAD_HAZARD_OBSTACLE
            entries.firstOrNull {
                it.id.equals(raw, ignoreCase = true) || it.titleMs.equals(raw, ignoreCase = true)
            }?.let { return it }
            val lower = raw.lowercase(Locale.US)
            return when {
                "tutup" in lower || "closure" in lower || "road_closed" in lower -> ROAD_CLOSED
                "bencana" in lower || "runtuh" in lower || "landslide" in lower || "banjir" in lower || "flood" in lower -> NATURAL_DISASTER
                "pembaikan" in lower || "road_works" in lower || "road works" in lower -> ROAD_WORKS
                "kemalangan" in lower || "crash" in lower || "accident" in lower -> ACCIDENT
                "bahu" in lower || "shoulder" in lower || "berhenti" in lower -> VEHICLE_ON_SHOULDER
                "polis" in lower || "speed" in lower || "trap" in lower -> POLICE_SPEED_TRAP
                else -> ROAD_HAZARD_OBSTACLE
            }
        }

        fun inferLegacySubOption(rawType: String?, rawSub: String?): HazardSubOption? {
            HazardSubOption.fromIdOrNull(rawSub)?.let { return it }
            return HazardSubOption.fromIdOrNull(rawType)
        }
    }
}

data class CommunityRoadReport(
    val id: String,
    val hazardType: RoadHazardType,
    val subOption: HazardSubOption? = null,
    val latitude: Double,
    val longitude: Double,
    val createdAt: Long,
    val expiresAt: Long,
    val reporterTag: String = "Komuniti LaluMana?",
    val yesVotes: Int = 0,
    val noVotes: Int = 0,
    val bearingDegrees: Float? = null,
) {
    val displayTitleMs: String
        get() = subOption?.fullTitleMs ?: hazardType.titleMs

    val effectiveBadgeColorHex: String
        get() = subOption?.badgeColorHex ?: hazardType.badgeColorHex
}

object CommunityHazardRepository {
    private const val PREFS_NAME = "community_traffic"
    private const val KEY_REPORTS = "reports_json"
    private const val KEY_REMOTE_REPORTS = "remote_reports_json"

    fun readActiveReports(context: Context): List<CommunityRoadReport> {
        val now = System.currentTimeMillis()
        val rawJson = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REPORTS, "[]") ?: "[]"

        val byId = LinkedHashMap<String, CommunityRoadReport>()
        val published = MalaysiaSafetyAlertRepository.loadPublishedCommunityRoadReports(context)
        val remoteRaw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REMOTE_REPORTS, "[]") ?: "[]"
        listOf(published, runCatching { JSONArray(remoteRaw) }.getOrDefault(JSONArray()), runCatching { JSONArray(rawJson) }.getOrDefault(JSONArray())).forEach { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val expires = obj.optLong("expires", 0L)
                if (expires <= now) continue
                val typeStr = obj.optString("hazardId").ifBlank { obj.optString("type") }
                if (RoadHazardType.isRemovedLegacyType(typeStr)) continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                byId[id] = CommunityRoadReport(
                    id = id,
                    hazardType = RoadHazardType.fromRawType(typeStr),
                    subOption = RoadHazardType.inferLegacySubOption(typeStr, obj.optString("subOptionId")),
                    latitude = obj.optDouble("lat", 0.0),
                    longitude = obj.optDouble("lon", 0.0),
                    createdAt = obj.optLong("created", now),
                    expiresAt = expires,
                    reporterTag = obj.optString("reporter", "Komuniti LaluMana?"),
                    yesVotes = obj.optInt("yesVotes", 0),
                    noVotes = obj.optInt("noVotes", 0),
                    bearingDegrees = if (obj.has("bearingDegrees") && !obj.isNull("bearingDegrees")) {
                        obj.optDouble("bearingDegrees").takeIf { it.isFinite() }?.toFloat()
                    } else null,
                )
            }
        }
        return byId.values.toList()
    }

    fun readLocalReportsForContribution(context: Context): List<JSONObject> {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REPORTS, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optLong("expires", 0L) > System.currentTimeMillis()) add(JSONObject(o.toString()))
            }
        }
    }

    fun isLocalReport(context: Context, reportId: String): Boolean =
        readLocalReportsForContribution(context).any { it.optString("id") == reportId }

    fun saveRemoteReports(context: Context, reports: List<CommunityRoadReport>) {
        val arr = JSONArray()
        reports.forEach { item ->
            val obj = JSONObject()
                .put("id", item.id)
                .put("hazardId", item.hazardType.id)
                .put("subOptionId", item.subOption?.id.orEmpty())
                .put("lat", item.latitude)
                .put("lon", item.longitude)
                .put("created", item.createdAt)
                .put("expires", item.expiresAt)
                .put("reporter", item.reporterTag)
                .put("yesVotes", item.yesVotes)
                .put("noVotes", item.noVotes)
            item.bearingDegrees?.takeIf { it.isFinite() }?.let { brg ->
                obj.put("bearingDegrees", brg.toDouble())
            }
            arr.put(obj)
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_REMOTE_REPORTS, arr.toString()).apply()
    }

    fun submitReport(
        context: Context,
        hazardType: RoadHazardType,
        latitude: Double,
        longitude: Double,
        subOption: HazardSubOption? = null,
        bearingDegrees: Float? = null,
    ): List<CommunityRoadReport> {
        val now = System.currentTimeMillis()
        val effectiveTtlMinutes = subOption?.ttlMinutes ?: hazardType.ttlMinutes
        val ttlMs = effectiveTtlMinutes * 60_000L

        if (subOption == HazardSubOption.POTHOLE) {
            runCatching {
                val pt = RoutePoint(latitude, longitude)
                val existingNearby = MalaysiaSafetyAlertRepository.loadAllActiveAlerts(context).any { a ->
                    a.category == SafetyAlertCategory.POTHOLE &&
                        GeoMath.distanceMeters(pt, RoutePoint(a.latitude, a.longitude)) <= 65.0
                }
                if (!existingNearby) {
                    val snap = GuidanceState.snapshot
                    val roadLabel = snap.currentSpeedLimitRoadLabel
                        .ifBlank { snap.route?.summaryRoad.orEmpty() }
                        .ifBlank { "Jalan Dilaporkan Pemandu" }
                    MalaysiaSafetyAlertRepository.addUserSafetyAlert(
                        context = context,
                        category = SafetyAlertCategory.POTHOLE,
                        title = "Jalan Berlubang / Mendap",
                        roadName = roadLabel,
                        latitude = latitude,
                        longitude = longitude,
                        speedLimitKmh = snap.currentSpeedLimitKmh.takeIf { it > 0 },
                        bearingDeg = (bearingDegrees ?: snap.bearingDegrees).toInt(),
                    )
                }
            }
        }

        val fresh = CommunityRoadReport(
            id = UUID.randomUUID().toString(),
            hazardType = hazardType,
            subOption = subOption,
            latitude = latitude,
            longitude = longitude,
            createdAt = now,
            expiresAt = now + ttlMs,
            reporterTag = "Pemandu LaluMana?",
            bearingDegrees = bearingDegrees?.let { (it + 360f) % 360f },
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
            val obj = JSONObject()
                .put("id", item.id)
                .put("hazardId", item.hazardType.id)
                .put("subOptionId", item.subOption?.id.orEmpty())
                .put("type", item.displayTitleMs)
                .put("lat", item.latitude)
                .put("lon", item.longitude)
                .put("created", item.createdAt)
                .put("expires", item.expiresAt)
                .put("reporter", item.reporterTag)
                .put("yesVotes", item.yesVotes)
                .put("noVotes", item.noVotes)
            item.bearingDegrees?.takeIf { it.isFinite() }?.let { brg ->
                obj.put("bearingDegrees", brg.toDouble())
            }
            array.put(obj)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REPORTS, array.toString())
            .apply()
    }
}
