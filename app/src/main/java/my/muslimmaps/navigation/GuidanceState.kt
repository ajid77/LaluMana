package my.muslimmaps.navigation

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.report.RoadHazardSubType
import my.muslimmaps.report.RoadHazardType
import java.util.Locale
import kotlin.math.abs

object GuidanceState {
    private val _state = MutableStateFlow(GuidanceSnapshot())
    val state: StateFlow<GuidanceSnapshot> = _state.asStateFlow()

    val snapshot: GuidanceSnapshot
        get() = _state.value

    fun refreshAutoDayNightTheme(context: Context) {
        val cur = _state.value
        val dark = when (cur.mapVisualTheme) {
            MapVisualTheme.AUTO_DAY_NIGHT -> PrayerScheduleHelper.shouldUseDarkMap(context, autoDayNightEnabled = true)
            MapVisualTheme.LIGHT_POSITRON -> false
            MapVisualTheme.DARK_NIGHT -> true
            MapVisualTheme.LIBERTY_3D -> false
        }
        if (cur.isDarkMapEffective != dark) {
            _state.value = cur.copy(isDarkMapEffective = dark)
        }
    }

    fun cycleMapVisualTheme(context: Context): MapVisualTheme {
        val order = MapVisualTheme.entries
        val next = order[(order.indexOf(_state.value.mapVisualTheme) + 1) % order.size]
        val dark = when (next) {
            MapVisualTheme.AUTO_DAY_NIGHT -> PrayerScheduleHelper.shouldUseDarkMap(context, autoDayNightEnabled = true)
            MapVisualTheme.LIGHT_POSITRON -> false
            MapVisualTheme.DARK_NIGHT -> true
            MapVisualTheme.LIBERTY_3D -> false
        }
        _state.value = _state.value.copy(mapVisualTheme = next, isDarkMapEffective = dark)
        return next
    }

    fun startNavigation(
        context: Context,
        destination: NavigationDestination,
        selectedRoute: RoutePlan,
        allCandidates: List<RoutePlan>,
    ) {
        val benchmarks = allCandidates.mapIndexed { idx, plan ->
            val code = "Route ${'A' + idx}"
            val badge = plan.routeBadge.takeIf { it.isNotBlank() && !it.startsWith("Route ") }?.let { " • $it" }.orEmpty()
            SuggestedRouteBenchmark(
                routeCode = code,
                label = "$code$badge",
                summaryRoad = plan.summaryRoad.ifBlank { plan.destinationName },
                durationSeconds = plan.effectiveDurationSeconds.coerceAtLeast(60.0),
                distanceMeters = plan.distanceMeters.coerceAtLeast(100.0),
                hasToll = plan.hasToll,
            )
        }
        HabitualRouteManager.startTrackingDriveSession(
            origin = selectedRoute.origin,
            destination = destination,
            suggestedBaselineRoutes = allCandidates,
        )
        refreshAutoDayNightTheme(context)
        _state.value = _state.value.copy(
            isNavigating = true,
            destination = destination,
            route = selectedRoute,
            initialSuggestedBenchmarks = benchmarks,
            manualDetourDetected = false,
            rerouteNotice = null,
            showArrivalConfirmation = false,
            completedTripSynopsis = null,
            totalDistanceMeters = 0.0,
            movingDurationSeconds = 0L,
            elapsedDurationSeconds = 0L,
            currentSpeedKmh = 0.0,
            maxSpeedKmh = 0.0,
            zeroSpeedStopsOverOneMinCount = 0,
            speedLimitExceedCount = 0,
            worstOverspeedSummary = null,
            loggedIncidents = emptyList(),
        )
    }

    fun updateTelemetry(
        deltaDistanceMeters: Double,
        deltaMovingSeconds: Long,
        deltaElapsedSeconds: Long,
        speedKmh: Double,
        jamStopIncrement: Int = 0,
        overspeedIncrement: Int = 0,
        overspeedNote: String? = null,
        currentPoint: RoutePoint? = null,
    ) {
        val cur = _state.value
        if (!cur.isNavigating) return
        val newDist = (cur.totalDistanceMeters + deltaDistanceMeters.coerceAtLeast(0.0)).coerceAtLeast(0.0)
        val newMov = (cur.movingDurationSeconds + deltaMovingSeconds.coerceAtLeast(0L)).coerceAtLeast(0L)
        val newEl = (cur.elapsedDurationSeconds + deltaElapsedSeconds.coerceAtLeast(0L)).coerceAtLeast(newMov)
        val newMaxSpd = maxOf(cur.maxSpeedKmh, speedKmh.coerceIn(0.0, 240.0))

        var manualDetour = cur.manualDetourDetected
        if (currentPoint != null) {
            HabitualRouteManager.onDriveBreadcrumbFix(currentPoint)
            val poly = cur.route?.geometry.orEmpty()
            if (poly.size >= 2 && GeoMath.distanceToPolylineMeters(currentPoint, poly) > 185.0) {
                manualDetour = true
            }
        }

        val worstNote = overspeedNote ?: cur.worstOverspeedSummary

        _state.value = cur.copy(
            totalDistanceMeters = newDist,
            movingDurationSeconds = newMov,
            elapsedDurationSeconds = newEl,
            currentSpeedKmh = speedKmh.coerceIn(0.0, 240.0),
            maxSpeedKmh = newMaxSpd,
            zeroSpeedStopsOverOneMinCount = cur.zeroSpeedStopsOverOneMinCount + jamStopIncrement,
            speedLimitExceedCount = cur.speedLimitExceedCount + overspeedIncrement,
            worstOverspeedSummary = worstNote,
            manualDetourDetected = manualDetour,
        )
    }

    fun recordReportedHazard(type: RoadHazardType, subType: RoadHazardSubType?) {
        val cur = _state.value
        val label = subType?.labelMs?.let { "${type.titleMs} ($it)" } ?: type.titleMs
        val updatedList = cur.loggedIncidents + (type to subType)
        val banner = if (type.requiresMandatoryReroute) {
            "Amaran Kritikal: $label — Lencongan aktif"
        } else {
            "Dilaporkan: $label (${type.ttlMinutes} min)"
        }
        _state.value = cur.copy(
            loggedIncidents = updatedList,
            activeHazardBanner = banner,
        )
    }

    fun selectRerouteAlternative(alt: RoutePlan) {
        _state.value = _state.value.copy(
            route = alt,
            rerouteNotice = null,
        )
    }

    fun dismissRerouteNotice() {
        _state.value = _state.value.copy(rerouteNotice = null)
    }

    fun snoozeArrivalConfirmation() {
        _state.value = _state.value.copy(showArrivalConfirmation = false)
    }

    fun confirmArrivalAndBuildSynopsis(context: Context): TripSynopsisReport? {
        val cur = _state.value
        val dest = cur.destination ?: return null
        val learnedPattern = runCatching {
            HabitualRouteManager.finalizeAndLearnDriveSession(
                context = context,
                activeRoute = cur.route,
                actualDistanceMeters = cur.totalDistanceMeters,
                actualElapsedSeconds = cur.elapsedDurationSeconds.coerceAtLeast(1L),
                manualDetourDetected = cur.manualDetourDetected,
            )
        }.getOrDefault(false)

        val actualDist = if (cur.totalDistanceMeters > 50.0) cur.totalDistanceMeters else (cur.route?.distanceMeters ?: 1000.0)
        val actualElapsed = cur.elapsedDurationSeconds.coerceAtLeast(1L)
        val actualMoving = cur.movingDurationSeconds.coerceAtLeast(1L).coerceAtMost(actualElapsed)
        val avgSpeed = if (actualMoving > 0L) {
            ((actualDist / 1000.0) / (actualMoving / 3600.0)).coerceIn(0.0, 220.0)
        } else 0.0

        val incidentMap = cur.loggedIncidents.groupingBy { (t, sub) ->
            sub?.labelMs?.let { "${t.titleMs} - $it" } ?: t.titleMs
        }.eachCount()

        val modeLabel = when {
            learnedPattern || cur.manualDetourDetected -> "Laluan Manual Anda (Corak Dipelajari)"
            cur.route != null -> "Mengikut ${cur.route.routeBadge}"
            else -> "Laluan Pemanduan Sebenar"
        }

        val comparisons = buildComparisons(
            actualDurationSec = actualElapsed.toDouble(),
            actualDistanceM = actualDist,
            benchmarks = cur.initialSuggestedBenchmarks,
            fallbackRoute = cur.route,
        )

        val synopsis = TripSynopsisReport(
            destinationName = dest.name,
            originName = cur.route?.origin?.let {
                String.format(Locale.US, "%.4f, %.4f", it.latitude, it.longitude)
            } ?: "Lokasi Mula",
            totalDistanceMeters = actualDist,
            movingDurationSeconds = actualMoving,
            totalElapsedSeconds = actualElapsed,
            averageSpeedKmh = avgSpeed,
            maxSpeedKmh = maxOf(cur.maxSpeedKmh, avgSpeed),
            zeroSpeedStopsOverOneMinCount = cur.zeroSpeedStopsOverOneMinCount,
            speedLimitExceedCount = cur.speedLimitExceedCount,
            worstOverspeedSummary = cur.worstOverspeedSummary,
            incidentCountsByTitle = incidentMap,
            chosenRouteModeLabel = modeLabel,
            learnedPatternSaved = learnedPattern || cur.manualDetourDetected,
            benchmarksCompared = comparisons,
        )

        _state.value = cur.copy(
            isNavigating = false,
            showArrivalConfirmation = false,
            completedTripSynopsis = synopsis,
            rerouteNotice = null,
        )
        return synopsis
    }

    fun dismissTripSynopsis() {
        _state.value = _state.value.copy(completedTripSynopsis = null)
    }

    fun stopNavigationImmediate() {
        _state.value = _state.value.copy(
            isNavigating = false,
            showArrivalConfirmation = false,
            rerouteNotice = null,
        )
    }

    private fun buildComparisons(
        actualDurationSec: Double,
        actualDistanceM: Double,
        benchmarks: List<SuggestedRouteBenchmark>,
        fallbackRoute: RoutePlan?,
    ): List<RouteComparisonEntry> {
        val list = if (benchmarks.isNotEmpty()) {
            benchmarks
        } else if (fallbackRoute != null) {
            listOf(
                SuggestedRouteBenchmark(
                    routeCode = "Route A",
                    label = "Route A",
                    summaryRoad = fallbackRoute.summaryRoad.ifBlank { fallbackRoute.destinationName },
                    durationSeconds = fallbackRoute.effectiveDurationSeconds.coerceAtLeast(60.0),
                    distanceMeters = fallbackRoute.distanceMeters.coerceAtLeast(100.0),
                    hasToll = fallbackRoute.hasToll,
                )
            )
        } else {
            emptyList()
        }

        return list.map { b ->
            val timeDelta = b.durationSeconds - actualDurationSec
            val distDelta = b.distanceMeters - actualDistanceM
            val timeMinDiff = kotlin.math.round(abs(timeDelta) / 60.0).toInt()
            val distKmDiff = abs(distDelta) / 1000.0

            val timePart = when {
                timeMinDiff == 0 -> "Masa sama"
                timeDelta > 0 -> "Anda jimat ${timeMinDiff}m"
                else -> "Cadangan laju ${timeMinDiff}m"
            }
            val distPart = when {
                distKmDiff < 0.05 -> "0.0 km"
                distDelta > 0 -> String.format(Locale.US, "-%.1f km", distKmDiff)
                else -> String.format(Locale.US, "+%.1f km", distKmDiff)
            }

            RouteComparisonEntry(
                label = b.label,
                summaryRoad = b.summaryRoad,
                durationSeconds = b.durationSeconds,
                distanceMeters = b.distanceMeters,
                timeDeltaSecondsVsActual = timeDelta,
                distanceDeltaMetersVsActual = distDelta,
                badgeText = "$timePart | $distPart",
            )
        }
    }
}
