package my.muslimmaps.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LockToRoutePolylineTest {

    @Test
    fun lockToRoutePolyline_staysOnForwardRoadAtCrossingFlyover() {
        // Segmen 0: Lebuhraya arah Utara (0 darjah) melintasi (3.005, 101.005)
        // Segmen 1..2: Gelung cloverleaf yang kemudian melintas Timur (90 darjah) di atas titik lintasan yang sama
        val route = listOf(
            RoutePoint(3.000, 101.005),
            RoutePoint(3.010, 101.005),
            RoutePoint(3.005, 101.000),
            RoutePoint(3.005, 101.010),
        )
        // GPS sedikit tersasar ~11m ke Timur dan hanya ~2m dari jejambat melintang Timur-Barat,
        // tetapi kereta sedang memandu ke arah Utara (heading = 2 darjah).
        val gpsNearCrossing = RoutePoint(3.00502, 101.00510)
        val locked = GeoMath.lockToRoutePolyline(
            here = gpsNearCrossing,
            headingDeg = 2.0,
            geometry = route,
            hintIndex = 0,
            maxLockMeters = 95.0,
        )
        assertNotNull(locked)
        locked!!
        assertEquals(0, locked.segmentIndex)
        assertEquals(101.005, locked.snappedPoint.longitude, 1e-5)
        assertEquals(0.0, locked.segmentBearingDegrees.toDouble(), 1.0)
    }

    @Test
    fun lockToRoutePolyline_locksUrbanMultipathDriftUpTo95m_andReleasesBeyondMax() {
        // Jalan lurus Timur-Barat di lat 3.000
        val road = listOf(
            RoutePoint(3.000, 101.000),
            RoutePoint(3.000, 101.015),
        )
        // Herotan GPS ~62m ke Utara (contoh: bawah flyover / bangunan tinggi)
        val drifted62m = RoutePoint(3.00056, 101.006)
        val locked = GeoMath.lockToRoutePolyline(
            here = drifted62m,
            headingDeg = 88.0,
            geometry = road,
            hintIndex = 0,
            maxLockMeters = 95.0,
        )
        assertNotNull(locked)
        locked!!
        assertEquals(3.000, locked.snappedPoint.latitude, 1e-5)
        assertEquals(90.0, locked.segmentBearingDegrees.toDouble(), 1.0)

        // Jika sudah keluar jauh ~135m melebihi maxLockMeters (95m), pulangkan null
        val farOff135m = RoutePoint(3.00122, 101.006)
        val unlocked = GeoMath.lockToRoutePolyline(
            here = farOff135m,
            headingDeg = 88.0,
            geometry = road,
            hintIndex = 0,
            maxLockMeters = 95.0,
        )
        assertNull(unlocked)
    }

    @Test
    fun lockToRoutePolyline_prefersMatchingCarriagewayDirectionOnUturnLoop() {
        // Segmen 0: Menghala Utara di lon 101.0000
        // Segmen 1: Pusingan-U pendek ke lon 101.00014 (~15m sebelah)
        // Segmen 2: Menghala Selatan (180 darjah) di lon 101.00014
        val uturnRoute = listOf(
            RoutePoint(3.000, 101.00000),
            RoutePoint(3.008, 101.00000),
            RoutePoint(3.008, 101.00014),
            RoutePoint(3.000, 101.00014),
        )
        // GPS kereta tersasar lebih dekat ke lorong bertentangan (lon 101.00011), tetapi arah kereta Utara (0 darjah)
        val gpsDriftedTowardOppositeLane = RoutePoint(3.004, 101.00011)
        val locked = GeoMath.lockToRoutePolyline(
            here = gpsDriftedTowardOppositeLane,
            headingDeg = 0.0,
            geometry = uturnRoute,
            hintIndex = 0,
            maxLockMeters = 95.0,
        )
        assertNotNull(locked)
        locked!!
        assertEquals(0, locked.segmentIndex)
        assertEquals(101.00000, locked.snappedPoint.longitude, 1e-5)
    }
}
