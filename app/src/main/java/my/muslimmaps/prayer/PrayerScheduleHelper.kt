package my.muslimmaps.prayer

import android.content.Context
import android.content.res.Configuration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object PrayerScheduleHelper {
    val MALAYSIA_ZONE: ZoneId = ZoneId.of("Asia/Kuala_Lumpur")

    fun isMalaysiaNightWindow(now: ZonedDateTime = ZonedDateTime.now(MALAYSIA_ZONE)): Boolean {
        val t = now.toLocalTime()
        val maghribStart = LocalTime.of(19, 15)
        val syurukEnd = LocalTime.of(7, 10)
        return t.isAfter(maghribStart) || t.isBefore(syurukEnd)
    }

    fun shouldUseDarkMap(
        context: Context,
        autoDayNightEnabled: Boolean = true,
        now: ZonedDateTime = ZonedDateTime.now(MALAYSIA_ZONE),
    ): Boolean {
        if (!autoDayNightEnabled) {
            val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return uiMode == Configuration.UI_MODE_NIGHT_YES
        }
        if (isMalaysiaNightWindow(now)) return true
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    fun currentZoneLabel(now: ZonedDateTime = ZonedDateTime.now(MALAYSIA_ZONE)): String {
        val dateLabel = LocalDate.of(now.year, now.month, now.dayOfMonth).dayOfWeek
            .getDisplayName(java.time.format.TextStyle.SHORT, Locale("ms", "MY"))
        return "Zon WLY01 • $dateLabel"
    }
}

object TimeFormat12h {
    private val formatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    fun format(zdt: ZonedDateTime): String = zdt.format(formatter)
}
