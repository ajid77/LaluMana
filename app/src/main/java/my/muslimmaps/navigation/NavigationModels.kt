package my.muslimmaps.navigation

import my.muslimmaps.report.RoadHazardSubType
import my.muslimmaps.report.RoadHazardType

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
)

data class NavigationDestination(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val subtitle: String = "",
)

enum class MalaysiaRouteProfile(val labelMs: String) {
    FASTEST_PRACTICAL("Terpantas & Praktikal"),
    FUEL_EFFICIENT("Jimat Minyak"),
    FEWER_TURNS("Kurang Simpang"),
    SHORTEST_NO_TOLL("Terdekat / Elak Tol"),
}

enum class MapVisualTheme(val labelMs: String) {
    AUTO_DAY_NIGHT("Auto Siang/Malam"),
    LIGHT_POSITRON("Peta Cerah"),
    DARK_NIGHT("Peta Malam"),
    LIBERTY_3D("3D Klasik"),
}

data class SuggestedRouteBenchmark(
    val routeCode: String,
    val label: String,
    val summaryRoad: String,
    val durationSeconds: Double,
    val distanceMeters: Double,
    val hasToll: Boolean,
)

data class RouteComparisonEntry(
    val label: String,
    val summaryRoad: String,
    val durationSeconds: Double,
    val distanceMeters: Double,
    val timeDeltaSecondsVsActual: Double,
    val distanceDeltaMetersVsActual: Double,
    val badgeText: String,
)

data class RoutePlan(
    val id: String,
    val destinationName: String,
    val origin: RoutePoint,
    val destination: RoutePoint,
    val geometry: List<RoutePoint>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val effectiveDurationSeconds: Double = durationSeconds,
    val summaryRoad: String = "",
    val routeBadge: String = "Route A",
    val hasToll: Boolean = false,
    val isHabitualRoutineRoute: Boolean = false,
    val trafficDelaySeconds: Double = 0.0,
)

data class MandatoryRerouteNotice(
    val reasonTitle: String,
    val reasonDetail: String,
    val alternativeRoutes: List<RoutePlan>,
    val appliedRouteIndex: Int = 0,
    val isAdvisoryOnlyForHabitual: Boolean = false,
)

data class TripSynopsisReport(
    val destinationName: String,
    val originName: String = "Lokasi Mula",
    val totalDistanceMeters: Double,
    val movingDurationSeconds: Long,
    val totalElapsedSeconds: Long,
    val averageSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val zeroSpeedStopsOverOneMinCount: Int,
    val speedLimitExceedCount: Int,
    val worstOverspeedSummary: String?,
    val incidentCountsByTitle: Map<String, Int>,
    val chosenRouteModeLabel: String = "Laluan Manual Anda",
    val learnedPatternSaved: Boolean = false,
    val benchmarksCompared: List<RouteComparisonEntry> = emptyList(),
)

data class GuidanceSnapshot(
    val isNavigating: Boolean = false,
    val isDarkMapEffective: Boolean = false,
    val mapVisualTheme: MapVisualTheme = MapVisualTheme.AUTO_DAY_NIGHT,
    val routeProfile: MalaysiaRouteProfile = MalaysiaRouteProfile.FASTEST_PRACTICAL,
    val liveTrafficOverlayOn: Boolean = true,
    val musafirModeId: String = "JAMAK_TAKDIM",
    val destination: NavigationDestination? = null,
    val route: RoutePlan? = null,
    val initialSuggestedBenchmarks: List<SuggestedRouteBenchmark> = emptyList(),
    val manualDetourDetected: Boolean = false,
    val activeHazardBanner: String? = null,
    val rerouteNotice: MandatoryRerouteNotice? = null,
    val showArrivalConfirmation: Boolean = false,
    val completedTripSynopsis: TripSynopsisReport? = null,
    val totalDistanceMeters: Double = 0.0,
    val movingDurationSeconds: Long = 0L,
    val elapsedDurationSeconds: Long = 0L,
    val currentSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val zeroSpeedStopsOverOneMinCount: Int = 0,
    val speedLimitExceedCount: Int = 0,
    val worstOverspeedSummary: String? = null,
    val loggedIncidents: List<Pair<RoadHazardType, RoadHazardSubType?>> = emptyList(),
)

object GeoMath {
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun distanceMeters(a: RoutePoint, b: RoutePoint): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val sinLat = kotlin.math.sin(dLat / 2.0)
        val sinLon = kotlin.math.sin(dLon / 2.0)
        val h = sinLat * sinLat + kotlin.math.cos(lat1) * kotlin.math.cos(lat2) * sinLon * sinLon
        return 2.0 * EARTH_RADIUS_M * kotlin.math.asin(h.coerceIn(0.0, 1.0).let { kotlin.math.sqrt(it) })
    }

    fun distanceToPolylineMeters(point: RoutePoint, polyline: List<RoutePoint>): Double {
        if (polyline.isEmpty()) return Double.MAX_VALUE
        if (polyline.size == 1) return distanceMeters(point, polyline.first())
        var minDist = Double.MAX_VALUE
        for (i in 0 until polyline.size - 1) {
            val d = distancePointToSegmentMeters(point, polyline[i], polyline[i + 1])
            if (d < minDist) minDist = d
        }
        return minDist
    }

    private fun distancePointToSegmentMeters(p: RoutePoint, a: RoutePoint, b: RoutePoint): Double {
        val latScale = 111_320.0
        val lonScale = 111_320.0 * kotlin.math.cos(Math.toRadians((a.latitude + b.latitude) / 2.0))
        val px = (p.longitude - a.longitude) * lonScale
        val py = (p.latitude - a.latitude) * latScale
        val bx = (b.longitude - a.longitude) * lonScale
        val by = (b.latitude - a.latitude) * latScale
        val lenSq = bx * bx + by * by
        if (lenSq <= 1e-6) return kotlin.math.hypot(px, py)
        val t = ((px * bx + py * by) / lenSq).coerceIn(0.0, 1.0)
        val projX = t * bx
        val projY = t * by
        return kotlin.math.hypot(px - projX, py - projY)
    }
}
