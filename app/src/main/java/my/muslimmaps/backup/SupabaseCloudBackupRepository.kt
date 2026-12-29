package my.muslimmaps.backup

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.BuildConfig
import my.muslimmaps.report.SupabaseCommunityReportRepository
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Menguruskan Log Masuk Google pilihan (opt-in) dan Auto-Backup / Auto-Restore
 * tetapan LaluMana? ke jadual `user_backups` di Supabase.
 *
 * Mod lalai aplikasi kekal anonymous sehingga pengguna memilih untuk log masuk Google.
 */
object SupabaseCloudBackupRepository {
    private const val PREFS = "lalumana_cloud_backup"
    private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
    private const val KEY_LAST_BACKUP_MS = "last_cloud_backup_ms"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var autoBackupJob: Job? = null

    val isGoogleSignInConfigured: Boolean
        get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank() && SupabaseCommunityReportRepository.isConfigured

    fun isAutoBackupEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_BACKUP, true)

    fun setAutoBackupEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_BACKUP, enabled)
            .apply()
    }

    fun lastBackupEpochMs(context: Context): Long =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_BACKUP_MS, 0L)

    suspend fun signInWithGoogleAndSync(context: Context): Result<String> {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    "GOOGLE_WEB_CLIENT_ID belum dikonfigurasi. Sila tambah Web Client ID Google dalam secrets.properties / GitHub Secrets."
                )
            )
        }
        val activity = findActivity(context)
            ?: return Result.failure(IllegalStateException("Sila log masuk daripada skrin utama telefon."))

        return runCatching {
            val credentialManager = CredentialManager.create(activity)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                error("Kelayakan Google ID tidak sah.")
            }
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val account = SupabaseCommunityReportRepository.signInWithGoogleIdToken(
                context = activity.applicationContext,
                idToken = googleCred.idToken,
                email = googleCred.id,
                displayName = googleCred.displayName,
            ).getOrThrow()

            val restored = restoreLatestBackup(activity.applicationContext, silentIfMissing = true).getOrNull()
            if (restored != null) {
                "Log masuk berjaya (${account.email ?: "Google"}) & $restored"
            } else {
                val uploaded = uploadBackup(activity.applicationContext).getOrNull()
                if (uploaded != null) {
                    "Log masuk berjaya (${account.email ?: "Google"}) & backup awal disimpan ke awan."
                } else {
                    "Log masuk Google berjaya (${account.email ?: "Google"})."
                }
            }
        }
    }

    suspend fun signOutToAnonymous(context: Context): Result<String> = runCatching {
        val appCtx = context.applicationContext
        runCatching {
            CredentialManager.create(appCtx).clearCredentialState(ClearCredentialStateRequest())
        }
        SupabaseCommunityReportRepository.signOutToAnonymous(appCtx)
        "Log keluar selesai. Aplikasi kembali kepada mod Anonymous."
    }

    suspend fun uploadBackup(context: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val account = SupabaseCommunityReportRepository.currentAccountInfo(appCtx)
            check(account.isGoogleSignedIn && account.userId.isNotBlank()) {
                "Sila log masuk dengan Google Account untuk simpan backup ke awan."
            }
            val jsonString = SettingsBackupManager.buildBackupJsonString(appCtx)
            val payloadJson = JSONObject(jsonString)
            val row = JSONObject()
                .put("user_id", account.userId)
                .put("email", account.email ?: "")
                .put("backup_version", payloadJson.optInt("backupFormatVersion", 3))
                .put("payload", payloadJson)
                .put("updated_at", Instant.now().toString())

            SupabaseCommunityReportRepository.authorizedRequest(
                context = appCtx,
                method = "POST",
                path = "/rest/v1/user_backups?on_conflict=user_id",
                body = row.toString(),
                prefer = "resolution=merge-duplicates,return=minimal",
            )
            val nowMs = System.currentTimeMillis()
            appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_BACKUP_MS, nowMs)
                .apply()
            "Backup awan berjaya disimpan (${account.email ?: "Google"})."
        }
    }

    suspend fun restoreLatestBackup(
        context: Context,
        silentIfMissing: Boolean = false,
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val account = SupabaseCommunityReportRepository.currentAccountInfo(appCtx)
            check(account.isGoogleSignedIn && account.userId.isNotBlank()) {
                "Sila log masuk dengan Google Account untuk pulihkan backup awan."
            }
            val raw = SupabaseCommunityReportRepository.authorizedRequest(
                context = appCtx,
                method = "GET",
                path = "/rest/v1/user_backups?user_id=eq.${account.userId}&select=payload,updated_at&limit=1",
            )
            val rows = JSONArray(raw)
            if (rows.length() == 0) {
                if (silentIfMissing) return@runCatching null
                error("Tiada backup awan ditemui untuk akaun ini lagi.")
            }
            val row = rows.optJSONObject(0) ?: error("Format backup awan tidak sah.")
            val payload = row.optJSONObject("payload") ?: error("Kandungan backup awan kosong.")
            val msg = SettingsBackupManager.restoreBackupFromJsonString(appCtx, payload.toString()).getOrThrow()
            val updatedMs = runCatching { Instant.parse(row.optString("updated_at")).toEpochMilli() }
                .getOrDefault(System.currentTimeMillis())
            appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_BACKUP_MS, updatedMs)
                .apply()
            msg
        }
    }

    /**
     * Menjadualkan auto-backup senyap ke Supabase jika pengguna sudah log masuk Google
     * dan fungsi Auto-Backup diaktifkan.
     */
    fun scheduleAutoBackup(context: Context, delayMs: Long = 5_000L) {
        val appCtx = context.applicationContext
        val account = SupabaseCommunityReportRepository.currentAccountInfo(appCtx)
        if (!account.isGoogleSignedIn || !isAutoBackupEnabled(appCtx)) return
        autoBackupJob?.cancel()
        autoBackupJob = scope.launch {
            delay(delayMs)
            uploadBackup(appCtx)
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
