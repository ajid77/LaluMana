package my.muslimmaps.navigation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class NavigationDestination(val name: String, val latitude: Double, val longitude: Double)

data class PolylineSnapResult(
    val snappedPoint: RoutePoint,
    val crossTrackMeters: Double,
    val segmentIndex: Int,
    val segmentBearingDegrees: Float,
    val remainingMeters: Double,
)

/**
 * Enjin interpolasi 60fps ala Waze untuk pergerakan kereta & kamera yang lancar tanpa tersentak-sentak.
 */
internal class SmoothCarMotionEngine {
    var hasPosition: Boolean = false
        private set
    var displayLat: Double = 0.0
        private set
    var displayLon: Double = 0.0
        private set
    var displayBearing: Double = 0.0
        private set
    var displayTilt: Double = 0.0
        private set
    var displayZoom: Double = 15.0
        private set
    var displayRoll: Float = 0f
        private set

    private var targetLat: Double = 0.0
    private var targetLon: Double = 0.0
    private var targetBearing: Double = 0.0
    private var targetTilt: Double = 0.0
    private var targetZoom: Double = 15.0
    private var targetRoll: Float = 0f
    private var targetSpeedMps: Float = 0f
    private var lastTargetNanos: Long = 0L

    fun updateTarget(
        lat: Double,
        lon: Double,
        bearingDeg: Double,
        tiltDeg: Double,
        zoom: Double,
        rollDeg: Float,
        speedMps: Float,
        nowNanos: Long = System.nanoTime(),
        snapImmediately: Boolean = false,
    ) {
        val jumpDist = if (hasPosition) {
            GeoMath.distanceMeters(RoutePoint(displayLat, displayLon), RoutePoint(lat, lon))
        } else Double.MAX_VALUE

        targetLat = lat
        targetLon = lon
        targetBearing = GeoMath.normalizeDegrees(bearingDeg)
        targetTilt = tiltDeg
        targetZoom = zoom
        targetRoll = rollDeg
        targetSpeedMps = speedMps.coerceIn(0f, 55f)
        lastTargetNanos = nowNanos

        if (!hasPosition || snapImmediately || jumpDist > 250.0) {
            hasPosition = true
            displayLat = lat
            displayLon = lon
            displayBearing = targetBearing
            displayTilt = tiltDeg
            displayZoom = zoom
            displayRoll = rollDeg
        }
    }

    fun updateCameraFramingOnly(tiltDeg: Double, zoom: Double, rollDeg: Float) {
        targetTilt = tiltDeg
        targetZoom = zoom
        targetRoll = rollDeg
    }

    fun step(nowNanos: Long, allowDeadReckoning: Boolean): Boolean {
        if (!hasPosition) return false
        val dtSec = ((nowNanos - lastStepNanos) / 1_000_000_000.0).coerceIn(0.001, 0.06)
        lastStepNanos = nowNanos

        val ageSec = ((nowNanos - lastTargetNanos) / 1_000_000_000.0).coerceAtLeast(0.0)
        var aimLat = targetLat
        var aimLon = targetLon

        // Dead-reckoning lembut (maksimum 1.15s / 24m) semasa memandu supaya kereta tidak berhenti di antara kemas kini GPS 1Hz
        if (allowDeadReckoning && targetSpeedMps > 2.2f && ageSec in 0.01..1.15) {
            val leadMeters = (targetSpeedMps * ageSec * 0.72).coerceAtMost(24.0)
            val radBearing = Math.toRadians(targetBearing)
            val cosLat = cos(Math.toRadians(targetLat)).coerceAtLeast(0.2)
            aimLat += (leadMeters * cos(radBearing)) / 111_320.0
            aimLon += (leadMeters * sin(radBearing)) / (111_320.0 * cosLat)
        }

        val posAlpha = 1.0 - exp(-dtSec * 6.5)
        val rotAlpha = 1.0 - exp(-dtSec * 7.2)
        val camAlpha = 1.0 - exp(-dtSec * 5.0)

        displayLat += (aimLat - displayLat) * posAlpha
        displayLon += (aimLon - displayLon) * posAlpha
        displayBearing = GeoMath.lerpAngleDegrees(displayBearing, targetBearing, rotAlpha)
        displayTilt += (targetTilt - displayTilt) * camAlpha
        displayZoom += (targetZoom - displayZoom) * camAlpha
        displayRoll += ((targetRoll - displayRoll) * rotAlpha.toFloat())
        return true
    }

    fun reset() {
        hasPosition = false
        lastStepNanos = System.nanoTime()
    }

    private var lastStepNanos: Long = System.nanoTime()
}

internal object GeoMath {
    fun normalizeDegrees(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    fun shortestSignedAngleDelta(fromDeg: Double, toDeg: Double): Double {
        var delta = (toDeg - fromDeg) % 360.0
        if (delta > 180.0) delta -= 360.0
        if (delta < -180.0) delta += 360.0
        return delta
    }

    fun lerpAngleDegrees(fromDeg: Double, toDeg: Double, fraction: Double): Double {
        val delta = shortestSignedAngleDelta(fromDeg, toDeg)
        return normalizeDegrees(fromDeg + delta * fraction.coerceIn(0.0, 1.0))
    }

    fun distanceMeters(a: RoutePoint, b: RoutePoint): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 12_742_000.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    fun bearingDegrees(from: RoutePoint, to: RoutePoint): Double {
        val phi1 = Math.toRadians(from.latitude)
        val phi2 = Math.toRadians(to.latitude)
        val dLambda = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun snapToPolyline(
        here: RoutePoint,
        geometry: List<RoutePoint>,
        hintIndex: Int = 0,
    ): PolylineSnapResult? {
        if (geometry.isEmpty()) return null
        if (geometry.size == 1) {
            val pt = geometry.first()
            return PolylineSnapResult(
                snappedPoint = pt,
                crossTrackMeters = distanceMeters(here, pt),
                segmentIndex = 0,
                segmentBearingDegrees = 0f,
                remainingMeters = distanceMeters(here, pt),
            )
        }

        val cosLat = cos(Math.toRadians(here.latitude)).coerceAtLeast(0.2)
        val metersPerLat = 111_320.0
        val metersPerLon = 111_320.0 * cosLat

        fun scanRange(startSeg: Int, endSegInclusive: Int): Pair<Int, Pair<RoutePoint, Double>>? {
            var bestSeg = -1
            var bestPt = geometry[0]
            var bestDist = Double.MAX_VALUE

            for (i in startSeg..endSegInclusive) {
                val a = geometry[i]
                val b = geometry[i + 1]
                val ax = (a.longitude - here.longitude) * metersPerLon
                val ay = (a.latitude - here.latitude) * metersPerLat
                val bx = (b.longitude - here.longitude) * metersPerLon
                val by = (b.latitude - here.latitude) * metersPerLat
                val dx = bx - ax
                val dy = by - ay
                val lenSq = dx * dx + dy * dy
                val t = if (lenSq > 1e-4) (-(ax * dx + ay * dy) / lenSq).coerceIn(0.0, 1.0) else 0.0
                val px = ax + dx * t
                val py = ay + dy * t
                val d = hypot(px, py)
                if (d < bestDist) {
                    bestDist = d
                    bestSeg = i
                    bestPt = RoutePoint(
                        latitude = a.latitude + (b.latitude - a.latitude) * t,
                        longitude = a.longitude + (b.longitude - a.longitude) * t,
                    )
                }
            }
            return if (bestSeg >= 0) bestSeg to (bestPt to bestDist) else null
        }

        val lastSeg = geometry.lastIndex - 1
        val localResult = if (hintIndex in 0..lastSeg) {
            val lo = (hintIndex - 6).coerceAtLeast(0)
            val hi = (hintIndex + 40).coerceAtMost(lastSeg)
            scanRange(lo, hi)
        } else null

        val chosen = if (localResult != null && localResult.second.second <= 42.0) {
            localResult
        } else {
            scanRange(0, lastSeg) ?: return null
        }

        val segIdx = chosen.first
        val snapped = chosen.second.first
        val crossTrack = chosen.second.second
        val segBearing = bearingDegrees(geometry[segIdx], geometry[segIdx + 1]).toFloat()

        var remMeters = distanceMeters(snapped, geometry[segIdx + 1])
        for (i in (segIdx + 1) until geometry.lastIndex) {
            remMeters += distanceMeters(geometry[i], geometry[i + 1])
        }

        return PolylineSnapResult(
            snappedPoint = snapped,
            crossTrackMeters = crossTrack,
            segmentIndex = segIdx,
            segmentBearingDegrees = segBearing,
            remainingMeters = remMeters,
        )
    }

    /**
     * Mengunci koordinat kereta tepat di atas garisan jalan laluan aktif dengan mengambil kira
     * arah pemanduan (heading) dan kesinambungan segmen (hintIndex), supaya kenderaan tidak
     * tergelincir ke tepi jalan atau melompat melintang ke jejambat / bulatan / lorong bertentangan.
     */
    fun lockToRoutePolyline(
        here: RoutePoint,
        headingDeg: Double?,
        geometry: List<RoutePoint>,
        hintIndex: Int = 0,
        maxLockMeters: Double = 95.0,
    ): PolylineSnapResult? {
        if (geometry.isEmpty()) return null
        if (geometry.size == 1) {
            val pt = geometry.first()
            val dist = distanceMeters(here, pt)
            return if (dist <= maxLockMeters) {
                PolylineSnapResult(
                    snappedPoint = pt,
                    crossTrackMeters = dist,
                    segmentIndex = 0,
                    segmentBearingDegrees = (headingDeg ?: 0.0).toFloat(),
                    remainingMeters = dist,
                )
            } else null
        }

        val cosLat = cos(Math.toRadians(here.latitude)).coerceAtLeast(0.2)
        val metersPerLat = 111_320.0
        val metersPerLon = 111_320.0 * cosLat
        val lastSeg = geometry.lastIndex - 1
        val validHeading = headingDeg?.takeIf { it.isFinite() }

        fun resolveNonZeroBearing(segIdx: Int, dx: Double, dy: Double): Double {
            if (dx * dx + dy * dy > 1e-4) {
                return (Math.toDegrees(atan2(dx, dy)) + 360.0) % 360.0
            }
            for (step in 1..4) {
                val fwd = segIdx + step
                if (fwd <= lastSeg && distanceMeters(geometry[fwd], geometry[fwd + 1]) > 0.05) {
                    return bearingDegrees(geometry[fwd], geometry[fwd + 1])
                }
                val back = segIdx - step
                if (back >= 0 && distanceMeters(geometry[back], geometry[back + 1]) > 0.05) {
                    return bearingDegrees(geometry[back], geometry[back + 1])
                }
            }
            return validHeading ?: 0.0
        }

        class Candidate(
            val segIdx: Int,
            val point: RoutePoint,
            val crossTrackMeters: Double,
            val segBearingDeg: Double,
            val angleDiffDeg: Double,
            val effectiveCost: Double,
        )

        fun scanHeadingAware(startSeg: Int, endSegInclusive: Int): Candidate? {
            var best: Candidate? = null
            for (i in startSeg..endSegInclusive) {
                val a = geometry[i]
                val b = geometry[i + 1]
                val ax = (a.longitude - here.longitude) * metersPerLon
                val ay = (a.latitude - here.latitude) * metersPerLat
                val bx = (b.longitude - here.longitude) * metersPerLon
                val by = (b.latitude - here.latitude) * metersPerLat
                val dx = bx - ax
                val dy = by - ay
                val lenSq = dx * dx + dy * dy
                val t = if (lenSq > 1e-4) (-(ax * dx + ay * dy) / lenSq).coerceIn(0.0, 1.0) else 0.0
                val px = ax + dx * t
                val py = ay + dy * t
                val dist = hypot(px, py)
                val segBrg = resolveNonZeroBearing(i, dx, dy)
                val angleDiff = if (validHeading != null) {
                    abs(shortestSignedAngleDelta(segBrg, validHeading))
                } else {
                    0.0
                }
                val anglePenalty = (angleDiff / 180.0) * 48.0
                val backtrackPenalty = if (hintIndex in 0..lastSeg && i < hintIndex - 2) 6.0 else 0.0
                val cost = dist + anglePenalty + backtrackPenalty
                if (best == null || cost < best.effectiveCost) {
                    best = Candidate(
                        segIdx = i,
                        point = RoutePoint(
                            latitude = a.latitude + (b.latitude - a.latitude) * t,
                            longitude = a.longitude + (b.longitude - a.longitude) * t,
                        ),
                        crossTrackMeters = dist,
                        segBearingDeg = segBrg,
                        angleDiffDeg = angleDiff,
                        effectiveCost = cost,
                    )
                }
            }
            return best
        }

        val localBest = if (hintIndex in 0..lastSeg) {
            val lo = (hintIndex - 4).coerceAtLeast(0)
            val hi = (hintIndex + 36).coerceAtMost(lastSeg)
            scanHeadingAware(lo, hi)
        } else null

        val chosen = if (localBest != null && localBest.crossTrackMeters <= 55.0 && localBest.angleDiffDeg <= 115.0) {
            localBest
        } else {
            scanHeadingAware(0, lastSeg) ?: return null
        }

        if (chosen.crossTrackMeters > maxLockMeters) return null

        val segIdx = chosen.segIdx
        val snapped = chosen.point
        var remMeters = distanceMeters(snapped, geometry[segIdx + 1])
        for (i in (segIdx + 1) until geometry.lastIndex) {
            remMeters += distanceMeters(geometry[i], geometry[i + 1])
        }

        return PolylineSnapResult(
            snappedPoint = snapped,
            crossTrackMeters = chosen.crossTrackMeters,
            segmentIndex = segIdx,
            segmentBearingDegrees = chosen.segBearingDeg.toFloat(),
            remainingMeters = remMeters,
        )
    }

    fun remainingPolylineMeters(here: RoutePoint, geometry: List<RoutePoint>, nearestIndex: Int): Double {
        if (geometry.isEmpty()) return 0.0
        val idx = nearestIndex.coerceIn(geometry.indices)
        var total = distanceMeters(here, geometry[idx])
        for (i in idx until geometry.lastIndex) {
            total += distanceMeters(geometry[i], geometry[i + 1])
        }
        return total
    }

    fun polylinePassesNear(geometry: List<RoutePoint>, fromIndex: Int, hazardPt: RoutePoint, radiusMeters: Double): Double? {
        if (geometry.isEmpty()) return null
        val start = fromIndex.coerceIn(geometry.indices)
        var walked = 0.0
        for (i in start until geometry.size) {
            if (i > start) walked += distanceMeters(geometry[i - 1], geometry[i])
            if (distanceMeters(geometry[i], hazardPt) <= radiusMeters) {
                return walked
            }
        }
        return null
    }
}

internal object CarOsrmRouter {
    private val repository = OsrmRoutingRepository()

    suspend fun fetchRoute(
        origin: RoutePoint,
        destination: NavigationDestination,
        preservePitstopPoint: RoutePoint? = null,
        preservePitstopName: String? = null,
        preserveBadge: String? = null,
        preserveNote: String? = null,
    ): RoutePlan = withContext(Dispatchers.IO) {
        if (preservePitstopPoint != null && !preservePitstopName.isNullOrBlank()) {
            repository.routeViaPrayerStop(
                start = origin,
                mosquePoint = preservePitstopPoint,
                mosqueName = preservePitstopName,
                end = RoutePoint(destination.latitude, destination.longitude),
                destinationName = destination.name,
                badgeLabel = preserveBadge ?: "Singgah Solat",
                prayerDetailNote = preserveNote.orEmpty(),
            )?.let { return@withContext it }
        }
        repository.route(
            start = origin,
            end = RoutePoint(destination.latitude, destination.longitude),
            destinationName = destination.name,
        )
    }

    suspend fun fetchRerouteAlternatives(
        origin: RoutePoint,
        destination: NavigationDestination,
        avoidPoint: RoutePoint? = null,
        preservePitstopPoint: RoutePoint? = null,
        preservePitstopName: String? = null,
        preserveBadge: String? = null,
        preserveNote: String? = null,
    ): List<RoutePlan> = withContext(Dispatchers.IO) {
        val end = RoutePoint(destination.latitude, destination.longitude)
        val rawOptions = ArrayList<RoutePlan>()

        runCatching { repository.routes(origin, end, destination.name) }
            .getOrDefault(emptyList())
            .let { rawOptions.addAll(it) }

        if (avoidPoint != null) {
            val cosLat = cos(Math.toRadians(avoidPoint.latitude)).coerceAtLeast(0.2)
            val dLat = end.latitude - origin.latitude
            val dLon = (end.longitude - origin.longitude) * cosLat
            val norm = hypot(dLat, dLon).takeIf { it > 1e-6 } ?: 1.0
            val offsetDeg = 0.014
            val perpLat = -dLon / norm * offsetDeg
            val perpLon = (dLat / norm * offsetDeg) / cosLat

            for ((idx, sign) in listOf(1.0, -1.0).withIndex()) {
                val detourWp = RoutePoint(avoidPoint.latitude + perpLat * sign, avoidPoint.longitude + perpLon * sign)
                runCatching {
                    repository.routeViaPrayerStop(
                        start = origin,
                        mosquePoint = detourWp,
                        mosqueName = "Lencongan Selamat",
                        end = end,
                        destinationName = destination.name,
                        badgeLabel = if (idx == 0) "Elak Halangan" else "Lencongan 2",
                        prayerDetailNote = "Mengelak kawasan jalan ditutup / terhalang",
                    )?.copy(
                        isPrayerStopRoute = false,
                        prayerStopMosqueName = null,
                        prayerStopPoint = null,
                    )
                }.getOrNull()?.let { detourPlan ->
                    if (GeoMath.polylinePassesNear(detourPlan.geometry, 0, avoidPoint, 95.0) == null) {
                        rawOptions.add(0, detourPlan)
                    }
                }
            }
        }

        if (preservePitstopPoint != null && !preservePitstopName.isNullOrBlank()) {
            runCatching {
                repository.routeViaPrayerStop(
                    start = origin,
                    mosquePoint = preservePitstopPoint,
                    mosqueName = preservePitstopName,
                    end = end,
                    destinationName = destination.name,
                    badgeLabel = preserveBadge ?: "Singgah Solat",
                    prayerDetailNote = preserveNote.orEmpty(),
                )
            }.getOrNull()?.let { rawOptions.add(it) }
        }

        val safeFiltered = if (avoidPoint != null) {
            val clearRoutes = rawOptions.filter { plan ->
                GeoMath.polylinePassesNear(plan.geometry, 0, avoidPoint, 90.0) == null
            }
            clearRoutes.ifEmpty { rawOptions }
        } else {
            rawOptions
        }

        val unique = ArrayList<RoutePlan>()
        for (cand in safeFiltered) {
            val dup = unique.any { ex ->
                kotlin.math.abs(ex.distanceMeters - cand.distanceMeters) < 150.0 &&
                    kotlin.math.abs(ex.effectiveDurationSeconds - cand.effectiveDurationSeconds) < 35.0
            }
            if (!dup) unique += cand
            if (unique.size >= 3) break
        }
        unique
    }
}
