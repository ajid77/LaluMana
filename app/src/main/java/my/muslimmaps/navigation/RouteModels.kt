package my.muslimmaps.navigation

data class RoutePoint(val latitude: Double, val longitude: Double)

data class RouteStep(
    val instruction: String,
    val road: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val maneuver: String,
    val point: RoutePoint,
)

data class RoutePlan(
    val destinationName: String,
    val destination: RoutePoint,
    val geometry: List<RoutePoint>,
    val steps: List<RouteStep>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val routeBadge: String = "Terpantas",
    val summaryRoad: String = "",
    val hasToll: Boolean = false,
    val isPrayerStopRoute: Boolean = false,
    val prayerStopMosqueName: String? = null,
    val prayerStopPoint: RoutePoint? = null,
    val prayerStopDetail: String? = null,
)

data class GuidanceSnapshot(
    val route: RoutePlan? = null,
    val active: Boolean = false,
    val stepIndex: Int = 0,
    val currentLocation: RoutePoint? = null,
    val distanceToNextMeters: Float = 0f,
    val bearingDegrees: Float = 0f,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Long = 0L,
    val voiceMuted: Boolean = false,
    val doaBannerActive: Boolean = false,
    val musafirModeId: String = "JAMAK_TAKDIM",
)

object GuidanceState {
    @Volatile
    var snapshot: GuidanceSnapshot = GuidanceSnapshot()
        private set

    private val observers = java.util.concurrent.CopyOnWriteArrayList<(GuidanceSnapshot) -> Unit>()

    fun observe(observer: (GuidanceSnapshot) -> Unit) {
        observers += observer
        observer(snapshot)
    }

    fun remove(observer: (GuidanceSnapshot) -> Unit) {
        observers -= observer
    }

    fun publish(value: GuidanceSnapshot) {
        snapshot = value
        observers.forEach { it(value) }
    }

    fun start(
        plan: RoutePlan,
        origin: RoutePoint? = snapshot.currentLocation,
        showDoaBanner: Boolean = false,
        musafirModeId: String = snapshot.musafirModeId,
    ) {
        val initialStep = if (plan.steps.size > 1 && plan.steps[0].maneuver.equals("depart", ignoreCase = true)) 1 else 0
        val distToNext = if (origin != null && plan.steps.isNotEmpty()) {
            GeoMath.distanceMeters(origin, plan.steps[initialStep].point).toFloat()
        } else {
            plan.steps.getOrNull(initialStep)?.distanceMeters?.toFloat() ?: 0f
        }
        val initialBearing = when {
            plan.geometry.size >= 2 -> {
                val startPt = plan.geometry.first()
                val nextDistinct = plan.geometry.drop(1).firstOrNull { GeoMath.distanceMeters(startPt, it) > 3.0 }
                    ?: plan.geometry[1]
                GeoMath.bearingDegrees(startPt, nextDistinct).toFloat()
            }
            else -> snapshot.bearingDegrees
        }
        publish(
            GuidanceSnapshot(
                route = plan,
                active = true,
                stepIndex = initialStep,
                currentLocation = origin,
                distanceToNextMeters = distToNext,
                bearingDegrees = initialBearing,
                remainingDistanceMeters = plan.distanceMeters,
                remainingDurationSeconds = plan.durationSeconds.toLong(),
                voiceMuted = snapshot.voiceMuted,
                doaBannerActive = showDoaBanner,
                musafirModeId = musafirModeId,
            )
        )
    }

    fun setDoaBannerActive(active: Boolean) {
        if (snapshot.doaBannerActive != active) {
            publish(snapshot.copy(doaBannerActive = active))
        }
    }

    fun setMusafirMode(modeId: String) {
        if (snapshot.musafirModeId != modeId) {
            publish(snapshot.copy(musafirModeId = modeId))
        }
    }

    fun toggleVoiceMute() {
        publish(snapshot.copy(voiceMuted = !snapshot.voiceMuted))
    }

    fun stop() {
        publish(
            GuidanceSnapshot(
                route = snapshot.route,
                active = false,
                currentLocation = snapshot.currentLocation,
                bearingDegrees = snapshot.bearingDegrees,
                voiceMuted = snapshot.voiceMuted,
                doaBannerActive = false,
                musafirModeId = snapshot.musafirModeId,
            )
        )
    }
}
