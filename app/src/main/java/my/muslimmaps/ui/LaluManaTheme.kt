package my.muslimmaps.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import my.muslimmaps.navigation.AppUiDarkMode
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.prayer.MalaysiaAstronomicalPrayerFallback
import my.muslimmaps.prayer.PrayerScheduleHelper
import java.time.ZonedDateTime
import java.util.Locale

private val LaluManaLightColors = lightColorScheme(
    primary = Color(0xFF059669),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF1D4ED8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1E3A8A),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
)

private val LaluManaNightDarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF1E3A8A),
    onSecondaryContainer = Color(0xFFDBEAFE),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF334155),
    error = Color(0xFFF87171),
)

object NightVisibilityHelper {
    private val helperScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedBoundaryKey: String = ""
    @Volatile
    private var cachedMaghribHm: Pair<Int, Int>? = null
    @Volatile
    private var cachedSyurukHm: Pair<Int, Int>? = null
    @Volatile
    private var lastBoundaryResolveMs: Long = 0L

    fun updateCachedNightBoundaries(maghribHm: Pair<Int, Int>?, syurukHm: Pair<Int, Int>?) {
        if (maghribHm != null) cachedMaghribHm = maghribHm
        if (syurukHm != null) cachedSyurukHm = syurukHm
    }

    private fun parseHm(raw: String?): Pair<Int, Int>? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return h to m
    }

    fun resolveIsNightForLocation(
        context: Context,
        location: RoutePoint? = null,
        uiDarkMode: AppUiDarkMode = AppUiDarkMode.AUTO_NIGHT,
    ): Boolean {
        val sysNightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val systemDark = sysNightMask == Configuration.UI_MODE_NIGHT_YES
        val now = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE)

        if (location != null) {
            val cellKey = String.format(Locale.US, "%s|%.1f,%.1f", now.toLocalDate().toString(), location.latitude, location.longitude)
            if (cachedMaghribHm == null || cachedSyurukHm == null) {
                runCatching {
                    val astroDay = MalaysiaAstronomicalPrayerFallback.computeForCoordinate(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        date = now.toLocalDate(),
                    )
                    parseHm(astroDay.maghrib)?.let { cachedMaghribHm = it }
                    parseHm(astroDay.syuruk)?.let { cachedSyurukHm = it }
                }
            }
            val nowMs = System.currentTimeMillis()
            if (cellKey != cachedBoundaryKey && nowMs - lastBoundaryResolveMs > 45_000L) {
                lastBoundaryResolveMs = nowMs
                val appCtx = context.applicationContext
                helperScope.launch {
                    runCatching {
                        val summary = PrayerScheduleHelper.resolveForCoordinate(appCtx, location.latitude, location.longitude)
                        if (summary != null) {
                            parseHm(summary.today.maghrib)?.let { cachedMaghribHm = it }
                            parseHm(summary.today.syuruk)?.let { cachedSyurukHm = it }
                            cachedBoundaryKey = cellKey
                        }
                    }
                }
            }
        }
        return resolveIsDarkNow(
            mode = uiDarkMode,
            systemDark = systemDark,
            now = now,
            maghribHourMinute = cachedMaghribHm,
            syurukHourMinute = cachedSyurukHm,
        )
    }

    fun resolveIsDarkNow(
        mode: AppUiDarkMode,
        systemDark: Boolean,
        now: ZonedDateTime,
        maghribHourMinute: Pair<Int, Int>? = null,
        syurukHourMinute: Pair<Int, Int>? = null,
    ): Boolean {
        return when (mode) {
            AppUiDarkMode.ALWAYS_DARK -> true
            AppUiDarkMode.ALWAYS_LIGHT -> false
            AppUiDarkMode.AUTO_NIGHT -> {
                val curMins = now.hour * 60 + now.minute
                val magMins = maghribHourMinute?.let { it.first * 60 + it.second } ?: (19 * 60 + 10)
                val syuMins = syurukHourMinute?.let { it.first * 60 + it.second } ?: (7 * 60 + 5)
                val isNightClock = curMins >= magMins || curMins < syuMins
                isNightClock || systemDark
            }
        }
    }
}

@Composable
fun LaluManaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) LaluManaNightDarkColors else LaluManaLightColors
    MaterialTheme(
        colorScheme = colors,
        content = content,
    )
}
