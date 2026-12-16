package my.muslimmaps.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val cleanVersion: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val htmlReleaseUrl: String,
    val isNewerThanInstalled: Boolean,
)

object GitHubReleaseUpdater {
    private const val API_LATEST_RELEASE = "https://api.github.com/repos/ajid77/LaluMana/releases/latest"
    const val REPO_RELEASES_WEB = "https://github.com/ajid77/LaluMana/releases"
    private const val PREFS_UPDATE = "user_settings"
    private const val KEY_AUTO_CHECK = "auto_check_github_release"
    private const val KEY_SKIPPED_TAG = "skipped_github_release_tag"

    fun isAutoCheckEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_CHECK, true)

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_CHECK, enabled)
            .apply()
    }

    fun markTagDismissed(context: Context, tag: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIPPED_TAG, tag)
            .apply()
    }

    fun wasTagDismissed(context: Context, tag: String): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_UPDATE, Context.MODE_PRIVATE)
            .getString(KEY_SKIPPED_TAG, "") == tag

    suspend fun checkLatestRelease(): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(API_LATEST_RELEASE).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LaluMana/${BuildConfig.VERSION_NAME} Android")
            }
            try {
                if (conn.responseCode !in 200..299) error("GitHub HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name").trim()
                if (tag.isEmpty()) error("Tiada tag release ditemui")
                val cleanRemote = tag.removePrefix("v").removePrefix("V").trim()
                val title = json.optString("name").ifBlank { "LaluMana? $tag" }
                val notes = json.optString("body").ifBlank { "Kemas kini baharu tersedia di GitHub ajid77/LaluMana." }
                val htmlUrl = json.optString("html_url").ifBlank { REPO_RELEASES_WEB }

                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        val dl = asset.optString("browser_download_url")
                        if (name.endsWith(".apk", ignoreCase = true) && dl.isNotBlank()) {
                            apkUrl = dl
                            break
                        }
                    }
                }

                val newer = compareSemVer(cleanRemote, BuildConfig.VERSION_NAME) > 0
                GitHubReleaseInfo(
                    tagName = tag,
                    cleanVersion = cleanRemote,
                    title = title,
                    releaseNotes = notes,
                    apkDownloadUrl = apkUrl,
                    htmlReleaseUrl = htmlUrl,
                    isNewerThanInstalled = newer,
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    fun startAutomaticApkDownload(context: Context, release: GitHubReleaseInfo): Result<String> = runCatching {
        val appCtx = context.applicationContext
        val apkUrl = release.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            appCtx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlReleaseUrl))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return@runCatching "Membuka halaman muat turun GitHub Release ${release.tagName}..."
        }

        val dm = appCtx.getSystemService(DownloadManager::class.java)
            ?: error("DownloadManager sistem tidak tersedia.")
        val fileName = "LaluMana-${release.tagName}.apk"
        val req = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("Memuat turun LaluMana? ${release.tagName}")
            .setDescription("Muat turun automatik dari GitHub ajid77/LaluMana")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)

        val downloadId = dm.enqueue(req)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id != downloadId) return
                runCatching { appCtx.unregisterReceiver(this) }
                val uri = runCatching { dm.getUriForDownloadedFile(downloadId) }.getOrNull() ?: return
                runCatching {
                    val install = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    appCtx.startActivity(install)
                }
            }
        }
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) {
            appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            ContextCompat.registerReceiver(appCtx, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }

        "Memuat turun $fileName secara automatik ke folder Downloads (pantau pada bar notifikasi atas)."
    }

    private fun compareSemVer(remoteVer: String, localVer: String): Int {
        val rParts = remoteVer.split(".", "-").mapNotNull { it.toIntOrNull() }
        val lParts = localVer.removePrefix("v").split(".", "-").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}
