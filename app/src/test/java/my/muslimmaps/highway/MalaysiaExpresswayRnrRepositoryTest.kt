package my.muslimmaps.highway

import my.muslimmaps.navigation.RoutePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MalaysiaExpresswayRnrRepositoryTest {

    @Test
    fun findUpcomingRnrSelectsSameDirectionStopAheadAndIgnoresOppositeSide() {
        // Koridor lebuhraya menghala ke Selatan (~180 darjah)
        val route = listOf(
            RoutePoint(2.9500, 101.6500),
            RoutePoint(2.9000, 101.6500),
            RoutePoint(2.8500, 101.6500),
            RoutePoint(2.8000, 101.6500),
        )
        val driver = RoutePoint(2.9400, 101.6500)

        val oppositeNorthbound = HighwayRnrStop(
            id = "rnr_test_nb",
            name = "R&R Dengkil (Arah Utara)",
            highwayCode = "E6 ELITE",
            latitude = 2.8800,
            longitude = 101.6495,
            bearingDeg = 0,
            bidirectional = false,
            hasSurau = true,
            hasPetrol = true,
            hasFood = true,
            is24h = true,
        )
        val matchingSouthbound = HighwayRnrStop(
            id = "rnr_test_sb",
            name = "R&R Dengkil (Arah Selatan)",
            highwayCode = "E6 ELITE",
            latitude = 2.8750,
            longitude = 101.6505,
            bearingDeg = 180,
            bidirectional = false,
            hasSurau = true,
            hasPetrol = true,
            hasFood = false,
            is24h = true,
        )

        val banner = MalaysiaExpresswayRnrRepository.findUpcomingRnrFromList(
            stops = listOf(oppositeNorthbound, matchingSouthbound),
            driverPt = driver,
            routeGeometry = route,
            nearestGeomIdx = 0,
        )

        assertNotNull(banner)
        assertEquals("rnr_test_sb", banner!!.stop.id)
        assertEquals("Surau · Minyak", banner.facilityBadge)
        // ~7.2 km di hadapan
        assertEquals("7.2 km", banner.formattedDistanceLabel())
    }

    @Test
    fun findUpcomingRnrIgnoresStopAlreadyPassedBehindDriver() {
        val route = listOf(
            RoutePoint(2.9500, 101.6500),
            RoutePoint(2.9000, 101.6500),
            RoutePoint(2.8500, 101.6500),
        )
        // Pemandu sudah berada di 2.8600 (melepasi R&R pada 2.9200)
        val driver = RoutePoint(2.8600, 101.6500)
        val passedStop = HighwayRnrStop(
            id = "rnr_passed_sb",
            name = "R&R Lepas (Arah Selatan)",
            highwayCode = "E6 ELITE",
            latitude = 2.9200,
            longitude = 101.6502,
            bearingDeg = 180,
            bidirectional = false,
            hasSurau = true,
            hasPetrol = false,
            hasFood = true,
            is24h = true,
        )

        val banner = MalaysiaExpresswayRnrRepository.findUpcomingRnrFromList(
            stops = listOf(passedStop),
            driverPt = driver,
            routeGeometry = route,
            nearestGeomIdx = 1,
        )
        assertNull(banner)
    }
}
