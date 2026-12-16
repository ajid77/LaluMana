package my.muslimmaps.analytics

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import my.muslimmaps.navigation.TripSynopsisReport
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.prayer.TimeFormat12h
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.util.Locale

data class LoggedTripRecord(
    val id: String,
    val dateIso: String,
    val monthIso: String,
    val startTime12h: String,
    val endTime12h: String,
    val destinationName: String,
    val distanceMeters: Double,
    val movingDurationSeconds: Long,
    val totalElapsedSeconds: Long,
    val averageSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val jamStopsOver1MinCount: Int,
    val speedLimitExceedCount: Int,
    val worstOverspeedSummary: String,
    val incidentsSummary: String,
    val musafirMode: String,
)

data class PeriodTripSummary(
    val periodLabel: String,
    val tripsCount: Int,
    val totalDistanceKm: Double,
    val totalMovingSeconds: Long,
    val totalElapsedSeconds: Long,
    val overallAvgSpeedKmh: Double,
    val peakSpeedKmh: Double,
    val totalJamStops: Int,
    val totalOverspeedCount: Int,
    val trips: List<LoggedTripRecord>,
)

object TripAnalyticsJournal {
    const val PREFS_NAME = "lalumana_trip_journal"
    private const val KEY_TRIPS = "logged_trips_json"
    private const val KEY_EMAIL = "research_recipient_email"
    private const val MAX_RECORDS = 500

    @Volatile
    private var lastLoggedSignature: String = ""
    @Volatile
    private var lastLoggedAtMs: Long = 0L

    fun readRecipientEmail(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_EMAIL, "")
            .orEmpty()
            .trim()

    fun saveRecipientEmail(context: Context, email: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EMAIL, email.trim())
            .apply()
    }

    fun recordCompletedTrip(
        context: Context,
        synopsis: TripSynopsisReport,
        musafirMode: String = "JAMAK_TAKDIM",
    ) {
        val nowWall = System.currentTimeMillis()
        val sig = "${synopsis.destinationName}|${synopsis.totalDistanceMeters.toInt()}|${synopsis.movingDurationSeconds}"
        if (sig == lastLoggedSignature && nowWall - lastLoggedAtMs < 15_000L) return
        lastLoggedSignature = sig
        lastLoggedAtMs = nowWall

        val nowZdt = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)
        val startZdt = nowZdt.minusSeconds(synopsis.totalElapsedSeconds.coerceAtLeast(1L))
        val dateIso = nowZdt.toLocalDate().toString()
        val monthIso = YearMonth.from(nowZdt).toString()

        val incText = if (synopsis.incidentCountsByTitle.isEmpty()) {
            "Tiada"
        } else {
            synopsis.incidentCountsByTitle.entries.joinToString("; ") { "${it.key} (${it.value})" }
        }

        val rec = LoggedTripRecord(
            id = "trip_$nowWall",
            dateIso = dateIso,
            monthIso = monthIso,
            startTime12h = TimeFormat12h.format(startZdt),
            endTime12h = TimeFormat12h.format(nowZdt),
            destinationName = synopsis.destinationName.ifBlank { "Destinasi" },
            distanceMeters = synopsis.totalDistanceMeters.coerceAtLeast(0.0),
            movingDurationSeconds = synopsis.movingDurationSeconds.coerceAtLeast(0L),
            totalElapsedSeconds = synopsis.totalElapsedSeconds.coerceAtLeast(1L),
            averageSpeedKmh = synopsis.averageSpeedKmh.coerceAtLeast(0.0),
            maxSpeedKmh = synopsis.maxSpeedKmh.coerceAtLeast(0.0),
            jamStopsOver1MinCount = synopsis.zeroSpeedStopsOverOneMinCount.coerceAtLeast(0),
            speedLimitExceedCount = synopsis.speedLimitExceedCount.coerceAtLeast(0),
            worstOverspeedSummary = synopsis.worstOverspeedSummary ?: "Patuh Had Laju",
            incidentsSummary = incText,
            musafirMode = musafirMode,
        )

        val updated = (listOf(rec) + readAll(context)).take(MAX_RECORDS)
        saveAll(context, updated)
    }

    fun readAll(context: Context): List<LoggedTripRecord> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TRIPS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        LoggedTripRecord(
                            id = o.optString("id", "trip_$i"),
                            dateIso = o.optString("dateIso", ""),
                            monthIso = o.optString("monthIso", ""),
                            startTime12h = o.optString("startTime12h", ""),
                            endTime12h = o.optString("endTime12h", ""),
                            destinationName = o.optString("dest", "Destinasi"),
                            distanceMeters = o.optDouble("distM", 0.0),
                            movingDurationSeconds = o.optLong("movSec", 0L),
                            totalElapsedSeconds = o.optLong("elSec", 0L),
                            averageSpeedKmh = o.optDouble("avgKmh", 0.0),
                            maxSpeedKmh = o.optDouble("maxKmh", 0.0),
                            jamStopsOver1MinCount = o.optInt("jamStops", 0),
                            speedLimitExceedCount = o.optInt("overCnt", 0),
                            worstOverspeedSummary = o.optString("worstOver", "Patuh Had Laju"),
                            incidentsSummary = o.optString("incidents", "Tiada"),
                            musafirMode = o.optString("musafir", "JAMAK_TAKDIM"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun summarizeToday(context: Context): PeriodTripSummary {
        val todayIso = LocalDate.now(PrayerScheduleHelper.MALAYSIA_ZONE).toString()
        val list = readAll(context).filter { it.dateIso == todayIso }
        return buildSummary("Hari Ini ($todayIso)", list)
    }

    fun summarizeCurrentMonth(context: Context): PeriodTripSummary {
        val monthIso = YearMonth.now(PrayerScheduleHelper.MALAYSIA_ZONE).toString()
        val list = readAll(context).filter { it.monthIso == monthIso }
        return buildSummary("Bulan Ini ($monthIso)", list)
    }

    private fun buildSummary(label: String, list: List<LoggedTripRecord>): PeriodTripSummary {
        val totalDistKm = list.sumOf { it.distanceMeters } / 1000.0
        val totalMovSec = list.sumOf { it.movingDurationSeconds }
        val totalElSec = list.sumOf { it.totalElapsedSeconds }
        val overallAvg = if (totalMovSec > 0L) (totalDistKm / (totalMovSec / 3600.0)).coerceIn(0.0, 240.0) else 0.0
        val peak = list.maxOfOrNull { it.maxSpeedKmh } ?: 0.0
        return PeriodTripSummary(
            periodLabel = label,
            tripsCount = list.size,
            totalDistanceKm = totalDistKm,
            totalMovingSeconds = totalMovSec,
            totalElapsedSeconds = totalElSec,
            overallAvgSpeedKmh = overallAvg,
            peakSpeedKmh = peak,
            totalJamStops = list.sumOf { it.jamStopsOver1MinCount },
            totalOverspeedCount = list.sumOf { it.speedLimitExceedCount },
            trips = list,
        )
    }

    fun launchEmailReport(
        context: Context,
        recipientEmail: String,
        isMonthly: Boolean,
    ): Result<String> = runCatching {
        val cleanEmail = recipientEmail.trim()
        if (cleanEmail.isNotEmpty()) saveRecipientEmail(context, cleanEmail)
        val summary = if (isMonthly) summarizeCurrentMonth(context) else summarizeToday(context)
        val tagSlug = if (isMonthly) {
            "Bulanan-${YearMonth.now(PrayerScheduleHelper.MALAYSIA_ZONE)}"
        } else {
            "Harian-${LocalDate.now(PrayerScheduleHelper.MALAYSIA_ZONE)}"
        }

        val reportDir = File(context.cacheDir, "trip_reports").apply { mkdirs() }
        val csvFile = File(reportDir, "LaluMana-Kajian-$tagSlug.csv")
        csvFile.writeText(buildCsvDataset(summary.trips), Charsets.UTF_8)

        val csvUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)
        val subject = "LaluMana? v1.4.0 - Laporan Kajian Perjalanan ${summary.periodLabel}"
        val body = buildEmailTextReport(summary)

        val emailIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            if (cleanEmail.isNotEmpty()) putExtra(Intent.EXTRA_EMAIL, arrayOf(cleanEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putExtra(Intent.EXTRA_STREAM, csvUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(emailIntent, "Hantar Emel Kajian Perjalanan LaluMana?")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        "Draf emel kajian (${summary.tripsCount} perjalanan) berserta lampiran CSV dibuka."
    }

    private fun buildEmailTextReport(s: PeriodTripSummary): String {
        fun hms(sec: Long): String {
            val h = sec / 3600L
            val m = (sec % 3600L) / 60L
            val rem = sec % 60L
            return String.format(Locale.US, "%d:%02d:%02d", h, m, rem)
        }
        val sb = StringBuilder()
        sb.appendLine("LAPORAN KAJIAN PERJALANAN MENDALAM - LALUMANA? v1.4.0")
        sb.appendLine("Tempoh Kajian: ${s.periodLabel}")
        sb.appendLine("======================================================")
        sb.appendLine("1. RINGKASAN AGREGAT:")
        sb.appendLine("   - Jumlah Perjalanan Direkodkan : ${s.tripsCount} perjalanan")
        sb.appendLine(String.format(Locale.US, "   - Jumlah Jarak Keseluruhan     : %.2f km", s.totalDistanceKm))
        sb.appendLine("   - Jumlah Masa Bergerak Aktif   : ${hms(s.totalMovingSeconds)} (H:mm:ss)")
        sb.appendLine("   - Jumlah Masa Keseluruhan      : ${hms(s.totalElapsedSeconds)} (H:mm:ss)")
        sb.appendLine(String.format(Locale.US, "   - Kelajuan Purata Keseluruhan  : %.1f km/j", s.overallAvgSpeedKmh))
        sb.appendLine(String.format(Locale.US, "   - Kelajuan Maksima Direkodkan  : %.1f km/j", s.peakSpeedKmh))
        sb.appendLine("   - Hentian Pegun > 1 Minit (Jam): ${s.totalJamStops} kali")
        sb.appendLine("   - Rekod Melebihi Had Laju      : ${s.totalOverspeedCount} kali")
        sb.appendLine()
        sb.appendLine("2. PERINCIAN SETIAP PERJALANAN:")
        if (s.trips.isEmpty()) {
            sb.appendLine("   (Tiada perjalanan ditamatkan dalam tempoh ini).")
        } else {
            s.trips.forEachIndexed { idx, t ->
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "   %d) [%s | %s - %s] -> %s | %.2f km | Bergerak %s | Purata %.1f km/j (Maks %.1f km/j) | Jam >1m: %dx | Had Laju: %dx (%s) | Mod: %s",
                        idx + 1,
                        t.dateIso,
                        t.startTime12h,
                        t.endTime12h,
                        t.destinationName,
                        t.distanceMeters / 1000.0,
                        hms(t.movingDurationSeconds),
                        t.averageSpeedKmh,
                        t.maxSpeedKmh,
                        t.jamStopsOver1MinCount,
                        t.speedLimitExceedCount,
                        t.worstOverspeedSummary,
                        t.musafirMode,
                    )
                )
            }
        }
        sb.appendLine()
        sb.appendLine("Nota: Fail dataset CSV dilampirkan bersama emel ini untuk kajian lanjut.")
        sb.appendLine("\"Ijazah terbaik datangnya dari jalanan\" - https://github.com/ajid77/LaluMana")
        return sb.toString()
    }

    private fun buildCsvDataset(trips: List<LoggedTripRecord>): String {
        fun esc(v: String): String = "\"" + v.replace("\"", "\"\"") + "\""
        val sb = StringBuilder()
        sb.appendLine("Tarikh,Bulan,Masa_Mula,Masa_Tamat,Destinasi,Jarak_KM,Masa_Bergerak_Saat,Masa_Penuh_Saat,Purata_KMJ,Maksima_KMJ,Hentian_Jam_Lebih_1Min,Melebihi_Had_Laju_Kali,Rekod_Had_Laju_Tertinggi,Insiden_Dilaporkan,Mod_Musafir")
        for (t in trips) {
            sb.appendLine(
                listOf(
                    t.dateIso,
                    t.monthIso,
                    esc(t.startTime12h),
                    esc(t.endTime12h),
                    esc(t.destinationName),
                    String.format(Locale.US, "%.3f", t.distanceMeters / 1000.0),
                    t.movingDurationSeconds.toString(),
                    t.totalElapsedSeconds.toString(),
                    String.format(Locale.US, "%.2f", t.averageSpeedKmh),
                    String.format(Locale.US, "%.2f", t.maxSpeedKmh),
                    t.jamStopsOver1MinCount.toString(),
                    t.speedLimitExceedCount.toString(),
                    esc(t.worstOverspeedSummary),
                    esc(t.incidentsSummary),
                    esc(t.musafirMode),
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportJsonObject(context: Context): JSONObject {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return JSONObject()
            .put("email", prefs.getString(KEY_EMAIL, ""))
            .put("trips", runCatching { JSONArray(prefs.getString(KEY_TRIPS, "[]")) }.getOrDefault(JSONArray()))
    }

    fun importJsonObject(context: Context, obj: JSONObject?) {
        if (obj == null) return
        val ed = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        obj.optString("email")?.takeIf { it.isNotBlank() }?.let { ed.putString(KEY_EMAIL, it) }
        obj.optJSONArray("trips")?.let { ed.putString(KEY_TRIPS, it.toString()) }
        ed.apply()
    }

    private fun saveAll(context: Context, list: List<LoggedTripRecord>) {
        val arr = JSONArray()
        for (t in list) {
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("dateIso", t.dateIso)
                    .put("monthIso", t.monthIso)
                    .put("startTime12h", t.startTime12h)
                    .put("endTime12h", t.endTime12h)
                    .put("dest", t.destinationName)
                    .put("distM", t.distanceMeters)
                    .put("movSec", t.movingDurationSeconds)
                    .put("elSec", t.totalElapsedSeconds)
                    .put("avgKmh", t.averageSpeedKmh)
                    .put("maxKmh", t.maxSpeedKmh)
                    .put("jamStops", t.jamStopsOver1MinCount)
                    .put("overCnt", t.speedLimitExceedCount)
                    .put("worstOver", t.worstOverspeedSummary)
                    .put("incidents", t.incidentsSummary)
                    .put("musafir", t.musafirMode)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TRIPS, arr.toString())
            .apply()
    }
}
