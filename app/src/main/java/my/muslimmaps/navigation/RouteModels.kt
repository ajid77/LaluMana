package my.muslimmaps.navigation

data class RoutePoint(val latitude: Double, val longitude: Double)
data class RouteStep(val instruction: String, val road: String, val distanceMeters: Double, val durationSeconds: Double, val maneuver: String, val point: RoutePoint)
data class RoutePlan(
    val destinationName: String,
    val destination: RoutePoint,
    val geometry: List<RoutePoint>,
    val steps: List<RouteStep>,
    val distanceMeters: Double,
    val durationSeconds: Double,
)

data class GuidanceSnapshot(
    val route: RoutePlan? = null,
    val active: Boolean = false,
    val stepIndex: Int = 0,
    val currentLocation: RoutePoint? = null,
    val distanceToNextMeters: Float = 0f,
)

object GuidanceState {
    @Volatile var snapshot: GuidanceSnapshot = GuidanceSnapshot()
        private set
    private val observers = java.util.concurrent.CopyOnWriteArrayList<(GuidanceSnapshot) -> Unit>()

    fun observe(observer: (GuidanceSnapshot) -> Unit) { observers += observer; observer(snapshot) }
    fun remove(observer: (GuidanceSnapshot) -> Unit) { observers -= observer }
    fun publish(value: GuidanceSnapshot) { snapshot = value; observers.forEach { it(value) } }
    fun stop() { publish(GuidanceSnapshot(route = snapshot.route, active = false)) }
}
