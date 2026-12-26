package my.muslimmaps.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathTest {

    @Test
    fun distance_putrajayaToKlcc_isAbout25km() {
        val putrajaya = RoutePoint(2.9264, 101.6964)
        val klcc = RoutePoint(3.1579, 101.7116)
        val km = GeoMath.distanceMeters(putrajaya, klcc) / 1000.0
        assertTrue("Unexpected distance: $km km", km in 25.0..26.5)
    }

    @Test
    fun distance_samePoint_isZero() {
        val p = RoutePoint(3.139, 101.6869)
        assertEquals(0.0, GeoMath.distanceMeters(p, p), 0.001)
    }

    @Test
    fun bearing_cardinalDirections() {
        val origin = RoutePoint(3.0, 101.0)
        assertEquals(0.0, GeoMath.bearingDegrees(origin, RoutePoint(4.0, 101.0)), 0.05)
        assertEquals(90.0, GeoMath.bearingDegrees(origin, RoutePoint(3.0, 102.0)), 0.3)
        assertEquals(180.0, GeoMath.bearingDegrees(origin, RoutePoint(2.0, 101.0)), 0.05)
        assertEquals(270.0, GeoMath.bearingDegrees(origin, RoutePoint(3.0, 100.0)), 0.3)
    }

    @Test
    fun angleHelpers_wrapAroundNorth() {
        assertEquals(350.0, GeoMath.normalizeDegrees(-10.0), 1e-9)
        assertEquals(20.0, GeoMath.shortestSignedAngleDelta(350.0, 10.0), 1e-9)
        assertEquals(-20.0, GeoMath.shortestSignedAngleDelta(10.0, 350.0), 1e-9)
        assertEquals(0.0, GeoMath.lerpAngleDegrees(350.0, 10.0, 0.5), 1e-9)
    }

    @Test
    fun snapToPolyline_reportsCrossTrackAndRemaining() {
        // Straight east-west road along lat 3.0 from lon 101.000 to 101.010 (~1.1 km)
        val road = listOf(RoutePoint(3.0, 101.000), RoutePoint(3.0, 101.010))
        // Vehicle ~20 m north of the road, halfway along
        val here = RoutePoint(3.00018, 101.005)
        val snap = GeoMath.snapToPolyline(here, road)
        assertNotNull(snap)
        snap!!
        assertEquals(20.0, snap.crossTrackMeters, 1.5)
        assertEquals(556.0, snap.remainingMeters, 6.0)
        assertEquals(90.0, snap.segmentBearingDegrees.toDouble(), 0.5)
        assertEquals(0, snap.segmentIndex)
    }

    @Test
    fun snapToPolyline_emptyGeometry_returnsNull() {
        assertEquals(null, GeoMath.snapToPolyline(RoutePoint(3.0, 101.0), emptyList()))
    }
}
