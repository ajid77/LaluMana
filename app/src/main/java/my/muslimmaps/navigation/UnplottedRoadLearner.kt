package my.muslimmaps.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

data class LearnedCommunityRoad(
    val id: String,
    val label: String,
    val points: List<RoutePoint>,
    val passCount: Int,
    val avgSpeedKmh: Int,
    val isVerified: Boolean,
    val updatedAtMs: Long,
    val firstObservedAtMs: Long = updatedAtMs,
    val accessStatus: CommunityRoadAccessStatus = CommunityRoadAccessStatus.UNKNOWN,
    val serverId: String? = null,
)

enum class CommunityRoadAccessStatus {
    UNKNOWN,
    PRIVATE,
    ACCESS_REQUIRED,
    NO_ACCESS;

    companion object {
        fun fromRaw(raw: String?): CommunityRoadAccessStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNKNOWN
    }
}

object UnplottedRoadLearner {
    const val PREFS_NAME = "lalumana_unplotted_roads"
    private const val KEY_ROADS_JSON = "learned_roads_json"
    private const val KEY_REQUIRED_PASSES = "promotion_required_passes"
    private const val KEY_LAST_SYNC_MS = "last_github_roads_sync_ms"
    private const val ASSET_FILE = "community_roads_malaysia.json"
    private const val REMOTE_FILE = "remote_synced_roads_malaysia.json"

    private const val GITHUB_RAW_ROADS_URL =
        "https://raw.githubusercontent.com/ajid77/LaluMana/main/community_roads_malaysia.json"
    private const val GITHUB_NEW_ISSUE_URL =
        "https://github.com/ajid77/LaluMana/issues/new"

    private val currentOffMapTrace = ArrayList<RoutePoint>()
    private var speedSumKmh = 0.0
    private var speedSamples = 0

    @Volatile
    private var cachedVerifiedRoads: List<LearnedCommunityRoad>? = null

    fun getRequiredPasses(context: Context): Int =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_REQUIRED_PASSES, 3)
            .coerceIn(3, 5)

    fun setRequiredPasses(context: Context, passes: Int) {
        val safe = passes.coerceIn(3, 5)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_REQUIRED_PASSES, safe)
            .apply()
        recomputeVerificationFlags(context, safe)
    }

    fun recordDrivingSample(
        context: Context,
        here: RoutePoint,
        speedKmh: Float,
        accuracyMeters: Float,
        crossTrackFromKnownRouteMeters: Double?,
    ) {
        val isOffKnownRoad = crossTrackFromKnownRouteMeters != null && crossTrackFromKnownRouteMeters >= 36.0
        val isLegitDrivingSpeed = speedKmh in 12.0f..95.0f && accuracyMeters <= 22.0f

        if (isOffKnownRoad && isLegitDrivingSpeed) {
            synchronized(currentOffMapTrace) {
                val last = currentOffMapTrace.lastOrNull()
                if (last == null || GeoMath.distanceMeters(last, here) >= 14.0) {
                    if (currentOffMapTrace.size < 220) {
                        currentOffMapTrace.add(here)
                        speedSumKmh += speedKmh.toDouble()
                        speedSamples++
                    }
                }
            }
        } else if (crossTrackFromKnownRouteMeters != null && crossTrackFromKnownRouteMeters <= 20.0) {
            flushActiveOffMapTraceIfValid(context)
        }
    }

    fun flushActiveOffMapTraceIfValid(context: Context) {
        val rawPts: List<RoutePoint>
        val avgSpd: Int
        synchronized(currentOffMapTrace) {
            if (currentOffMapTrace.size < 5) {
                currentOffMapTrace.clear()
                speedSumKmh = 0.0
                speedSamples = 0
                return
            }
            rawPts = currentOffMapTrace.toList()
            avgSpd = if (speedSamples > 0) (speedSumKmh / speedSamples).toInt().coerceIn(15, 90) else 35
            currentOffMapTrace.clear()
            speedSumKmh = 0.0
            speedSamples = 0
        }

        val lengthMeters = polylineLength(rawPts)
        if (lengthMeters < 110.0) return

        val simplified = simplifyPolyline(rawPts, minStepMeters = 18.0)
        if (simplified.size < 3) return

        val reqPasses = getRequiredPasses(context)
        val localList = readLocalLearnedRoads(context).toMutableList()
        val now = System.currentTimeMillis()

        val matchIdx = localList.indexOfFirst { existing ->
            isSameUnplottedCorridor(existing.points, simplified)
        }

        if (matchIdx >= 0) {
            val old = localList.removeAt(matchIdx)
            val newPasses = old.passCount + 1
            val blended = blendPolylines(old.points, simplified)
            val updated = old.copy(
                points = blended,
                passCount = newPasses,
                avgSpeedKmh = ((old.avgSpeedKmh + avgSpd) / 2).coerceIn(15, 90),
                isVerified = old.isVerified || newPasses >= reqPasses,
                updatedAtMs = now,
            )
            localList.add(0, updated)
        } else {
            val fresh = LearnedCommunityRoad(
                id = "uproad_${UUID.randomUUID().toString().take(8)}",
                label = "Laluan Komuniti Baharu",
                points = simplified,
                passCount = 1,
                avgSpeedKmh = avgSpd,
                isVerified = 1 >= reqPasses,
                updatedAtMs = now,
                firstObservedAtMs = now,
            )
            localList.add(0, fresh)
        }

        saveLocalLearnedRoads(context, localList.take(120))
        cachedVerifiedRoads = null
    }

    fun loadAllVerifiedCommunityRoads(context: Context): List<LearnedCommunityRoad> {
        cachedVerifiedRoads?.let { return it }
        synchronized(this) {
            cachedVerifiedRoads?.let { return it }
            val appCtx = context.applicationContext
            val assetList = runCatching {
                val raw = appCtx.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseRoadsJsonArray(JSONObject(raw).optJSONArray("roads"), forceVerified = true)
            }.getOrDefault(emptyList())

            val remoteFile = File(appCtx.filesDir, REMOTE_FILE)
            val remoteList = if (remoteFile.exists()) {
                runCatching {
                    parseRoadsJsonArray(JSONObject(remoteFile.readText(Charsets.UTF_8)).optJSONArray("roads"), forceVerified = true)
                }.getOrDefault(emptyList())
            } else emptyList()

            // First-drive observations are useful community map segments; repeat count is metadata.
            val localVerified = readLocalLearnedRoads(appCtx)

            val byId = LinkedHashMap<String, LearnedCommunityRoad>()
            for (r in assetList) byId[r.id] = r
            for (r in remoteList) byId[r.id] = r
            for (r in localVerified) byId[r.id] = r.copy(isVerified = true)

            val merged = byId.values.toList()
            cachedVerifiedRoads = merged
            return merged
        }
    }

    fun readLocalLearnedRoads(context: Context): List<LearnedCommunityRoad> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ROADS_JSON, "[]")
            .orEmpty()
        return runCatching { parseRoadsJsonArray(JSONArray(raw), forceVerified = false) }.getOrDefault(emptyList())
    }

    suspend fun syncFromGitHubIfNeeded(context: Context, force: Boolean = false): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val last = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
                val now = System.currentTimeMillis()
                if (!force && now - last < 8 * 3600_000L) {
                    return@runCatching loadAllVerifiedCommunityRoads(appCtx).size
                }
                val conn = (URL(GITHUB_RAW_ROADS_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_500
                    readTimeout = 7_500
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "LaluMana/4.0.0 Android RoadSync")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val txt = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        if (JSONObject(txt).optJSONArray("roads") != null) {
                            File(appCtx.filesDir, REMOTE_FILE).writeText(txt, Charsets.UTF_8)
                            prefs.edit().putLong(KEY_LAST_SYNC_MS, now).apply()
                            cachedVerifiedRoads = null
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                loadAllVerifiedCommunityRoads(appCtx).size
            }
        }

    fun launchSubmitVerifiedRoadsToGitHub(context: Context): Result<String> = runCatching {
        val reqPasses = getRequiredPasses(context)
        val verifiedLocal = readLocalLearnedRoads(context).filter { it.isVerified || it.passCount >= reqPasses }
        if (verifiedLocal.isEmpty()) {
            error("Belum ada laluan baharu yang mencapai $reqPasses kali pemanduan sah untuk dikongsi ke GitHub.")
        }
        val roadsArr = serializeRoadsToJsonArray(verifiedLocal)
        val payload = JSONObject()
            .put("clientVersion", "4.0.0")
            .put("submittedAtEpochMs", System.currentTimeMillis())
            .put("verifiedRoads", roadsArr)

        val title = "[Community Road Sync] Sumbangan ${verifiedLocal.size} Laluan Baharu Terbukti (>= ${reqPasses}x)"
        val body = buildString {
            appendLine("Assalamualaikum admin `ajid77`, berikut ialah laluan belum dipetakan (unplotted roads) yang telah disahkan melalui corak pemanduan berulang (>= ${reqPasses}x) untuk digabungkan ke dalam `community_roads_malaysia.json` (label `approved-road`):")
            appendLine()
            appendLine("```json")
            appendLine(payload.toString(2))
            appendLine("```")
        }
        val url = "$GITHUB_NEW_ISSUE_URL?labels=${URLEncoder.encode("community-road", "UTF-8")}" +
            "&title=${URLEncoder.encode(title, "UTF-8")}" +
            "&body=${URLEncoder.encode(body, "UTF-8")}"
        context.applicationContext.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        "Membuka borang GitHub untuk menyumbang ${verifiedLocal.size} laluan baharu kepada semua pengguna."
    }

    fun exportJsonArray(context: Context): JSONArray =
        serializeRoadsToJsonArray(readLocalLearnedRoads(context))

    fun importJsonArray(context: Context, arr: JSONArray?) {
        if (arr == null) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ROADS_JSON, arr.toString())
            .apply()
        cachedVerifiedRoads = null
    }

    private fun recomputeVerificationFlags(context: Context, reqPasses: Int) {
        val updated = readLocalLearnedRoads(context).map { r ->
            r.copy(isVerified = r.passCount >= reqPasses)
        }
        saveLocalLearnedRoads(context, updated)
        cachedVerifiedRoads = null
    }

    private fun saveLocalLearnedRoads(context: Context, list: List<LearnedCommunityRoad>) {
        val arr = serializeRoadsToJsonArray(list)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ROADS_JSON, arr.toString())
            .apply()
    }

    private fun serializeRoadsToJsonArray(list: List<LearnedCommunityRoad>): JSONArray {
        val arr = JSONArray()
        for (r in list) {
            val ptsArr = JSONArray()
            for (pt in r.points) {
                ptsArr.put(
                    JSONArray()
                        .put(String.format(Locale.US, "%.6f", pt.latitude).toDouble())
                        .put(String.format(Locale.US, "%.6f", pt.longitude).toDouble())
                )
            }
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("label", r.label)
                    .put("passCount", r.passCount)
                    .put("avgSpeedKmh", r.avgSpeedKmh)
                    .put("verified", r.isVerified)
                    .put("updatedMs", r.updatedAtMs)
                    .put("firstObservedMs", r.firstObservedAtMs)
                    .put("accessStatus", r.accessStatus.name)
                    .put("serverId", r.serverId)
                    .put("coords", ptsArr)
            )
        }
        return arr
    }

    private fun parseRoadsJsonArray(arr: JSONArray?, forceVerified: Boolean): List<LearnedCommunityRoad> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val cArr = o.optJSONArray("coords") ?: continue
                val pts = ArrayList<RoutePoint>(cArr.length())
                for (j in 0 until cArr.length()) {
                    val pair = cArr.optJSONArray(j) ?: continue
                    val la = pair.optDouble(0, Double.NaN)
                    val lo = pair.optDouble(1, Double.NaN)
                    if (la.isFinite() && lo.isFinite()) pts.add(RoutePoint(la, lo))
                }
                if (pts.size < 2) continue
                val passes = o.optInt("passCount", 3).coerceAtLeast(1)
                add(
                    LearnedCommunityRoad(
                        id = o.optString("id", "uproad_$i"),
                        label = o.optString("label", "Laluan Komuniti"),
                        points = pts,
                        passCount = passes,
                        avgSpeedKmh = o.optInt("avgSpeedKmh", 35),
                        isVerified = forceVerified || o.optBoolean("verified", false),
                        updatedAtMs = o.optLong("updatedMs", 0L),
                        firstObservedAtMs = o.optLong("firstObservedMs", o.optLong("updatedMs", 0L)),
                        accessStatus = CommunityRoadAccessStatus.fromRaw(o.optString("accessStatus")),
                        serverId = o.optString("serverId").takeIf { it.isNotBlank() },
                    )
                )
            }
        }
    }

    private fun polylineLength(pts: List<RoutePoint>): Double {
        var acc = 0.0
        for (i in 1 until pts.size) acc += GeoMath.distanceMeters(pts[i - 1], pts[i])
        return acc
    }

    private fun simplifyPolyline(pts: List<RoutePoint>, minStepMeters: Double): List<RoutePoint> {
        if (pts.size <= 2) return pts
        val out = ArrayList<RoutePoint>()
        out.add(pts.first())
        for (i in 1 until pts.lastIndex) {
            if (GeoMath.distanceMeters(out.last(), pts[i]) >= minStepMeters) {
                out.add(pts[i])
            }
        }
        out.add(pts.last())
        return out
    }

    private fun isSameUnplottedCorridor(a: List<RoutePoint>, b: List<RoutePoint>): Boolean {
        if (a.size < 2 || b.size < 2) return false
        val sameDirStart = GeoMath.distanceMeters(a.first(), b.first()) <= 55.0 && GeoMath.distanceMeters(a.last(), b.last()) <= 55.0
        val revDirStart = GeoMath.distanceMeters(a.first(), b.last()) <= 55.0 && GeoMath.distanceMeters(a.last(), b.first()) <= 55.0
        if (!sameDirStart && !revDirStart) return false

        var totalDist = 0.0
        for (pt in b) {
            val minD = a.minOf { GeoMath.distanceMeters(pt, it) }
            totalDist += minD
        }
        return (totalDist / b.size.toDouble()) <= 24.0
    }

    private fun blendPolylines(existing: List<RoutePoint>, fresh: List<RoutePoint>): List<RoutePoint> {
        if (existing.size < 2) return fresh
        val alignedFresh = if (GeoMath.distanceMeters(existing.first(), fresh.last()) < GeoMath.distanceMeters(existing.first(), fresh.first())) {
            fresh.asReversed()
        } else fresh

        return existing.map { ePt ->
            val nearest = alignedFresh.minByOrNull { GeoMath.distanceMeters(ePt, it) } ?: ePt
            if (GeoMath.distanceMeters(ePt, nearest) <= 22.0) {
                RoutePoint((ePt.latitude * 0.65) + (nearest.latitude * 0.35), (ePt.longitude * 0.65) + (nearest.longitude * 0.35))
            } else ePt
        }
    }
}
