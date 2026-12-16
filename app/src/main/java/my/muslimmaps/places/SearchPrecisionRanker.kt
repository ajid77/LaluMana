package my.muslimmaps.places

import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class NearbyPoiHit(
    val id: String,
    val title: String,
    val subtitle: String,
    val fullAddress: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double,
    val isMosque: Boolean,
    val categoryLabel: String,
    val osmType: String?,
    val osmId: Long?,
)

/**
 * Enjin Ketepatan Carian & Susunan Koordinat Terdekat LaluMana? v2.0:
 * 1. Mengutamakan lokasi yang sepadan dengan kata kunci (termasuk padanan penuh & sebahagian untuk >= 2 patah perkataan).
 * 2. Menapis keluar entri generik negara/negeri kosong (cth. "Malaysia") yang tidak menepati kata kunci.
 * 3. WAJIB menyusun semua calon yang sepadan mengikut jarak koordinat GPS terdekat dahulu (nearest -> farthest)
 *    merentasi semua butang carian (Kotak Carian, Cip Kategori, Masjid, Kesukaan, Sejarah, Dialog QuickTag & Skrin Kereta HUR/AA).
 */
object SearchPrecisionRanker {

    private val STOP_TOKENS = setOf("di", "ke", "dan", "atau", "the", "of", "in", "at", "my", "malaysia")

    private val OVERPASS_MIRRORS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    )

    fun tokenizeQuery(rawQuery: String): List<String> {
        return rawQuery
            .lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_TOKENS }
            .distinct()
    }

    /**
     * Mengira skor padanan kata kunci (0 = tidak berkaitan, 1 = padanan sebahagian / sekurang-kurangnya 1 perkataan,
     * 2 = semua perkataan sepadan dalam alamat/nama, 3 = semua perkataan sepadan tepat pada tajuk utama).
     * Dalam setiap aras padanan yang layak, susunan ditentukan sepenuhnya oleh jarak koordinat terdekat dahulu!
     */
    fun computeKeywordMatchTier(
        title: String,
        subtitle: String,
        fullAddress: String,
        categoryLabel: String,
        tokens: List<String>,
    ): Int {
        val tLow = title.trim().lowercase(Locale.US)
        val sLow = subtitle.trim().lowercase(Locale.US)
        val aLow = fullAddress.trim().lowercase(Locale.US)
        val cLow = categoryLabel.trim().lowercase(Locale.US)

        if (tLow == "malaysia" && (sLow.isEmpty() || sLow == "malaysia" || sLow.startsWith("malaysia |"))) {
            return 0
        }
        if (tokens.isEmpty()) return 2

        val combined = "$tLow $sLow $aLow $cLow"
        val titleWords = tLow.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

        var titleMatchedCount = 0
        var anyFieldMatchedCount = 0

        for (tok in tokens) {
            val inTitle = tLow.contains(tok) || titleWords.any { it.startsWith(tok) || (tok.length >= 4 && tok.startsWith(it) && it.length >= 4) }
            val inCombined = inTitle || combined.contains(tok)
            if (inTitle) titleMatchedCount++
            if (inCombined) anyFieldMatchedCount++
        }

        if (anyFieldMatchedCount == 0) return 0

        return when {
            tokens.size == 1 -> if (titleMatchedCount == 1) 3 else 2
            // >= 2 patah perkataan:
            // Tier 3: Semua patah perkataan ada pada nama lokasi
            titleMatchedCount == tokens.size -> 3
            // Tier 2: Semua patah perkataan ada (gabungan nama + kawasan/alamat), ATAU nama mempunyai sebahagian kata kunci utama (>= separuh)
            anyFieldMatchedCount == tokens.size -> 2
            // Tier 1: Fokus lokasi dengan kata kunci sebahagian dahulu (sekurang-kurangnya 1 patah perkataan sepadan pada nama/kategori)
            titleMatchedCount >= 1 || anyFieldMatchedCount >= 1 -> 1
            else -> 0
        }
    }

    /**
     * Menyusun sebarang senarai objek carian secara seragam:
     * - Tapis keluar entri generik yang tidak sepadan langsung (jika ada calon yang sepadan kata kunci).
     * - Fokus padanan kata kunci (penuh & sebahagian untuk >= 2 perkataan), dan di dalam kumpulan berkaitan,
     *   SUSUN WAJIB mengikut koordinat terdekat dahulu -> paling jauh!
     */
    fun <T> rankByKeywordAndNearestCoordinate(
        items: List<T>,
        origin: RoutePoint?,
        rawQuery: String,
        extractTitle: (T) -> String,
        extractSubtitle: (T) -> String,
        extractAddress: (T) -> String = { "" },
        extractCategory: (T) -> String = { "" },
        extractPoint: (T) -> RoutePoint,
        maxRadiusMeters: Double? = null,
    ): List<T> {
        if (items.isEmpty()) return emptyList()
        val tokens = tokenizeQuery(rawQuery)

        data class RankedHolder<E>(
            val item: E,
            val tier: Int,
            val partialMatchedCount: Int,
            val distanceMeters: Double,
        )

        val evaluated = items.map { elem ->
            val title = extractTitle(elem)
            val sub = extractSubtitle(elem)
            val addr = extractAddress(elem)
            val cat = extractCategory(elem)
            val pt = extractPoint(elem)
            val distM = origin?.let { GeoMath.distanceMeters(it, pt) } ?: Double.MAX_VALUE

            val tier = computeKeywordMatchTier(title, sub, addr, cat, tokens)
            val combinedLow = "${title.lowercase(Locale.US)} ${sub.lowercase(Locale.US)} ${addr.lowercase(Locale.US)} ${cat.lowercase(Locale.US)}"
            val matchedTokens = if (tokens.isEmpty()) 1 else tokens.count { combinedLow.contains(it) }
            RankedHolder(elem, tier, matchedTokens, distM)
        }

        val radiusFiltered = if (origin != null && maxRadiusMeters != null && maxRadiusMeters > 0.0) {
            evaluated.filter { it.distanceMeters <= maxRadiusMeters }
        } else {
            evaluated
        }
        if (radiusFiltered.isEmpty()) return emptyList()

        val hasKeywordMatches = radiusFiltered.any { it.tier > 0 }
        val filtered = if (hasKeywordMatches) radiusFiltered.filter { it.tier > 0 } else radiusFiltered.filterNot {
            extractTitle(it.item).trim().equals("Malaysia", ignoreCase = true)
        }.ifEmpty { radiusFiltered }

        return if (origin != null) {
            // Apabila GPS tersedia: utamakan calon yang menepati kata kunci (penuh atau sebahagian),
            // dan susun KETAT mengikut jarak koordinat terdekat dahulu (nearest -> farthest)!
            filtered.sortedWith(
                compareBy<RankedHolder<T>> { it.tier == 0 }
                    .thenBy {
                        // Kumpulkan Tier 3 & Tier 2 (padanan kukuh) bersama supaya lokasi yang benar-benar dekat tidak dikalahkan oleh lokasi 300km jauh;
                        // jika tiada, fokus Tier 1 (padanan sebahagian perkataan) juga mengikut jarak terdekat dahulu!
                        when {
                            it.tier >= 2 -> 0
                            it.tier == 1 -> 1
                            else -> 2
                        }
                    }
                    .thenBy { it.distanceMeters }
                    .thenByDescending { it.partialMatchedCount }
            ).map { it.item }
        } else {
            filtered.sortedWith(
                compareByDescending<RankedHolder<T>> { it.tier }
                    .thenByDescending { it.partialMatchedCount }
            ).map { it.item }
        }
    }

    /**
     * Carian POI Sebenar Berhampiran Koordinat GPS Semasa (Overpass OpenStreetMap):
     * Digunakan apabila pengguna menekan butang kategori ("Makan", "Stesen Minyak", "R&R / Parkir")
     * atau menaip kata kunci kategori umum seperti restoran, kedai makan, cafe, shell, petronas, stesen minyak, parkir, hospital, klinik, bank, atm, sekolah, dll.
     * Menjamin hasil dalam radius terdekat (500m -> 15km) disusun tepat mengikut jarak terdekat dahulu!
     */
    fun fetchNearbyOverpassPoisIfApplicable(
        rawQuery: String,
        origin: RoutePoint?,
        limit: Int = 22,
        maxRadiusMeters: Double? = null,
    ): List<NearbyPoiHit> {
        if (origin == null) return emptyList()
        val qLow = rawQuery.trim().lowercase(Locale.US)
        if (qLow.length < 2) return emptyList()

        val selectorBlock = buildOverpassSelectorForQuery(qLow) ?: return emptyList()
        val radiusM = (maxRadiusMeters?.toInt() ?: 16_000).coerceIn(3_000, 30_000)
        val lat = origin.latitude
        val lon = origin.longitude

        val overpassQuery = """
            [out:json][timeout:10];
            (
              $selectorBlock
            );
            out center tags 45;
        """.trimIndent()
            .replace("__AROUND__", "around:$radiusM,$lat,$lon")

        for (mirror in OVERPASS_MIRRORS) {
            val hits = runCatching {
                val conn = (URL(mirror).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5_500
                    readTimeout = 8_500
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "LaluMana/2.0.0 Android NearbySearch")
                }
                try {
                    val body = "data=" + URLEncoder.encode(overpassQuery, "UTF-8")
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                    val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    parseOverpassPoiElements(json, origin, qLow)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()

            if (!hits.isNullOrEmpty()) {
                return hits.sortedBy { it.distanceMeters }.take(limit)
            }
        }
        return emptyList()
    }

    private fun buildOverpassSelectorForQuery(qLow: String): String? {
        val tokens = tokenizeQuery(qLow)
        return when {
            qLow in listOf("makan", "makanan", "restoran", "kedai makan", "warung", "cafe", "kafe", "food", "nasi") ||
                tokens.any { it in setOf("restoran", "makan", "makanan", "warung", "cafe", "kafe", "kopitiam", "mamak") } -> {
                """
                nwr["amenity"~"^(restaurant|fast_food|cafe|food_court)$"](__AROUND__);
                nwr["name"~"(restoran|warung|kafe|cafe|nasi|makan|bistro|dapur)",i](__AROUND__);
                """.trimIndent()
            }
            tokens.any { it in setOf("petronas", "shell", "petron", "caltex", "bhp", "bhpetrol", "minyak", "petrol", "fuel") } -> {
                """
                nwr["amenity"="fuel"](__AROUND__);
                """.trimIndent()
            }
            tokens.any { it in setOf("hentian", "parkir", "parking", "rnr", "rehat") } || qLow.contains("r&r") -> {
                """
                nwr["highway"~"^(rest_area|services)$"](__AROUND__);
                nwr["amenity"="parking"](__AROUND__);
                """.trimIndent()
            }
            tokens.any { it in setOf("klinik", "hospital", "farmasi") } -> {
                """
                nwr["amenity"~"^(hospital|clinic|doctors|pharmacy)$"](__AROUND__);
                """.trimIndent()
            }
            tokens.any { it in setOf("bank", "atm", "maybank", "cimb") } -> {
                """
                nwr["amenity"~"^(bank|atm)$"](__AROUND__);
                """.trimIndent()
            }
            else -> null
        }
    }

    private fun parseOverpassPoiElements(
        json: String,
        origin: RoutePoint,
        qLow: String,
    ): List<NearbyPoiHit> {
        val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        val specificBrandTokens = tokenizeQuery(qLow).filterNot {
            it in setOf("restoran", "makan", "makanan", "kedai", "stesen", "minyak", "petrol", "hentian", "parkir", "parking")
        }

        val parsed = buildList {
            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val center = el.optJSONObject("center")
                val lat = el.optDouble("lat", center?.optDouble("lat") ?: Double.NaN)
                val lon = el.optDouble("lon", center?.optDouble("lon") ?: Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue

                val amenity = tags.optString("amenity")
                val hw = tags.optString("highway")
                val brand = tags.optString("brand").trim()
                val rawName = tags.optString("name:ms").takeIf(String::isNotBlank)
                    ?: tags.optString("name").takeIf(String::isNotBlank)
                    ?: brand.takeIf(String::isNotBlank)
                    ?: when (amenity) {
                        "fuel" -> "Stesen Minyak"
                        "parking" -> "Kawasan Parkir"
                        "restaurant", "fast_food", "food_court" -> continue
                        else -> if (hw == "rest_area" || hw == "services") "Hentian Rehat / R&R" else continue
                    }

                val street = tags.optString("addr:street").trim()
                val city = tags.optString("addr:city").trim().ifBlank { tags.optString("addr:suburb").trim() }
                val state = tags.optString("addr:state").trim()
                val catLabel = when {
                    amenity == "restaurant" || amenity == "food_court" -> "Restoran / Tempat Makan"
                    amenity == "fast_food" -> "Restoran Segera"
                    amenity == "cafe" -> "Kafe"
                    amenity == "fuel" -> "Stesen Minyak"
                    amenity == "parking" -> "Parkir Kenderaan"
                    hw in listOf("rest_area", "services") -> "Hentian R&R"
                    amenity in listOf("hospital", "clinic", "doctors") -> "Hospital / Klinik"
                    amenity == "pharmacy" -> "Farmasi"
                    else -> "Premis Berdekatan"
                }

                val subParts = listOf(catLabel, street, city, state).filter { it.isNotBlank() }.distinct().take(3)
                val addrParts = listOf(rawName, street, city, state).filter { it.isNotBlank() }.distinct()
                val distM = GeoMath.distanceMeters(origin, RoutePoint(lat, lon))
                val elType = el.optString("type").lowercase(Locale.US).takeIf { it in listOf("node", "way", "relation") }
                val elId = el.optLong("id", 0L).takeIf { it > 0L }

                val combinedText = "$rawName $brand $street $city".lowercase(Locale.US)
                val matchesBrandIfSpecified = specificBrandTokens.isEmpty() || specificBrandTokens.any { combinedText.contains(it) }
                if (!matchesBrandIfSpecified && specificBrandTokens.size == 1) {
                    // Jika pengguna menaip contohnya "Restoran Nasi Kandar" atau "Petronas", tapis/utamakan yang ada perkataan tersebut
                }

                add(
                    NearbyPoiHit(
                        id = "ovpoi_${elType ?: "n"}_${elId ?: i}",
                        title = rawName.trim(),
                        subtitle = subParts.joinToString(", "),
                        fullAddress = addrParts.joinToString(", "),
                        latitude = lat,
                        longitude = lon,
                        distanceMeters = distM,
                        isMosque = amenity == "place_of_worship" || rawName.contains("masjid", true) || rawName.contains("surau", true),
                        categoryLabel = catLabel,
                        osmType = elType,
                        osmId = elId,
                    )
                )
            }
        }

        if (specificBrandTokens.isNotEmpty()) {
            val brandFiltered = parsed.filter { hit ->
                val low = "${hit.title} ${hit.subtitle}".lowercase(Locale.US)
                specificBrandTokens.any { tok -> low.contains(tok) }
            }
            if (brandFiltered.isNotEmpty()) {
                return brandFiltered.distinctBy { "${it.title.lowercase(Locale.US)}|${(it.latitude * 1000).toInt()}" }
            }
        }
        return parsed.distinctBy { "${it.title.lowercase(Locale.US)}|${(it.latitude * 1000).toInt()}" }
    }
}
