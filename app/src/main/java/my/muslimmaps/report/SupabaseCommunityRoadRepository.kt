package my.muslimmaps.report

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.BuildConfig
import my.muslimmaps.navigation.CommunityRoadAccessStatus
import my.muslimmaps.navigation.LearnedCommunityRoad
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/** Syncs simplified community road segments and access reports through Supabase. */
object SupabaseCommunityRoadRepository {
    suspend fun sync(context: Context): Result<List<LearnedCommunityRoad>> = withContext(Dispatchers.IO) {
        runCatching {
            check(SupabaseCommunityReportRepository.isConfigured) { "Supabase belum dikonfigurasi dalam binaan ini." }
            val appContext = context.applicationContext
            val token = SupabaseCommunityReportRepository.accessToken(appContext)

            for (road in my.muslimmaps.navigation.UnplottedRoadLearner.readLocalLearnedRoads(appContext)) {
                val row = JSONObject()
                    .put("client_id", road.id)
                    .put("geometry", geometryJson(road.points))
                    .put("label", road.label)
                    .put("observed_count", road.passCount.coerceAtLeast(1))
                    .put("first_observed_at", Instant.ofEpochMilli(road.firstObservedAtMs).toString())
                    .put("last_observed_at", Instant.ofEpochMilli(road.updatedAtMs).toString())
                    .put("reporter_id", SupabaseCommunityReportRepository.userId(appContext))
                request(token, "POST", "/rest/v1/community_roads?on_conflict=client_id", row.toString(), "resolution=merge-duplicates,return=minimal")
            }

            val raw = request(
                token,
                "GET",
                "/rest/v1/community_roads_with_access?select=id,client_id,geometry,label,observed_count,first_observed_at,last_observed_at,access_status,access_report_count&order=last_observed_at.desc&limit=3000",
            )
            val rows = JSONArray(raw)
            buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val geo = row.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                    val points = buildList {
                        for (j in 0 until geo.length()) {
                            val pair = geo.optJSONArray(j) ?: continue
                            if (pair.length() < 2) continue
                            val lon = pair.optDouble(0, Double.NaN)
                            val lat = pair.optDouble(1, Double.NaN)
                            if (lat.isFinite() && lon.isFinite()) add(RoutePoint(lat, lon))
                        }
                    }
                    if (points.size < 2) continue
                    val updated = runCatching { Instant.parse(row.optString("last_observed_at")).toEpochMilli() }.getOrDefault(0L)
                    val first = runCatching { Instant.parse(row.optString("first_observed_at")).toEpochMilli() }.getOrDefault(updated)
                    add(
                        LearnedCommunityRoad(
                            id = row.optString("client_id").ifBlank { "supabase_${row.optString("id")}" },
                            label = row.optString("label", "Laluan komuniti"),
                            points = points,
                            passCount = row.optInt("observed_count", 1).coerceAtLeast(1),
                            avgSpeedKmh = 35,
                            isVerified = false,
                            updatedAtMs = updated,
                            firstObservedAtMs = first,
                            accessStatus = CommunityRoadAccessStatus.fromRaw(row.optString("access_status")),
                            serverId = row.optString("id").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }
    }

    suspend fun reportAccess(context: Context, roadId: String, status: CommunityRoadAccessStatus, note: String = ""): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(status != CommunityRoadAccessStatus.UNKNOWN) { "Pilih status akses untuk dihantar." }
                check(SupabaseCommunityReportRepository.isConfigured) { "Supabase belum dikonfigurasi dalam binaan ini." }
                val appContext = context.applicationContext
                val token = SupabaseCommunityReportRepository.accessToken(appContext)
                val body = JSONObject()
                    .put("road_id", roadId)
                    .put("access_status", status.name)
                    .put("note", note.trim().take(280))
                    .put("reporter_id", SupabaseCommunityReportRepository.userId(appContext))
                request(token, "POST", "/rest/v1/community_road_access_reports?on_conflict=road_id,reporter_id", body.toString(), "resolution=merge-duplicates,return=minimal")
                Unit
            }
        }

    private fun geometryJson(points: List<RoutePoint>): JSONObject {
        val coords = JSONArray()
        points.forEach { coords.put(JSONArray().put(it.longitude).put(it.latitude)) }
        return JSONObject().put("type", "LineString").put("coordinates", coords)
    }

    private fun request(token: String, method: String, path: String, body: String? = null, prefer: String? = null): String {
        val connection = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 12_000
            setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            prefer?.let { setRequestProperty("Prefer", it) }
            if (body != null) {
                doOutput = true
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Supabase HTTP $code: ${text.take(400)}")
            return text
        } finally {
            connection.disconnect()
        }
    }
}
