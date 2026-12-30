package my.muslimmaps.car

import android.content.Context
import android.location.Location
import android.media.AudioAttributes
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.navigation.ArrivalConfirmationPrompt
import my.muslimmaps.navigation.CarOsrmRouter
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.LaluManaAppHolder
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.HabitualRouteManager
import my.muslimmaps.navigation.UnplottedRoadLearner
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.safety.SafetyVerificationPrompt
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.RoadSpeedLimitRepository
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.navigation.TripSynopsisReport
import my.muslimmaps.traffic.GoogleLiveTrafficRepository

internal object CarInProcessNavigator {
    private val navScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeRerouteJob: Job? = null
    private var offRouteCount: Int = 0
    private var offRouteFirstMs: Long = 0L
    private var lastRerouteElapsedMs: Long = 0L

    private var cachedRoute: RoutePlan? = null
    private var stepGeomIdx: IntArray = IntArray(0)
    private var lastSegIdx: Int = 0
    private var lastBearing: Float? = null
    private var lastSpeedMps: Float = 0f

    private var startElapsedMs: Long = 0L
    private var lastFixElapsedMs: Long = 0L
    private var lastPt: RoutePoint? = null
    private var totalDistM: Double = 0.0
    private var movingMs: Long = 0L
    private var maxKmh: Double = 0.0
    private var stopStartMs: Long? = null
    private var stopQualified: Boolean = false
    private var jamStopsCount: Int = 0
    private var overspeedCount: Int = 0
    private var overspeedFlagged: Boolean = false
    private var worstSummary: String? = null
    private var worstDelta: Double = 0.0
    private var pitstopVisited: Boolean = false
    private val promptedSafetyIds = HashSet<String>()

    fun resetForNewDrive() {
        val nowEl = SystemClock.elapsedRealtime()
        activeRerouteJob?.cancel()
        offRouteCount = 0
        offRouteFirstMs = 0L
        cachedRoute = null
        lastSegIdx = 0
        lastBearing = null
        lastSpeedMps = 0f
        startElapsedMs = nowEl
        lastFixElapsedMs = nowEl
        lastPt = null
        totalDistM = 0.0
        movingMs = 0L
        maxKmh = 0.0
        stopStartMs = null
        stopQualified = false
        jamStopsCount = 0
        overspeedCount = 0
        overspeedFlagged = false
        worstSummary = null
        worstDelta = 0.0
        pitstopVisited = false
        promptedSafetyIds.clear()
        NavigationTrackingService.resetLiveTelemetryMirror(nowEl)
    }

    fun playDoaFromCarContext(context: Context) {
        val navAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        GuidanceState.setDoaBannerActive(true)
        DoaKenderaanManager.playAuthenticMaleQariOrFallback(
            context = context.applicationContext,
            audioAttributes = navAttrs,
            fallbackTts = null,
            onComplete = { GuidanceState.setDoaBannerActive(false) },
        )
    }

    fun onCarPassiveFix(fix: Location) {
        val cur = GuidanceState.snapshot
        val route = cur.route ?: return
        if (!cur.active || route.steps.isEmpty()) return

        val nowEl = SystemClock.elapsedRealtime()
        if (nowEl - GuidanceState.lastServiceLocationFixElapsedMs < 2_400L) return

        if (route !== cachedRoute) {
            if (startElapsedMs == 0L) resetForNewDrive()
            cachedRoute = route
            lastSegIdx = 0
            offRouteCount = 0
            offRouteFirstMs = 0L
            stepGeomIdx = IntArray(route.steps.size) { idx ->
                val pt = route.steps[idx].point
                route.geometry.indices.minByOrNull { GeoMath.distanceMeters(pt, route.geometry[it]) } ?: 0
            }
        }

        val rawHere = RoutePoint(fix.latitude, fix.longitude)
        val dtMs = (nowEl - lastFixElapsedMs).coerceIn(0L, 12_000L)
        lastFixElapsedMs = nowEl

        route.prayerStopPoint?.let { stopPt ->
            if (!pitstopVisited && GeoMath.distanceMeters(rawHere, stopPt) < 85.0) {
                pitstopVisited = true
            }
        }

        lastPt?.let { prev ->
            val d = GeoMath.distanceMeters(prev, rawHere)
            if (d in 1.5..400.0) totalDistM += d
        }
        lastPt = rawHere
        HabitualRouteManager.onDriveBreadcrumbFix(rawHere)

        val speedMps = if (fix.hasSpeed()) fix.speed.coerceAtLeast(0f) else 0f
        val speedKmh = speedMps * 3.6f
        if (speedKmh.toDouble() in 0.0..250.0 && speedKmh > maxKmh) maxKmh = speedKmh.toDouble()
        if (speedKmh > 1.8f) movingMs += dtMs

        if (speedKmh <= 1.8f) {
            val s0 = stopStartMs
            if (s0 == null) {
                stopStartMs = nowEl
                stopQualified = false
            } else if (!stopQualified && nowEl - s0 >= 60_000L) {
                stopQualified = true
            }
        } else if (speedKmh >= 4.0f) {
            if (stopQualified) jamStopsCount++
            stopStartMs = null
            stopQualified = false
        }

        val headingHint = when {
            fix.hasBearing() && speedKmh >= 6.0f -> fix.bearing.toDouble()
            lastBearing != null -> lastBearing!!.toDouble()
            else -> null
        }
        val snap = GeoMath.lockToRoutePolyline(
            here = rawHere,
            headingDeg = headingHint,
            geometry = route.geometry,
            hintIndex = lastSegIdx,
            maxLockMeters = 95.0,
        ) ?: GeoMath.snapToPolyline(rawHere, route.geometry, lastSegIdx)
        val nearestGeom = snap?.segmentIndex ?: 0
        lastSegIdx = nearestGeom
        val crossTrack = snap?.crossTrackMeters ?: 0.0
        runCatching {
            UnplottedRoadLearner.recordDrivingSample(
                context = LaluManaAppHolder.appContext,
                here = rawHere,
                speedKmh = speedKmh,
                accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else 15f,
                crossTrackFromKnownRouteMeters = snap?.crossTrackMeters ?: 50.0,
            )
        }

        val accuracyOk = !fix.hasAccuracy() || fix.accuracy <= 45f
        val headingDiv = if (snap != null && fix.hasBearing() && speedKmh >= 8.0f) {
            kotlin.math.abs(GeoMath.shortestSignedAngleDelta(snap.segmentBearingDegrees.toDouble(), fix.bearing.toDouble()))
        } else 0.0
        val turnedAway = headingDiv >= 50.0 && (crossTrack >= 10.0 || speedKmh >= 14.0f)
        val offThreshold = if (route.isHabitualRoutineRoute) 75.0 else if (speedKmh > 65f) 36.0 else 26.0

        val inBelumLagiZone = NavigationTrackingService.liveBelumLagiActive && GeoMath.distanceMeters(rawHere, route.destination) <= 380.0
        if (accuracyOk && !inBelumLagiZone && (turnedAway || crossTrack > offThreshold)) {
            if (offRouteCount == 0) offRouteFirstMs = nowEl
            offRouteCount++
            val confirmed = (offRouteCount >= 2 && (nowEl - offRouteFirstMs) >= 1_400L) || crossTrack > 55.0
            if (confirmed && (nowEl - lastRerouteElapsedMs) >= 5_500L) {
                triggerImmediateCarReroute(rawHere, route)
            }
        } else if (!turnedAway && crossTrack <= offThreshold - 6.0) {
            offRouteCount = 0
            offRouteFirstMs = 0L
        }

        val displayPt = if (snap != null && crossTrack <= 95.0) snap.snappedPoint else rawHere

        var step = cur.stepIndex.coerceIn(0, route.steps.lastIndex)
        if (step == 0 && route.steps.size > 1 && route.steps[0].maneuver.equals("depart", ignoreCase = true)) step = 1
        while (step < route.steps.lastIndex && nearestGeom >= stepGeomIdx[step] + 2) step++

        val leftMeters = GeoMath.distanceMeters(displayPt, route.steps[step].point).toFloat()
        val remMeters = snap?.remainingMeters ?: GeoMath.remainingPolylineMeters(displayPt, route.geometry, nearestGeom)
        val ratioDur = if (route.distanceMeters > 1.0) (route.effectiveDurationSeconds * (remMeters / route.distanceMeters)).toLong() else 0L
        val remSec = if (speedMps > 4.5f && ratioDur > 0L) {
            val liveEta = (remMeters / speedMps.toDouble()).toLong()
            ((ratioDur * 0.65) + (liveEta * 0.35)).toLong().coerceAtLeast(15L)
        } else ratioDur.coerceAtLeast((remMeters / 11.5).toLong())

        val rawBrg = when {
            turnedAway && fix.hasBearing() -> fix.bearing
            snap != null && crossTrack <= 65.0 -> snap.segmentBearingDegrees
            fix.hasBearing() && speedMps > 2.0f -> fix.bearing
            snap != null -> snap.segmentBearingDegrees
            else -> cur.bearingDegrees
        }
        val prevBrg = lastBearing ?: rawBrg
        val brg = GeoMath.lerpAngleDegrees(prevBrg.toDouble(), rawBrg.toDouble(), 0.55).toFloat()
        val deltaHdg = GeoMath.shortestSignedAngleDelta(prevBrg.toDouble(), brg.toDouble()).toFloat()
        lastBearing = brg

        val braking = (lastSpeedMps - speedMps) >= 1.35f || (speedKmh in 2f..22f && leftMeters < 65f)
        lastSpeedMps = speedMps
        val roll = (deltaHdg * 0.45f).coerceIn(-12f, 12f)
        val frac = if (route.distanceMeters > 1.0) (1.0 - (remMeters / route.distanceMeters)).toFloat().coerceIn(0f, 1f) else 0f

        val roadName = route.steps.getOrNull(step)?.road.orEmpty()
        val speedInfo = RoadSpeedLimitRepository.resolveSpeedLimitNonBlocking(displayPt, roadName, brg)
        val decelAlert = RoadSpeedLimitRepository.evaluateSuddenDecelerationAheadNonBlocking(
            here = rawHere,
            instantSpeedKmh = speedKmh,
            carBearingDeg = brg,
            route = route,
            stepIndex = step,
        )
        val (aheadSafety, verifyCand) = runCatching {
            MalaysiaSafetyAlertRepository.scanRouteAhead(
                context = LaluManaAppHolder.appContext,
                here = rawHere,
                carBearingDeg = brg,
                routeGeometry = route.geometry,
                nearestGeomIdx = nearestGeom,
                alreadyPromptedIds = promptedSafetyIds,
            )
        }.getOrDefault(null to null)
        var verifyPrompt = cur.safetyVerificationPrompt
        if (verifyPrompt != null && nowEl >= verifyPrompt.expiresAtElapsedMs) verifyPrompt = null
        if (verifyCand != null && verifyPrompt == null) {
            promptedSafetyIds.add(verifyCand.id)
            verifyPrompt = SafetyVerificationPrompt(verifyCand, nowEl + 10_500L)
        }
        val limitKmh = speedInfo.limitKmh
        val overMargin = speedKmh - limitKmh.toFloat()
        val isOver = overMargin >= 5.0f
        if (isOver) {
            if (!overspeedFlagged) {
                overspeedFlagged = true
                overspeedCount++
            }
            if (overMargin.toDouble() > worstDelta) {
                worstDelta = overMargin.toDouble()
                val lbl = speedInfo.roadLabel.ifBlank { roadName.ifBlank { "Jalan Semasa" } }
                worstSummary = "${speedKmh.toInt()} km/j di $lbl (Had $limitKmh km/j)"
            }
        } else if (overMargin <= 1.5f) {
            overspeedFlagged = false
        }

        GuidanceState.publish(
            cur.copy(
                stepIndex = step,
                currentLocation = displayPt,
                distanceToNextMeters = leftMeters,
                bearingDegrees = brg,
                carRollDegrees = roll,
                isBraking = braking,
                currentSpeedKmh = speedKmh,
                currentSpeedLimitKmh = limitKmh,
                currentSpeedLimitVerified = speedInfo.isVerified,
                currentSpeedLimitEstimated = false,
                currentSpeedLimitRoadLabel = speedInfo.roadLabel,
                activeSlowZoneBadge = speedInfo.slowZoneBadge,
                suddenDecelerationAlert = decelAlert,
                approachingSafetyAlert = aheadSafety,
                safetyVerificationPrompt = verifyPrompt,
                isOverSpeedLimit = isOver,
                remainingDistanceMeters = remMeters,
                remainingDurationSeconds = remSec,
                traveledFraction = frac,
                liveTrafficGrade = route.trafficGrade,
            )
        )

        NavigationTrackingService.syncLiveTelemetryMirror(
            startMs = startElapsedMs,
            lastPt = lastPt,
            distMeters = totalDistM,
            movMs = movingMs,
            maxKmh = maxKmh,
            jamStops = jamStopsCount + (if (stopQualified) 1 else 0),
            overCount = overspeedCount,
            worstOver = worstSummary,
        )

        val arrRadius = if (NavigationTrackingService.liveBelumLagiActive) 55.0 else 42.0
        if (GeoMath.distanceMeters(rawHere, route.destination) < arrRadius &&
            cur.arrivalConfirmationPrompt == null &&
            nowEl >= NavigationTrackingService.liveSnoozedUntilElapsedMs
        ) {
            val elSec = ((nowEl - startElapsedMs) / 1000L).coerceAtLeast(1L)
            val movSec = (movingMs / 1000L).coerceAtLeast(1L)
            val dist = if (totalDistM >= 30.0) totalDistM else route.distanceMeters
            val avg = ((dist / 1000.0) / (movSec / 3600.0)).coerceIn(0.0, 220.0)
            GuidanceState.promptArrivalConfirmation(
                ArrivalConfirmationPrompt(
                    destinationName = route.destinationName,
                    preparedSynopsis = run {
                        val cmp = HabitualRouteManager.evaluateSynopsisRouteComparison(
                            route = route,
                            actualDurationSeconds = elSec,
                            actualDistanceMeters = dist,
                        )
                        TripSynopsisReport(
                            destinationName = route.destinationName,
                            totalDistanceMeters = dist,
                            movingDurationSeconds = movSec,
                            totalElapsedSeconds = elSec,
                            averageSpeedKmh = avg,
                            maxSpeedKmh = maxOf(maxKmh, avg),
                            zeroSpeedStopsOverOneMinCount = jamStopsCount,
                            speedLimitExceedCount = overspeedCount,
                            worstOverspeedSummary = worstSummary,
                            incidentCountsByTitle = emptyMap(),
                            usedManualCustomPattern = cmp.first,
                            patternLearned = cmp.first || route.isHabitualRoutineRoute,
                            chosenRouteLabel = cmp.second,
                            routeComparisons = cmp.third,
                        )
                    },
                )
            )
        }
    }

    private fun triggerImmediateCarReroute(here: RoutePoint, oldRoute: RoutePlan) {
        activeRerouteJob?.cancel()
        lastRerouteElapsedMs = SystemClock.elapsedRealtime()
        offRouteCount = 0
        offRouteFirstMs = 0L
        val keepStop = if (oldRoute.isPrayerStopRoute && !pitstopVisited) oldRoute.prayerStopPoint else null
        GuidanceState.setSilentRerouteBanner("Mengira laluan baharu ikut arah terkini...")

        activeRerouteJob = navScope.launch {
            runCatching {
                val fetched = CarOsrmRouter.fetchRoute(
                    origin = here,
                    destination = NavigationDestination(
                        name = oldRoute.destinationName,
                        latitude = oldRoute.destination.latitude,
                        longitude = oldRoute.destination.longitude,
                    ),
                    preservePitstopPoint = keepStop,
                    preservePitstopName = oldRoute.prayerStopMosqueName,
                    preserveBadge = oldRoute.routeBadge,
                    preserveNote = oldRoute.prayerStopDetail,
                )
                if (GuidanceState.snapshot.liveTrafficOverlayOn && fetched.durationInTrafficSeconds == null) {
                    withContext(Dispatchers.IO) {
                        GoogleLiveTrafficRepository.enrichRoutesWithLiveTraffic(
                            origin = here,
                            destination = fetched.destination,
                            plans = listOf(fetched),
                        ).firstOrNull() ?: fetched
                    }
                } else fetched
            }.onSuccess { newPlan ->
                if (GuidanceState.snapshot.active) {
                    GuidanceState.start(
                        plan = newPlan,
                        origin = here,
                        showDoaBanner = GuidanceState.snapshot.doaBannerActive,
                        keepRerouteNotice = null,
                        isMidDriveReroute = true,
                    )
                    GuidanceState.setSilentRerouteBanner("Laluan dikira semula")
                    delay(3_500L)
                    if (GuidanceState.snapshot.silentRerouteBanner == "Laluan dikira semula") {
                        GuidanceState.setSilentRerouteBanner(null)
                    }
                }
            }.onFailure {
                GuidanceState.setSilentRerouteBanner(null)
            }
        }
    }
}
