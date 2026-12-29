package my.muslimmaps.safety

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.report.CommunityHazardRepository
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

enum class SafetyAlertCategory(
    val id: String,
    val titleMs: String,
    val shortBadge: String,
    val badgeColorHex: String,
    val voicePromptEn: String,
    val isPersistent: Boolean = true,
) {
    AWAS_AES(
        id = "AWAS_AES",
        titleMs = "Kamera Had Laju AWAS / AES",
        shortBadge = "AWAS / AES",
        badgeColorHex = "#B91C1C",
        voicePromptEn = "Caution. AWAS speed camera ahead.",
        isPersistent = true,
    ),
    POTHOLE(
        id = "POTHOLE",
        titleMs = "Jalan Berlobang",
        shortBadge = "Jalan Berlobang",
        badgeColorHex = "#7C2D12",
        voicePromptEn = "Caution. Pothole reported ahead. Watch the road.",
        isPersistent = true,
    ),
    FLOOD_PRONE_RAIN(
        id = "FLOOD_PRONE_RAIN",
        titleMs = "Zon Mudah Banjir Bila Hujan",
        shortBadge = "Risiko Banjir Hujan",
        badgeColorHex = "#0369A1",
        voicePromptEn = "Caution. Rain flood-prone road zone ahead.",
        isPersistent = true,
    ),
    POLICE_OPS_ZONE(
        id = "POLICE_OPS_ZONE",
        titleMs = "Zon Lazim Operasi Polis / Speed Trap",
        shortBadge = "Zon Operasi",
        badgeColorHex = "#1D4ED8",
        voicePromptEn = "Caution. Common police speed check zone ahead.",
        isPersistent = true,
    ),
    ACCIDENT_BLACKSPOT(
        id = "ACCIDENT_BLACKSPOT",
        titleMs = "Kawasan Kerap Kemalangan (Blackspot)",
        shortBadge = "Zon Kemalangan",
        badgeColorHex = "#D97706",
        voicePromptEn = "Caution. High accident blackspot zone ahead. Drive carefully.",
        isPersistent = true,
    ),
    RED_LIGHT_CAMERA(
        id = "RED_LIGHT_CAMERA",
        titleMs = "Kamera Lampu Isyarat Merah",
        shortBadge = "Kamera Lampu Merah",
        badgeColorHex = "#6A1B9A",
        voicePromptEn = "Caution. Red light traffic camera ahead.",
        isPersistent = true,
    ),
    TRAFFIC_CAMERA(
        id = "TRAFFIC_CAMERA",
        titleMs = "Kamera Pemantauan Trafik",
        shortBadge = "Kamera Trafik",
        badgeColorHex = "#1565C0",
        voicePromptEn = "Traffic monitoring camera ahead.",
        isPersistent = true,
    );

    companion object {
        fun fromId(raw: String?): SafetyAlertCategory =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AWAS_AES
    }
}

data class MalaysiaSafetyAlertPoint(
    val id: String,
    val category: SafetyAlertCategory,
    val title: String,
    val highwayOrRoad: String,
    val latitude: Double,
    val longitude: Double,
    val speedLimitKmh: Int?,
    val bearingDeg: Int,
    val bidirectional: Boolean,
    val yesVotes: Int,
    val noVotes: Int,
    val conditionTag: String = "ALWAYS",
    val isUserAdded: Boolean = false,
) {
    val confidencePercent: Int
        get() {
            val total = (yesVotes + noVotes).coerceAtLeast(1)
            return ((yesVotes * 100) / total).coerceIn(10, 100)
        }
}

data class ApproachingSafetyAlertBanner(
    val alert: MalaysiaSafetyAlertPoint,
    val distanceAheadMeters: Int,
)

data class SafetyVerificationPrompt(
    val alert: MalaysiaSafetyAlertPoint,
    val expiresAtElapsedMs: Long,
)

data class CommunitySpeedLimitOverride(
    val cellKey: String,
    val latitude: Double,
    val longitude: Double,
    val roadLabel: String,
    val limitKmh: Int,
    val createdAtMs: Long,
)

object MalaysiaSafetyAlertRepository {
    private const val ASSET_FILE = "community_alerts_malaysia.json"
    private const val REMOTE_SYNC_FILENAME = "remote_synced_alerts_malaysia.json"
    private const val PREFS_SAFETY = "lalumana_safety_v2"
    private const val KEY_USER_ALERTS = "user_added_alerts_json"
    private const val KEY_VOTES = "user_alert_votes_json"
    private const val KEY_SPEED_OVERRIDES = "user_speed_limit_overrides_json"
    private const val KEY_LAST_GITHUB_SYNC_MS = "last_github_alerts_sync_ms"

    private const val GITHUB_RAW_ALERTS_URL =
        "https://raw.githubusercontent.com/ajid77/LaluMana/main/community_alerts_malaysia.json"
    private const val GITHUB_NEW_ISSUE_URL =
        "https://github.com/ajid77/LaluMana/issues/new"

    @Volatile
    private var cachedCombinedAlerts: List<MalaysiaSafetyAlertPoint>? = null

    @Volatile
    private var cachedSpeedOverrides: Map<String, CommunitySpeedLimitOverride>? = null

    fun cellKeyForSpeed(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.3f,%.3f", lat, lon)

    fun loadAllActiveAlerts(context: Context): List<MalaysiaSafetyAlertPoint> {
        cachedCombinedAlerts?.let { return it }
        synchronized(this) {
            cachedCombinedAlerts?.let { return it }
            val appCtx = context.applicationContext
            val assetAlerts = runCatching {
                val json = appCtx.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseAlertsArray(JSONObject(json).optJSONArray("alerts"), isUserAdded = false)
            }.getOrDefault(emptyList())

            val remoteFile = File(appCtx.filesDir, REMOTE_SYNC_FILENAME)
            val remoteAlerts = if (remoteFile.exists()) {
                runCatching {
                    parseAlertsArray(JSONObject(remoteFile.readText(Charsets.UTF_8)).optJSONArray("alerts"), isUserAdded = false)
                }.getOrDefault(emptyList())
            } else emptyList()

            val prefs = appCtx.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE)
            val userAlerts = runCatching {
                parseAlertsArray(JSONArray(prefs.getString(KEY_USER_ALERTS, "[]")), isUserAdded = true)
            }.getOrDefault(emptyList())

            val localVotes = readLocalVotesMap(appCtx)
            val byId = LinkedHashMap<String, MalaysiaSafetyAlertPoint>()
            for (a in assetAlerts) byId[a.id] = a
            for (r in remoteAlerts) byId[r.id] = r
            for (u in userAlerts) byId[u.id] = u

            val merged = byId.values.mapNotNull { item ->
                val voteDelta = localVotes[item.id]
                val adjYes = item.yesVotes + (if (voteDelta == true) 1 else 0)
                val adjNo = item.noVotes + (if (voteDelta == false) 1 else 0)
                val retiredPothole = item.category == SafetyAlertCategory.POTHOLE && ((item.isUserAdded && voteDelta == false) || adjNo >= adjYes + 2)
                if (retiredPothole || (item.category != SafetyAlertCategory.AWAS_AES && item.category != SafetyAlertCategory.POTHOLE && adjNo >= adjYes + 4)) null
                else item.copy(yesVotes = adjYes, noVotes = adjNo)
            }
            cachedCombinedAlerts = merged
            return merged
        }
    }

    suspend fun syncLatestFromGitHubIfNeeded(context: Context, force: Boolean = false): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val prefs = appCtx.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE)
                val lastSync = prefs.getLong(KEY_LAST_GITHUB_SYNC_MS, 0L)
                val now = System.currentTimeMillis()
                if (!force && now - lastSync < 6 * 3600_000L) {
                    return@runCatching loadAllActiveAlerts(appCtx).size
                }
                val conn = (URL(GITHUB_RAW_ALERTS_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 7_000
                    readTimeout = 8_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "LaluMana/4.4.1 Android AlertSync")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        if (JSONObject(raw).optJSONArray("alerts") != null) {
                            File(appCtx.filesDir, REMOTE_SYNC_FILENAME).writeText(raw, Charsets.UTF_8)
                            prefs.edit().putLong(KEY_LAST_GITHUB_SYNC_MS, now).apply()
                            cachedCombinedAlerts = null
                            cachedSpeedOverrides = null
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                loadAllActiveAlerts(appCtx).size
            }
        }

    fun recordVerificationVote(context: Context, alertId: String, stillActive: Boolean) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE)
        val votesArr = runCatching { JSONArray(prefs.getString(KEY_VOTES, "[]")) }.getOrDefault(JSONArray())
        val filtered = JSONArray()
        for (i in 0 until votesArr.length()) {
            val o = votesArr.optJSONObject(i) ?: continue
            if (o.optString("alertId") != alertId) filtered.put(o)
        }
        filtered.put(JSONObject().put("alertId", alertId).put("stillActive", stillActive).put("votedAtMs", System.currentTimeMillis()))
        prefs.edit().putString(KEY_VOTES, filtered.toString()).apply()
        cachedCombinedAlerts = null
    }

    /** Returns approved temporary road reports from the last downloaded community database. */
    fun loadPublishedCommunityRoadReports(context: Context): JSONArray {
        val remoteFile = File(context.applicationContext.filesDir, REMOTE_SYNC_FILENAME)
        if (!remoteFile.exists()) return JSONArray()
        return runCatching {
            JSONObject(remoteFile.readText(Charsets.UTF_8)).optJSONArray("communityReports") ?: JSONArray()
        }.getOrDefault(JSONArray())
    }

    fun addUserSafetyAlert(
        context: Context,
        category: SafetyAlertCategory,
        title: String,
        roadName: String,
        latitude: Double,
        longitude: Double,
        speedLimitKmh: Int?,
        bearingDeg: Int,
    ): MalaysiaSafetyAlertPoint {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE)
        val arr = runCatching { JSONArray(prefs.getString(KEY_USER_ALERTS, "[]")) }.getOrDefault(JSONArray())
        val id = "usr_${category.id.lowercase(Locale.US)}_${UUID.randomUUID().toString().take(8)}"
        val isBidir = category == SafetyAlertCategory.FLOOD_PRONE_RAIN
        val normalizedBearing = ((bearingDeg % 360) + 360) % 360
        val obj = JSONObject()
            .put("id", id)
            .put("category", category.id)
            .put("title", title.trim().ifBlank { category.titleMs })
            .put("highway", roadName.trim().ifBlank { "Jalan Malaysia" })
            .put("lat", latitude)
            .put("lon", longitude)
            .put("speedLimitKmh", speedLimitKmh ?: 0)
            .put("bearingDeg", normalizedBearing)
            .put("bidirectional", isBidir)
            .put("yesVotes", 1)
            .put("noVotes", 0)
        arr.put(obj)
        prefs.edit().putString(KEY_USER_ALERTS, arr.toString()).apply()
        cachedCombinedAlerts = null
        return MalaysiaSafetyAlertPoint(
            id = id,
            category = category,
            title = title.trim().ifBlank { category.titleMs },
            highwayOrRoad = roadName.trim().ifBlank { "Jalan Malaysia" },
            latitude = latitude,
            longitude = longitude,
            speedLimitKmh = speedLimitKmh?.takeIf { it > 0 },
            bearingDeg = normalizedBearing,
            bidirectional = isBidir,
            yesVotes = 1,
            noVotes = 0,
            isUserAdded = true,
        )
    }

    fun saveCommunitySpeedLimitOverride(
        context: Context,
        point: RoutePoint,
        roadLabel: String,
        limitKmh: Int,
    ) {
        val safeLimit = limitKmh.coerceIn(20, 130)
        val key = cellKeyForSpeed(point.latitude, point.longitude)
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE)
        val arr = runCatching { JSONArray(prefs.getString(KEY_SPEED_OVERRIDES, "[]")) }.getOrDefault(JSONArray())
        val updated = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("cellKey") != key) updated.put(o)
        }
        updated.put(
            JSONObject()
                .put("cellKey", key)
                .put("lat", point.latitude)
                .put("lon", point.longitude)
                .put("road", roadLabel.trim().ifBlank { "Jalan Semasa" })
                .put("limitKmh", safeLimit)
                .put("createdAtMs", System.currentTimeMillis())
        )
        prefs.edit().putString(KEY_SPEED_OVERRIDES, updated.toString()).apply()
        cachedSpeedOverrides = null
    }

    fun findSpeedLimitOverride(context: Context, point: RoutePoint): CommunitySpeedLimitOverride? {
        val map = cachedSpeedOverrides ?: loadSpeedOverridesMap(context).also { cachedSpeedOverrides = it }
        return map[cellKeyForSpeed(point.latitude, point.longitude)]
    }

    fun pendingContributionCount(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE)
        val a = runCatching { JSONArray(prefs.getString(KEY_USER_ALERTS, "[]")).length() }.getOrDefault(0)
        val v = runCatching { JSONArray(prefs.getString(KEY_VOTES, "[]")).length() }.getOrDefault(0)
        val s = runCatching { JSONArray(prefs.getString(KEY_SPEED_OVERRIDES, "[]")).length() }.getOrDefault(0)
        return a + v + s
    }

    fun launchSubmitContributionsToGitHubRepo(context: Context): Result<String> = runCatching {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE)
        val newAlerts = runCatching { JSONArray(prefs.getString(KEY_USER_ALERTS, "[]")) }.getOrDefault(JSONArray())
        val votes = runCatching { JSONArray(prefs.getString(KEY_VOTES, "[]")) }.getOrDefault(JSONArray())
        val speedOverrides = runCatching { JSONArray(prefs.getString(KEY_SPEED_OVERRIDES, "[]")) }.getOrDefault(JSONArray())
        val communityReports = JSONArray().apply {
            CommunityHazardRepository.readLocalReportsForContribution(appCtx).forEach { put(it) }
        }

        val total = newAlerts.length() + votes.length() + speedOverrides.length() + communityReports.length()
        if (total == 0) error("Tiada rekod pengesahan Ya/Tiada, lokasi Alert baharu, atau pembetulan had laju untuk dihantar lagi.")

        val payload = JSONObject()
            .put("clientVersion", "4.4.1")
            .put("submittedAtEpochMs", System.currentTimeMillis())
            .put("newAlerts", newAlerts)
            .put("votes", votes)
            .put("speedLimitOverrides", speedOverrides)
            .put("communityReports", communityReports)

        val issueTitle = "[Community Alert Sync] Sumbangan Koordinat AWAS/Ops/Had Laju ($total rekod)"
        val issueBody = buildString {
            appendLine("Assalamualaikum admin `ajid77`, berikut ialah data pengesahan komuniti LaluMana? v4.4.1 untuk diseragamkan ke dalam `community_alerts_malaysia.json` (letakkan label `approved-alert` untuk auto-merge):")
            appendLine()
            appendLine("```json")
            appendLine(payload.toString(2))
            appendLine("```")
        }

        val url = "$GITHUB_NEW_ISSUE_URL?labels=${URLEncoder.encode("community-alert", "UTF-8")}" +
            "&title=${URLEncoder.encode(issueTitle, "UTF-8")}" +
            "&body=${URLEncoder.encode(issueBody, "UTF-8")}"

        appCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Membuka borang penghantaran rasmi GitHub ajid77/LaluMana ($total rekod sedia diseragamkan)."
    }

    fun scanRouteAhead(
        context: Context,
        here: RoutePoint,
        carBearingDeg: Float,
        routeGeometry: List<RoutePoint>,
        nearestGeomIdx: Int,
        alreadyPromptedIds: Set<String>,
    ): Pair<ApproachingSafetyAlertBanner?, MalaysiaSafetyAlertPoint?> {
        CorridorWeatherChecker.refreshNonBlockingIfNeeded(
            here = here,
            routeGeometry = routeGeometry,
            startIndex = nearestGeomIdx,
            destinationPoint = routeGeometry.lastOrNull(),
        )
        val isRaining = CorridorWeatherChecker.isRainingInCorridor
        val alerts = loadAllActiveAlerts(context)
        if (alerts.isEmpty()) return null to null

        var closestApproach: ApproachingSafetyAlertBanner? = null
        var promptCandidate: MalaysiaSafetyAlertPoint? = null

        val driverSnap = if (routeGeometry.size >= 2) {
            GeoMath.snapToPolyline(here, routeGeometry, nearestGeomIdx)
        } else null

        for (alert in alerts) {
            // Jika amaran khusus waktu hujan sahaja (FLOOD_PRONE_RAIN) dan cuaca sedang kering, jangan ganggu dengan amaran suara
            if (alert.category == SafetyAlertCategory.FLOOD_PRONE_RAIN && alert.conditionTag.equals("WHEN_RAINING", true) && !isRaining) {
                continue
            }
            val pt = RoutePoint(alert.latitude, alert.longitude)
            val directMeters = GeoMath.distanceMeters(here, pt)
            if (directMeters > 1_250.0) continue

            val maxCrossTrack = if (alert.category == SafetyAlertCategory.FLOOD_PRONE_RAIN) 35.0 else 20.0
            var referenceBearing = carBearingDeg.toDouble()

            val alongRouteMeters: Double? = if (driverSnap != null) {
                val alertSnap = GeoMath.snapToPolyline(pt, routeGeometry, driverSnap.segmentIndex)
                if (alertSnap == null || alertSnap.crossTrackMeters > maxCrossTrack) {
                    continue
                }
                referenceBearing = alertSnap.segmentBearingDegrees.toDouble()
                val ahead = driverSnap.remainingMeters - alertSnap.remainingMeters
                if (ahead < -25.0) continue
                ahead
            } else {
                val bearingToPt = GeoMath.bearingDegrees(here, pt)
                val aheadAngle = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(carBearingDeg.toDouble(), bearingToPt))
                if (aheadAngle <= 35.0) directMeters else null
            }

            if (!alert.bidirectional) {
                val hdgDiff = kotlin.math.abs(GeoMath.shortestSignedAngleDelta(referenceBearing, alert.bearingDeg.toDouble()))
                if (hdgDiff > 45.0) continue
            }

            if (alongRouteMeters != null && alongRouteMeters in 20.0..900.0) {
                val distInt = alongRouteMeters.toInt()
                if (closestApproach == null || distInt < closestApproach.distanceAheadMeters) {
                    closestApproach = ApproachingSafetyAlertBanner(alert, distInt)
                }
            }

            val eligibleForVerify = if (driverSnap != null) {
                alongRouteMeters != null && alongRouteMeters in -20.0..125.0
            } else {
                alongRouteMeters != null && directMeters <= 125.0
            }
            if (eligibleForVerify && alert.id !in alreadyPromptedIds && promptCandidate == null) {
                promptCandidate = alert
            }
        }
        return closestApproach to promptCandidate
    }

    fun exportJsonObject(context: Context): JSONObject {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE)
        return JSONObject()
            .put("userAlerts", runCatching { JSONArray(prefs.getString(KEY_USER_ALERTS, "[]")) }.getOrDefault(JSONArray()))
            .put("votes", runCatching { JSONArray(prefs.getString(KEY_VOTES, "[]")) }.getOrDefault(JSONArray()))
            .put("speedOverrides", runCatching { JSONArray(prefs.getString(KEY_SPEED_OVERRIDES, "[]")) }.getOrDefault(JSONArray()))
    }

    fun importJsonObject(context: Context, obj: JSONObject?) {
        if (obj == null) return
        val ed = context.applicationContext.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE).edit()
        obj.optJSONArray("userAlerts")?.let { ed.putString(KEY_USER_ALERTS, it.toString()) }
        obj.optJSONArray("votes")?.let { ed.putString(KEY_VOTES, it.toString()) }
        obj.optJSONArray("speedOverrides")?.let { ed.putString(KEY_SPEED_OVERRIDES, it.toString()) }
        ed.apply()
        cachedCombinedAlerts = null
        cachedSpeedOverrides = null
    }

    private fun readLocalVotesMap(context: Context): Map<String, Boolean> {
        val raw = context.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE).getString(KEY_VOTES, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("alertId")
                    if (id.isNotBlank()) put(id, o.optBoolean("stillActive", true))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun loadSpeedOverridesMap(context: Context): Map<String, CommunitySpeedLimitOverride> {
        val appCtx = context.applicationContext
        val out = LinkedHashMap<String, CommunitySpeedLimitOverride>()
        val remoteFile = File(appCtx.filesDir, REMOTE_SYNC_FILENAME)
        if (remoteFile.exists()) {
            runCatching {
                val arr = JSONObject(remoteFile.readText(Charsets.UTF_8)).optJSONArray("speedLimitOverrides")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val lat = o.optDouble("lat", Double.NaN)
                        val lon = o.optDouble("lon", Double.NaN)
                        val lim = o.optInt("limitKmh", 0)
                        if (lat.isFinite() && lon.isFinite() && lim in 20..130) {
                            val k = o.optString("cellKey").ifBlank { cellKeyForSpeed(lat, lon) }
                            out[k] = CommunitySpeedLimitOverride(k, lat, lon, o.optString("road", ""), lim, o.optLong("createdAtMs", 0L))
                        }
                    }
                }
            }
        }
        val raw = appCtx.getSharedPreferences(PREFS_SAFETY, Context.MODE_PRIVATE).getString(KEY_SPEED_OVERRIDES, "[]")
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val lat = o.optDouble("lat", Double.NaN)
                val lon = o.optDouble("lon", Double.NaN)
                val lim = o.optInt("limitKmh", 0)
                if (lat.isFinite() && lon.isFinite() && lim in 20..130) {
                    val k = o.optString("cellKey").ifBlank { cellKeyForSpeed(lat, lon) }
                    out[k] = CommunitySpeedLimitOverride(k, lat, lon, o.optString("road", ""), lim, o.optLong("createdAtMs", 0L))
                }
            }
        }
        return out
    }

    private fun parseAlertsArray(arr: JSONArray?, isUserAdded: Boolean): List<MalaysiaSafetyAlertPoint> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val lat = o.optDouble("lat", Double.NaN)
                val lon = o.optDouble("lon", Double.NaN)
                if (id.isBlank() || !lat.isFinite() || !lon.isFinite()) continue
                add(
                    MalaysiaSafetyAlertPoint(
                        id = id,
                        category = SafetyAlertCategory.fromId(o.optString("category")),
                        title = o.optString("title", "Amaran Jalan Raya"),
                        highwayOrRoad = o.optString("highway", "Malaysia"),
                        latitude = lat,
                        longitude = lon,
                        speedLimitKmh = o.optInt("speedLimitKmh", 0).takeIf { it > 0 },
                        bearingDeg = o.optInt("bearingDeg", 0),
                        bidirectional = o.optBoolean("bidirectional", true),
                        yesVotes = o.optInt("yesVotes", 1).coerceAtLeast(0),
                        noVotes = o.optInt("noVotes", 0).coerceAtLeast(0),
                        conditionTag = o.optString("condition", "ALWAYS"),
                        isUserAdded = isUserAdded,
                    )
                )
            }
        }
    }
}
