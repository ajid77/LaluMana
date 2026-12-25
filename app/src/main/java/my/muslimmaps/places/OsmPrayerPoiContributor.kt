package my.muslimmaps.places

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.offline.MalaysiaOfflineMapManager
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

enum class PrayerPoiKind(
    val id: String,
    val labelMs: String,
    val defaultNamePrefix: String,
    val amenityTag: String,
    val buildingTag: String?,
    val defaultAccess: PrayerPoiAccess,
    val default24h: Boolean,
    val defaultJumaat: Boolean,
) {
    MASJID(
        id = "MASJID",
        labelMs = "Masjid",
        defaultNamePrefix = "Masjid",
        amenityTag = "place_of_worship",
        buildingTag = "mosque",
        defaultAccess = PrayerPoiAccess.PUBLIC,
        default24h = false,
        defaultJumaat = true,
    ),
    SURAU_JUMAAT(
        id = "SURAU_JUMAAT",
        labelMs = "Surau Diri Jumaat",
        defaultNamePrefix = "Surau",
        amenityTag = "place_of_worship",
        buildingTag = "surau",
        defaultAccess = PrayerPoiAccess.PUBLIC,
        default24h = false,
        defaultJumaat = true,
    ),
    SURAU(
        id = "SURAU",
        labelMs = "Surau Taman / Kariah",
        defaultNamePrefix = "Surau",
        amenityTag = "place_of_worship",
        buildingTag = "surau",
        defaultAccess = PrayerPoiAccess.PUBLIC,
        default24h = false,
        defaultJumaat = false,
    ),
    SURAU_RNR(
        id = "SURAU_RNR",
        labelMs = "Surau R&R / Hentian",
        defaultNamePrefix = "Surau R&R",
        amenityTag = "prayer_room",
        buildingTag = null,
        defaultAccess = PrayerPoiAccess.PUBLIC,
        default24h = true,
        defaultJumaat = false,
    ),
    SURAU_GOV(
        id = "SURAU_GOV",
        labelMs = "Surau Pejabat Kerajaan",
        defaultNamePrefix = "Surau",
        amenityTag = "prayer_room",
        buildingTag = null,
        defaultAccess = PrayerPoiAccess.VISITORS_CUSTOMERS,
        default24h = false,
        defaultJumaat = false,
    ),
    SURAU_MALL(
        id = "SURAU_MALL",
        labelMs = "Surau Mall / Transit",
        defaultNamePrefix = "Surau",
        amenityTag = "prayer_room",
        buildingTag = null,
        defaultAccess = PrayerPoiAccess.VISITORS_CUSTOMERS,
        default24h = false,
        defaultJumaat = false,
    ),
    SURAU_PETROL(
        id = "SURAU_PETROL",
        labelMs = "Surau Stesen Minyak",
        defaultNamePrefix = "Surau",
        amenityTag = "prayer_room",
        buildingTag = null,
        defaultAccess = PrayerPoiAccess.VISITORS_CUSTOMERS,
        default24h = true,
        defaultJumaat = false,
    ),
    MUSOLLA(
        id = "MUSOLLA",
        labelMs = "Musolla / Balaisah",
        defaultNamePrefix = "Musolla",
        amenityTag = "prayer_room",
        buildingTag = null,
        defaultAccess = PrayerPoiAccess.PUBLIC,
        default24h = false,
        defaultJumaat = false,
    );

    companion object {
        fun fromId(id: String?): PrayerPoiKind =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SURAU
    }
}

enum class PrayerPoiAccess(
    val id: String,
    val labelMs: String,
    val osmValue: String,
) {
    PUBLIC("PUBLIC", "Awam (Terbuka)", "yes"),
    VISITORS_CUSTOMERS("VISITORS_CUSTOMERS", "Pelawat / Pelanggan", "customers"),
    STAFF_PERMISSIVE("STAFF_PERMISSIVE", "Staf / Perlu Kebenaran", "permissive");

    companion object {
        fun fromId(id: String?): PrayerPoiAccess =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: PUBLIC
    }
}

enum class OsmPoiSyncStatus {
    PENDING_OSM_NOTE,
    SUBMITTED_OSM_NOTE,
    LOCAL_ONLY;

    companion object {
        fun fromRaw(raw: String?): OsmPoiSyncStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING_OSM_NOTE
    }
}

data class OsmPrayerPoiSubmission(
    val id: String,
    val name: String,
    val kind: PrayerPoiKind,
    val latitude: Double,
    val longitude: Double,
    val level: String = "",
    val operatorName: String = "",
    val access: PrayerPoiAccess = kind.defaultAccess,
    val is24Hours: Boolean = kind.default24h,
    val hasFridayJumaat: Boolean = kind.defaultJumaat,
    val hasFemaleSpace: Boolean = true,
    val hasWudhu: Boolean = true,
    val isWheelchairFriendly: Boolean = false,
    val hasAircond: Boolean = false,
    val extraNote: String = "",
    val osmNoteId: Long? = null,
    val status: OsmPoiSyncStatus = OsmPoiSyncStatus.PENDING_OSM_NOTE,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    fun osmTagsMap(): LinkedHashMap<String, String> {
        val tags = LinkedHashMap<String, String>()
        tags["name"] = name.trim()
        tags["amenity"] = kind.amenityTag
        tags["religion"] = "muslim"
        tags["denomination"] = "sunni"
        kind.buildingTag?.let { tags["building"] = it }
        if (kind == PrayerPoiKind.SURAU_RNR) tags["place_of_worship:type"] = "surau"
        if (kind == PrayerPoiKind.SURAU || kind == PrayerPoiKind.SURAU_JUMAAT) {
            tags["place_of_worship:type"] = "surau"
        }
        level.trim().takeIf { it.isNotEmpty() }?.let { tags["level"] = it }
        operatorName.trim().takeIf { it.isNotEmpty() }?.let { tags["operator"] = it }
        tags["access"] = access.osmValue
        if (is24Hours) tags["opening_hours"] = "24/7"
        if (hasFridayJumaat) tags["prayer:friday"] = "yes"
        if (hasFemaleSpace) tags["female"] = "yes"
        if (hasWudhu) tags["toilets"] = "yes"
        if (isWheelchairFriendly) tags["wheelchair"] = "yes"
        if (hasAircond) tags["air_conditioning"] = "yes"
        tags["source"] = "survey;LaluMana?"
        return tags
    }

    fun formatOsmTagsText(): String =
        osmTagsMap().entries.joinToString("\n") { (k, v) -> "$k=$v" }

    fun formatOsmNoteBody(): String = buildString {
        appendLine("[LaluMana? Malaysia Muslim POI]")
        appendLine("Kategori: ${kind.labelMs}")
        appendLine("Nama: ${name.trim()}")
        extraNote.trim().takeIf { it.isNotEmpty() }?.let { appendLine("Catatan: $it") }
        appendLine()
        appendLine("Cadangan Tag OpenStreetMap:")
        appendLine(formatOsmTagsText())
    }.trim()

    fun osmNoteUrl(): String? = osmNoteId?.let { "https://www.openstreetmap.org/note/$it" }

    fun osmIdEditorUrl(): String = String.format(
        Locale.US,
        "https://www.openstreetmap.org/edit?editor=id#map=19/%.6f/%.6f",
        latitude,
        longitude,
    )
}

/**
 * Pengurus Sumbangan POI Tempat Solat (Masjid, Surau, Musolla, Surau R&R & Surau Pejabat Kerajaan)
 * terus ke OpenStreetMap secara percuma melalui API Nota Rasmi OSM (`/api/0.6/notes.json`),
 * sambil menambah POI ke cache tempatan supaya pemandu dapat menggunakannya serta-merta.
 */
object OsmPrayerPoiContributor {
    private const val PREFS_NAME = "lalumana_osm_poi_contribs"
    private const val KEY_SUBMISSIONS = "submissions_json"
    private const val OSM_NOTES_ENDPOINT = "https://api.openstreetmap.org/api/0.6/notes.json"
    private const val GITHUB_NEW_ISSUE_URL = "https://github.com/ajid77/LaluMana/issues/new"
    private const val MAX_STORED = 200

    fun readAll(context: Context): List<OsmPrayerPoiSubmission> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SUBMISSIONS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    val lat = o.optDouble("lat", Double.NaN)
                    val lon = o.optDouble("lon", Double.NaN)
                    if (name.isEmpty() || !lat.isFinite() || !lon.isFinite()) continue
                    val kind = PrayerPoiKind.fromId(o.optString("kind"))
                    add(
                        OsmPrayerPoiSubmission(
                            id = o.optString("id").ifBlank { "poi_$i" },
                            name = name,
                            kind = kind,
                            latitude = lat,
                            longitude = lon,
                            level = o.optString("level", ""),
                            operatorName = o.optString("operator", ""),
                            access = PrayerPoiAccess.fromId(o.optString("access")),
                            is24Hours = o.optBoolean("h24", kind.default24h),
                            hasFridayJumaat = o.optBoolean("jumaat", kind.defaultJumaat),
                            hasFemaleSpace = o.optBoolean("female", true),
                            hasWudhu = o.optBoolean("wudhu", true),
                            isWheelchairFriendly = o.optBoolean("oku", false),
                            hasAircond = o.optBoolean("ac", false),
                            extraNote = o.optString("note", ""),
                            osmNoteId = if (o.has("osmNoteId") && !o.isNull("osmNoteId")) o.optLong("osmNoteId") else null,
                            status = OsmPoiSyncStatus.fromRaw(o.optString("status")),
                            createdAtMs = o.optLong("createdMs", 0L),
                        )
                    )
                }
            }.sortedByDescending { it.createdAtMs }
        }.getOrDefault(emptyList())
    }

    fun pendingCount(context: Context): Int =
        readAll(context).count { it.status == OsmPoiSyncStatus.PENDING_OSM_NOTE }

    /**
     * Menyimpan POI secara tempatan (muncul terus sebagai pin Masjid/Surau di peta pengguna)
     * dan menghantar Nota POI berstruktur percuma ke OpenStreetMap.org.
     */
    suspend fun submitAndPublishToOsmNote(
        context: Context,
        draft: OsmPrayerPoiSubmission,
    ): Result<OsmPrayerPoiSubmission> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val clean = draft.copy(
            id = draft.id.ifBlank { "osm_poi_${UUID.randomUUID().toString().take(8)}" },
            name = draft.name.trim(),
            createdAtMs = if (draft.createdAtMs > 0L) draft.createdAtMs else System.currentTimeMillis(),
        )
        require(clean.name.isNotBlank()) { "Sila masukkan nama Masjid / Surau / Musolla." }

        // 1. Segera masukkan ke pangkalan Masjid/Surau tempatan supaya terus kelihatan & boleh dinavigasi
        MalaysiaOfflineMapManager.mergeAndPersistOfflineMosques(
            appCtx,
            listOf(
                NearbyPrayerPlace(
                    id = "contrib/${clean.id}",
                    name = clean.name,
                    latitude = clean.latitude,
                    longitude = clean.longitude,
                    distanceMeters = 0,
                )
            ),
        )

        // 2. Hantar Nota Rasmi Percuma ke OpenStreetMap (/api/0.6/notes.json)
        val noteResult = runCatching { postOpenStreetMapNote(clean) }
        val finalized = noteResult.fold(
            onSuccess = { noteId ->
                clean.copy(osmNoteId = noteId, status = OsmPoiSyncStatus.SUBMITTED_OSM_NOTE)
            },
            onFailure = {
                clean.copy(status = OsmPoiSyncStatus.PENDING_OSM_NOTE)
            },
        )
        upsertLocalSubmission(appCtx, finalized)
        if (noteResult.isSuccess) {
            Result.success(finalized)
        } else {
            Result.failure(
                IllegalStateException(
                    "Disimpan di peta peranti anda, tetapi gagal dihantar ke OpenStreetMap sekarang (${noteResult.exceptionOrNull()?.localizedMessage ?: "Tiada internet"}). Boleh cuba hantar semula bila ada talian."
                )
            )
        }
    }

    suspend fun syncPendingNotes(context: Context): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val current = readAll(appCtx)
        var sent = 0
        var failed = 0
        val updated = current.map { item ->
            if (item.status != OsmPoiSyncStatus.PENDING_OSM_NOTE) {
                item
            } else {
                val noteId = runCatching { postOpenStreetMapNote(item) }.getOrNull()
                if (noteId != null) {
                    sent++
                    item.copy(osmNoteId = noteId, status = OsmPoiSyncStatus.SUBMITTED_OSM_NOTE)
                } else {
                    failed++
                    item
                }
            }
        }
        saveAll(appCtx, updated)
        sent to failed
    }

    fun copyTagsToClipboard(context: Context, submission: OsmPrayerPoiSubmission) {
        val clip = context.getSystemService(ClipboardManager::class.java)
        clip?.setPrimaryClip(ClipData.newPlainText("OSM Prayer POI Tags", submission.formatOsmTagsText()))
    }

    fun openOsmNoteOrEditorInBrowser(context: Context, submission: OsmPrayerPoiSubmission) {
        val targetUrl = submission.osmNoteUrl() ?: submission.osmIdEditorUrl()
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun launchGitHubPoiIssue(context: Context, submission: OsmPrayerPoiSubmission): Result<String> = runCatching {
        val payload = JSONObject().apply {
            put("type", "muslim_prayer_poi")
            put("name", submission.name)
            put("kind", submission.kind.id)
            put("latitude", submission.latitude)
            put("longitude", submission.longitude)
            put("osmNoteId", submission.osmNoteId)
            val tagsObj = JSONObject()
            submission.osmTagsMap().forEach { (k, v) -> tagsObj.put(k, v) }
            put("osmTags", tagsObj)
        }
        val title = URLEncoder.encode("[OSM POI] ${submission.kind.labelMs}: ${submission.name}", "UTF-8")
        val body = URLEncoder.encode(
            "Sumbangan POI Tempat Solat Malaysia daripada LaluMana?:\n\n```json\n${payload.toString(2)}\n```",
            "UTF-8",
        )
        val url = "$GITHUB_NEW_ISSUE_URL?title=$title&body=$body"
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        "Membuka borang GitHub untuk perkongsian POI komuniti."
    }

    private fun postOpenStreetMapNote(submission: OsmPrayerPoiSubmission): Long {
        val params = "lat=${String.format(Locale.US, "%.6f", submission.latitude)}" +
            "&lon=${String.format(Locale.US, "%.6f", submission.longitude)}" +
            "&text=${URLEncoder.encode(submission.formatOsmNoteBody(), "UTF-8")}"
        val conn = (URL(OSM_NOTES_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 9_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LaluMana/4.4.2 Android OSM-POI-Contributor")
        }
        return try {
            conn.outputStream.use { it.write(params.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("OSM Note HTTP $code: ${resp.take(200)}")
            }
            val root = JSONObject(resp)
            root.optJSONObject("properties")?.optLong("id")?.takeIf { it > 0L }
                ?: error("OSM tidak memulangkan ID nota")
        } finally {
            conn.disconnect()
        }
    }

    private fun upsertLocalSubmission(context: Context, entry: OsmPrayerPoiSubmission) {
        val current = readAll(context).toMutableList()
        current.removeAll { it.id == entry.id }
        saveAll(context, (listOf(entry) + current).take(MAX_STORED))
    }

    private fun saveAll(context: Context, list: List<OsmPrayerPoiSubmission>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("kind", s.kind.id)
                    .put("lat", s.latitude)
                    .put("lon", s.longitude)
                    .put("level", s.level)
                    .put("operator", s.operatorName)
                    .put("access", s.access.id)
                    .put("h24", s.is24Hours)
                    .put("jumaat", s.hasFridayJumaat)
                    .put("female", s.hasFemaleSpace)
                    .put("wudhu", s.hasWudhu)
                    .put("oku", s.isWheelchairFriendly)
                    .put("ac", s.hasAircond)
                    .put("note", s.extraNote)
                    .put("osmNoteId", s.osmNoteId)
                    .put("status", s.status.name)
                    .put("createdMs", s.createdAtMs)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUBMISSIONS, arr.toString())
            .apply()
    }
}
