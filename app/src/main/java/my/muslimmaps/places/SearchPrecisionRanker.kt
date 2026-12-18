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

    private val GENERIC_CATEGORY_WORDS = setOf(
        // Makanan & Minuman
        "makan", "makanan", "minum", "minuman", "restoran", "restaurant", "kedai", "warung",
        "hawker", "stall", "gerai", "medan", "selera", "sarapan", "breakfast", "brunch",
        "tengah", "hari", "lunch", "malam", "dinner", "supper", "moreh", "iftar", "sahur",
        "lepak", "cafe", "kafe", "coffee", "kopi", "kopitiam", "mamak", "bistro", "dapur",
        "food", "court", "halal", "bakery", "bakeri", "kek", "roti", "pastry", "dessert",
        "aiskrim", "cendol", "abc", "pasar",
        // Stesen Minyak, Bahan Api & Pengecas EV
        "stesen", "station", "minyak", "petrol", "fuel", "gas", "pam", "pump", "isi",
        "service", "servis", "ron95", "ron97", "ron100", "diesel", "euro5", "biodiesel",
        "ngv", "lpg", "ev", "charger", "charging", "pengecas", "elektrik", "supercharger",
        "fast", "dc", "ac",
        // R&R, Parkir & Tandas
        "hentian", "sebelah", "rehat", "rawat", "rnr", "layby", "parkir", "parking",
        "carpark", "letak", "kereta", "tandas", "toilet", "surau",
        // Kesihatan & Farmasi
        "klinik", "clinic", "hospital", "kesihatan", "perubatan", "medical", "centre",
        "center", "doktor", "doctor", "pergigian", "gigi", "dental", "dentist", "optometris",
        "mata", "farmasi", "pharmacy", "ubat", "kecemasan", "emergency", "dialisis",
        // Perbankan & Kewangan
        "bank", "atm", "cdm", "cawangan", "branch", "kewangan", "pengurup", "wang",
        "money", "changer", "rahnu", "pajak", "gadai",
        // Bengkel, Tayar & Cuci Kereta
        "bengkel", "workshop", "mekanik", "mechanic", "auto", "servis", "tayar", "tyre",
        "tire", "bateri", "battery", "alignment", "aircond", "towing", "tunda", "carwash",
        "cuci", "basuh",
        // Pasaraya, Serbaneka & Beli-Belah
        "pasaraya", "supermarket", "hypermarket", "grocer", "grocery", "runcit", "mart",
        "minimarket", "convenience", "serbaneka", "mall", "shopping", "kompleks", "plaza",
        "hardware", "perkakas", "dobi", "laundry", "layan", "diri",
        // Penginapan & Pelancongan
        "hotel", "homestay", "inap", "desa", "resort", "chalet", "motel", "hostel",
        "lodging", "penginapan", "guest", "house",
        // Pengangkutan & Perkhidmatan Awam
        "terminal", "bas", "bus", "lrt", "mrt", "ktm", "komuter", "erl", "monorel",
        "train", "keretapi", "jeti", "jetty", "feri", "ferry", "airport", "lapangan",
        "terbang", "pos", "post", "kurier", "courier", "parcel", "balai", "polis",
        "police", "bomba", "jpj", "utc", "pejabat"
    )

    private fun buildOverpassSelectorForQuery(qLow: String): String? {
        val tokens = tokenizeQuery(qLow)

        // 1. STESEN MINYAK, BAHAN API (RON95/97/DIESEL/NGV) & PENGECAS EV (EV CHARGER)
        val fuelBrandsAndTerms = setOf(
            "petronas", "shell", "petron", "caltex", "bhp", "bhpetrol", "five", "esso",
            "mobil", "mesra", "setel", "minyak", "petrol", "fuel", "pam", "pump",
            "ron95", "ron97", "ron100", "diesel", "euro5", "ngv", "lpg",
            "ev", "charger", "charging", "pengecas", "supercharger", "gentari",
            "chargev", "jomcharge", "handal", "electron", "tesla", "plug"
        )
        val isEvSpecific = qLow.contains("ev ") || qLow.endsWith(" ev") || qLow == "ev" ||
            qLow.contains("pengecas") || qLow.contains("charging") || qLow.contains("charger") ||
            tokens.any { it in setOf("ev", "charger", "charging", "pengecas", "supercharger", "gentari", "chargev", "jomcharge", "handal", "tesla") }

        val isFuelOrEvQuery = isEvSpecific ||
            qLow.contains("stesen minyak") || qLow.contains("pam minyak") ||
            qLow.contains("isi minyak") || qLow.contains("gas station") ||
            qLow.contains("petrol station") || qLow.contains("service station") ||
            qLow.contains("kedai mesra") || qLow.contains("dc handal") ||
            qLow.contains("tnb electron") || qLow.contains("shell recharge") ||
            tokens.any { it in fuelBrandsAndTerms }

        // 2. MAKANAN, MINUMAN, GERAI, HAWKER, SARAPAN, TENGAH HARI, DINNER, SUPPER & BAKERI
        val foodMealKeywords = setOf(
            "makan", "makanan", "minum", "minuman", "restoran", "restaurant", "warung",
            "hawker", "stall", "gerai", "medan", "selera", "sarapan", "breakfast", "brunch",
            "lunch", "dinner", "supper", "moreh", "iftar", "sahur", "lepak", "cafe", "kafe",
            "coffee", "kopi", "kopitiam", "mamak", "bistro", "dapur", "food", "nasi", "kandar",
            "lemak", "ayam", "ikan", "daging", "kambing", "roti", "canai", "mee", "mi", "bihun",
            "kuey", "teow", "laksa", "bakso", "sate", "satay", "bakar", "goreng", "sup", "tomyam",
            "tom", "yam", "western", "seafood", "burger", "pizza", "sushi", "ramen", "thai",
            "arab", "mandi", "briyani", "beriani", "char", "cendol", "abc", "aiskrim", "dessert",
            "bakery", "bakeri", "kek", "cake", "pastry", "steamboat", "grill", "bbq"
        )
        val isFoodOrMealQuery =
            qLow.contains("makanan tengah hari") || qLow.contains("makan tengah hari") ||
                qLow.contains("makan malam") || qLow.contains("kedai makan") ||
                qLow.contains("gerai makan") || qLow.contains("medan selera") ||
                qLow.contains("food court") || qLow.contains("pasar malam") ||
                qLow.contains("hawker") || qLow.contains("stall") ||
                qLow in foodMealKeywords || tokens.any { it in foodMealKeywords }

        // 3. R&R, HENTIAN SEBELAH, PARKIR & TANDAS AWAM
        val isRestOrParkingQuery =
            qLow.contains("r&r") || qLow.contains("r & r") || qLow.contains("hentian sebelah") ||
                qLow.contains("rehat dan rawat") || qLow.contains("letak kereta") ||
                qLow.contains("tandas awam") ||
                tokens.any { it in setOf("hentian", "parkir", "parking", "carpark", "rnr", "rehat", "layby", "tandas", "toilet") }

        // 4. KLINIK, HOSPITAL, PERGIGIAN, OPTOMETRIS & FARMASI
        val isHealthQuery =
            qLow.contains("klinik kesihatan") || qLow.contains("klinik pergigian") ||
                qLow.contains("pusat perubatan") || qLow.contains("medical centre") ||
                tokens.any {
                    it in setOf(
                        "klinik", "clinic", "hospital", "farmasi", "pharmacy", "doktor", "doctor",
                        "pergigian", "dental", "dentist", "optometris", "dialisis", "guardian",
                        "watsons", "caring", "alpro", "poliklinik"
                    )
                }

        // 5. BANK, ATM, TABUNG HAJI, AR-RAHNU & PENGURUP WANG
        val isBankOrAtmQuery =
            qLow.contains("tabung haji") || qLow.contains("bank islam") || qLow.contains("bank rakyat") ||
                qLow.contains("bank muamalat") || qLow.contains("public bank") || qLow.contains("hong leong") ||
                qLow.contains("ar-rahnu") || qLow.contains("ar rahnu") || qLow.contains("money changer") ||
                qLow.contains("pengurup wang") ||
                tokens.any {
                    it in setOf(
                        "bank", "atm", "cdm", "maybank", "cimb", "rhb", "ambank", "bsn",
                        "affin", "alliance", "agrobank", "muamalat", "ocbc", "uob", "hsbc",
                        "citibank", "rahnu"
                    )
                }

        // 6. BENGKEL KERETA / MOTOR, TAYAR, BATERI, TOWING & CAR WASH
        val isWorkshopAutoQuery =
            qLow.contains("bengkel kereta") || qLow.contains("bengkel motor") ||
                qLow.contains("kedai tayar") || qLow.contains("cuci kereta") ||
                qLow.contains("car wash") || qLow.contains("pusat servis") ||
                tokens.any {
                    it in setOf(
                        "bengkel", "workshop", "mekanik", "mechanic", "tayar", "tyre", "tire",
                        "bateri", "battery", "carwash", "towing", "tunda", "autobacs", "petronasauto"
                    )
                }

        // 7. PASARAYA, KEDAI SERBANEKA, RUNCIT, HARDWARE & DOBI
        val isRetailOrMartQuery =
            qLow.contains("99 speedmart") || qLow.contains("kk mart") || qLow.contains("7-eleven") ||
                qLow.contains("7 eleven") || qLow.contains("family mart") || qLow.contains("mr diy") ||
                qLow.contains("eco shop") || qLow.contains("jaya grocer") || qLow.contains("village grocer") ||
                qLow.contains("pasar raya") || qLow.contains("kedai runcit") || qLow.contains("kedai serbaneka") ||
                qLow.contains("dobi layan diri") ||
                tokens.any {
                    it in setOf(
                        "pasaraya", "supermarket", "hypermarket", "grocer", "runcit", "speedmart",
                        "kkmart", "seveneleven", "familymart", "mynews", "mydin", "lotus", "lotuss",
                        "econsave", "giant", "aeon", "tfvalue", "billion", "nsk", "zemart",
                        "checkers", "diy", "ecoshop", "ninso", "mall", "dobi", "laundry"
                    )
                }

        // 8. HOTEL, HOMESTAY, RESORT & PENGINAPAN
        val isLodgingQuery =
            qLow.contains("inap desa") || qLow.contains("guest house") ||
                tokens.any { it in setOf("hotel", "homestay", "resort", "chalet", "motel", "hostel", "penginapan") }

        // 9. PENGANGKUTAN AWAM, STESEN LRT/MRT/KTM, TERMINAL BAS, AIRPORT & PERKHIDMATAN AWAM
        val isTransportOrCivicQuery =
            qLow.contains("balai polis") || qLow.contains("balai bomba") || qLow.contains("pejabat pos") ||
                qLow.contains("terminal bas") || qLow.contains("lapangan terbang") ||
                tokens.any {
                    it in setOf(
                        "lrt", "mrt", "ktm", "komuter", "monorel", "erl", "terminal", "airport",
                        "jeti", "jetty", "feri", "polis", "police", "bomba", "jpj", "utc",
                        "poslaju", "jnt", "dhl", "ninjavan", "flash"
                    )
                }

        return when {
            isFuelOrEvQuery -> {
                if (isEvSpecific) {
                    """
                    nwr["amenity"="charging_station"](__AROUND__);
                    nwr["amenity"="fuel"]["socket:type2"](__AROUND__);
                    nwr["amenity"="fuel"]["socket:ccs"](__AROUND__);
                    nwr["name"~"(ev|charger|charging|gentari|chargev|jomcharge|handal|electron|supercharger|recharge)",i](__AROUND__);
                    """.trimIndent()
                } else {
                    """
                    nwr["amenity"~"^(fuel|charging_station)$"](__AROUND__);
                    nwr["name"~"(petronas|shell|petron|caltex|bhpetrol|bhp|five|esso|mobil|stesen minyak|petrol|gentari|chargev)",i](__AROUND__);
                    """.trimIndent()
                }
            }
            isFoodOrMealQuery -> {
                """
                nwr["amenity"~"^(restaurant|fast_food|cafe|food_court|biergarten|ice_cream)$"](__AROUND__);
                nwr["shop"~"^(bakery|pastry|confectionery|coffee|tea|deli)$"](__AROUND__);
                nwr["cuisine"](__AROUND__);
                nwr["name"~"(restoran|warung|hawker|stall|gerai|selera|sarapan|breakfast|lunch|dinner|supper|kafe|cafe|nasi|makan|kopitiam|mamak|roti|mee|laksa|tomyam|sate|bakar|goreng|western|seafood|bistro|dapur|bakery|kek)",i](__AROUND__);
                """.trimIndent()
            }
            isRestOrParkingQuery -> {
                """
                nwr["highway"~"^(rest_area|services)$"](__AROUND__);
                nwr["amenity"~"^(parking|Parking|toilets)$"](__AROUND__);
                nwr["name"~"(r&r|hentian|rehat|parkir|parking|letak kereta)",i](__AROUND__);
                """.trimIndent()
            }
            isHealthQuery -> {
                """
                nwr["amenity"~"^(hospital|clinic|doctors|dentist|pharmacy)$"](__AROUND__);
                nwr["healthcare"~"^(hospital|clinic|doctor|dentist|pharmacy|optometrist|dialysis)$"](__AROUND__);
                nwr["shop"~"^(chemist|optician|medical_supply)$"](__AROUND__);
                nwr["name"~"(klinik|hospital|farmasi|pharmacy|pergigian|dental|perubatan|medical|guardian|watsons|caring|alpro)",i](__AROUND__);
                """.trimIndent()
            }
            isBankOrAtmQuery -> {
                """
                nwr["amenity"~"^(bank|atm|bureau_de_change)$"](__AROUND__);
                nwr["name"~"(bank|atm|maybank|cimb|rhb|public bank|ambank|hong leong|bsn|bank islam|bank rakyat|muamalat|affin|agrobank|tabung haji|ar-rahnu|rahnu|money changer)",i](__AROUND__);
                """.trimIndent()
            }
            isWorkshopAutoQuery -> {
                """
                nwr["shop"~"^(car_repair|tyres|car_parts|motorcycle_repair)$"](__AROUND__);
                nwr["amenity"="car_wash"](__AROUND__);
                nwr["name"~"(bengkel|workshop|servis kereta|auto service|tayar|tyre|bateri|car wash|cuci kereta)",i](__AROUND__);
                """.trimIndent()
            }
            isRetailOrMartQuery -> {
                """
                nwr["shop"~"^(supermarket|convenience|mall|department_store|doityourself|hardware|variety_store|laundry)$"](__AROUND__);
                nwr["name"~"(speedmart|kk mart|7-eleven|familymart|mynews|mydin|lotus|econsave|giant|aeon|jaya grocer|mr diy|eco-shop|pasaraya|runcit|dobi|laundry)",i](__AROUND__);
                """.trimIndent()
            }
            isLodgingQuery -> {
                """
                nwr["tourism"~"^(hotel|motel|guest_house|hostel|chalet|apartment)$"](__AROUND__);
                nwr["name"~"(hotel|homestay|resort|chalet|inn|lodge|inap)",i](__AROUND__);
                """.trimIndent()
            }
            isTransportOrCivicQuery -> {
                """
                nwr["railway"~"^(station|halt|subway_entrance)$"](__AROUND__);
                nwr["amenity"~"^(bus_station|ferry_terminal|police|fire_station|post_office|courthouse|townhall)$"](__AROUND__);
                nwr["aeroway"="aerodrome"](__AROUND__);
                nwr["office"="government"](__AROUND__);
                nwr["name"~"(stesen lrt|stesen mrt|ktm|terminal bas|jeti|lapangan terbang|balai polis|balai bomba|pejabat pos|jpj|utc)",i](__AROUND__);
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
        val specificBrandTokens = tokenizeQuery(qLow).filterNot { it in GENERIC_CATEGORY_WORDS }

        val parsed = buildList {
            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val center = el.optJSONObject("center")
                val lat = el.optDouble("lat", center?.optDouble("lat") ?: Double.NaN)
                val lon = el.optDouble("lon", center?.optDouble("lon") ?: Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue

                val amenity = tags.optString("amenity")
                val shop = tags.optString("shop")
                val tourism = tags.optString("tourism")
                val railway = tags.optString("railway")
                val healthcare = tags.optString("healthcare")
                val hw = tags.optString("highway")
                val brand = tags.optString("brand").trim()
                val operatorName = tags.optString("operator").trim()

                val rawName = tags.optString("name:ms").takeIf(String::isNotBlank)
                    ?: tags.optString("name").takeIf(String::isNotBlank)
                    ?: brand.takeIf(String::isNotBlank)
                    ?: operatorName.takeIf(String::isNotBlank)
                    ?: when {
                        amenity == "fuel" -> "Stesen Minyak"
                        amenity == "charging_station" -> "Stesen Pengecas EV"
                        amenity == "parking" -> "Kawasan Parkir"
                        amenity == "toilets" -> "Tandas Awam"
                        amenity == "atm" -> "Mesin ATM"
                        amenity == "car_wash" -> "Pusat Cuci Kereta"
                        shop == "car_repair" -> "Bengkel Kenderaan"
                        shop == "tyres" -> "Kedai Tayar"
                        shop == "laundry" -> "Dobi"
                        hw == "rest_area" || hw == "services" -> "Hentian Rehat / R&R"
                        else -> continue
                    }

                val street = tags.optString("addr:street").trim()
                val city = tags.optString("addr:city").trim().ifBlank { tags.optString("addr:suburb").trim() }
                val state = tags.optString("addr:state").trim()

                // Sertakan maklumat jenama / bahan api jika stesen minyak atau pengecas EV
                val fuelTypes = buildList {
                    if (tags.optString("fuel:octane_95") == "yes") add("RON95")
                    if (tags.optString("fuel:octane_97") == "yes") add("RON97")
                    if (tags.optString("fuel:diesel") == "yes") add("Diesel")
                    if (tags.optString("fuel:cng") == "yes" || tags.optString("fuel:lpg") == "yes") add("NGV/LPG")
                    if (amenity == "charging_station" || tags.has("socket:ccs") || tags.has("socket:type2")) add("Pengecas EV")
                }.joinToString("/")

                val nameAndTagsLow = "$rawName $brand $operatorName ${tags.optString("cuisine")} $shop $tourism".lowercase(Locale.US)
                val catLabel = when {
                    amenity == "charging_station" -> if (fuelTypes.isNotBlank()) "Stesen Pengecas EV ($fuelTypes)" else "Stesen Pengecas EV"
                    amenity == "fuel" -> {
                        val bTag = brand.takeIf { it.isNotBlank() && !rawName.contains(it, ignoreCase = true) }
                        listOfNotNull("Stesen Minyak", bTag, fuelTypes.takeIf { it.isNotBlank() }).joinToString(" • ")
                    }
                    "sarapan" in nameAndTagsLow || "breakfast" in nameAndTagsLow -> "Sarapan / Breakfast"
                    "supper" in nameAndTagsLow || "moreh" in nameAndTagsLow -> "Supper / Lewat Malam"
                    "dinner" in nameAndTagsLow || ("malam" in nameAndTagsLow && amenity in listOf("restaurant", "fast_food", "cafe", "food_court")) -> "Makan Malam / Dinner"
                    "lunch" in nameAndTagsLow || "tengah hari" in nameAndTagsLow -> "Makanan Tengah Hari"
                    "hawker" in nameAndTagsLow || "stall" in nameAndTagsLow || "gerai" in nameAndTagsLow || "selera" in nameAndTagsLow || amenity == "food_court" -> "Hawker / Gerai / Medan Selera"
                    shop in listOf("bakery", "pastry", "confectionery") || "bakery" in nameAndTagsLow || "bakeri" in nameAndTagsLow -> "Bakeri & Pastri"
                    amenity == "restaurant" -> "Restoran / Tempat Makan"
                    amenity == "fast_food" -> "Restoran Segera"
                    amenity == "cafe" || shop in listOf("coffee", "tea") -> "Kafe & Kopi"
                    amenity == "ice_cream" -> "Aiskrim & Pencuci Mulut"
                    amenity == "parking" -> "Parkir Kenderaan"
                    amenity == "toilets" -> "Tandas Awam"
                    hw in listOf("rest_area", "services") -> "Hentian R&R / Sebelah"
                    amenity == "dentist" || healthcare == "dentist" || "pergigian" in nameAndTagsLow || "dental" in nameAndTagsLow -> "Klinik Pergigian"
                    amenity in listOf("hospital", "clinic", "doctors") || healthcare in listOf("hospital", "clinic", "doctor") -> "Hospital / Klinik"
                    amenity == "pharmacy" || healthcare == "pharmacy" || shop == "chemist" -> "Farmasi"
                    shop == "optician" || healthcare == "optometrist" -> "Optometris / Kedai Cermin Mata"
                    amenity == "bank" -> "Bank"
                    amenity == "atm" -> "ATM"
                    amenity == "bureau_de_change" -> "Pengurup Wang"
                    shop in listOf("car_repair", "motorcycle_repair") -> "Bengkel Kenderaan"
                    shop == "tyres" -> "Kedai Tayar & Bateri"
                    amenity == "car_wash" -> "Cuci Kereta (Car Wash)"
                    shop == "supermarket" -> "Pasaraya / Supermarket"
                    shop == "convenience" -> "Kedai Serbaneka / Runcit"
                    shop in listOf("mall", "department_store") -> "Pusat Beli-Belah"
                    shop in listOf("doityourself", "hardware") -> "Perkakas / Hardware & DIY"
                    shop == "laundry" -> "Dobi / Laundry"
                    tourism in listOf("hotel", "motel", "guest_house", "hostel", "chalet", "apartment") -> "Hotel & Penginapan"
                    railway in listOf("station", "halt", "subway_entrance") || amenity in listOf("bus_station", "ferry_terminal") -> "Terminal / Stesen Pengangkutan"
                    amenity == "police" -> "Balai Polis"
                    amenity == "fire_station" -> "Balai Bomba"
                    amenity == "post_office" -> "Pejabat Pos / Kurier"
                    else -> "Premis Berdekatan"
                }

                val subParts = listOf(catLabel, street, city, state).filter { it.isNotBlank() }.distinct().take(3)
                val addrParts = listOf(rawName, street, city, state).filter { it.isNotBlank() }.distinct()
                val distM = GeoMath.distanceMeters(origin, RoutePoint(lat, lon))
                val elType = el.optString("type").lowercase(Locale.US).takeIf { it in listOf("node", "way", "relation") }
                val elId = el.optLong("id", 0L).takeIf { it > 0L }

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
