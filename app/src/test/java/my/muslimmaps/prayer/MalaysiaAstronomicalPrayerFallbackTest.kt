package my.muslimmaps.prayer

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class MalaysiaAstronomicalPrayerFallbackTest {

    private fun t(s: String): LocalTime = LocalTime.parse(s)

    @Test
    fun kualaLumpur_times_areOrderedAndPlausible() {
        val day = MalaysiaAstronomicalPrayerFallback.computeForCoordinate(
            latitude = 3.1390,
            longitude = 101.6869,
            date = LocalDate.of(2026, 12, 27),
        )
        val imsak = t(day.imsak)
        val subuh = t(day.subuh)
        val syuruk = t(day.syuruk)
        val zohor = t(day.zohor)
        val asar = t(day.asar)
        val maghrib = t(day.maghrib)
        val isyak = t(day.isyak)

        assertTrue(imsak.isBefore(subuh))
        assertTrue(subuh.isBefore(syuruk))
        assertTrue(syuruk.isBefore(zohor))
        assertTrue(zohor.isBefore(asar))
        assertTrue(asar.isBefore(maghrib))
        assertTrue(maghrib.isBefore(isyak))

        assertTrue("Subuh ${day.subuh}", subuh.isAfter(t("05:30")) && subuh.isBefore(t("06:10")))
        assertTrue("Zohor ${day.zohor}", zohor.isAfter(t("13:05")) && zohor.isBefore(t("13:20")))
        assertTrue("Maghrib ${day.maghrib}", maghrib.isAfter(t("18:55")) && maghrib.isBefore(t("19:30")))
    }

    @Test
    fun eastMalaysia_zohorIsEarlierThanPeninsula() {
        val date = LocalDate.of(2026, 6, 15)
        val kl = MalaysiaAstronomicalPrayerFallback.computeForCoordinate(3.139, 101.6869, date)
        val kk = MalaysiaAstronomicalPrayerFallback.computeForCoordinate(5.9804, 116.0735, date)
        assertTrue(t(kk.zohor).isBefore(t(kl.zohor)))
    }
}
