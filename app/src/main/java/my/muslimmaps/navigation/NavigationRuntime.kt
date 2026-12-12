package my.muslimmaps.navigation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A coordinate chosen from the map or a search result. */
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
}

/** Suspending OSRM wrapper shared by Android Auto mosque navigation and automatic off-route recalculation. */
internal object CarOsrmRouter {
    private val repository = OsrmRoutingRepository()

    suspend fun fetchRoute(origin: RoutePoint, destination: NavigationDestination): RoutePlan =
        withContext(Dispatchers.IO) {
            repository.route(
                start = origin,
                end = RoutePoint(destination.latitude, destination.longitude),
                destinationName = destination.name,
            )
        }
}
