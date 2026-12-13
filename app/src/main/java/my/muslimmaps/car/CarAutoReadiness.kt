package my.muslimmaps.car

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

data class AndroidAutoCheckResult(
    val playServicesInstalled: Boolean,
    val playServicesIsSystem: Boolean,
    val androidAutoInstalled: Boolean,
    val backgroundLocationGranted: Boolean,
    val batteryUnrestricted: Boolean,
    val kingInstallerPresent: Boolean,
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
    private const val KING_INSTALLER_PKG = "com.kinginstaller"
    private const val KING_INSTALLER_RELEASE_URL = "https://github.com/fcaronte/KingInstaller/releases/latest"

    fun inspect(context: Context): AndroidAutoCheckResult {
        val pm = context.packageManager
        val gms = getAppInfoCompat(pm, PLAY_SERVICES_PACKAGE)
        val auto = getAppInfoCompat(pm, AUTO_PACKAGE)
        val king = getAppInfoCompat(pm, KING_INSTALLER_PKG)

        val bgLocGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

        val powerMgr = context.getSystemService(PowerManager::class.java)
        val unrestrictedBattery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && powerMgr != null) {
            powerMgr.isIgnoringBatteryOptimizations(context.packageName)
        } else true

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
            backgroundLocationGranted = bgLocGranted,
            batteryUnrestricted = unrestrictedBattery,
            kingInstallerPresent = king != null,
            installingPackage = installing,
            initiatingPackage = initiating,
        )
    }

    /**
     * Eksport APK LaluMana? & salin nama pakej `com.android.vending` ke papan keratan (clipboard)
     * supaya pengguna Malaysia boleh terus tampal di dalam King Installer dengan 1 sentuhan!
     */
    fun shareInstalledApkForKingInstaller(context: Context) {
        runCatching {
            val clip = context.getSystemService(ClipboardManager::class.java)
            clip?.setPrimaryClip(ClipData.newPlainText("PlayStorePackage", PLAY_STORE_PKG))

            val sourceApk = File(context.applicationInfo.sourceDir)
            val shareDir = File(context.cacheDir, "share_apk").apply { mkdirs() }
            val outApk = File(shareDir, "LaluMana-v1.0.2-car.apk")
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
                Intent.createChooser(send, "Pilih King Installer (com.android.vending disalin)")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun openKingInstallerDownloadPage(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(KING_INSTALLER_RELEASE_URL))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun requestUnrestrictedBattery(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val launchedDirect = runCatching {
                val i = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
                true
            }.getOrDefault(false)

            if (!launchedDirect) {
                openAppDetailsSettings(context)
            }
        }
    }

    fun openAppDetailsSettings(context: Context) {
        runCatching {
            val i = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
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
            val launchedAutoAppInfo = runCatching {
                val i = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$AUTO_PACKAGE"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
                true
            }.getOrDefault(false)

            if (!launchedAutoAppInfo) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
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
