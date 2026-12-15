package my.muslimmaps.prayer

import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFormat12h {
    private val FMT_12H: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun format(zdt: ZonedDateTime): String = zdt.format(FMT_12H)

    fun format(lt: LocalTime): String = lt.format(FMT_12H)

    fun formatRaw24hClock(rawClock: String?): String {
        val clean = rawClock?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        return runCatching {
            val parts = clean.split(":")
            if (parts.size >= 2) {
                val h = parts[0].trim().toInt()
                val m = parts[1].trim().take(2).toInt()
                LocalTime.of(h.coerceIn(0, 23), m.coerceIn(0, 59)).format(FMT_12H)
            } else {
                LocalTime.parse(clean).format(FMT_12H)
            }
        }.getOrDefault(clean)
    }

    fun convertAny24hTokensInText(text: String): String {
        val regex = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b")
        return regex.replace(text) { match ->
            val h = match.groupValues[1].toIntOrNull() ?: return@replace match.value
            val m = match.groupValues[2].toIntOrNull() ?: return@replace match.value
            if (h == 24) "12:00 AM" else LocalTime.of(h, m).format(FMT_12H)
        }
    }
}
