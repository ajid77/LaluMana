package my.muslimmaps.navigation

import android.content.Context
import android.speech.tts.TextToSpeech
import my.muslimmaps.prayer.PrayerScheduleHelper
import java.time.LocalDate
import java.util.Locale

enum class DoaTriggerMode(val id: String, val title: String) {
    EVERY_START("EVERY_START", "Setiap kali navigasi bermula"),
    ONCE_A_DAY("ONCE_A_DAY", "Sehari sekali"),
    MIN_DISTANCE("MIN_DISTANCE", "Hanya perjalanan melebihi jarak minima"),
    DISABLED("DISABLED", "Matikan bacaan doa");

    companion object {
        fun fromId(id: String?): DoaTriggerMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: EVERY_START
    }
}

data class DoaSettings(
    val mode: DoaTriggerMode = DoaTriggerMode.EVERY_START,
    val minDistanceKm: Int = DEFAULT_MIN_DISTANCE_KM,
) {
    fun shortBadge(): String = when (mode) {
        DoaTriggerMode.EVERY_START -> "Doa: Setiap Kali"
        DoaTriggerMode.ONCE_A_DAY -> "Doa: 1x Sehari"
        DoaTriggerMode.MIN_DISTANCE -> "Doa: >${minDistanceKm} km"
        DoaTriggerMode.DISABLED -> "Doa: Mati"
    }

    companion object {
        const val DEFAULT_MIN_DISTANCE_KM = 15
    }
}

object DoaKenderaanManager {
    private const val PREFS_NAME = "doa_kenderaan_prefs"
    private const val KEY_MODE = "doa_trigger_mode"
    private const val KEY_MIN_KM = "doa_min_distance_km"
    private const val KEY_LAST_DATE = "doa_last_recited_date"

    // Surah Az-Zukhruf (43:13-14) - Doa Menaiki Kenderaan (pure ASCII unicode escapes)
    const val ARABIC_TEXT = "\u0628\u0650\u0633\u0652\u0645\u0650 \u0627\u0644\u0644\u064E\u0651\u0647\u0650 \u060C \u0633\u064F\u0628\u0652\u062D\u064E\u0627\u0646\u064E \u0627\u0644\u064E\u0651\u0630\u0650\u064A \u0633\u064E\u062E\u064E\u0651\u0631\u064E \u0644\u064E\u0646\u064E\u0627 \u0647\u064E\u0670\u0630\u064E\u0627 \u0648\u064E\u0645\u064E\u0627 \u0643\u064F\u0646\u064E\u0651\u0627 \u0644\u064E\u0647\u064F \u0645\u064F\u0642\u0652\u0631\u0650\u0646\u0650\u064A\u0646\u064E \u060C \u0648\u064E\u0625\u0650\u0646\u064E\u0651\u0627 \u0625\u0650\u0644\u064E\u0649\u0670 \u0631\u064E\u0628\u0650\u0651\u0646\u064E\u0627 \u0644\u064E\u0645\u064F\u0646\u0652\u0642\u064E\u0644\u0650\u0628\u064F\u0648\u0646\u064E"
    const val ARABIC_TTS_SCRIPT = "\u0628\u0650\u0633\u0652\u0645\u0650 \u0627\u0644\u0644\u064E\u0651\u0647\u0650 \u0627\u0644\u0631\u064E\u0651\u062D\u0652\u0645\u064E\u0646\u0650 \u0627\u0644\u0631\u064E\u0651\u062D\u0650\u064A\u0645\u0650 . \u0633\u064F\u0628\u0652\u062D\u064E\u0627\u0646\u064E \u0627\u0644\u064E\u0651\u0630\u0650\u064A \u0633\u064E\u062E\u064E\u0651\u0631\u064E \u0644\u064E\u0646\u064E\u0627 \u0647\u064E\u0630\u064E\u0627 \u0648\u064E\u0645\u064E\u0627 \u0643\u064F\u0646\u064E\u0651\u0627 \u0644\u064E\u0647\u064F \u0645\u064F\u0642\u0652\u0631\u0650\u0646\u0650\u064A\u0646\u064E \u060C \u0648\u064E\u0625\u0650\u0646\u064E\u0651\u0627 \u0625\u0650\u0644\u064E\u0649 \u0631\u064E\u0628\u0650\u0651\u0646\u064E\u0627 \u0644\u064E\u0645\u064F\u0646\u0652\u0642\u064E\u0644\u0650\u0628\u064F\u0648\u0646\u064E"
    const val RUMI_TEXT =
        "Bismillah. Subhanallazi sakh-khara lana haza wa ma kunna lahu muqrinin, wa inna ila Rabbina lamunqalibun."
    const val PHONETIC_MALAY_TTS =
        "Bismillaahirrahmaanirrahiim. Subhaanallazii sakh-khara lanaa haazaa, wa maa kunnaa lahuu muqriniin. Wa innaa ilaa rabbinaa lamunqalibuun."
    const val MALAY_MEANING =
        "Maha Suci Allah yang telah memudahkan kenderaan ini untuk kami, sedang kami sebelum itu tidak terdaya menguasainya, dan sesungguhnya kepada Tuhan kamilah kami akan kembali."

    fun readSettings(context: Context): DoaSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = DoaTriggerMode.fromId(prefs.getString(KEY_MODE, DoaTriggerMode.EVERY_START.id))
        val minKm = prefs.getInt(KEY_MIN_KM, DoaSettings.DEFAULT_MIN_DISTANCE_KM).coerceIn(1, 500)
        return DoaSettings(mode = mode, minDistanceKm = minKm)
    }

    fun saveSettings(context: Context, settings: DoaSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_MODE, settings.mode.id)
            .putInt(KEY_MIN_KM, settings.minDistanceKm.coerceIn(1, 500))
            .apply()
    }

    fun evaluateAndConsumeTrigger(context: Context, routeDistanceMeters: Double): Boolean {
        val settings = readSettings(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayStr = LocalDate.now(PrayerScheduleHelper.MALAYSIA_ZONE).toString()

        val shouldPlay = when (settings.mode) {
            DoaTriggerMode.EVERY_START -> true
            DoaTriggerMode.ONCE_A_DAY -> prefs.getString(KEY_LAST_DATE, "") != todayStr
            DoaTriggerMode.MIN_DISTANCE -> routeDistanceMeters >= settings.minDistanceKm * 1000.0
            DoaTriggerMode.DISABLED -> false
        }

        if (shouldPlay) {
            prefs.edit().putString(KEY_LAST_DATE, todayStr).apply()
        }
        return shouldPlay
    }

    fun configureAndSpeakDoa(
        tts: TextToSpeech,
        queueMode: Int = TextToSpeech.QUEUE_FLUSH,
        utteranceId: String = "nav-doa-kenderaan",
    ) {
        val arabicLocales = listOf(Locale("ar", "SA"), Locale("ar"))
        val pickedArabic = arabicLocales.firstOrNull { loc ->
            val avail = tts.isLanguageAvailable(loc)
            avail >= TextToSpeech.LANG_AVAILABLE
        }

        if (pickedArabic != null) {
            tts.language = pickedArabic
            tts.setSpeechRate(0.86f)
            tts.speak(ARABIC_TTS_SCRIPT, queueMode, null, utteranceId)
            return
        }

        val malayLocales = listOf(Locale("ms", "MY"), Locale("ms"), Locale("id", "ID"))
        val pickedMalay = malayLocales.firstOrNull { loc ->
            val avail = tts.isLanguageAvailable(loc)
            avail >= TextToSpeech.LANG_AVAILABLE
        }
        if (pickedMalay != null) {
            tts.language = pickedMalay
            tts.setSpeechRate(0.90f)
            tts.speak(PHONETIC_MALAY_TTS, queueMode, null, utteranceId)
            return
        }

        tts.language = Locale.UK
        tts.setSpeechRate(0.88f)
        tts.speak(PHONETIC_MALAY_TTS, queueMode, null, utteranceId)
    }
}
