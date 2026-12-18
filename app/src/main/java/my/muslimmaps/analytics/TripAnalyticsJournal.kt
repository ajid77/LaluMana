package my.muslimmaps.analytics

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import my.muslimmaps.navigation.RouteComparisonEntry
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
import kotlin.math.abs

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
    val chosenRouteLabel: String = "Laluan Dipandu",
    val usedManualCustomPattern: Boolean = false,
    val patternLearned: Boolean = false,
    val routeComparisonsSummary: String = "Tiada data perbandingan",
    val routeComparisons: List<RouteComparisonEntry> = emptyList(),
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
    private const val KEY_PENDING_EMAIL_FLAG = "pending_car_email_export"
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

    fun markPendingEmailFromCar(context: Context, pending: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PENDING_EMAIL_FLAG, pending)
            .apply()
    }

    fun consumePendingEmailFromCar(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val was = prefs.getBoolean(KEY_PENDING_EMAIL_FLAG, false)
        if (was) prefs.edit().putBoolean(KEY_PENDING_EMAIL_FLAG, false).apply()
        return was
    }

    fun formatComparisonDeltaBadge(entry: RouteComparisonEntry): String {
        val diffMin = (entry.savedDurationSeconds / 60.0).toInt()
        val timePart = when {
            diffMin > 0 -> "Jimat ${diffMin}m"
            diffMin < 0 -> "+${abs(diffMin)}m"
            else -> "Masa Sama"
        }
        val deltaKm = entry.deltaDistanceMeters / 1000.0
        val distPart = when {
            deltaKm <= -0.05 -> String.format(Locale.US, "%.1f km", deltaKm)
            deltaKm >= 0.05 -> String.format(Locale.US, "+%.1f km", deltaKm)
            else -> "0.0 km"
        }
        return "$timePart | $distPart"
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

        val cmpSummary = if (synopsis.routeComparisons.isEmpty()) {
            "Tiada cadangan alternatif"
        } else {
            synopsis.routeComparisons.joinToString(" ; ") { c ->
                val bmMin = (c.benchmarkDurationSeconds / 60L).coerceAtLeast(1L)
                val bmKm = String.format(Locale.US, "%.1f km", c.benchmarkDistanceMeters / 1000.0)
                "${c.label}: ${bmMin}m ($bmKm) [${formatComparisonDeltaBadge(c)}]"
            }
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
            chosenRouteLabel = synopsis.chosenRouteLabel,
            usedManualCustomPattern = synopsis.usedManualCustomPattern,
            patternLearned = synopsis.patternLearned,
            routeComparisonsSummary = cmpSummary,
            routeComparisons = synopsis.routeComparisons,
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
                    val cmpArr = o.optJSONArray("cmpList")
                    val cmpEntries = buildList {
                        if (cmpArr != null) {
                            for (j in 0 until cmpArr.length()) {
                                val co = cmpArr.optJSONObject(j) ?: continue
                                add(
                                    RouteComparisonEntry(
                                        label = co.optString("lbl", "Route"),
                                        benchmarkDurationSeconds = co.optLong("bmSec", 60L),
                                        benchmarkDistanceMeters = co.optDouble("bmDist", 0.0),
                                        savedDurationSeconds = co.optLong("savSec", 0L),
                                        deltaDistanceMeters = co.optDouble("dDist", 0.0),
                                        matchedDriverPath = co.optBoolean("matched", false),
                                    )
                                )
                            }
                        }
                    }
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
                            chosenRouteLabel = o.optString("chosenLbl", "Laluan Dipandu"),
                            usedManualCustomPattern = o.optBoolean("manualPat", false),
                            patternLearned = o.optBoolean("patLearned", false),
                            routeComparisonsSummary = o.optString("cmpSum", "Tiada data perbandingan"),
                            routeComparisons = cmpEntries,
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

    fun launchSingleTripEmailReport(
        context: Context,
        synopsis: TripSynopsisReport,
        recipientEmail: String = readRecipientEmail(context),
    ): Result<String> = runCatching {
        val cleanEmail = recipientEmail.trim()
        if (cleanEmail.isNotEmpty()) saveRecipientEmail(context, cleanEmail)

        val dateSlug = LocalDate.now(PrayerScheduleHelper.MALAYSIA_ZONE).toString()
        val reportDir = File(context.cacheDir, "trip_reports").apply { mkdirs() }
        val pngFile = File(reportDir, "LaluMana-Sinopsis-$dateSlug.png")
        val csvFile = File(reportDir, "LaluMana-Data-Perbandingan-$dateSlug.csv")

        renderSynopsisInfographicPng(synopsis, dateSlug, pngFile)

        val latestTrips = readAll(context)
        val matchingRecords = if (latestTrips.isNotEmpty()) listOf(latestTrips.first()) else emptyList()
        csvFile.writeText(buildCsvDataset(matchingRecords, fallbackSynopsis = synopsis), Charsets.UTF_8)

        val pngUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pngFile)
        val csvUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)

        val subject = "LaluMana? v3.5.0 - Sinopsis & Perbandingan Laluan (${synopsis.destinationName})"
        val body = buildSingleSynopsisEmailText(synopsis, dateSlug)
        openMultiAttachmentEmailChooser(context, cleanEmail, subject, body, arrayListOf(pngUri, csvUri))
        "Draf emel kajian dibuka bersama Infografik PNG & Dataset CSV."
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

        val pngFile = File(reportDir, "LaluMana-Infografik-$tagSlug.png")
        val latestTrip = summary.trips.firstOrNull()
        val uris = ArrayList<Uri>()
        if (latestTrip != null) {
            val synFromRecord = TripSynopsisReport(
                destinationName = latestTrip.destinationName,
                totalDistanceMeters = latestTrip.distanceMeters,
                movingDurationSeconds = latestTrip.movingDurationSeconds,
                totalElapsedSeconds = latestTrip.totalElapsedSeconds,
                averageSpeedKmh = latestTrip.averageSpeedKmh,
                maxSpeedKmh = latestTrip.maxSpeedKmh,
                zeroSpeedStopsOverOneMinCount = latestTrip.jamStopsOver1MinCount,
                speedLimitExceedCount = latestTrip.speedLimitExceedCount,
                worstOverspeedSummary = latestTrip.worstOverspeedSummary,
                incidentCountsByTitle = emptyMap(),
                usedManualCustomPattern = latestTrip.usedManualCustomPattern,
                patternLearned = latestTrip.patternLearned,
                chosenRouteLabel = latestTrip.chosenRouteLabel,
                routeComparisons = latestTrip.routeComparisons,
            )
            renderSynopsisInfographicPng(synFromRecord, latestTrip.dateIso.ifBlank { tagSlug }, pngFile)
            uris += FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pngFile)
        }
        uris += csvUri

        val subject = "LaluMana? v3.5.0 - Laporan Kajian Perjalanan ${summary.periodLabel}"
        val body = buildEmailTextReport(summary)
        openMultiAttachmentEmailChooser(context, cleanEmail, subject, body, uris)
        "Draf emel kajian (${summary.tripsCount} perjalanan) berserta Grafik PNG & CSV dibuka."
    }

    private fun openMultiAttachmentEmailChooser(
        context: Context,
        cleanEmail: String,
        subject: String,
        body: String,
        uris: ArrayList<Uri>,
    ) {
        val intent = if (uris.size > 1) {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                if (cleanEmail.isNotEmpty()) putExtra(Intent.EXTRA_EMAIL, arrayOf(cleanEmail))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                val clip = ClipData.newUri(context.contentResolver, "LaluMana Report", uris.first())
                for (i in 1 until uris.size) clip.addItem(ClipData.Item(uris[i]))
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                if (cleanEmail.isNotEmpty()) putExtra(Intent.EXTRA_EMAIL, arrayOf(cleanEmail))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                uris.firstOrNull()?.let { putExtra(Intent.EXTRA_STREAM, it) }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(
            Intent.createChooser(intent, "Hantar Emel Kajian & Infografik LaluMana?")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun renderSynopsisInfographicPng(
        synopsis: TripSynopsisReport,
        dateLabel: String,
        outFile: File,
    ) {
        val width = 1080
        val rowsCount = synopsis.routeComparisons.size.coerceAtMost(4)
        val height = 1040 + (rowsCount * 145)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        canvas.drawColor(Color.parseColor("#F1F5F9"))

        val cardRect = RectF(42f, 42f, width - 42f, height - 42f)
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFDF7")
            style = Paint.Style.FILL
        }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardFill)
        canvas.drawRoundRect(cardRect, 48f, 48f, cardBorder)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText("Sinopsis & Kajian Laluan LaluMana? v3.5", 92f, 132f, titlePaint)
        val destClean = synopsis.destinationName.take(44)
        canvas.drawText("Tiba: $destClean  •  Tarikh: $dateLabel", 92f, 184f, subPaint)

        val distKm = String.format(Locale.US, "%.1f km", synopsis.totalDistanceMeters / 1000.0)
        val durMin = "${(synopsis.totalElapsedSeconds / 60L).coerceAtLeast(1L)} min"
        val avgSpd = String.format(Locale.US, "%.1f km/j", synopsis.averageSpeedKmh)
        val discipline = if (synopsis.speedLimitExceedCount == 0) {
            "Patuh Had Laju • Jam: ${synopsis.zeroSpeedStopsOverOneMinCount}x"
        } else {
            "Had Laju: ${synopsis.speedLimitExceedCount}x • Jam: ${synopsis.zeroSpeedStopsOverOneMinCount}x"
        }

        data class TileSpec(val rect: RectF, val bg: String, val stroke: String, val value: String, val label: String)
        val colW = (width - 214f) / 2f
        val tiles = listOf(
            TileSpec(RectF(92f, 232f, 92f + colW, 392f), "#E0F2FE", "#0284C7", distKm, "Jarak Sebenar"),
            TileSpec(RectF(122f + colW, 232f, 122f + colW * 2, 392f), "#FFEDD5", "#EA580C", durMin, "Masa Pemanduan"),
            TileSpec(RectF(92f, 418f, 92f + colW, 578f), "#ECFEFF", "#0891B2", avgSpd, "Kelajuan Purata (Maks ${String.format(Locale.US, "%.0f", synopsis.maxSpeedKmh)})"),
            TileSpec(RectF(122f + colW, 418f, 122f + colW * 2, 578f), "#F3E8FF", "#7C3AED", discipline, "Disiplin & Trafik"),
        )
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 25f
        }
        for (t in tiles) {
            val tf = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(t.bg); style = Paint.Style.FILL }
            val ts = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(t.stroke); style = Paint.Style.STROKE; strokeWidth = 3f }
            canvas.drawRoundRect(t.rect, 28f, 28f, tf)
            canvas.drawRoundRect(t.rect, 28f, 28f, ts)
            canvas.drawText(t.value, t.rect.left + 30f, t.rect.top + 74f, valPaint)
            canvas.drawText(t.label, t.rect.left + 30f, t.rect.top + 122f, lblPaint)
        }

        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Perbandingan Laluan Anda vs Cadangan (Masa & Jarak)", 92f, 656f, secPaint)

        val actualMin = (synopsis.totalElapsedSeconds / 60L).coerceAtLeast(1L)
        val maxSec = maxOf(
            synopsis.totalElapsedSeconds,
            synopsis.routeComparisons.maxOfOrNull { it.benchmarkDurationSeconds } ?: synopsis.totalElapsedSeconds,
        ).coerceAtLeast(60L)

        fun drawBarRow(
            topY: Float,
            rowTitle: String,
            subMetrics: String,
            badgeText: String,
            badgeBg: String,
            badgeFg: String,
            barColor: String,
            ratio: Float,
        ) {
            val rowTitleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 29f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rowSubP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 25f
            }
            canvas.drawText(rowTitle.take(36), 92f, topY + 34f, rowTitleP)
            canvas.drawText(subMetrics, 92f, topY + 70f, rowSubP)

            val bPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(badgeFg)
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bw = bPaint.measureText(badgeText) + 38f
            val bRect = RectF(width - 92f - bw, topY + 6f, width - 92f, topY + 52f)
            canvas.drawRoundRect(bRect, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(badgeBg) })
            canvas.drawText(badgeText, bRect.left + 19f, bRect.top + 32f, bPaint)

            val trackRect = RectF(92f, topY + 86f, width - 92f, topY + 110f)
            canvas.drawRoundRect(trackRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") })
            val fillW = ((width - 184f) * ratio.coerceIn(0.12f, 1f))
            val fillRect = RectF(92f, topY + 86f, 92f + fillW, topY + 110f)
            canvas.drawRoundRect(fillRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(barColor) })
        }

        val driverBadge = if (synopsis.patternLearned || synopsis.usedManualCustomPattern) "Corak Dipelajari" else "Laluan Dipilih"
        drawBarRow(
            topY = 695f,
            rowTitle = synopsis.chosenRouteLabel,
            subMetrics = "$actualMin min • $distKm",
            badgeText = driverBadge,
            badgeBg = "#FEF3C7",
            badgeFg = "#B45309",
            barColor = "#F59E0B",
            ratio = synopsis.totalElapsedSeconds.toFloat() / maxSec.toFloat(),
        )

        var curY = 840f
        for (cmp in synopsis.routeComparisons.take(4)) {
            val bmMin = (cmp.benchmarkDurationSeconds / 60L).coerceAtLeast(1L)
            val bmKm = String.format(Locale.US, "%.1f km", cmp.benchmarkDistanceMeters / 1000.0)
            val badge = formatComparisonDeltaBadge(cmp)
            val savedPositive = cmp.savedDurationSeconds >= 0L
            drawBarRow(
                topY = curY,
                rowTitle = cmp.label,
                subMetrics = "$bmMin min • $bmKm",
                badgeText = badge,
                badgeBg = if (savedPositive) "#DCFCE7" else "#FFEDD5",
                badgeFg = if (savedPositive) "#15803D" else "#C2410C",
                barColor = "#60A5FA",
                ratio = cmp.benchmarkDurationSeconds.toFloat() / maxSec.toFloat(),
            )
            curY += 145f
        }

        val footerP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 24f
        }
        canvas.drawText("Dijana automatik oleh Smart Route Engine LaluMana? v3.5.0 • github.com/ajid77/LaluMana", 92f, height - 80f, footerP)

        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()
    }

    private fun buildSingleSynopsisEmailText(s: TripSynopsisReport, dateLabel: String): String {
        val distKm = String.format(Locale.US, "%.2f km", s.totalDistanceMeters / 1000.0)
        val elMin = (s.totalElapsedSeconds / 60L).coerceAtLeast(1L)
        val movMin = (s.movingDurationSeconds / 60L).coerceAtLeast(1L)
        val sb = StringBuilder()
        sb.appendLine("SINOPSIS & KAJIAN PERBANDINGAN LALUAN - LALUMANA? v3.5.0")
        sb.appendLine("Tarikh: $dateLabel | Destinasi: ${s.destinationName}")
        sb.appendLine("==========================================================")
        sb.appendLine("• Laluan Dipilih     : ${s.chosenRouteLabel}${if (s.patternLearned) " [Corak Dipelajari]" else ""}")
        sb.appendLine("• Jarak Sebenar      : $distKm")
        sb.appendLine("• Masa Pemanduan     : $elMin minit (Bergerak aktif: $movMin minit)")
        sb.appendLine(String.format(Locale.US, "• Kelajuan Purata    : %.1f km/j (Maks: %.1f km/j)", s.averageSpeedKmh, s.maxSpeedKmh))
        sb.appendLine("• Hentian Jam (>1m)  : ${s.zeroSpeedStopsOverOneMinCount} kali")
        sb.appendLine("• Rekod Had Laju     : ${s.speedLimitExceedCount} kali (${s.worstOverspeedSummary ?: "Patuh Had Laju"})")
        sb.appendLine()
        sb.appendLine("PERBANDINGAN LALUAN ANDA VS CADANGAN (MASA & JARAK):")
        if (s.routeComparisons.isEmpty()) {
            sb.appendLine("  (Tiada laluan alternatif direkodkan bagi sesi ini)")
        } else {
            s.routeComparisons.forEach { c ->
                val bmMin = (c.benchmarkDurationSeconds / 60L).coerceAtLeast(1L)
                val bmKm = String.format(Locale.US, "%.2f km", c.benchmarkDistanceMeters / 1000.0)
                sb.appendLine("  - ${c.label}: $bmMin min | $bmKm -> [${formatComparisonDeltaBadge(c)}]")
            }
        }
        sb.appendLine()
        sb.appendLine("Lampiran disertakan: (1) Infografik Visual PNG, dan (2) Dataset Kajian CSV.")
        return sb.toString()
    }

    private fun buildEmailTextReport(s: PeriodTripSummary): String {
        fun hms(sec: Long): String {
            val h = sec / 3600L
            val m = (sec % 3600L) / 60L
            val rem = sec % 60L
            return String.format(Locale.US, "%d:%02d:%02d", h, m, rem)
        }
        val sb = StringBuilder()
        sb.appendLine("LAPORAN KAJIAN PERJALANAN & PERBANDINGAN LALUAN - LALUMANA? v3.5.0")
        sb.appendLine("Tempoh Kajian: ${s.periodLabel}")
        sb.appendLine("==================================================================")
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
        sb.appendLine("2. PERINCIAN SETIAP PERJALANAN & PERBANDINGAN LALUAN:")
        if (s.trips.isEmpty()) {
            sb.appendLine("   (Tiada perjalanan ditamatkan dalam tempoh ini).")
        } else {
            s.trips.forEachIndexed { idx, t ->
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "   %d) [%s | %s - %s] -> %s | %s | %.2f km | Masa %s | Purata %.1f km/j | Perbandingan: %s",
                        idx + 1,
                        t.dateIso,
                        t.startTime12h,
                        t.endTime12h,
                        t.destinationName,
                        t.chosenRouteLabel,
                        t.distanceMeters / 1000.0,
                        hms(t.totalElapsedSeconds),
                        t.averageSpeedKmh,
                        t.routeComparisonsSummary,
                    )
                )
            }
        }
        sb.appendLine()
        sb.appendLine("Nota: Infografik PNG & dataset CSV dilampirkan bersama emel ini untuk kajian lanjut.")
        sb.appendLine("\"Ijazah terbaik datangnya dari jalanan\" - https://github.com/ajid77/LaluMana")
        return sb.toString()
    }

    private fun buildCsvDataset(
        trips: List<LoggedTripRecord>,
        fallbackSynopsis: TripSynopsisReport? = null,
    ): String {
        fun esc(v: String): String = "\"" + v.replace("\"", "\"\"") + "\""
        val sb = StringBuilder()
        sb.appendLine("Tarikh,Bulan,Masa_Mula,Masa_Tamat,Destinasi,Laluan_Dipilih,Corak_Manual_Dipelajari,Jarak_Sebenar_KM,Masa_Bergerak_Saat,Masa_Penuh_Saat,Purata_KMJ,Maksima_KMJ,Hentian_Jam_Lebih_1Min,Melebihi_Had_Laju_Kali,RouteA_Masa_Min,RouteA_Jarak_KM,RouteB_Masa_Min,RouteB_Jarak_KM,RouteC_Masa_Min,RouteC_Jarak_KM,Ringkasan_Perbandingan_Delta,Insiden_Dilaporkan,Mod_Musafir")
        if (trips.isEmpty() && fallbackSynopsis != null) {
            val today = LocalDate.now(PrayerScheduleHelper.MALAYSIA_ZONE).toString()
            val cA = fallbackSynopsis.routeComparisons.getOrNull(0)
            val cB = fallbackSynopsis.routeComparisons.getOrNull(1)
            val cC = fallbackSynopsis.routeComparisons.getOrNull(2)
            val cmpSum = fallbackSynopsis.routeComparisons.joinToString("; ") { "${it.label}: ${formatComparisonDeltaBadge(it)}" }
            sb.appendLine(
                listOf(
                    today,
                    today.take(7),
                    esc("-"),
                    esc("-"),
                    esc(fallbackSynopsis.destinationName),
                    esc(fallbackSynopsis.chosenRouteLabel),
                    if (fallbackSynopsis.patternLearned) "YA" else "TIDAK",
                    String.format(Locale.US, "%.3f", fallbackSynopsis.totalDistanceMeters / 1000.0),
                    fallbackSynopsis.movingDurationSeconds.toString(),
                    fallbackSynopsis.totalElapsedSeconds.toString(),
                    String.format(Locale.US, "%.2f", fallbackSynopsis.averageSpeedKmh),
                    String.format(Locale.US, "%.2f", fallbackSynopsis.maxSpeedKmh),
                    fallbackSynopsis.zeroSpeedStopsOverOneMinCount.toString(),
                    fallbackSynopsis.speedLimitExceedCount.toString(),
                    cA?.let { (it.benchmarkDurationSeconds / 60L).toString() } ?: "",
                    cA?.let { String.format(Locale.US, "%.2f", it.benchmarkDistanceMeters / 1000.0) } ?: "",
                    cB?.let { (it.benchmarkDurationSeconds / 60L).toString() } ?: "",
                    cB?.let { String.format(Locale.US, "%.2f", it.benchmarkDistanceMeters / 1000.0) } ?: "",
                    cC?.let { (it.benchmarkDurationSeconds / 60L).toString() } ?: "",
                    cC?.let { String.format(Locale.US, "%.2f", it.benchmarkDistanceMeters / 1000.0) } ?: "",
                    esc(cmpSum),
                    esc("Tiada"),
                    esc("MUKIM_TAMAM"),
                ).joinToString(",")
            )
            return sb.toString()
        }
        for (t in trips) {
            val cA = t.routeComparisons.getOrNull(0)
            val cB = t.routeComparisons.getOrNull(1)
            val cC = t.routeComparisons.getOrNull(2)
            sb.appendLine(
                listOf(
                    t.dateIso,
                    t.monthIso,
                    esc(t.startTime12h),
                    esc(t.endTime12h),
                    esc(t.destinationName),
                    esc(t.chosenRouteLabel),
                    if (t.patternLearned || t.usedManualCustomPattern) "YA" else "TIDAK",
                    String.format(Locale.US, "%.3f", t.distanceMeters / 1000.0),
                    t.movingDurationSeconds.toString(),
                    t.totalElapsedSeconds.toString(),
                    String.format(Locale.US, "%.2f", t.averageSpeedKmh),
                    String.format(Locale.US, "%.2f", t.maxSpeedKmh),
                    t.jamStopsOver1MinCount.toString(),
                    t.speedLimitExceedCount.toString(),
                    cA?.let { (it.benchmarkDurationSeconds / 60L).toString() } ?: "",
                    cA?.let { String.format(Locale.US, "%.2f", it.benchmarkDistanceMeters / 1000.0) } ?: "",
                    cB?.let { (it.benchmarkDurationSeconds / 60L).toString() } ?: "",
                    cB?.let { String.format(Locale.US, "%.2f", it.benchmarkDistanceMeters / 1000.0) } ?: "",
                    cC?.let { (it.benchmarkDurationSeconds / 60L).toString() } ?: "",
                    cC?.let { String.format(Locale.US, "%.2f", it.benchmarkDistanceMeters / 1000.0) } ?: "",
                    esc(t.routeComparisonsSummary),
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
            val cmpArr = JSONArray()
            for (c in t.routeComparisons) {
                cmpArr.put(
                    JSONObject()
                        .put("lbl", c.label)
                        .put("bmSec", c.benchmarkDurationSeconds)
                        .put("bmDist", c.benchmarkDistanceMeters)
                        .put("savSec", c.savedDurationSeconds)
                        .put("dDist", c.deltaDistanceMeters)
                        .put("matched", c.matchedDriverPath)
                )
            }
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
                    .put("chosenLbl", t.chosenRouteLabel)
                    .put("manualPat", t.usedManualCustomPattern)
                    .put("patLearned", t.patternLearned)
                    .put("cmpSum", t.routeComparisonsSummary)
                    .put("cmpList", cmpArr)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TRIPS, arr.toString())
            .apply()
    }
}
