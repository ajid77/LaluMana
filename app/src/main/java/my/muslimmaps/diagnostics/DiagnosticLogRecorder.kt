package my.muslimmaps.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import my.muslimmaps.BuildConfig
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Perakam Log Diagnostik & Ralat Tempatan Tanpa ADB:
 * - Menyimpan sehingga 80 rekod peristiwa penting (kehilangan/pemulihan GPS, Android Auto/HUR,
 *   ralat rangkaian/suara, dan sebarang crash tidak dijangka) ke dalam fail tempatan ringan.
 * - Direka khas untuk peranti yang dikunci akses ADB oleh telco (contohnya Honor 400 Smart)
 *   supaya laporan debug boleh disalin atau dikongsi terus dari menu aplikasi.
 */
object DiagnosticLogRecorder {
    private const val LOG_FILE_NAME = "lalumana_diagnostics.log"
    private const val MAX_ENTRIES = 80
    private val TIMESTAMP_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val FILE_STAMP_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    @Volatile
    private var crashHandlerInstalled = false

    fun installCrashHandler(context: Context) {
        if (crashHandlerInstalled) return
        synchronized(this) {
            if (crashHandlerInstalled) return
            val appCtx = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    recordError(
                        context = appCtx,
                        tag = "CRASH",
                        message = "Uncaught exception pada thread '${thread.name}'",
                        throwable = throwable,
                    )
                }
                previous?.uncaughtException(thread, throwable)
            }
            crashHandlerInstalled = true
            recordEvent(
                context = appCtx,
                tag = "APP",
                message = "Sesi bermula: LaluMana? v${BuildConfig.VERSION_NAME} (${Build.MANUFACTURER} ${Build.MODEL}, SDK ${Build.VERSION.SDK_INT})",
            )
        }
    }

    fun recordEvent(context: Context, tag: String, message: String) {
        appendEntry(context.applicationContext, level = "INFO", tag = tag, message = message, throwable = null)
    }

    fun recordWarning(context: Context, tag: String, message: String) {
        appendEntry(context.applicationContext, level = "WARN", tag = tag, message = message, throwable = null)
    }

    fun recordError(context: Context, tag: String, message: String, throwable: Throwable? = null) {
        appendEntry(context.applicationContext, level = "ERR", tag = tag, message = message, throwable = throwable)
    }

    @Synchronized
    private fun appendEntry(
        appCtx: Context,
        level: String,
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        runCatching {
            val file = logFile(appCtx)
            val stamp = LocalDateTime.now().format(TIMESTAMP_FMT)
            val formatted = formatLogEntry(stamp, level, tag, message, throwable)
            val existing = if (file.exists()) {
                file.readText(Charsets.UTF_8)
                    .split("\n---ENTRY---\n")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            } else {
                emptyList()
            }
            val updated = (existing + formatted).takeLast(MAX_ENTRIES)
            file.writeText(updated.joinToString("\n---ENTRY---\n"), Charsets.UTF_8)
        }
    }

    internal fun formatLogEntry(
        timestamp: String,
        level: String,
        tag: String,
        message: String,
        throwable: Throwable? = null,
    ): String {
        val cleanMsg = message.trim().replace("\r", "")
        val header = "[$timestamp] [$level/$tag] $cleanMsg"
        if (throwable == null) return header
        val frames = throwable.stackTrace.take(10).joinToString("\n") { "  at $it" }
        val causeLine = throwable.cause?.let { "\n  Caused by: ${it.javaClass.simpleName}: ${it.message}" }.orEmpty()
        return "$header\n  ${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}\n$frames$causeLine"
    }

    @Synchronized
    fun readRecentEntries(context: Context, limit: Int = 50): List<String> = runCatching {
        val file = logFile(context.applicationContext)
        if (!file.exists()) return emptyList()
        file.readText(Charsets.UTF_8)
            .split("\n---ENTRY---\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeLast(limit.coerceIn(1, MAX_ENTRIES))
    }.getOrDefault(emptyList())

    @Synchronized
    fun clearLogs(context: Context) {
        runCatching {
            val file = logFile(context.applicationContext)
            if (file.exists()) file.delete()
        }
    }

    fun buildExportReportText(context: Context): String {
        val entries = readRecentEntries(context, limit = MAX_ENTRIES)
        return buildString {
            appendLine("=== LAPORAN DIAGNOSTIK LALUMANA? ===")
            appendLine("Versi: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Peranti: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
            appendLine("Jumlah Rekod: ${entries.size}")
            appendLine("====================================")
            if (entries.isEmpty()) {
                appendLine("Tiada ralat atau log direkodkan setakat ini.")
            } else {
                entries.forEach { entry ->
                    appendLine(entry)
                    appendLine()
                }
            }
        }
    }

    fun copyLogsToClipboard(context: Context): Result<String> = runCatching {
        val appCtx = context.applicationContext
        val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: error("Papan keratan tidak tersedia.")
        val report = buildExportReportText(appCtx)
        cm.setPrimaryClip(ClipData.newPlainText("Log Diagnostik LaluMana?", report))
        "Log diagnostik disalin ke papan keratan!"
    }

    fun shareDiagnosticLogFile(context: Context): Result<String> = runCatching {
        val report = buildExportReportText(context)
        val dir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
        val stamp = LocalDateTime.now().format(FILE_STAMP_FMT)
        val file = File(dir, "LaluMana-Diagnostik-$stamp.txt")
        file.writeText(report, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Log Diagnostik LaluMana? v${BuildConfig.VERSION_NAME}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Kongsi Log Diagnostik LaluMana?")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        "Fail log diagnostik sedia untuk dikongsi."
    }

    private fun logFile(appCtx: Context): File = File(appCtx.filesDir, LOG_FILE_NAME)
}
