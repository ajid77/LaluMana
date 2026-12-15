package my.muslimmaps.car

import android.content.Context
import android.location.Location
import android.media.AudioAttributes
import android.os.SystemClock
import my.muslimmaps.navigation.ArrivalConfirmationPrompt
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.RoadSpeedLimitRepository
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.navigation.TripSynopsisReport

internal object CarInProcessNavigator {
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

    fun resetForNewDrive() {
        val nowEl = SystemClock.elapsedRealtime()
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
    }

    fun playDoaFromCarContext(context: Context) {
        val navAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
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
            stepGeomIdx = IntArray(route.steps.size) { idx ->
                val pt = route.steps[idx].point
                route.geometry.indices.minByOrNull { GeoMath.distanceMeters(pt, route.geometry[it]) } ?: 0
            }
        }

        val rawHere = RoutePoint(fix.latitude, fix.longitude)
        val dtMs = (nowEl - lastFixElapsedMs).coerceIn(0L, 12_000L)
        lastFixElapsedMs = nowEl

        lastPt?.let { prev ->
            val d = GeoMath.distanceMeters(prev, rawHere)
            if (d in 1.5..400.0) totalDistM += d
        }
        lastPt = rawHere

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

        val snap = GeoMath.snapToPolyline(rawHere, route.geometry, lastSegIdx)
        val nearestGeom = snap?.segmentIndex ?: 0
        lastSegIdx = nearestGeom
        val crossTrack = snap?.crossTrackMeters ?: 0.0
        val displayPt = if (snap != null && crossTrack <= 32.0) snap.snappedPoint else rawHere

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
            snap != null && crossTrack <= 24.0 -> snap.segmentBearingDegrees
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
        val speedInfo = RoadSpeedLimitRepository.resolveSpeedLimitNonBlocking(displayPt, roadName)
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
                isOverSpeedLimit = isOver,
                remainingDistanceMeters = remMeters,
                remainingDurationSeconds = remSec,
                traveledFraction = frac,
                liveTrafficGrade = route.trafficGrade,
            )
        )

        if (GeoMath.distanceMeters(rawHere, route.destination) < 42.0 && cur.arrivalConfirmationPrompt == null) {
            val elSec = ((nowEl - startElapsedMs) / 1000L).coerceAtLeast(1L)
            val movSec = (movingMs / 1000L).coerceAtLeast(1L)
            val dist = if (totalDistM >= 30.0) totalDistM else route.distanceMeters
            val avg = ((dist / 1000.0) / (movSec / 3600.0)).coerceIn(0.0, 220.0)
            GuidanceState.promptArrivalConfirmation(
                ArrivalConfirmationPrompt(
                    destinationName = route.destinationName,
                    preparedSynopsis = TripSynopsisReport(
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
                    ),
                )
            )
        }
    }
}
