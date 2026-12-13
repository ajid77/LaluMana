package my.muslimmaps.car

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

data class AndroidAutoCheckResult(
    val playServicesInstalled: Boolean,
    val playServicesIsSystem: Boolean,
    val androidAutoInstalled: Boolean,
    val installingPackage: String?,
    val initiatingPackage: String?,
) {
    val recordedAsPlayStore: Boolean
        get() = installingPackage == CarAutoReadiness.PLAY_STORE_PKG ||
            initiatingPackage == CarAutoReadiness.PLAY_STORE_PKG

    val fullyRecordedBothFields: Boolean
        get() = installingPackage == CarAutoReadiness.PLAY_STORE_PKG &&
            initiatingPackage == CarAutoReadiness.PLAY_STORE_PKG

    val isReadyForCar: Boolean
        get() = playServicesInstalled && playServicesIsSystem && androidAutoInstalled && recordedAsPlayStore
}

object CarAutoReadiness {
    const val AUTO_PACKAGE = "com.google.android.projection.gearhead"
    const val PLAY_SERVICES_PACKAGE = "com.google.android.gms"
    const val PLAY_STORE_PKG = "com.android.vending"

    fun inspect(context: Context): AndroidAutoCheckResult {
        val pm = context.packageManager
        val gms = getAppInfoCompat(pm, PLAY_SERVICES_PACKAGE)
        val auto = getAppInfoCompat(pm, AUTO_PACKAGE)

        val installing = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()

        val initiating = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(context.packageName).initiatingPackageName
            } else installing
        }.getOrNull()

        return AndroidAutoCheckResult(
            playServicesInstalled = gms != null,
            playServicesIsSystem = gms != null && (gms.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            androidAutoInstalled = auto != null && auto.enabled,
            installingPackage = installing,
            initiatingPackage = initiating,
        )
    }

    fun shareInstalledApkForKingInstaller(context: Context) {
        runCatching {
            val sourceApk = File(context.applicationInfo.sourceDir)
            val shareDir = File(context.cacheDir, "share_apk").apply { mkdirs() }
            val outApk = File(shareDir, "LaluMana-v1.0.1-car.apk")
            sourceApk.inputStream().use { input ->
                outApk.outputStream().use { output -> input.copyTo(output) }
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outApk,
            )
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(send, "Pilih King Installer atau simpan APK")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun openAndroidAutoSettings(context: Context) {
        val launchedGearhead = runCatching {
            val intent = Intent("com.google.android.projection.gearhead.SETTINGS").apply {
                setPackage(AUTO_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else false
        }.getOrDefault(false)

        if (!launchedGearhead) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private fun getAppInfoCompat(pm: PackageManager, pkg: String): ApplicationInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
    }.getOrNull()
}
