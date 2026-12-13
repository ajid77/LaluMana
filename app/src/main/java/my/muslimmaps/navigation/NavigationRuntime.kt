package my.muslimmaps.navigation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class NavigationDestination(val name: String, val latitude: Double, val longitude: Double)

internal object GeoMath {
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
