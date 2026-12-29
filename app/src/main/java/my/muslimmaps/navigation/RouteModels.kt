package my.muslimmaps.navigation

import android.content.Context
import android.os.SystemClock
import my.muslimmaps.highway.UpcomingHighwayRnrBanner
import my.muslimmaps.safety.ApproachingSafetyAlertBanner
import my.muslimmaps.safety.SafetyVerificationPrompt

enum class AppUiDarkMode(
    val id: String,
    val titleMs: String,
    val shortBadge: String,
) {
    AUTO_NIGHT("AUTO_NIGHT", "Auto (Maghrib - Syuruk / Sistem)", "Tema: Auto Malam"),
    ALWAYS_DARK("ALWAYS_DARK", "Mod Gelap (Mesra Malam)", "Tema: Gelap"),
    ALWAYS_LIGHT("ALWAYS_LIGHT", "Mod Cerah (Siang)", "Tema: Cerah");

    fun nextMode(): AppUiDarkMode = when (this) {
        AUTO_NIGHT -> ALWAYS_DARK
        ALWAYS_DARK -> ALWAYS_LIGHT
        ALWAYS_LIGHT -> AUTO_NIGHT
    }

    companion object {
        fun fromId(id: String?): AppUiDarkMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO_NIGHT
    }
}

data class SuddenDecelerationAlert(
    val id: Long,
    val zoneTitle: String,
    val targetSpeedKmh: Int,
    val cruisingSpeedKmh: Int,
    val distanceAheadMeters: Int,
)

enum class MalaysiaRouteProfile(
    val id: String,
    val titleMs: String,
    val shortChip: String,
    val subtitleMs: String,
) {
    PRACTICAL_FAST(
        id = "PRACTICAL_FAST",
        titleMs = "Terpantas & Praktikal",
        shortChip = "Praktikal",
        subtitleMs = "Utamakan jalan utama & elak belok kanan melintas arus trafik",
    ),
    ECO_FUEL(
        id = "ECO_FUEL",
        titleMs = "Paling Jimat Minyak",
        shortChip = "Jimat Minyak",
        subtitleMs = "Seimbang jarak pendek & kelajuan malar tanpa lencongan jauh",
    ),
    LOW_INTERSECTIONS(
        id = "LOW_INTERSECTIONS",
        titleMs = "Kurang Simpang",
        shortChip = "Kurang Simpang",
        subtitleMs = "Minimumkan bilangan belokan & lintasan trafik melintang",
    ),
    SHORTEST_NO_TOLL(
        id = "SHORTEST_NO_TOLL",
        titleMs = "Terdekat / Elak Tol",
        shortChip = "Terdekat / Bebas Tol",
        subtitleMs = "Jarak kilometer terpendek atau laluan bebas tol",
    );

    fun nextProfile(): MalaysiaRouteProfile = when (this) {
        PRACTICAL_FAST -> ECO_FUEL
        ECO_FUEL -> LOW_INTERSECTIONS
        LOW_INTERSECTIONS -> SHORTEST_NO_TOLL
        SHORTEST_NO_TOLL -> PRACTICAL_FAST
    }

    companion object {
        fun fromId(id: String?): MalaysiaRouteProfile =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: PRACTICAL_FAST
    }
}

enum class MapVisualTheme(
    val id: String,
    val titleMs: String,
    val shortBadge: String,
    val styleUrl: String,
    val isDark: Boolean,
    val isSatellite: Boolean = false,
) {
    AUTO_DAY_NIGHT(
        id = "AUTO_DAY_NIGHT",
        titleMs = "Auto Siang / Malam (Maghrib - Syuruk)",
        shortBadge = "Peta: Auto",
        styleUrl = "https://tiles.openfreemap.org/styles/positron",
        isDark = false,
    ),
    VELA_DAY(
        id = "VELA_DAY",
        titleMs = "OSM Cerah (Kontras Vela)",
        shortBadge = "Peta: Cerah",
        styleUrl = "https://tiles.openfreemap.org/styles/positron",
        isDark = false,
    ),
    VELA_NIGHT(
        id = "VELA_NIGHT",
        titleMs = "OSM Malam (Gelap Vela)",
        shortBadge = "Peta: Malam",
        styleUrl = "https://tiles.openfreemap.org/styles/dark",
        isDark = true,
    ),
    LIBERTY_3D(
        id = "LIBERTY_3D",
        titleMs = "OSM Klasik 3D (Liberty)",
        shortBadge = "Peta: 3D",
        styleUrl = "https://tiles.openfreemap.org/styles/liberty",
        isDark = false,
    ),
    SATELLITE(
        id = "SATELLITE",
        titleMs = "Satelit + Jalan OSM (Lokasi POI)",
        shortBadge = "Peta: Satelit",
        styleUrl = "https://tiles.openfreemap.org/styles/dark",
        isDark = true,
        isSatellite = true,
    );

    fun resolveEffectiveTheme(isNightNow: Boolean): MapVisualTheme = when (this) {
        AUTO_DAY_NIGHT -> if (isNightNow) VELA_NIGHT else VELA_DAY
        else -> this
    }

    fun nextTheme(): MapVisualTheme = when (this) {
        AUTO_DAY_NIGHT -> VELA_DAY
        VELA_DAY -> VELA_NIGHT
        VELA_NIGHT -> LIBERTY_3D
        LIBERTY_3D -> SATELLITE
        SATELLITE -> AUTO_DAY_NIGHT
    }

    companion object {
        fun fromId(id: String?): MapVisualTheme =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO_DAY_NIGHT
    }
}

enum class NavAudioMode(
    val id: String,
    val titleMs: String,
    val subtitleMs: String,
    val shortBadge: String,
) {
    FULL(
        id = "FULL",
        titleMs = "Notifikasi Penuh",
        subtitleMs = "Semua arahan belokan, ketibaan & amaran jalanan",
        shortBadge = "Audio: Notifikasi Penuh",
    ),
    ALERTS_ONLY(
        id = "ALERTS_ONLY",
        titleMs = "Amaran sahaja",
        subtitleMs = "Hanya amaran penting (Had Laju, AWAS, Traffic Jam, Lencongan & Insiden)",
        shortBadge = "Audio: Amaran sahaja",
    ),
    SILENT(
        id = "SILENT",
        titleMs = "Senyap",
        subtitleMs = "Senyapkan arahan & amaran (Bacaan doa tetap dimainkan)",
        shortBadge = "Audio: Senyap",
    );

    fun nextMode(): NavAudioMode = when (this) {
        FULL -> ALERTS_ONLY
        ALERTS_ONLY -> SILENT
        SILENT -> FULL
    }

    companion object {
        fun fromId(id: String?): NavAudioMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: FULL
    }
}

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
    val isHabitualRoutineRoute: Boolean = false,
    val habitualCorridorId: String? = null,
    val habitualViaWaypoints: List<RoutePoint> = emptyList(),
    val turnCount: Int = 0,
    val crossTrafficRightTurnCount: Int = 0,
    val estimatedFuelLitres: Double = 0.0,
    val practicalityNote: String? = null,
    val trafficSignalCount: Int? = null,
    val trafficSignalPoints: List<RoutePoint> = emptyList(),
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
    val isAdvisoryOnlyForHabitual: Boolean = false,
)

data class HighSpeedJamAlert(
    val id: Long,
    val distanceAheadMeters: Int,
    val currentSpeedKmh: Int,
    val expiresAtElapsedMs: Long,
)

data class SuggestedRouteBenchmark(
    val slotCode: String,
    val summaryLabel: String,
    val estimatedDurationSeconds: Long,
    val distanceMeters: Double,
    val isInitiallySelected: Boolean,
    val sampledGeometry: List<RoutePoint> = emptyList(),
)

data class RouteComparisonEntry(
    val label: String,
    val benchmarkDurationSeconds: Long,
    val benchmarkDistanceMeters: Double,
    val savedDurationSeconds: Long,
    val deltaDistanceMeters: Double,
    val matchedDriverPath: Boolean = false,
)

data class TripSynopsisReport(
    val destinationName: String,
    val totalDistanceMeters: Double,
    val movingDurationSeconds: Long,
    val totalElapsedSeconds: Long,
    val averageSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val zeroSpeedStopsOverOneMinCount: Int,
    val speedLimitExceedCount: Int = 0,
    val worstOverspeedSummary: String? = null,
    val incidentCountsByTitle: Map<String, Int>,
    val usedManualCustomPattern: Boolean = false,
    val patternLearned: Boolean = false,
    val chosenRouteLabel: String = "Laluan Dipandu",
    val routeComparisons: List<RouteComparisonEntry> = emptyList(),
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
    val currentSpeedLimitKmh: Int = 0,
    val currentSpeedLimitVerified: Boolean = false,
    val currentSpeedLimitEstimated: Boolean = false,
    val currentSpeedLimitRoadLabel: String = "",
    val activeSlowZoneBadge: String? = null,
    val suddenDecelerationAlert: SuddenDecelerationAlert? = null,
    val uiDarkMode: AppUiDarkMode = AppUiDarkMode.AUTO_NIGHT,
    val isOverSpeedLimit: Boolean = false,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Long = 0L,
    val traveledFraction: Float = 0f,
    val liveTrafficGrade: LiveTrafficGrade? = null,
    val liveTrafficOverlayOn: Boolean = true,
    val mapTheme: MapVisualTheme = MapVisualTheme.AUTO_DAY_NIGHT,
    val routeProfile: MalaysiaRouteProfile = MalaysiaRouteProfile.PRACTICAL_FAST,
    val carProjectionSurfaceActive: Boolean = false,
    val audioMode: NavAudioMode = NavAudioMode.FULL,
    val voiceMuted: Boolean = false,
    val doaBannerActive: Boolean = false,
    val musafirModeId: String = "MUKIM_TAMAM",
    val mandatoryRerouteNotice: MandatoryRerouteNotice? = null,
    val approachingSafetyAlert: ApproachingSafetyAlertBanner? = null,
    val upcomingHighwayRnr: UpcomingHighwayRnrBanner? = null,
    val safetyVerificationPrompt: SafetyVerificationPrompt? = null,
    val highSpeedJamAlert: HighSpeedJamAlert? = null,
    val gpsSignalLost: Boolean = false,
    val silentRerouteBanner: String? = null,
    val initialSuggestedBenchmarks: List<SuggestedRouteBenchmark> = emptyList(),
    val arrivalConfirmationPrompt: ArrivalConfirmationPrompt? = null,
    val completedTripSynopsis: TripSynopsisReport? = null,
)

object GuidanceState {
    @Volatile
    var appSessionStartElapsedMs: Long = SystemClock.elapsedRealtime()
        private set

    @Volatile
    var lastNavigationStartElapsedMs: Long = 0L
        private set

    @Volatile
    var lastServiceLocationFixElapsedMs: Long = 0L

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

    fun setCarProjectionSurfaceActive(active: Boolean) {
        if (snapshot.carProjectionSurfaceActive != active) {
            publish(snapshot.copy(carProjectionSurfaceActive = active))
        }
    }

    private fun buildBenchmarksFromCandidates(
        chosenPlan: RoutePlan,
        candidateRoutes: List<RoutePlan>,
    ): List<SuggestedRouteBenchmark> {
        val pool = if (candidateRoutes.isNotEmpty()) candidateRoutes else listOf(chosenPlan)
        val letters = listOf("A", "B", "C", "D", "E")
        return pool.take(5).mapIndexed { idx, r ->
            val slot = "Route ${letters.getOrElse(idx) { "${idx + 1}" }}"
            val roadShort = r.summaryRoad.trim().ifBlank { r.routeBadge.trim() }
            val step = (r.geometry.size / 60).coerceAtLeast(1)
            val sampled = buildList {
                for (i in r.geometry.indices step step) add(r.geometry[i])
                r.geometry.lastOrNull()?.let { last ->
                    if (isEmpty() || last != last()) add(last)
                }
            }
            val selectedMatch = r === chosenPlan || (
                kotlin.math.abs(r.distanceMeters - chosenPlan.distanceMeters) < 40.0 &&
                    kotlin.math.abs(r.effectiveDurationSeconds - chosenPlan.effectiveDurationSeconds) < 20.0 &&
                    r.summaryRoad == chosenPlan.summaryRoad
                )
            SuggestedRouteBenchmark(
                slotCode = slot,
                summaryLabel = roadShort,
                estimatedDurationSeconds = r.effectiveDurationSeconds.toLong().coerceAtLeast(30L),
                distanceMeters = r.distanceMeters.coerceAtLeast(10.0),
                isInitiallySelected = selectedMatch,
                sampledGeometry = sampled,
            )
        }
    }

    fun start(
        plan: RoutePlan,
        origin: RoutePoint? = snapshot.currentLocation,
        showDoaBanner: Boolean = false,
        musafirModeId: String = snapshot.musafirModeId,
        keepRerouteNotice: MandatoryRerouteNotice? = null,
        candidateRoutes: List<RoutePlan> = emptyList(),
        isMidDriveReroute: Boolean = false,
    ) {
        if (!isMidDriveReroute) {
            lastNavigationStartElapsedMs = SystemClock.elapsedRealtime()
        }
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
        val initialRoad = plan.steps.getOrNull(initialStep)?.road.orEmpty()
        val initialSpeedInfo = RoadSpeedLimitRepository.resolveSpeedLimitNonBlocking(origin, initialRoad, initialBearing)

        val lockedBenchmarks = if (isMidDriveReroute && snapshot.initialSuggestedBenchmarks.isNotEmpty()) {
            snapshot.initialSuggestedBenchmarks
        } else {
            buildBenchmarksFromCandidates(plan, candidateRoutes)
        }

        if (!isMidDriveReroute) {
            HabitualRouteManager.startTrackingDriveSession(
                origin = origin ?: plan.geometry.firstOrNull(),
                destination = NavigationDestination(plan.destinationName, plan.destination.latitude, plan.destination.longitude),
                initialBenchmarks = lockedBenchmarks,
            )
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
                currentSpeedLimitKmh = initialSpeedInfo.limitKmh,
                currentSpeedLimitVerified = initialSpeedInfo.isVerified,
                currentSpeedLimitEstimated = false,
                currentSpeedLimitRoadLabel = initialSpeedInfo.roadLabel,
                activeSlowZoneBadge = initialSpeedInfo.slowZoneBadge,
                suddenDecelerationAlert = null,
                uiDarkMode = snapshot.uiDarkMode,
                isOverSpeedLimit = false,
                remainingDistanceMeters = plan.distanceMeters,
                remainingDurationSeconds = plan.effectiveDurationSeconds.toLong(),
                traveledFraction = 0f,
                liveTrafficGrade = plan.trafficGrade,
                liveTrafficOverlayOn = snapshot.liveTrafficOverlayOn,
                mapTheme = snapshot.mapTheme,
                routeProfile = snapshot.routeProfile,
                carProjectionSurfaceActive = snapshot.carProjectionSurfaceActive,
                audioMode = snapshot.audioMode,
                voiceMuted = snapshot.audioMode == NavAudioMode.SILENT,
                doaBannerActive = showDoaBanner,
                musafirModeId = musafirModeId,
                mandatoryRerouteNotice = keepRerouteNotice,
                approachingSafetyAlert = null,
                safetyVerificationPrompt = null,
                highSpeedJamAlert = snapshot.highSpeedJamAlert,
                initialSuggestedBenchmarks = lockedBenchmarks,
                arrivalConfirmationPrompt = null,
                completedTripSynopsis = null,
            )
        )
    }

    fun publishAdvisoryRerouteNotice(notice: MandatoryRerouteNotice) {
        if (!snapshot.active) return
        publish(snapshot.copy(mandatoryRerouteNotice = notice))
    }

    fun setApproachingSafetyAlert(banner: ApproachingSafetyAlertBanner?) {
        if (snapshot.approachingSafetyAlert != banner) {
            publish(snapshot.copy(approachingSafetyAlert = banner))
        }
    }

    fun promptSafetyVerification(prompt: SafetyVerificationPrompt?) {
        if (snapshot.safetyVerificationPrompt != prompt) {
            publish(snapshot.copy(safetyVerificationPrompt = prompt))
        }
    }

    fun dismissSafetyVerification() {
        if (snapshot.safetyVerificationPrompt != null) {
            publish(snapshot.copy(safetyVerificationPrompt = null))
        }
    }

    fun promptArrivalConfirmation(prompt: ArrivalConfirmationPrompt) {
        val cur = snapshot
        if (!cur.active || cur.arrivalConfirmationPrompt != null) return
        publish(cur.copy(arrivalConfirmationPrompt = prompt))
    }

    fun confirmArrivalAndShowSynopsis(overrideSynopsis: TripSynopsisReport? = null) {
        val cur = snapshot
        val synopsis = overrideSynopsis ?: cur.arrivalConfirmationPrompt?.preparedSynopsis ?: return
        DoaKenderaanManager.stopActivePlayback()
        publish(
            GuidanceSnapshot(
                route = cur.route,
                active = false,
                currentLocation = cur.currentLocation,
                bearingDegrees = cur.bearingDegrees,
                currentSpeedLimitKmh = cur.currentSpeedLimitKmh,
                currentSpeedLimitVerified = cur.currentSpeedLimitVerified,
                currentSpeedLimitEstimated = false,
                currentSpeedLimitRoadLabel = cur.currentSpeedLimitRoadLabel,
                uiDarkMode = cur.uiDarkMode,
                liveTrafficOverlayOn = cur.liveTrafficOverlayOn,
                mapTheme = cur.mapTheme,
                routeProfile = cur.routeProfile,
                carProjectionSurfaceActive = cur.carProjectionSurfaceActive,
                audioMode = cur.audioMode,
                voiceMuted = cur.audioMode == NavAudioMode.SILENT,
                doaBannerActive = false,
                musafirModeId = cur.musafirModeId,
                mandatoryRerouteNotice = null,
                approachingSafetyAlert = null,
                safetyVerificationPrompt = null,
                highSpeedJamAlert = null,
                initialSuggestedBenchmarks = emptyList(),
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
            isMidDriveReroute = true,
        )
    }

    fun triggerHighSpeedJamAlert(alert: HighSpeedJamAlert?) {
        publish(snapshot.copy(highSpeedJamAlert = alert))
    }

    fun setGpsSignalLost(lost: Boolean) {
        if (snapshot.gpsSignalLost != lost) {
            publish(snapshot.copy(gpsSignalLost = lost))
        }
    }

    fun setSilentRerouteBanner(text: String?) {
        if (snapshot.silentRerouteBanner != text) {
            publish(snapshot.copy(silentRerouteBanner = text))
        }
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

    private const val AUDIO_PREFS = "user_settings"
    private const val KEY_NAV_AUDIO_MODE = "nav_audio_mode"
    private const val KEY_MAP_THEME = "map_visual_theme"
    private const val KEY_ROUTE_PROFILE = "malaysia_route_profile"
    private const val KEY_UI_DARK_MODE = "app_ui_dark_mode"

    fun initAudioMode(context: Context): NavAudioMode {
        val prefs = context.applicationContext.getSharedPreferences(AUDIO_PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_NAV_AUDIO_MODE, NavAudioMode.FULL.id)
        val savedTheme = MapVisualTheme.fromId(prefs.getString(KEY_MAP_THEME, MapVisualTheme.AUTO_DAY_NIGHT.id))
        val savedProfile = MalaysiaRouteProfile.fromId(prefs.getString(KEY_ROUTE_PROFILE, MalaysiaRouteProfile.PRACTICAL_FAST.id))
        val savedDark = AppUiDarkMode.fromId(prefs.getString(KEY_UI_DARK_MODE, AppUiDarkMode.AUTO_NIGHT.id))
        val mode = NavAudioMode.fromId(saved)
        publish(
            snapshot.copy(
                audioMode = mode,
                voiceMuted = mode == NavAudioMode.SILENT,
                mapTheme = savedTheme,
                routeProfile = savedProfile,
                uiDarkMode = savedDark,
            )
        )
        return mode
    }

    fun setUiDarkMode(darkMode: AppUiDarkMode, context: Context? = null) {
        context?.applicationContext
            ?.getSharedPreferences(AUDIO_PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_UI_DARK_MODE, darkMode.id)
            ?.apply()
        val syncedMapTheme = when (darkMode) {
            AppUiDarkMode.ALWAYS_DARK -> MapVisualTheme.VELA_NIGHT
            AppUiDarkMode.ALWAYS_LIGHT -> if (snapshot.mapTheme == MapVisualTheme.VELA_NIGHT) MapVisualTheme.VELA_DAY else snapshot.mapTheme
            AppUiDarkMode.AUTO_NIGHT -> MapVisualTheme.AUTO_DAY_NIGHT
        }
        if (syncedMapTheme != snapshot.mapTheme) {
            context?.applicationContext
                ?.getSharedPreferences(AUDIO_PREFS, Context.MODE_PRIVATE)
                ?.edit()
                ?.putString(KEY_MAP_THEME, syncedMapTheme.id)
                ?.apply()
        }
        publish(snapshot.copy(uiDarkMode = darkMode, mapTheme = syncedMapTheme))
    }

    fun cycleUiDarkMode(context: Context? = null): AppUiDarkMode {
        val next = snapshot.uiDarkMode.nextMode()
        setUiDarkMode(next, context)
        return next
    }

    fun setRouteProfile(profile: MalaysiaRouteProfile, context: Context? = null) {
        context?.applicationContext
            ?.getSharedPreferences(AUDIO_PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_ROUTE_PROFILE, profile.id)
            ?.apply()
        if (snapshot.routeProfile != profile) {
            publish(snapshot.copy(routeProfile = profile))
        }
    }

    fun cycleRouteProfile(context: Context? = null): MalaysiaRouteProfile {
        val next = snapshot.routeProfile.nextProfile()
        setRouteProfile(next, context)
        return next
    }

    fun setMapTheme(theme: MapVisualTheme, context: Context? = null) {
        context?.applicationContext
            ?.getSharedPreferences(AUDIO_PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_MAP_THEME, theme.id)
            ?.apply()
        if (snapshot.mapTheme != theme) {
            publish(snapshot.copy(mapTheme = theme))
        }
    }

    fun cycleMapTheme(context: Context? = null): MapVisualTheme {
        val next = snapshot.mapTheme.nextTheme()
        setMapTheme(next, context)
        return next
    }

    fun setAudioMode(mode: NavAudioMode, context: Context? = null) {
        context?.applicationContext
            ?.getSharedPreferences(AUDIO_PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_NAV_AUDIO_MODE, mode.id)
            ?.apply()
        if (snapshot.audioMode != mode || snapshot.voiceMuted != (mode == NavAudioMode.SILENT)) {
            publish(snapshot.copy(audioMode = mode, voiceMuted = mode == NavAudioMode.SILENT))
        }
    }

    fun cycleAudioMode(context: Context? = null): NavAudioMode {
        val next = snapshot.audioMode.nextMode()
        setAudioMode(next, context)
        return next
    }

    fun toggleVoiceMute() {
        cycleAudioMode(null)
    }

    fun stop() {
        DoaKenderaanManager.stopActivePlayback()
        publish(
            GuidanceSnapshot(
                route = snapshot.route,
                active = false,
                currentLocation = snapshot.currentLocation,
                bearingDegrees = snapshot.bearingDegrees,
                currentSpeedLimitKmh = snapshot.currentSpeedLimitKmh,
                currentSpeedLimitVerified = snapshot.currentSpeedLimitVerified,
                currentSpeedLimitEstimated = false,
                currentSpeedLimitRoadLabel = snapshot.currentSpeedLimitRoadLabel,
                uiDarkMode = snapshot.uiDarkMode,
                liveTrafficOverlayOn = snapshot.liveTrafficOverlayOn,
                mapTheme = snapshot.mapTheme,
                routeProfile = snapshot.routeProfile,
                carProjectionSurfaceActive = snapshot.carProjectionSurfaceActive,
                audioMode = snapshot.audioMode,
                voiceMuted = snapshot.audioMode == NavAudioMode.SILENT,
                doaBannerActive = false,
                musafirModeId = snapshot.musafirModeId,
                mandatoryRerouteNotice = null,
                approachingSafetyAlert = null,
                safetyVerificationPrompt = null,
                highSpeedJamAlert = null,
                initialSuggestedBenchmarks = emptyList(),
                arrivalConfirmationPrompt = null,
                completedTripSynopsis = snapshot.completedTripSynopsis,
            )
        )
    }
}
