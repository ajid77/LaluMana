package my.muslimmaps.places

import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.RoutePoint
import java.util.Locale

data class OfflineMalaysiaPlace(
    val name: String,
    val stateArea: String,
    val latitude: Double,
    val longitude: Double,
    val isMosque: Boolean = false,
    val keywords: String = "",
)

/**
 * Pangkalan data bandar, pekan, lapangan terbang, universiti & masjid utama Malaysia secara luar talian (offline):
 * Memastikan carian destinasi pada Telefon dan HeadUnit Reloaded / Android Auto sentiasa pantas & tepat
 * walaupun ketika pelayan Nominatim/Photon disekat firewall pejabat atau liputan internet lemah.
 */
object MalaysiaOfflineGazetteer {
    private val places: List<OfflineMalaysiaPlace> = listOf(
        // Putrajaya, Kuala Lumpur & Lembah Klang / Selangor
        OfflineMalaysiaPlace("Putrajaya", "Wilayah Persekutuan Putrajaya", 2.9264, 101.6964, keywords = "presint mohe kpt"),
        OfflineMalaysiaPlace("Kementerian Pendidikan Tinggi (MOHE)", "Presint 5, Putrajaya", 2.8981, 101.6746, keywords = "kpt mohe"),
        OfflineMalaysiaPlace("Masjid Putra Putrajaya", "Presint 1, Putrajaya", 2.9360, 101.6894, isMosque = true),
        OfflineMalaysiaPlace("Masjid Tuanku Mizan Zainal Abidin", "Presint 3, Putrajaya (Masjid Besi)", 2.9221, 101.6806, isMosque = true),
        OfflineMalaysiaPlace("Cyberjaya", "Sepang, Selangor", 2.9213, 101.6559),
        OfflineMalaysiaPlace("Banting", "Kuala Langat, Selangor", 2.8136, 101.5019, keywords = "morib jugra telok panglima garang olak lempit"),
        OfflineMalaysiaPlace("Telok Panglima Garang", "Kuala Langat, Selangor", 2.9073, 101.4694, keywords = "tpg banting"),
        OfflineMalaysiaPlace("Jenjarom", "Kuala Langat, Selangor", 2.8767, 101.4959, keywords = "bandar saujana putra"),
        OfflineMalaysiaPlace("Dengkil", "Sepang, Selangor", 2.8587, 101.6782),
        OfflineMalaysiaPlace("Sepang", "Selangor", 2.6914, 101.7495, keywords = "salak tinggi kota warisan"),
        OfflineMalaysiaPlace("KLIA Terminal 1", "Lapangan Terbang Antarabangsa Kuala Lumpur, Sepang", 2.7456, 101.7072, keywords = "airport klia1"),
        OfflineMalaysiaPlace("KLIA Terminal 2 (klia2)", "Sepang, Selangor", 2.7433, 101.6855, keywords = "airport klia2"),
        OfflineMalaysiaPlace("Masjid Sultan Abdul Samad KLIA", "Sepang, Selangor", 2.7806, 101.6997, isMosque = true),
        OfflineMalaysiaPlace("Kajang", "Hulu Langat, Selangor", 2.9935, 101.7874),
        OfflineMalaysiaPlace("Bandar Baru Bangi", "Selangor", 2.9617, 101.7544, keywords = "bangi ukm"),
        OfflineMalaysiaPlace("Semenyih", "Hulu Langat, Selangor", 2.9516, 101.8432),
        OfflineMalaysiaPlace("Seri Kembangan", "Petaling, Selangor", 3.0220, 101.7055, keywords = "serdang upm"),
        OfflineMalaysiaPlace("Puchong", "Petaling, Selangor", 3.0327, 101.6188),
        OfflineMalaysiaPlace("Subang Jaya", "Petaling, Selangor", 3.0565, 101.5851, keywords = "usj sunway"),
        OfflineMalaysiaPlace("Petaling Jaya", "Selangor", 3.1073, 101.6067, keywords = "pj damansara"),
        OfflineMalaysiaPlace("Shah Alam", "Selangor", 3.0738, 101.5183, keywords = "seksyen uitm setia alam"),
        OfflineMalaysiaPlace("Masjid Sultan Salahuddin Abdul Aziz Shah", "Shah Alam, Selangor (Masjid Biru)", 3.0786, 101.5206, isMosque = true),
        OfflineMalaysiaPlace("Klang", "Selangor", 3.0449, 101.4456, keywords = "pelabuhan klang port klang meru kapar"),
        OfflineMalaysiaPlace("Kuala Selangor", "Selangor", 3.3402, 101.2508, keywords = "puncak alam"),
        OfflineMalaysiaPlace("Sabak Bernam", "Selangor", 3.7698, 100.9879, keywords = "sekinchan tanjung karang sungai besar"),
        OfflineMalaysiaPlace("Rawang", "Gombak, Selangor", 3.3213, 101.5767, keywords = "selayang"),
        OfflineMalaysiaPlace("Gombak", "Selangor", 3.2535, 101.6533, keywords = "batu caves uia iium"),
        OfflineMalaysiaPlace("Ampang", "Selangor", 3.1491, 101.7625),
        OfflineMalaysiaPlace("Cheras", "Kuala Lumpur / Selangor", 3.1068, 101.7259),
        OfflineMalaysiaPlace("Kuala Lumpur (KLCC)", "Wilayah Persekutuan Kuala Lumpur", 3.1579, 101.7116, keywords = "kl bukit bintang kl sentral"),
        OfflineMalaysiaPlace("Masjid Negara", "Tasik Perdana, Kuala Lumpur", 3.1419, 101.6917, isMosque = true),
        OfflineMalaysiaPlace("Masjid Wilayah Persekutuan", "Jalan Tuanku Abdul Halim, Kuala Lumpur", 3.1721, 101.6708, isMosque = true),

        // Negeri Sembilan, Melaka & Johor
        OfflineMalaysiaPlace("Nilai", "Negeri Sembilan", 2.8167, 101.7972, keywords = "usim bandar enstek"),
        OfflineMalaysiaPlace("Seremban", "Negeri Sembilan", 2.7258, 101.9424, keywords = "senawang seremban 2"),
        OfflineMalaysiaPlace("Port Dickson", "Negeri Sembilan", 2.5225, 101.7963, keywords = "pd teluk kemang"),
        OfflineMalaysiaPlace("Kuala Pilah", "Negeri Sembilan", 2.7389, 102.2487, keywords = "bahau"),
        OfflineMalaysiaPlace("Tampin", "Negeri Sembilan", 2.4701, 102.2302, keywords = "rembau gemas"),
        OfflineMalaysiaPlace("Alor Gajah", "Melaka", 2.3804, 102.2089, keywords = "masjid tanah"),
        OfflineMalaysiaPlace("Bandaraya Melaka", "Melaka", 2.1896, 102.2501, keywords = "melaka ayer keroh banda hilir"),
        OfflineMalaysiaPlace("Masjid Selat Melaka", "Pulau Melaka, Melaka", 2.1789, 102.2490, isMosque = true),
        OfflineMalaysiaPlace("Jasin", "Melaka", 2.3097, 102.4300, keywords = "merlimau"),
        OfflineMalaysiaPlace("Muar", "Johor", 2.0442, 102.5689, keywords = "tangkak pagoh"),
        OfflineMalaysiaPlace("Batu Pahat", "Johor", 1.8548, 102.9325, keywords = "ayer hitam parit raja uthm"),
        OfflineMalaysiaPlace("Kluang", "Johor", 2.0301, 103.3185, keywords = "simpang renggam"),
        OfflineMalaysiaPlace("Segamat", "Johor", 2.5148, 102.8158),
        OfflineMalaysiaPlace("Pontian", "Johor", 1.4866, 103.3896),
        OfflineMalaysiaPlace("Kulai", "Johor", 1.6561, 103.6032, keywords = "senai"),
        OfflineMalaysiaPlace("Johor Bahru", "Johor", 1.4927, 103.7414, keywords = "jb skudai utm larkin pasir gudang iskandar puteri"),
        OfflineMalaysiaPlace("Kota Tinggi", "Johor", 1.7381, 103.8999, keywords = "desaru pengerang"),
        OfflineMalaysiaPlace("Mersing", "Johor", 2.4312, 103.8405),

        // Perak, Pulau Pinang, Kedah & Perlis
        OfflineMalaysiaPlace("Tanjung Malim", "Perak", 3.6825, 101.5217, keywords = "upsi slim river"),
        OfflineMalaysiaPlace("Teluk Intan", "Perak", 4.0259, 101.0213, keywords = "bagan datuk"),
        OfflineMalaysiaPlace("Tapah", "Perak", 4.1975, 101.2612, keywords = "kampar gopeng bidor"),
        OfflineMalaysiaPlace("Seri Iskandar", "Perak Tengah, Perak", 4.3590, 100.9849, keywords = "utp uitm perak"),
        OfflineMalaysiaPlace("Lumut", "Manjung, Perak", 4.2323, 100.6298, keywords = "sitiawan seri manjung pangkor"),
        OfflineMalaysiaPlace("Ipoh", "Perak", 4.5975, 101.0901, keywords = "tambun meru raya"),
        OfflineMalaysiaPlace("Kuala Kangsar", "Perak", 4.7673, 100.9421, keywords = "masjid ubudiah"),
        OfflineMalaysiaPlace("Taiping", "Perak", 4.8519, 100.7416, keywords = "kamunting parit buntar"),
        OfflineMalaysiaPlace("Gerik", "Hulu Perak, Perak", 5.4287, 101.1328),
        OfflineMalaysiaPlace("Bukit Mertajam", "Seberang Perai, Pulau Pinang", 5.3630, 100.4667, keywords = "perai nibong tebal kepala batas"),
        OfflineMalaysiaPlace("Butterworth", "Pulau Pinang", 5.3991, 100.3638),
        OfflineMalaysiaPlace("George Town", "Pulau Pinang", 5.4141, 100.3288, keywords = "penang pulau pinang bayan lepas usm"),
        OfflineMalaysiaPlace("Kulim", "Kedah", 5.3650, 100.5618, keywords = "baling"),
        OfflineMalaysiaPlace("Sungai Petani", "Kedah", 5.6470, 100.4877, keywords = "gurun yan"),
        OfflineMalaysiaPlace("Alor Setar", "Kedah", 6.1248, 100.3678, keywords = "jitra sintok uum kuala kedah"),
        OfflineMalaysiaPlace("Kuah, Langkawi", "Kedah", 6.3265, 99.8432, keywords = "langkawi"),
        OfflineMalaysiaPlace("Kangar", "Perlis", 6.4414, 100.1986, keywords = "perlis arau kuala perlis padang besar"),

        // Pahang, Terengganu & Kelantan
        OfflineMalaysiaPlace("Genting Highlands", "Bentong, Pahang", 3.4237, 101.7932),
        OfflineMalaysiaPlace("Bentong", "Pahang", 3.5227, 101.9087, keywords = "karak"),
        OfflineMalaysiaPlace("Raub", "Pahang", 3.7899, 101.8570, keywords = "kuala lipis"),
        OfflineMalaysiaPlace("Cameron Highlands", "Tanah Rata / Brinchang, Pahang", 4.4721, 101.3801),
        OfflineMalaysiaPlace("Temerloh", "Pahang", 3.4506, 102.4176, keywords = "mentakab maran"),
        OfflineMalaysiaPlace("Jerantut", "Pahang", 3.9360, 102.3626),
        OfflineMalaysiaPlace("Pekan", "Pahang", 3.4836, 103.3996, keywords = "umpsa rompin muadzam shah"),
        OfflineMalaysiaPlace("Kuantan", "Pahang", 3.8126, 103.3256, keywords = "indera mahkota gambang teluk cempedak"),
        OfflineMalaysiaPlace("Chukai, Kemaman", "Terengganu", 4.2332, 103.4179, keywords = "kemaman kerteh paka"),
        OfflineMalaysiaPlace("Dungun", "Terengganu", 4.7569, 103.4197, keywords = "marang"),
        OfflineMalaysiaPlace("Kuala Terengganu", "Terengganu", 5.3296, 103.1370, keywords = "gong badak unisza umt masjid kristal"),
        OfflineMalaysiaPlace("Masjid Kristal", "Pulau Wan Man, Kuala Terengganu", 5.3223, 103.1206, isMosque = true),
        OfflineMalaysiaPlace("Jerteh, Besut", "Terengganu", 5.7366, 102.4897, keywords = "besut kuala besut"),
        OfflineMalaysiaPlace("Gua Musang", "Kelantan", 4.8843, 101.9682, keywords = "kuala krai"),
        OfflineMalaysiaPlace("Machang", "Kelantan", 5.7635, 102.2156, keywords = "tanah merah pasir puteh jeli"),
        OfflineMalaysiaPlace("Kota Bharu", "Kelantan", 6.1254, 102.2381, keywords = "kb kubang kerian wakaf che yeh pasir mas tumpat"),

        // Sarawak, Sabah & Labuan
        OfflineMalaysiaPlace("Kuching", "Sarawak", 1.5533, 110.3592, keywords = "kota samarahan unimas"),
        OfflineMalaysiaPlace("Sibu", "Sarawak", 2.2873, 111.8305, keywords = "sarikei mukah"),
        OfflineMalaysiaPlace("Bintulu", "Sarawak", 3.1713, 113.0419),
        OfflineMalaysiaPlace("Miri", "Sarawak", 4.3995, 113.9914, keywords = "limbang lawas"),
        OfflineMalaysiaPlace("Wilayah Persekutuan Labuan", "Labuan", 5.2831, 115.2308),
        OfflineMalaysiaPlace("Kota Kinabalu", "Sabah", 5.9804, 116.0735, keywords = "kk ums penampang putatan"),
        OfflineMalaysiaPlace("Kundasang / Ranau", "Sabah", 5.9848, 116.5776),
        OfflineMalaysiaPlace("Sandakan", "Sabah", 5.8394, 118.1172),
        OfflineMalaysiaPlace("Tawau", "Sabah", 4.2446, 117.8912, keywords = "semporna lahad datu"),
    )

    fun search(query: String, origin: RoutePoint?, limit: Int = 6): List<Pair<OfflineMalaysiaPlace, Double?>> {
        val q = query.trim().lowercase(Locale.US)
        if (q.length < 2) return emptyList()

        return places
            .mapNotNull { place ->
                val nameLow = place.name.lowercase(Locale.US)
                val stateLow = place.stateArea.lowercase(Locale.US)
                val kwLow = place.keywords.lowercase(Locale.US)
                val score = when {
                    nameLow == q -> 100
                    nameLow.startsWith(q) -> 85
                    nameLow.contains(q) -> 72
                    kwLow.split(" ").any { it.startsWith(q) } -> 62
                    stateLow.contains(q) || kwLow.contains(q) -> 45
                    else -> 0
                }
                if (score == 0) null else {
                    val dist = origin?.let {
                        GeoMath.distanceMeters(it, RoutePoint(place.latitude, place.longitude))
                    }
                    Triple(place, dist, score)
                }
            }
            .sortedWith(
                compareByDescending<Triple<OfflineMalaysiaPlace, Double?, Int>> { it.third }
                    .thenBy { it.second ?: Double.MAX_VALUE }
            )
            .take(limit)
            .map { it.first to it.second }
    }
}
