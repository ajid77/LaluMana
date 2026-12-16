package my.muslimmaps.prayer

import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pengiraan Astronomi Waktu Solat Luar Talian Malaysia (Piawaian MABIMS / JAKIM):
 * Berfungsi sebagai sandaran automatik apabila pemandu berada di kawasan tiada liputan internet
 * (cth. FT4 Gerik-Jeli, Gua Musang, LPT2, pedalaman Sabah/Sarawak) dan jadual bulanan e-Solat
 * bagi zon rentas negeri tersebut belum pernah dimuat turun ke cache peranti.
 *
 * Parameter Malaysia / MABIMS:
 * - Subuh: Sudut matahari -20.0 darjah (+2 minit ihtiyat)
 * - Syuruk: Sudut matahari -0.833 darjah
 * - Zohor: Transit matahari (Zawal) + 2 minit ihtiyat
 * - Asar: Mazhab Syafi'i (panjang bayang = 1x tinggi objek + bayang zawal) + 2 minit ihtiyat
 * - Maghrib: Sudut matahari -0.833 darjah + 2 minit ihtiyat
 * - Isyak: Sudut matahari -18.0 darjah + 2 minit ihtiyat
 */
object MalaysiaAstronomicalPrayerFallback {

    private val zoneRepresentativeCoords: Map<String, Pair<Double, Double>> = mapOf(
        "WLY01" to (3.1390 to 101.6869), "WLY02" to (5.2831 to 115.2308),
        "SGR01" to (3.0738 to 101.5183), "SGR02" to (3.3402 to 101.2508), "SGR03" to (2.8136 to 101.5019),
        "JHR01" to (2.4554 to 104.5141), "JHR02" to (1.4927 to 103.7414), "JHR03" to (2.0301 to 103.3185), "JHR04" to (2.0442 to 102.5689),
        "KDH01" to (6.1248 to 100.3678), "KDH02" to (5.6470 to 100.4877), "KDH03" to (6.2500 to 100.6800),
        "KDH04" to (5.6700 to 100.9100), "KDH05" to (5.3650 to 100.5618), "KDH06" to (6.3265 to 99.8432), "KDH07" to (5.7950 to 100.4350),
        "KTN01" to (6.1254 to 102.2381), "KTN02" to (4.8843 to 101.9682),
        "MLK01" to (2.1896 to 102.2501),
        "NGS01" to (2.4701 to 102.2302), "NGS02" to (2.7258 to 101.9424), "NGS03" to (2.5225 to 101.7963),
        "PHG01" to (2.8100 to 104.1600), "PHG02" to (3.8126 to 103.3256), "PHG03" to (3.4506 to 102.4176),
        "PHG04" to (3.5227 to 101.9087), "PHG05" to (3.3515 to 101.7985), "PHG06" to (4.4721 to 101.3801),
        "PLS01" to (6.4414 to 100.1986),
        "PNG01" to (5.4141 to 100.3288),
        "PRK01" to (3.6825 to 101.5217), "PRK02" to (4.5975 to 101.0901), "PRK03" to (5.4287 to 101.1328),
        "PRK04" to (5.7100 to 101.4500), "PRK05" to (4.0259 to 101.0213), "PRK06" to (4.8519 to 100.7416), "PRK07" to (4.8650 to 100.7950),
        "TRG01" to (5.3296 to 103.1370), "TRG02" to (5.7366 to 102.4897), "TRG03" to (5.0700 to 102.9300), "TRG04" to (4.2332 to 103.4179),
        "SBH01" to (5.8394 to 118.1172), "SBH02" to (5.0300 to 117.6500), "SBH03" to (4.2446 to 117.8912),
        "SBH04" to (4.2500 to 117.8800), "SBH05" to (6.8800 to 116.8400), "SBH06" to (5.9848 to 116.5776),
        "SBH07" to (5.9804 to 116.0735), "SBH08" to (5.3300 to 116.1600), "SBH09" to (5.1200 to 115.9500),
        "SWK01" to (4.7600 to 115.0100), "SWK02" to (4.3995 to 113.9914), "SWK03" to (3.1713 to 113.0419),
        "SWK04" to (2.2873 to 111.8305), "SWK05" to (2.1300 to 111.5200), "SWK06" to (1.2300 to 111.4600),
        "SWK07" to (1.4500 to 110.5000), "SWK08" to (1.5533 to 110.3592), "SWK09" to (1.7500 to 109.8500),
    )

    fun computeForZone(zone: JakimZone, date: LocalDate): PrayerDay {
        val (lat, lon) = zoneRepresentativeCoords[zone.code.uppercase(Locale.US)]
            ?: inferStateFallbackCoord(zone.state)
        return computeForCoordinate(lat, lon, date)
    }

    fun computeForCoordinate(latitude: Double, longitude: Double, date: LocalDate): PrayerDay {
        val jd = julianDay(date.year, date.monthValue, date.dayOfMonth)
        val d = jd - 2451545.0

        val g = Math.toRadians((357.529 + 0.98560028 * d) % 360.0)
        val q = (280.459 + 0.98564736 * d) % 360.0
        val l = Math.toRadians((q + 1.915 * sin(g) + 0.020 * sin(2.0 * g)) % 360.0)
        val e = Math.toRadians(23.439 - 0.00000036 * d)

        val raDeg = Math.toDegrees(atan2(cos(e) * sin(l), cos(l)))
        val raHours = ((raDeg / 15.0) + 24.0) % 24.0
        val decl = asin(sin(e) * sin(l))
        val eqTimeHours = ((q / 15.0) - raHours).let { raw ->
            when {
                raw > 12.0 -> raw - 24.0
                raw < -12.0 -> raw + 24.0
                else -> raw
            }
        }

        val tz = 8.0 // Asia/Kuala_Lumpur UTC+8
        val transit = 12.0 + tz - (longitude / 15.0) - eqTimeHours
        val latRad = Math.toRadians(latitude)

        fun hourAngleHours(altDeg: Double): Double {
            val altRad = Math.toRadians(altDeg)
            val cosH = ((sin(altRad) - sin(latRad) * sin(decl)) / (cos(latRad) * cos(decl))).coerceIn(-0.9999, 0.9999)
            return Math.toDegrees(acos(cosH)) / 15.0
        }

        val asarAltDeg = Math.toDegrees(atan(1.0 / (1.0 + tan(kotlin.math.abs(latRad - decl)))))

        val subuhH = transit - hourAngleHours(-20.0) + (2.0 / 60.0)
        val imsakH = subuhH - (10.0 / 60.0)
        val syurukH = transit - hourAngleHours(-0.833)
        val dhuhaH = syurukH + (28.0 / 60.0)
        val zohorH = transit + (2.5 / 60.0)
        val asarH = transit + hourAngleHours(asarAltDeg) + (2.0 / 60.0)
        val maghribH = transit + hourAngleHours(-0.833) + (2.5 / 60.0)
        val isyakH = transit + hourAngleHours(-18.0) + (2.0 / 60.0)

        return PrayerDay(
            date = String.format(Locale.US, "%02d-%02d-%04d", date.dayOfMonth, date.monthValue, date.year),
            hijriDate = "",
            imsak = hoursToClock(imsakH),
            subuh = hoursToClock(subuhH),
            syuruk = hoursToClock(syurukH),
            dhuha = hoursToClock(dhuhaH),
            zohor = hoursToClock(zohorH),
            asar = hoursToClock(asarH),
            maghrib = hoursToClock(maghribH),
            isyak = hoursToClock(isyakH),
        )
    }

    private fun hoursToClock(rawHours: Double): String {
        val norm = ((rawHours % 24.0) + 24.0) % 24.0
        val totalMins = kotlin.math.round(norm * 60.0).toInt() % (24 * 60)
        val h = totalMins / 60
        val m = totalMins % 60
        return LocalTime.of(h, m).toString()
    }

    private fun julianDay(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun inferStateFallbackCoord(state: String): Pair<Double, Double> {
        val s = state.lowercase(Locale.US)
        return when {
            "sabah" in s -> 5.9804 to 116.0735
            "sarawak" in s -> 1.5533 to 110.3592
            "kelantan" in s -> 6.1254 to 102.2381
            "terengganu" in s -> 5.3296 to 103.1370
            "pahang" in s -> 3.8126 to 103.3256
            "johor" in s -> 1.4927 to 103.7414
            "kedah" in s || "perlis" in s -> 6.1248 to 100.3678
            "pinang" in s -> 5.4141 to 100.3288
            "perak" in s -> 4.5975 to 101.0901
            else -> 3.0738 to 101.5183
        }
    }
}
