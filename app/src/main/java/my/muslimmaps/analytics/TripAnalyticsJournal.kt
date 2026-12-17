package my.muslimmaps.analytics

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import my.muslimmaps.navigation.TripSynopsisReport
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.prayer.TimeFormat12h
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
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
    val chosenRouteModeLabel: String,
    val comparisonSummaryText: String,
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
    const val PREFS_NAME = "lalumana_trip_journal_v35"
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
        val sig = "${synopsis.destinationName}|${synopsis.totalDistanceMeters.toInt()}|${synopsis.totalElapsedSeconds}"
        if (sig == lastLoggedSignature && nowWall - lastLoggedAtMs < 10_000L) return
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

        val compText = if (synopsis.benchmarksCompared.isEmpty()) {
            synopsis.chosenRouteModeLabel
        } else {
            synopsis.benchmarksCompared.joinToString(" | ") { "${it.label}: ${it.badgeText}" }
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
            chosenRouteModeLabel = synopsis.chosenRouteModeLabel,
            comparisonSummaryText = compText,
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
                            chosenRouteModeLabel = o.optString("routeMode", "Laluan Manual Anda"),
                            comparisonSummaryText = o.optString("compText", ""),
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

    fun launchDualAttachmentEmail(
        context: Context,
        recipientEmail: String,
        latestSynopsis: TripSynopsisReport? = null,
        isMonthly: Boolean = false,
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
        val csvFile = File(reportDir, "LaluMana-v35-Data-$tagSlug.csv")
        csvFile.writeText(buildCsvDataset(summary.trips), Charsets.UTF_8)

        val pngFile = File(reportDir, "LaluMana-v35-Infografik-$tagSlug.png")
        val bitmap = renderComparisonInfographicBitmap(latestSynopsis, summary)
        FileOutputStream(pngFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()

        val authority = "${context.packageName}.fileprovider"
        val pngUri = FileProvider.getUriForFile(context, authority, pngFile)
        val csvUri = FileProvider.getUriForFile(context, authority, csvFile)

        val subject = "LaluMana? v3.5 - Sinopsis Grafik & Data Kajian (${summary.periodLabel})"
        val body = buildEmailTextReport(latestSynopsis, summary)

        val attachments = arrayListOf(pngUri, csvUri)
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            if (cleanEmail.isNotEmpty()) putExtra(Intent.EXTRA_EMAIL, arrayOf(cleanEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, attachments)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "Hantar Grafik (.PNG) & Data (.CSV) Kajian LaluMana?")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        "Draf emel dengan lampiran Grafik (.PNG) dan Data (.CSV) dibuka."
    }

    private fun renderComparisonInfographicBitmap(
        latest: TripSynopsisReport?,
        period: PeriodTripSummary,
    ): Bitmap {
        val width = 1080
        val height = 1440
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor("#FFFDF7") }
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#334155")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#0F172A")
            textSize = 44f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#475569")
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#1E293B")
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#1E293B")
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        canvas.drawRoundRect(RectF(28f, 28f, width - 28f, height - 28f), 32f, 32f, framePaint)

        val headerBox = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor("#E0F2FE") }
        canvas.drawRoundRect(RectF(52f, 52f, width - 52f, 210f), 24f, 24f, headerBox)
        canvas.drawText("LaluMana? v3.5 — Sinopsis Kajian Laluan", 84f, 116f, titlePaint)
        val destTitle = latest?.destinationName ?: period.periodLabel
        canvas.drawText("Destinasi / Tempoh: $destTitle", 84f, 168f, subPaint)

        val actualKm = latest?.let { it.totalDistanceMeters / 1000.0 } ?: period.totalDistanceKm
        val actualMin = latest?.let { (it.totalElapsedSeconds / 60.0) } ?: (period.totalElapsedSeconds / 60.0)
        val avgSpd = latest?.averageSpeedKmh ?: period.overallAvgSpeedKmh
        val maxSpd = latest?.maxSpeedKmh ?: period.peakSpeedKmh

        val cards = listOf(
            Quad("Jarak Sebenar", String.format(Locale.US, "%.1f km", actualKm), "#DBEAFE", "#1D4ED8"),
            Quad("Masa Pemanduan", String.format(Locale.US, "%.0f min", actualMin), "#FFEDD5", "#C2410C"),
            Quad("Kelajuan Purata", String.format(Locale.US, "%.1f km/j", avgSpd), "#E0F7FA", "#0E7490"),
            Quad("Kelajuan Maksima", String.format(Locale.US, "%.1f km/j", maxSpd), "#EDE9FE", "#6D28D9"),
        )
        val gridTop = 242f
        val boxW = (width - 124f) / 2f
        val boxH = 155f
        cards.forEachIndexed { i, q ->
            val col = i % 2
            val row = i / 2
            val left = 52f + col * (boxW + 20f)
            val top = gridTop + row * (boxH + 18f)
            val rect = RectF(left, top, left + boxW, top + boxH)
            canvas.drawRoundRect(rect, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor(q.fill) })
            canvas.drawRoundRect(rect, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor(q.border)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            })
            canvas.drawText(q.label, left + 24f, top + 52f, subPaint)
            canvas.drawText(q.value, left + 24f, top + 114f, titlePaint)
        }

        val compTop = 615f
        canvas.drawText("Perbandingan Masa & Jarak: Laluan Anda vs Cadangan", 56f, compTop, sectionPaint)

        val rows = buildList {
            add(
                BarItem(
                    title = latest?.chosenRouteModeLabel ?: "Laluan Manual Anda",
                    sub = String.format(Locale.US, "%.0f min • %.1f km", actualMin, actualKm),
                    minutes = actualMin,
                    colorHex = "#D97706",
                    tag = "DIPANDU",
                )
            )
            latest?.benchmarksCompared?.take(3)?.forEach { b ->
                val bMin = b.durationSeconds / 60.0
                val bKm = b.distanceMeters / 1000.0
                add(
                    BarItem(
                        title = "${b.label} (${b.summaryRoad})",
                        sub = String.format(Locale.US, "%.0f min • %.1f km", bMin, bKm),
                        minutes = bMin,
                        colorHex = "#2563EB",
                        tag = b.badgeText,
                    )
                )
            }
        }

        val maxMin = maxOf(rows.maxOfOrNull { it.minutes } ?: 30.0, 1.0)
        var yCursor = compTop + 42f
        for (item in rows) {
            val cardRect = RectF(52f, yCursor, width - 52f, yCursor + 150f)
            canvas.drawRoundRect(cardRect, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#F8FAFC")
            })
            canvas.drawRoundRect(cardRect, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            })
            canvas.drawText(item.title, 76f, yCursor + 44f, bodyPaint)
            canvas.drawText("${item.sub}  [${item.tag}]", 76f, yCursor + 82f, subPaint)

            val barBg = RectF(76f, yCursor + 104f, width - 76f, yCursor + 128f)
            canvas.drawRoundRect(barBg, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#E2E8F0")
            })
            val ratio = (item.minutes / maxMin).coerceIn(0.08, 1.0).toFloat()
            val barFg = RectF(76f, yCursor + 104f, 76f + (barBg.width() * ratio), yCursor + 128f)
            canvas.drawRoundRect(barFg, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor(item.colorHex)
            })
            yCursor += 168f
        }

        canvas.drawText(
            "Lampiran: Grafik Infografik (.PNG) & Dataset Perbandingan (.CSV) • LaluMana? v3.5",
            56f,
            height - 56f,
            subPaint,
        )
        return bmp
    }

    private data class Quad(val label: String, val value: String, val fill: String, val border: String)
    private data class BarItem(val title: String, val sub: String, val minutes: Double, val colorHex: String, val tag: String)

    private fun buildEmailTextReport(latest: TripSynopsisReport?, s: PeriodTripSummary): String {
        fun hms(sec: Long): String {
            val h = sec / 3600L
            val m = (sec % 3600L) / 60L
            val rem = sec % 60L
            return String.format(Locale.US, "%d:%02d:%02d", h, m, rem)
        }
        val sb = StringBuilder()
        sb.appendLine("LAPORAN KAJIAN LALUMANA? v3.5 (GRAFIK .PNG + DATA .CSV)")
        sb.appendLine("Tempoh: ${s.periodLabel}")
        sb.appendLine("=======================================================")
        if (latest != null) {
            sb.appendLine("SINOPSIS TERKINI -> ${latest.destinationName}")
            sb.appendLine("Mod Laluan: ${latest.chosenRouteModeLabel}")
            sb.appendLine(
                String.format(
                    Locale.US,
                    "Jarak Sebenar: %.2f km | Masa Bergerak: %s | Masa Penuh: %s | Purata: %.1f km/j | Maks: %.1f km/j",
                    latest.totalDistanceMeters / 1000.0,
                    hms(latest.movingDurationSeconds),
                    hms(latest.totalElapsedSeconds),
                    latest.averageSpeedKmh,
                    latest.maxSpeedKmh,
                )
            )
            if (latest.benchmarksCompared.isNotEmpty()) {
                sb.appendLine("Perbandingan Laluan Sebenar vs Cadangan:")
                latest.benchmarksCompared.forEach { b ->
                    sb.appendLine(
                        String.format(
                            Locale.US,
                            "  * %s (%s): %.1f min, %.2f km -> %s",
                            b.label,
                            b.summaryRoad,
                            b.durationSeconds / 60.0,
                            b.distanceMeters / 1000.0,
                            b.badgeText,
                        )
                    )
                }
            }
            sb.appendLine()
        }
        sb.appendLine("RINGKASAN TEMPOH (${s.periodLabel}):")
        sb.appendLine("  - Jumlah Perjalanan : ${s.tripsCount}")
        sb.appendLine(String.format(Locale.US, "  - Jumlah Jarak      : %.2f km", s.totalDistanceKm))
        sb.appendLine("  - Jumlah Masa Penuh : ${hms(s.totalElapsedSeconds)}")
        sb.appendLine(String.format(Locale.US, "  - Kelajuan Purata   : %.1f km/j", s.overallAvgSpeedKmh))
        sb.appendLine()
        sb.appendLine("Dua fail dilampirkan: Infografik (.PNG) dan Dataset (.CSV).")
        return sb.toString()
    }

    private fun buildCsvDataset(trips: List<LoggedTripRecord>): String {
        fun esc(v: String): String = """ + v.replace(""", """") + """
        val sb = StringBuilder()
        sb.appendLine("Tarikh,Bulan,Masa_Mula,Masa_Tamat,Destinasi,Mod_Laluan,Jarak_KM,Masa_Bergerak_Saat,Masa_Penuh_Saat,Purata_KMJ,Maksima_KMJ,Hentian_Jam_Lebih_1Min,Melebihi_Had_Laju_Kali,Insiden_Dilaporkan,Perbandingan_Cadangan")
        for (t in trips) {
            sb.appendLine(
                listOf(
                    t.dateIso,
                    t.monthIso,
                    esc(t.startTime12h),
                    esc(t.endTime12h),
                    esc(t.destinationName),
                    esc(t.chosenRouteModeLabel),
                    String.format(Locale.US, "%.3f", t.distanceMeters / 1000.0),
                    t.movingDurationSeconds.toString(),
                    t.totalElapsedSeconds.toString(),
                    String.format(Locale.US, "%.2f", t.averageSpeedKmh),
                    String.format(Locale.US, "%.2f", t.maxSpeedKmh),
                    t.jamStopsOver1MinCount.toString(),
                    t.speedLimitExceedCount.toString(),
                    esc(t.incidentsSummary),
                    esc(t.comparisonSummaryText),
                ).joinToString(",")
            )
        }
        return sb.toString()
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
                    .put("routeMode", t.chosenRouteModeLabel)
                    .put("compText", t.comparisonSummaryText)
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
