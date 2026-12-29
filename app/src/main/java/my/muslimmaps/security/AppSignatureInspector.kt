package my.muslimmaps.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest
import java.util.Locale

data class ApkSigningSummary(
    val packageName: String,
    val sha1ColonHex: String,
    val sha256ColonHex: String,
    val isDebugCertificate: Boolean,
)

/**
 * Membaca sijil tandatangan APK sebenar (SHA-1 & SHA-256) terus di dalam telefon tanpa memerlukan ADB.
 * Memudahkan pengguna mengunci `MAPS_API_KEY` dan mendaftarkan OAuth `GOOGLE_WEB_CLIENT_ID` di Google Cloud Console.
 */
object AppSignatureInspector {

    fun inspect(context: Context): ApkSigningSummary = runCatching {
        val appCtx = context.applicationContext
        val pkgName = appCtx.packageName
        val pm = appCtx.packageManager
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            sigs?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        }

        if (certBytes == null || certBytes.isEmpty()) {
            return ApkSigningSummary(
                packageName = pkgName,
                sha1ColonHex = "Tidak dapat dibaca",
                sha256ColonHex = "Tidak dapat dibaca",
                isDebugCertificate = false,
            )
        }

        val sha1 = formatDigestColonHex(certBytes, "SHA-1")
        val sha256 = formatDigestColonHex(certBytes, "SHA-256")
        val rawText = String(certBytes, Charsets.ISO_8859_1)
        val isDebug = rawText.contains("Android Debug", ignoreCase = true)
        ApkSigningSummary(
            packageName = pkgName,
            sha1ColonHex = sha1,
            sha256ColonHex = sha256,
            isDebugCertificate = isDebug,
        )
    }.getOrElse {
        ApkSigningSummary(
            packageName = context.packageName,
            sha1ColonHex = "Tidak dapat dibaca",
            sha256ColonHex = "Tidak dapat dibaca",
            isDebugCertificate = false,
        )
    }

    internal fun formatDigestColonHex(bytes: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(bytes)
        return digest.joinToString(":") { b ->
            String.format(Locale.US, "%02X", b.toInt() and 0xFF)
        }
    }
}
