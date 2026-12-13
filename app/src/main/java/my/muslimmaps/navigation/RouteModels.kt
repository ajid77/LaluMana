package my.muslimmaps.navigation

import android.os.SystemClock

enum class LiveTrafficGrade {
    LIGHT,
    MODERATE,
    HEAVY;

    companion object {
        const val MODERATE_RATIO = 1.15
        const val MODERATE_DELAY_S = 120.0
        const val HEAVY_RATIO = 1.40
        const val HEAVY_DELAY_S = 300.0

        fun evaluate(typicalSeconds: Double, liveTrafficSeconds: Double?): LiveTrafficGrade? {
            val live = liveTrafficSeconds ?: return null
            if (typicalSeconds <= 0.0 || live <= 0.0) return null
            val ratio = live / typicalSeconds
            val delay = (live - typicalSeconds).coerceAtLeast(0.0)
            return when {
                ratio > HEAVY_RATIO && delay >= HEAVY_DELAY_S -> HEAVY
                ratio > MODERATE_RATIO && delay >= MODERATE_DELAY_S -> MODERATE
                else -> LIGHT
            }
        }
    }
}

data class TrafficCongestionSpan(
    val startFraction: Float,
    val endFraction: Float,
    val level: Int,
)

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
    val durationInTrafficSeconds: Double? = null,
    val trafficDelaySeconds: Double? = null,
    val trafficGrade: LiveTrafficGrade? = null,
    val trafficSpans: List<TrafficCongestionSpan> = emptyList(),
    val routeBadge: String = "Terpantas",
    val summaryRoad: String = "",
    val hasToll: Boolean = false,
    val isPrayerStopRoute: Boolean = false,
    val prayerStopMosqueName: String? = null,
    val prayerStopPoint: RoutePoint? = null,
    val prayerStopDetail: String? = null,
) {
    val effectiveDurationSeconds: Double
        get() = durationInTrafficSeconds?.takeIf { it > 0.0 } ?: durationSeconds
}

data class MandatoryRerouteNotice(
    val id: Long,
    val reasonTitle: String,
    val reasonDetail: String,
    val alternativeRoutes: List<RoutePlan>,
    val appliedRouteIndex: Int = 0,
)

data class HighSpeedJamAlert(
    val id: Long,
    val distanceAheadMeters: Int,
    val currentSpeedKmh: Int,
    val expiresAtElapsedMs: Long,
)

data class TripSynopsisReport(
    val destinationName: String,
    val totalDistanceMeters: Double,
    val movingDurationSeconds: Long,
    val totalElapsedSeconds: Long,
    val averageSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val zeroSpeedStopsOverOneMinCount: Int,
    val incidentCountsByTitle: Map<String, Int>,
)

data class ArrivalConfirmationPrompt(
    val destinationName: String,
    val preparedSynopsis: TripSynopsisReport,
)

data class GuidanceSnapshot(
    val route: RoutePlan? = null,
    val active: Boolean = false,
    val stepIndex: Int = 0,
    val currentLocation: RoutePoint? = null,
    val distanceToNextMeters: Float = 0f,
    val bearingDegrees: Float = 0f,
    val carRollDegrees: Float = 0f,
    val isBraking: Boolean = false,
    val currentSpeedKmh: Float = 0f,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Long = 0L,
    val traveledFraction: Float = 0f,
    val liveTrafficGrade: LiveTrafficGrade? = null,
    val liveTrafficOverlayOn: Boolean = true,
    val voiceMuted: Boolean = false,
    val doaBannerActive: Boolean = false,
    val musafirModeId: String = "JAMAK_TAKDIM",
    val mandatoryRerouteNotice: MandatoryRerouteNotice? = null,
    val highSpeedJamAlert: HighSpeedJamAlert? = null,
    val arrivalConfirmationPrompt: ArrivalConfirmationPrompt? = null,
    val completedTripSynopsis: TripSynopsisReport? = null,
)

object GuidanceState {
    @Volatile
    var appSessionStartElapsedMs: Long = SystemClock.elapsedRealtime()
        private set

    @Volatile
    var snapshot: GuidanceSnapshot = GuidanceSnapshot()
        private set

    private val observers = java.util.concurrent.CopyOnWriteArrayList<(GuidanceSnapshot) -> Unit>()

    fun markAppSessionStarted(elapsedMs: Long = SystemClock.elapsedRealtime()) {
        appSessionStartElapsedMs = elapsedMs
    }

    fun resetAppSessionTimerOnExit() {
        appSessionStartElapsedMs = SystemClock.elapsedRealtime()
    }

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
        keepRerouteNotice: MandatoryRerouteNotice? = null,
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
                carRollDegrees = 0f,
                isBraking = false,
                currentSpeedKmh = snapshot.currentSpeedKmh,
                remainingDistanceMeters = plan.distanceMeters,
                remainingDurationSeconds = plan.effectiveDurationSeconds.toLong(),
                traveledFraction = 0f,
                liveTrafficGrade = plan.trafficGrade,
                liveTrafficOverlayOn = snapshot.liveTrafficOverlayOn,
                voiceMuted = snapshot.voiceMuted,
                doaBannerActive = showDoaBanner,
                musafirModeId = musafirModeId,
                mandatoryRerouteNotice = keepRerouteNotice,
                highSpeedJamAlert = snapshot.highSpeedJamAlert,
                arrivalConfirmationPrompt = null,
                completedTripSynopsis = null,
            )
        )
    }

    fun promptArrivalConfirmation(prompt: ArrivalConfirmationPrompt) {
        val cur = snapshot
        if (!cur.active || cur.arrivalConfirmationPrompt != null) return
        publish(cur.copy(arrivalConfirmationPrompt = prompt))
    }

    fun confirmArrivalAndShowSynopsis() {
        val cur = snapshot
        val synopsis = cur.arrivalConfirmationPrompt?.preparedSynopsis ?: return
        DoaKenderaanManager.stopActivePlayback()
        publish(
            GuidanceSnapshot(
                route = cur.route,
                active = false,
                currentLocation = cur.currentLocation,
                bearingDegrees = cur.bearingDegrees,
                liveTrafficOverlayOn = cur.liveTrafficOverlayOn,
                voiceMuted = cur.voiceMuted,
                doaBannerActive = false,
                musafirModeId = cur.musafirModeId,
                mandatoryRerouteNotice = null,
                highSpeedJamAlert = null,
                arrivalConfirmationPrompt = null,
                completedTripSynopsis = synopsis,
            )
        )
    }

    fun dismissArrivalPromptKeepDriving() {
        if (snapshot.arrivalConfirmationPrompt != null) {
            publish(snapshot.copy(arrivalConfirmationPrompt = null))
        }
    }

    fun dismissTripSynopsis() {
        if (snapshot.completedTripSynopsis != null) {
            publish(snapshot.copy(completedTripSynopsis = null))
        }
    }

    fun dismissRerouteNotice() {
        if (snapshot.mandatoryRerouteNotice != null) {
            publish(snapshot.copy(mandatoryRerouteNotice = null))
        }
    }

    fun selectRerouteAlternative(chosenPlan: RoutePlan) {
        val cur = snapshot
        if (!cur.active) return
        start(
            plan = chosenPlan,
            origin = cur.currentLocation,
            showDoaBanner = false,
            musafirModeId = cur.musafirModeId,
            keepRerouteNotice = null,
        )
    }

    fun triggerHighSpeedJamAlert(alert: HighSpeedJamAlert?) {
        publish(snapshot.copy(highSpeedJamAlert = alert))
    }

    fun setLiveTrafficOverlay(enabled: Boolean) {
        if (snapshot.liveTrafficOverlayOn != enabled) {
            publish(snapshot.copy(liveTrafficOverlayOn = enabled))
        }
    }

    fun upgradeActiveRouteTraffic(updatedPlan: RoutePlan) {
        val cur = snapshot
        if (!cur.active || cur.route == null) return
        val shareLeft = (1f - cur.traveledFraction).coerceIn(0.05f, 1f).toDouble()
        val updatedRemSec = (updatedPlan.effectiveDurationSeconds * shareLeft).toLong().coerceAtLeast(15L)
        publish(
            cur.copy(
                route = updatedPlan,
                remainingDurationSeconds = updatedRemSec,
                liveTrafficGrade = updatedPlan.trafficGrade,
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
        DoaKenderaanManager.stopActivePlayback()
        publish(
            GuidanceSnapshot(
                route = snapshot.route,
                active = false,
                currentLocation = snapshot.currentLocation,
                bearingDegrees = snapshot.bearingDegrees,
                liveTrafficOverlayOn = snapshot.liveTrafficOverlayOn,
                voiceMuted = snapshot.voiceMuted,
                doaBannerActive = false,
                musafirModeId = snapshot.musafirModeId,
                mandatoryRerouteNotice = null,
                highSpeedJamAlert = null,
                arrivalConfirmationPrompt = null,
                completedTripSynopsis = snapshot.completedTripSynopsis,
            )
        )
    }
}
