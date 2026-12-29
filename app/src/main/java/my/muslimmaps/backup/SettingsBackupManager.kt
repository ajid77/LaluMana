package my.muslimmaps.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import my.muslimmaps.analytics.TripAnalyticsJournal
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.HabitualRouteManager
import my.muslimmaps.navigation.UnplottedRoadLearner
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.places.PrivatePlacesRepository
import my.muslimmaps.places.QuickTagRepository
import my.muslimmaps.places.SearchHistoryRepository
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object SettingsBackupManager {
    private val PREF_BUCKETS = listOf(
        "user_settings",
        "doa_kenderaan_prefs",
        "lalumana_quick_tags",
        "lalumana_favourite_places",
        "lalumana_private_places",
        "lalumana_unplotted_roads",
    )

    fun defaultBackupFileName(): String {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
        return "LaluMana-Backup-$stamp.json"
    }

    fun buildBackupJsonString(context: Context): String {
        val appCtx = context.applicationContext
        val root = JSONObject()
        root.put("app", "LaluMana?")
        root.put("backupFormatVersion", 3)
        root.put("createdAtEpochMs", System.currentTimeMillis())

        val prefsContainer = JSONObject()
        for (bucket in PREF_BUCKETS) {
            val sp = appCtx.getSharedPreferences(bucket, Context.MODE_PRIVATE)
            val bObj = JSONObject()
            for ((k, v) in sp.all) {
                if (k == null || v == null) continue
                val entry = JSONObject()
                when (v) {
                    is Boolean -> entry.put("t", "bool").put("v", v)
                    is Int -> entry.put("t", "int").put("v", v)
                    is Long -> entry.put("t", "long").put("v", v)
                    is Float -> entry.put("t", "float").put("v", v.toDouble())
                    is String -> entry.put("t", "str").put("v", v)
                    else -> continue
                }
                bObj.put(k, entry)
            }
            prefsContainer.put(bucket, bObj)
        }
        root.put("sharedPreferences", prefsContainer)
        root.put("topBarQuickPlaces", QuickTagRepository.exportExplicitBackupObject(appCtx))
        root.put("favouritePlaces", FavouritePlacesRepository.exportJsonArray(appCtx))
        root.put("privatePlaces", PrivatePlacesRepository.exportJsonArray(appCtx))
        root.put("unplottedCommunityRoads", UnplottedRoadLearner.exportJsonArray(appCtx))
        root.put("searchHistory", SearchHistoryRepository.exportJsonArray(appCtx))
        root.put("habitualRoutes", HabitualRouteManager.exportJsonArray(appCtx))
        root.put("safetyAlerts", MalaysiaSafetyAlertRepository.exportJsonObject(appCtx))
        root.put("tripJournal", TripAnalyticsJournal.exportJsonObject(appCtx))
        return root.toString(2)
    }

    fun writeBackupToUri(context: Context, targetUri: Uri): Result<String> = runCatching {
        val appCtx = context.applicationContext
        val json = buildBackupJsonString(appCtx)
        val out = appCtx.contentResolver.openOutputStream(targetUri)
            ?: error("Tidak dapat membuka lokasi fail simpanan.")
        out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        val tkCount = QuickTagRepository.readAllTempatKebiasaan(appCtx).size
        val favCount = FavouritePlacesRepository.readAll(appCtx).size
        "Backup v3 disimpan (termasuk Rumah, Pejabat, $tkCount Tempat Kebiasaan & $favCount Lokasi Kesukaan)!"
    }

    fun shareBackupFileQuick(context: Context): Result<String> = runCatching {
        val json = buildBackupJsonString(context)
        val dir = File(context.cacheDir, "backups").apply { mkdirs() }
        val file = File(dir, defaultBackupFileName())
        file.writeText(json, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Backup Tetapan LaluMana? v3.0")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Simpan / Kongsi Fail Backup LaluMana?")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        "Fail backup sedia untuk dikongsi atau disimpan ke Google Drive / WhatsApp / Fail."
    }

    fun restoreBackupFromUri(context: Context, sourceUri: Uri): Result<String> = runCatching {
        val raw = context.contentResolver.openInputStream(sourceUri)
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: error("Fail backup tidak dapat dibaca.")
        restoreBackupFromJsonString(context, raw).getOrThrow()
    }

    fun restoreBackupFromJsonString(context: Context, raw: String): Result<String> = runCatching {
        val appCtx = context.applicationContext
        val root = JSONObject(raw)
        if (!root.optString("app").startsWith("LaluMana")) {
            error("Fail JSON ini bukan fail backup LaluMana? yang sah.")
        }

        val prefsContainer = root.optJSONObject("sharedPreferences")
        if (prefsContainer != null) {
            for (bucket in PREF_BUCKETS) {
                val bObj = prefsContainer.optJSONObject(bucket) ?: continue
                val ed = appCtx.getSharedPreferences(bucket, Context.MODE_PRIVATE).edit()
                val keys = bObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val entry = bObj.optJSONObject(k) ?: continue
                    when (entry.optString("t")) {
                        "bool" -> ed.putBoolean(k, entry.optBoolean("v"))
                        "int" -> ed.putInt(k, entry.optInt("v"))
                        "long" -> ed.putLong(k, entry.optLong("v"))
                        "float" -> ed.putFloat(k, entry.optDouble("v").toFloat())
                        "str" -> ed.putString(k, entry.optString("v"))
                    }
                }
                ed.commit()
            }
        }

        QuickTagRepository.importExplicitBackupObject(appCtx, root.optJSONObject("topBarQuickPlaces"))
        FavouritePlacesRepository.importJsonArray(appCtx, root.optJSONArray("favouritePlaces"))
        PrivatePlacesRepository.importJsonArray(appCtx, root.optJSONArray("privatePlaces"))
        UnplottedRoadLearner.importJsonArray(appCtx, root.optJSONArray("unplottedCommunityRoads"))
        SearchHistoryRepository.importJsonArray(appCtx, root.optJSONArray("searchHistory"))
        HabitualRouteManager.importJsonArray(appCtx, root.optJSONArray("habitualRoutes"))
        MalaysiaSafetyAlertRepository.importJsonObject(appCtx, root.optJSONObject("safetyAlerts"))
        TripAnalyticsJournal.importJsonObject(appCtx, root.optJSONObject("tripJournal"))

        GuidanceState.initAudioMode(appCtx)
        GoogleLiveTrafficRepository.initAndReadEnabled(appCtx)

        val tkCount = QuickTagRepository.readAllTempatKebiasaan(appCtx).size
        val favCount = FavouritePlacesRepository.readAll(appCtx).size
        "Tetapan dipulihkan: Rumah, Pejabat, $tkCount Tempat Kebiasaan & $favCount Lokasi Kesukaan!"
    }
}
