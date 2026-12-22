package my.muslimmaps.report

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant

/** Small REST client for the public Supabase community report tables. */
object SupabaseCommunityReportRepository {
    private const val PREFS = "supabase_community_reports"
    private const val ACCESS = "access_token"
    private const val REFRESH = "refresh_token"
    private const val USER_ID = "user_id"
    private const val EXPIRES = "expires_at_ms"

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()

    internal fun accessToken(context: Context): String = ensureSession(context.applicationContext).accessToken
    internal fun userId(context: Context): String = ensureSession(context.applicationContext).userId

    suspend fun sync(context: Context): Result<List<CommunityRoadReport>> = withContext(Dispatchers.IO) {
        runCatching {
            check(isConfigured) { "Supabase belum dikonfigurasi dalam binaan ini." }
            val appContext = context.applicationContext
            val session = ensureSession(appContext)
            for (report in CommunityHazardRepository.readLocalReportsForContribution(appContext)) {
                val row = JSONObject(report.toString())
                    .put("reporter_id", session.userId)
                    .put("created_at", Instant.ofEpochMilli(report.optLong("created")).toString())
                    .put("expires_at", Instant.ofEpochMilli(report.optLong("expires")).toString())
                row.remove("created")
                row.remove("expires")
                row.remove("hazardId")
                row.remove("subOptionId")
                row.remove("lat")
                row.remove("lon")
                row.remove("reporter")
                row.remove("type")
                row.put("hazard_id", report.optString("hazardId"))
                    .put("sub_option_id", report.optString("subOptionId"))
                    .put("latitude", report.optDouble("lat"))
                    .put("longitude", report.optDouble("lon"))
                    .put("bearing_degrees", report.optDouble("bearingDegrees").takeIf { report.has("bearingDegrees") && it.isFinite() })
                request(session.accessToken, "POST", "/rest/v1/community_reports?on_conflict=id", row.toString(), "resolution=ignore-duplicates,return=minimal")
            }
            val now = URLEncoder.encode(Instant.now().toString(), Charsets.UTF_8.name())
            val raw = request(
                session.accessToken,
                "GET",
                "/rest/v1/community_reports?select=id,hazard_id,sub_option_id,latitude,longitude,bearing_degrees,created_at,expires_at,yes_count,no_count&expires_at=gt.$now&order=created_at.desc&limit=1000",
            )
            val rows = JSONArray(raw)
            val reports = buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val created = runCatching { Instant.parse(row.optString("created_at")).toEpochMilli() }.getOrDefault(0L)
                    val expires = runCatching { Instant.parse(row.optString("expires_at")).toEpochMilli() }.getOrDefault(0L)
                    if (created <= 0L || expires <= System.currentTimeMillis()) continue
                    add(
                        CommunityRoadReport(
                            id = row.optString("id"),
                            hazardType = RoadHazardType.fromRawType(row.optString("hazard_id")),
                            subOption = HazardSubOption.fromIdOrNull(row.optString("sub_option_id")),
                            latitude = row.optDouble("latitude"),
                            longitude = row.optDouble("longitude"),
                            createdAt = created,
                            expiresAt = expires,
                            reporterTag = "Laporan komuniti · ${row.optInt("yes_count")} pengesahan",
                            yesVotes = row.optInt("yes_count"),
                            noVotes = row.optInt("no_count"),
                            bearingDegrees = if (row.isNull("bearing_degrees")) null else row.optDouble("bearing_degrees").toFloat(),
                        )
                    )
                }
            }
            CommunityHazardRepository.saveRemoteReports(appContext, reports)
            reports
        }
    }

    suspend fun confirm(context: Context, reportId: String, stillActive: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            check(isConfigured) { "Supabase belum dikonfigurasi dalam binaan ini." }
            val appContext = context.applicationContext
            val session = ensureSession(appContext)
            val body = JSONObject()
                .put("report_id", reportId)
                .put("user_id", session.userId)
                .put("still_active", stillActive)
            request(session.accessToken, "POST", "/rest/v1/community_report_confirmations", body.toString(), "return=minimal")
            Unit
        }
    }

    private data class Session(val accessToken: String, val userId: String)

    private fun ensureSession(context: Context): Session {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (prefs.getLong(EXPIRES, 0L) > now + 60_000L && prefs.getString(ACCESS, null) != null) {
            return Session(prefs.getString(ACCESS, "")!!, prefs.getString(USER_ID, "")!!)
        }
        val refresh = prefs.getString(REFRESH, null)
        val response = if (!refresh.isNullOrBlank()) {
            runCatching {
                request(null, "POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh).toString())
            }.getOrNull()
        } else null
        val authResponse = response ?: request(null, "POST", "/auth/v1/signup", "{}")
        val json = JSONObject(authResponse)
        val access = json.optString("access_token")
        val refreshToken = json.optString("refresh_token")
        val userId = json.optJSONObject("user")?.optString("id").orEmpty()
        check(access.isNotBlank() && userId.isNotBlank()) { "Supabase tidak mengembalikan sesi pengguna tanpa nama." }
        prefs.edit()
            .putString(ACCESS, access)
            .putString(REFRESH, refreshToken)
            .putString(USER_ID, userId)
            .putLong(EXPIRES, now + json.optLong("expires_in", 3600L) * 1000L)
            .apply()
        return Session(access, userId)
    }

    private fun request(
        accessToken: String?,
        method: String,
        path: String,
        body: String? = null,
        prefer: String? = null,
    ): String {
        val connection = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer ${accessToken ?: BuildConfig.SUPABASE_PUBLISHABLE_KEY}")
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
            if (code !in 200..299) error("Supabase HTTP $code: ${text.take(500)}")
            return text
        } finally {
            connection.disconnect()
        }
    }
}
