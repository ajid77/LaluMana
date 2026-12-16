package my.muslimmaps.navigation

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import my.muslimmaps.prayer.PrayerScheduleHelper
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Pilihan Qari Lelaki Terkenal & Berpengaruh Dunia untuk Doa Memulakan Perjalanan Versi Pendek:
 * Menggabungkan sebahagian Surah Az-Zukhruf ayat 13 (bermula tepat pada "Subhanallazi sakh-khara lana...")
 * dan ayat 14 ("Wa inna ila Rabbina lamunqalibun"), tanpa mukadimah awal ayat 13 & tanpa Bismillah penuh.
 */
enum class FamousMaleQari(
    val id: String,
    val displayName: String,
    val roleSubtitle: String,
    val everyAyahFolder: String,
    val ayah13DuaStartRatio: Float,
) {
    MISHARY_ALAFASY(
        id = "MISHARY_ALAFASY",
        displayName = "Sheikh Mishary Rashid Alafasy",
        roleSubtitle = "Imam Masjid Al-Kabir, Kuwait",
        everyAyahFolder = "Alafasy_128kbps",
        ayah13DuaStartRatio = 0.45f,
    ),
    ABDURRAHMAN_SUDAIS(
        id = "ABDURRAHMAN_SUDAIS",
        displayName = "Sheikh Abdurrahman As-Sudais",
        roleSubtitle = "Imam Besar Masjidil Haram, Makkah",
        everyAyahFolder = "Abdurrahmaan_As-Sudais_192kbps",
        ayah13DuaStartRatio = 0.44f,
    ),
    MAHER_AL_MUAIQLY(
        id = "MAHER_AL_MUAIQLY",
        displayName = "Sheikh Maher Al-Muaiqly",
        roleSubtitle = "Imam Masjidil Haram, Makkah",
        everyAyahFolder = "MaherAlMuaiqly128kbps",
        ayah13DuaStartRatio = 0.45f,
    ),
    SAAD_AL_GHAMDI(
        id = "SAAD_AL_GHAMDI",
        displayName = "Sheikh Saad Al-Ghamdi",
        roleSubtitle = "Qari & Mantan Imam Masjid Nabawi",
        everyAyahFolder = "Ghamadi_40kbps",
        ayah13DuaStartRatio = 0.45f,
    );

    /** Hanya muat turun & mainkan Ayat 13 (dipotong terus ke bahagian doa) + Ayat 14 bagi versi pendek yang padat. */
    fun shortAyahUrls(): List<Pair<String, String>> = listOf(
        "043013.mp3" to "https://everyayah.com/data/$everyAyahFolder/043013.mp3",
        "043014.mp3" to "https://everyayah.com/data/$everyAyahFolder/043014.mp3",
    )

    companion object {
        fun fromId(id: String?): FamousMaleQari =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MISHARY_ALAFASY
    }
}

enum class DoaTriggerMode(val id: String, val title: String) {
    EVERY_START("EVERY_START", "Setiap kali navigasi bermula"),
    ONCE_A_DAY("ONCE_A_DAY", "Sehari sekali"),
    MIN_DISTANCE("MIN_DISTANCE", "Hanya perjalanan melebihi jarak minima"),
    DISABLED("DISABLED", "Matikan bacaan doa");

    companion object {
        fun fromId(id: String?): DoaTriggerMode =
            entries.firstOrNull { it != DISABLED && it.id.equals(id, ignoreCase = true) } ?: EVERY_START
    }
}

data class DoaSettings(
    val mode: DoaTriggerMode = DoaTriggerMode.EVERY_START,
    val minDistanceKm: Int = DEFAULT_MIN_DISTANCE_KM,
    val qari: FamousMaleQari = FamousMaleQari.MISHARY_ALAFASY,
) {
    fun shortBadge(): String = when (mode) {
        DoaTriggerMode.EVERY_START -> "Doa: Setiap Kali"
        DoaTriggerMode.ONCE_A_DAY -> "Doa: 1x Sehari"
        DoaTriggerMode.MIN_DISTANCE -> "Doa: >${minDistanceKm} km"
        DoaTriggerMode.DISABLED -> "Doa: Setiap Kali"
    }

    companion object {
        const val DEFAULT_MIN_DISTANCE_KM = 15
    }
}

object DoaKenderaanManager {
    private const val PREFS_NAME = "doa_kenderaan_prefs"
    private const val KEY_MODE = "doa_trigger_mode"
    private const val KEY_MIN_KM = "doa_min_distance_km"
    private const val KEY_QARI = "doa_male_qari"
    private const val KEY_LAST_DATE = "doa_last_recited_date"

    // Versi Pendek: Sebahagian Surah Az-Zukhruf (43:13) + Ayat 14
    const val ARABIC_TEXT = "\u0633\u064F\u0628\u0652\u062D\u064E\u0627\u0646\u064E \u0627\u0644\u064E\u0651\u0630\u0650\u064A \u0633\u064E\u062E\u064E\u0651\u0631\u064E \u0644\u064E\u0646\u064E\u0627 \u0647\u064E\u0670\u0630\u064E\u0627 \u0648\u064E\u0645\u064E\u0627 \u0643\u064F\u0646\u064E\u0651\u0627 \u0644\u064E\u0647\u064F \u0645\u064F\u0642\u0652\u0631\u0650\u0646\u0650\u064A\u0646\u064E \u060C \u0648\u064E\u0625\u0650\u0646\u064E\u0651\u0627 \u0625\u0650\u0644\u064E\u0649\u0670 \u0631\u064E\u0628\u0650\u0651\u0646\u064E\u0627 \u0644\u064E\u0645\u064F\u0646\u0652\u0642\u064E\u0644\u0650\u0628\u064F\u0648\u0646\u064E"
    const val ARABIC_TTS_SCRIPT = "\u0633\u064F\u0628\u0652\u062D\u064E\u0627\u0646\u064E \u0627\u0644\u064E\u0651\u0630\u0650\u064A \u0633\u064E\u062E\u064E\u0651\u0631\u064E \u0644\u064E\u0646\u064E\u0627 \u0647\u064E\u0630\u064E\u0627 \u0648\u064E\u0645\u064E\u0627 \u0643\u064F\u0646\u064E\u0651\u0627 \u0644\u064E\u0647\u064F \u0645\u064F\u0642\u0652\u0631\u0650\u0646\u0650\u064A\u0646\u064E \u060C \u0648\u064E\u0625\u0650\u0646\u064E\u0651\u0627 \u0625\u0650\u0644\u064E\u0649 \u0631\u064E\u0628\u0650\u0651\u0646\u064E\u0627 \u0644\u064E\u0645\u064F\u0646\u0652\u0642\u064E\u0644\u0650\u0628\u064F\u0648\u0646\u064E"
    const val RUMI_TEXT =
        "Subhanallazi sakh-khara lana haza wa ma kunna lahu muqrinin, wa inna ila Rabbina lamunqalibun. (Az-Zukhruf 43:13-14)"
    const val PHONETIC_MALAY_TTS =
        "Subhaanallazii sakh-khara lanaa haazaa, wa maa kunnaa lahuu muqriniin. Wa innaa ilaa rabbinaa lamunqalibuun."
    const val MALAY_MEANING =
        "Maha Suci Allah yang telah memudahkan kenderaan ini untuk kami, sedang kami sebelum itu tidak terdaya menguasainya, dan sesungguhnya kepada Tuhan kamilah kami akan kembali."

    private val downloadExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var activePlayer: MediaPlayer? = null

    @Volatile
    private var playbackSessionToken: Long = 0L

    @Volatile
    private var activeAudioManager: AudioManager? = null

    @Volatile
    private var activeExclusiveFocusReq: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { }

    private fun acquireMusicPausingFocus(context: Context): AudioAttributes {
        releaseMusicPausingFocus()
        val am = context.applicationContext.getSystemService(AudioManager::class.java)
        activeAudioManager = am
        val speechMediaAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        if (am != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(speechMediaAttrs)
                    .setWillPauseWhenDucked(true)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                    .build()
                activeExclusiveFocusReq = req
                runCatching { am.requestAudioFocus(req) }
            } else {
                @Suppress("DEPRECATION")
                runCatching {
                    am.requestAudioFocus(
                        focusChangeListener,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
                    )
                }
            }
        }
        return speechMediaAttrs
    }

    fun releaseMusicPausingFocus() {
        val am = activeAudioManager
        val req = activeExclusiveFocusReq
        activeExclusiveFocusReq = null
        if (am != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && req != null) {
                runCatching { am.abandonAudioFocusRequest(req) }
            } else {
                @Suppress("DEPRECATION")
                runCatching { am.abandonAudioFocus(focusChangeListener) }
            }
        }
    }

    fun readSettings(context: Context): DoaSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = DoaTriggerMode.fromId(prefs.getString(KEY_MODE, DoaTriggerMode.EVERY_START.id))
        val minKm = prefs.getInt(KEY_MIN_KM, DoaSettings.DEFAULT_MIN_DISTANCE_KM).coerceIn(1, 500)
        val qari = FamousMaleQari.fromId(prefs.getString(KEY_QARI, FamousMaleQari.MISHARY_ALAFASY.id))
        return DoaSettings(mode = mode, minDistanceKm = minKm, qari = qari)
    }

    fun saveSettings(context: Context, settings: DoaSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_MODE, settings.mode.id)
            .putInt(KEY_MIN_KM, settings.minDistanceKm.coerceIn(1, 500))
            .putString(KEY_QARI, settings.qari.id)
            .apply()
        precacheQariAudioAsync(context, settings.qari)
    }

    fun evaluateAndConsumeTrigger(context: Context, routeDistanceMeters: Double): Boolean {
        val settings = readSettings(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayStr = LocalDate.now(PrayerScheduleHelper.MALAYSIA_ZONE).toString()

        val shouldPlay = when (settings.mode) {
            DoaTriggerMode.EVERY_START -> true
            DoaTriggerMode.ONCE_A_DAY -> prefs.getString(KEY_LAST_DATE, "") != todayStr
            DoaTriggerMode.MIN_DISTANCE -> routeDistanceMeters >= settings.minDistanceKm * 1000.0
            DoaTriggerMode.DISABLED -> true
        }

        if (shouldPlay) {
            prefs.edit().putString(KEY_LAST_DATE, todayStr).apply()
        }
        return shouldPlay
    }

    fun precacheQariAudioAsync(context: Context, qari: FamousMaleQari = readSettings(context).qari) {
        val appCtx = context.applicationContext
        downloadExecutor.execute {
            runCatching { ensureCachedFiles(appCtx, qari) }
        }
    }

    fun stopActivePlayback() {
        playbackSessionToken = System.nanoTime()
        val p = activePlayer
        activePlayer = null
        runCatching {
            if (p != null) {
                if (p.isPlaying) p.stop()
                p.release()
            }
        }
        releaseMusicPausingFocus()
    }

    fun playAuthenticMaleQariOrFallback(
        context: Context,
        qari: FamousMaleQari = readSettings(context).qari,
        audioAttributes: AudioAttributes,
        fallbackTts: TextToSpeech?,
        onComplete: () -> Unit,
    ) {
        stopActivePlayback()
        val token = System.nanoTime()
        playbackSessionToken = token
        val appCtx = context.applicationContext
        val doaAttrs = acquireMusicPausingFocus(appCtx)
        val wrappedComplete = {
            releaseMusicPausingFocus()
            onComplete()
        }

        downloadExecutor.execute {
            val files = runCatching { ensureCachedFiles(appCtx, qari) }.getOrNull()
            if (playbackSessionToken != token) return@execute

            if (files != null && files.size == 2 && files.all { it.exists() && it.length() > 800L }) {
                mainHandler.post {
                    if (playbackSessionToken != token) return@post
                    playShortCombinedAyahs(
                        files = files,
                        index = 0,
                        qari = qari,
                        token = token,
                        audioAttributes = doaAttrs,
                        onFinished = wrappedComplete,
                        onErrorFallback = {
                            if (fallbackTts != null) {
                                fallbackTts.setAudioAttributes(doaAttrs)
                                configureAndSpeakMaleTts(fallbackTts)
                            } else {
                                wrappedComplete()
                            }
                        },
                    )
                }
            } else {
                mainHandler.post {
                    if (playbackSessionToken != token) return@post
                    if (fallbackTts != null) {
                        fallbackTts.setAudioAttributes(doaAttrs)
                        configureAndSpeakMaleTts(fallbackTts)
                    } else {
                        wrappedComplete()
                    }
                }
            }
        }
    }

    private fun playShortCombinedAyahs(
        files: List<File>,
        index: Int,
        qari: FamousMaleQari,
        token: Long,
        audioAttributes: AudioAttributes,
        onFinished: () -> Unit,
        onErrorFallback: () -> Unit,
    ) {
        if (playbackSessionToken != token) return
        if (index >= files.size) {
            activePlayer = null
            onFinished()
            return
        }

        val targetFile = files[index]
        runCatching {
            val mp = MediaPlayer()
            activePlayer = mp
            mp.setAudioAttributes(audioAttributes)
            mp.setDataSource(targetFile.absolutePath)
            mp.setOnCompletionListener { completed ->
                runCatching { completed.release() }
                if (activePlayer === completed) activePlayer = null
                playShortCombinedAyahs(files, index + 1, qari, token, audioAttributes, onFinished, onErrorFallback)
            }
            mp.setOnErrorListener { errored, _, _ ->
                runCatching { errored.release() }
                if (activePlayer === errored) activePlayer = null
                if (index == 0) onErrorFallback() else onFinished()
                true
            }
            mp.prepare()
            // Bagi Ayat 13 (index == 0), langkau mukadimah awal ("Litastawu 'ala zuhurihi...") terus ke "Subhanallazi sakh-khara lana..."
            if (index == 0) {
                val durMs = mp.duration
                if (durMs > 3_500) {
                    val seekMs = (durMs * qari.ayah13DuaStartRatio).toInt().coerceIn(1_200, durMs - 2_000)
                    mp.seekTo(seekMs)
                }
            }
            mp.start()
        }.onFailure {
            activePlayer = null
            if (index == 0) onErrorFallback() else onFinished()
        }
    }

    private fun ensureCachedFiles(context: Context, qari: FamousMaleQari): List<File> {
        val dir = File(context.filesDir, "doa_qari_cache/${qari.id}").apply { mkdirs() }
        val result = ArrayList<File>(2)
        for ((fileName, urlStr) in qari.shortAyahUrls()) {
            val target = File(dir, fileName)
            if (!target.exists() || target.length() < 800L) {
                val tmp = File(dir, "$fileName.tmp")
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7_500
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "LaluMana/1.4.0 Android")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { input ->
                            tmp.outputStream().use { output -> input.copyTo(output) }
                        }
                        if (tmp.length() > 800L) {
                            tmp.renameTo(target)
                        } else {
                            tmp.delete()
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
            result += target
        }
        return result
    }

    fun configureAndSpeakMaleTts(
        tts: TextToSpeech,
        queueMode: Int = TextToSpeech.QUEUE_FLUSH,
        utteranceId: String = "nav-doa-kenderaan",
    ) {
        fun selectMaleVoiceForLanguage(langPrefix: String): Voice? {
            val allVoices = runCatching { tts.voices }.getOrNull() ?: return null
            val langMatches = allVoices.filter { v ->
                v.locale?.language.equals(langPrefix, ignoreCase = true) && !v.isNetworkConnectionRequired
            }.ifEmpty {
                allVoices.filter { v -> v.locale?.language.equals(langPrefix, ignoreCase = true) }
            }
            return langMatches.firstOrNull { v ->
                val n = v.name.lowercase(Locale.US)
                n.contains("male") && !n.contains("female")
            } ?: langMatches.firstOrNull { v ->
                val n = v.name.lowercase(Locale.US)
                n.contains("-ard") || n.contains("-are") || n.contains("-arb") || n.contains("-msd") || n.contains("-idd")
            }
        }

        val arabicLocales = listOf(Locale("ar", "SA"), Locale("ar"))
        val pickedArabic = arabicLocales.firstOrNull { loc ->
            tts.isLanguageAvailable(loc) >= TextToSpeech.LANG_AVAILABLE
        }
        if (pickedArabic != null) {
            tts.language = pickedArabic
            selectMaleVoiceForLanguage("ar")?.let { v -> runCatching { tts.voice = v } }
            tts.setPitch(0.80f)
            tts.setSpeechRate(0.88f)
            tts.speak(ARABIC_TTS_SCRIPT, queueMode, null, utteranceId)
            return
        }

        val malayLocales = listOf(Locale("ms", "MY"), Locale("ms"), Locale("id", "ID"))
        val pickedMalay = malayLocales.firstOrNull { loc ->
            tts.isLanguageAvailable(loc) >= TextToSpeech.LANG_AVAILABLE
        }
        if (pickedMalay != null) {
            tts.language = pickedMalay
            selectMaleVoiceForLanguage(pickedMalay.language)?.let { v -> runCatching { tts.voice = v } }
            tts.setPitch(0.78f)
            tts.setSpeechRate(0.90f)
            tts.speak(PHONETIC_MALAY_TTS, queueMode, null, utteranceId)
            return
        }

        tts.language = Locale.UK
        selectMaleVoiceForLanguage("en")?.let { v -> runCatching { tts.voice = v } }
        tts.setPitch(0.78f)
        tts.setSpeechRate(0.88f)
        tts.speak(PHONETIC_MALAY_TTS, queueMode, null, utteranceId)
    }
}
