package my.muslimmaps.car

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.car.app.model.CarIcon
import androidx.core.graphics.drawable.IconCompat
import my.muslimmaps.navigation.TripSynopsisReport
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarText
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.model.Distance
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.Destination
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.car.app.navigation.model.Trip
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.LiveTrafficGrade
import my.muslimmaps.navigation.NavAudioMode
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.RoutePoint
import java.util.TimeZone
import java.util.concurrent.TimeUnit

internal class MuslimMapsCarScreen(carContext: CarContext) : Screen(carContext) {
    private val mapRenderer = CarMapRenderer(carContext)
    private var navReported = false
    private var lastTripKey = ""
    private var lastTripUpdateMs = 0L
    private var lastToastedJamId = 0L
    private var lastToastedSafetyId = ""
    private var lastVerifyPromptId = ""
    private var lastHandledRerouteId = 0L
    private var lastGpsLostShown = false
    private var lastSilentRerouteText: String? = null
    private var arrivalPromptShown = false
    private var lastShownSynopsisRef: TripSynopsisReport? = null
    private val belumLagiCarIcon: CarIcon by lazy { buildBelumLagiBadgeIcon() }
    private var snapshot = GuidanceState.snapshot
    private val mainHandler = Handler(Looper.getMainLooper())
    private val navManager by lazy { carContext.getCarService(NavigationManager::class.java) }

    private val observer: (GuidanceSnapshot) -> Unit = { update ->
        snapshot = update
        mainHandler.post {
            if (update.active && !navReported) {
                runCatching { navManager.navigationStarted() }
                navReported = true
                lastTripKey = ""
            } else if (!update.active && navReported) {
                runCatching { navManager.navigationEnded() }
                navReported = false
                lastTripKey = ""
                arrivalPromptShown = false
            }

            if (update.gpsSignalLost && !lastGpsLostShown) {
                lastGpsLostShown = true
                CarToast.makeText(carContext, "Signal GPS tidak dapat dikesan", CarToast.LENGTH_LONG).show()
            } else if (!update.gpsSignalLost) {
                lastGpsLostShown = false
            }

            if (update.silentRerouteBanner != null && update.silentRerouteBanner != lastSilentRerouteText) {
                lastSilentRerouteText = update.silentRerouteBanner
                CarToast.makeText(carContext, update.silentRerouteBanner, CarToast.LENGTH_SHORT).show()
            } else if (update.silentRerouteBanner == null) {
                lastSilentRerouteText = null
            }

            update.approachingSafetyAlert?.let { banner ->
                if (banner.alert.id != lastToastedSafetyId && banner.distanceAheadMeters <= 650) {
                    lastToastedSafetyId = banner.alert.id
                    val lim = banner.alert.speedLimitKmh?.let { " ($it km/j)" }.orEmpty()
                    runCatching {
                        CarToast.makeText(
                            carContext,
                            "${banner.alert.category.shortBadge}: ${banner.alert.title}$lim - ${banner.distanceAheadMeters}m",
                            CarToast.LENGTH_LONG,
                        ).show()
                    }
                }
            }

            update.safetyVerificationPrompt?.let { vp ->
                if (vp.alert.id != lastVerifyPromptId && screenManager.top === this && update.arrivalConfirmationPrompt == null) {
                    lastVerifyPromptId = vp.alert.id
                    runCatching {
                        screenManager.push(SafetyVerifyCarScreen(carContext, vp.alert) { })
                    }
                }
            }

            update.highSpeedJamAlert?.let { jam ->
                if (jam.id != lastToastedJamId) {
                    lastToastedJamId = jam.id
                    CarToast.makeText(carContext, "(!) AMARAN: KESESAKAN TERUK ${jam.distanceAheadMeters}m DI HADAPAN!", CarToast.LENGTH_LONG).show()
                }
            }

            update.mandatoryRerouteNotice?.let { notice ->
                if (notice.id != lastHandledRerouteId && screenManager.top === this) {
                    lastHandledRerouteId = notice.id
                    CarToast.makeText(carContext, notice.reasonTitle, CarToast.LENGTH_LONG).show()
                    screenManager.push(
                        RerouteChoiceCarScreen(carContext, notice) {
                            lastHandledRerouteId = notice.id
                        }
                    )
                }
            }

            if (update.arrivalConfirmationPrompt != null) {
                if (!arrivalPromptShown) {
                    arrivalPromptShown = true
                }
            } else {
                arrivalPromptShown = false
            }

            val doneSyn = update.completedTripSynopsis
            if (doneSyn != null && doneSyn !== lastShownSynopsisRef && screenManager.top === this) {
                lastShownSynopsisRef = doneSyn
                runCatching {
                    screenManager.push(TripSynopsisCarScreen(carContext, doneSyn) { })
                }
            } else if (doneSyn == null) {
                lastShownSynopsisRef = null
            }

            mapRenderer.renderSnapshot(update)
            if (screenManager.top === this) {
                invalidate()
            }
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                mapRenderer.attach()
            }

            override fun onStart(owner: LifecycleOwner) {
                mapRenderer.startPassiveLocationIfPermitted()
                mapRenderer.clearMosquePins()
                mapRenderer.refreshHazardPins()
                runCatching {
                    navManager.setNavigationManagerCallback(object : NavigationManagerCallback {
                        override fun onStopNavigation() {
                            if (SystemClock.elapsedRealtime() - GuidanceState.lastNavigationStartElapsedMs < 2_200L) {
                                return
                            }
                            completeJourneyAtCurrentPoint()
                        }

                        override fun onAutoDriveEnabled() {
                            runCatching { CarToast.makeText(carContext, "Auto-drive aktif", CarToast.LENGTH_SHORT).show() }
                        }
                    })
                }
                GuidanceState.observe(observer)
            }

            override fun onStop(owner: LifecycleOwner) {
                GuidanceState.remove(observer)
                if (navReported && !GuidanceState.snapshot.active) {
                    runCatching { navManager.navigationEnded() }
                    navReported = false
                }
                runCatching { navManager.clearNavigationManagerCallback() }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                if (navReported) {
                    runCatching { navManager.navigationEnded() }
                    navReported = false
                }
                mapRenderer.detachAndDestroy()
            }
        })
    }

    fun resolveCurrentCarOrigin(): RoutePoint? = mapRenderer.resolveLiveOrFallbackLocation()

    override fun onGetTemplate(): NavigationTemplate = SafeCarTemplates.safeNavigationTemplate(
        onRetryOrOpenSearch = { screenManager.push(SearchDestinationCarScreen(carContext, mapRenderer)) },
    ) {
        val actionStripBuilder = ActionStrip.Builder()
        if (!snapshot.active) {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setIcon(CarIconFactory.searchIcon)
                    .setTitle("Cari")
                    .setOnClickListener {
                        screenManager.push(SearchDestinationCarScreen(carContext, mapRenderer))
                    }
                    .build()
            )
            actionStripBuilder.addAction(
                Action.Builder()
                    .setIcon(CarIconFactory.mosqueIcon)
                    .setOnClickListener {
                        screenManager.push(NearbyMosquesCarScreen(carContext, mapRenderer))
                    }
                    .build()
            )
            actionStripBuilder.addAction(
                Action.Builder()
                    .setIcon(CarIconFactory.prayerClockIcon)
                    .setOnClickListener {
                        screenManager.push(PrayerTimesCarScreen(carContext, mapRenderer))
                    }
                    .build()
            )
            actionStripBuilder.addAction(
                Action.Builder()
                    .setIcon(CarIconFactory.settingsIcon)
                    .setOnClickListener {
                        screenManager.push(CarSettingsScreen(carContext, mapRenderer))
                    }
                    .build()
            )
        } else {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setIcon(CarIconFactory.warningTriangleIcon)
                    .setOnClickListener {
                        screenManager.push(ReportHazardCarScreen(carContext, mapRenderer))
                    }
                    .build()
            )
            if (snapshot.arrivalConfirmationPrompt != null) {
                actionStripBuilder.addAction(
                    Action.Builder()
                        .setIcon(belumLagiCarIcon)
                        .setOnClickListener {
                            NavigationTrackingService.snoozeArrivalKeepCounting(carContext)
                            CarToast.makeText(carContext, "Belum Lagi — kiraan laluan diteruskan", CarToast.LENGTH_SHORT).show()
                            invalidate()
                        }
                        .build()
                )
            } else {
                actionStripBuilder.addAction(
                    Action.Builder()
                        .setIcon(CarIconFactory.mosqueIcon)
                        .setOnClickListener {
                            screenManager.push(NearbyMosquesCarScreen(carContext, mapRenderer))
                        }
                        .build()
                )
            }
            actionStripBuilder.addAction(buildVoiceToggleAction())
            actionStripBuilder.addAction(
                Action.Builder()
                    .setIcon(CarIconFactory.stopNavIcon)
                    .setTitle("Tamat")
                    .setOnClickListener { completeJourneyAtCurrentPoint() }
                    .build()
            )
        }

        val builder = NavigationTemplate.Builder()
            .setActionStrip(actionStripBuilder.build())

        if (carContext.carAppApiLevel >= 2) {
            val mapActionStrip = ActionStrip.Builder()
                .addAction(Action.PAN)
                .addAction(
                    Action.Builder()
                        .setIcon(CarIconFactory.symbolIcon("+"))
                        .setOnClickListener { mapRenderer.adjustZoom(1.0) }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(CarIconFactory.symbolIcon("-"))
                        .setOnClickListener { mapRenderer.adjustZoom(-1.0) }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(CarIconFactory.recenterIcon)
                        .setOnClickListener {
                            mapRenderer.recenterOnDriver()
                            CarToast.makeText(carContext, "Kembali ke lokasi semasa", CarToast.LENGTH_SHORT).show()
                            invalidate()
                        }
                        .build()
                )
                .build()

            builder.setMapActionStrip(mapActionStrip)
            builder.setPanModeListener { inPan ->
                mapRenderer.isPanMode = inPan
                if (!inPan) mapRenderer.renderSnapshot(snapshot)
                invalidate()
            }
        }

        val route = snapshot.route
        if (snapshot.active && route != null && route.steps.isNotEmpty()) {
            val i = snapshot.stepIndex.coerceIn(route.steps.indices)
            val current = route.steps[i]
            val maneuverType = carManeuver(current.maneuver)
            val stepDistance = formatCarDistance(snapshot.distanceToNextMeters.toDouble())

            val step = Step.Builder()
                .setCue(current.instruction.ifBlank { "Continue straight" })
                .setManeuver(
                    Maneuver.Builder(maneuverType)
                        .setIcon(CarIconFactory.maneuverIcon(maneuverType))
                        .build()
                )
                .apply {
                    current.road.takeIf(String::isNotBlank)?.let(::setRoad)
                }
                .build()

            val info = RoutingInfo.Builder()
                .setCurrentStep(step, stepDistance)

            route.steps.getOrNull(i + 1)?.let { next ->
                val nextType = carManeuver(next.maneuver)
                info.setNextStep(
                    Step.Builder()
                        .setCue(next.instruction.ifBlank { "Next turn" })
                        .setManeuver(
                            Maneuver.Builder(nextType)
                                .setIcon(CarIconFactory.maneuverIcon(nextType))
                                .build()
                        )
                        .build()
                )
            }
            builder.setNavigationInfo(info.build())

            val remMeters = if (snapshot.remainingDistanceMeters > 0.0) {
                snapshot.remainingDistanceMeters
            } else {
                route.distanceMeters
            }
            val remSeconds = if (snapshot.remainingDurationSeconds > 0L) {
                snapshot.remainingDurationSeconds
            } else {
                route.effectiveDurationSeconds.toLong()
            }

            if (remMeters > 0.0) {
                val grade = snapshot.liveTrafficGrade ?: route.trafficGrade
                val timeColor = when (grade) {
                    LiveTrafficGrade.HEAVY -> CarColor.RED
                    LiveTrafficGrade.MODERATE -> CarColor.YELLOW
                    else -> CarColor.GREEN
                }
                val nowWallMs = System.currentTimeMillis()
                val etaMillis = nowWallMs + TimeUnit.SECONDS.toMillis(remSeconds.coerceAtLeast(0L))
                val estimateBuilder = TravelEstimate.Builder(
                    formatCarDistance(remMeters),
                    DateTimeWithZone.create(etaMillis, TimeZone.getDefault())
                )
                    .setRemainingTimeSeconds(remSeconds.coerceAtLeast(0L))
                    .setRemainingTimeColor(timeColor)

                if (carContext.carAppApiLevel >= 5 && route.destinationName.isNotBlank()) {
                    estimateBuilder.setTripText(CarText.create(route.destinationName))
                }
                val destEstimate = estimateBuilder.build()
                builder.setDestinationTravelEstimate(destEstimate)

                val tripKey = "$i|${(snapshot.distanceToNextMeters / 20f).toInt()}|${remSeconds / 30L}"
                val elapsedMs = SystemClock.elapsedRealtime()
                if (navReported && tripKey != lastTripKey && elapsedMs - lastTripUpdateMs >= 1_000L) {
                    lastTripKey = tripKey
                    lastTripUpdateMs = elapsedMs
                    runCatching {
                        val secsToStep = if (remMeters > 1.0) {
                            (remSeconds.toDouble() * (snapshot.distanceToNextMeters.toDouble() / remMeters)).toLong().coerceAtLeast(0L)
                        } else 0L
                        val stepEtaMs = nowWallMs + TimeUnit.SECONDS.toMillis(secsToStep)
                        val stepEstimate = TravelEstimate.Builder(
                            stepDistance,
                            DateTimeWithZone.create(stepEtaMs, TimeZone.getDefault()),
                        ).setRemainingTimeSeconds(secsToStep).build()

                        val trip = Trip.Builder()
                            .addStep(step, stepEstimate)
                            .apply { current.road.takeIf(String::isNotBlank)?.let(::setCurrentRoad) }
                            .addDestination(
                                Destination.Builder()
                                    .setName(route.destinationName.ifBlank { "Destinasi" })
                                    .build(),
                                destEstimate,
                            )
                            .build()
                        navManager.updateTrip(trip)
                    }
                }
            }
        }
        builder.build()
    }

    private fun buildVoiceToggleAction(): Action {
        val icon = when (snapshot.audioMode) {
            NavAudioMode.FULL -> CarIconFactory.voiceOnIcon
            NavAudioMode.ALERTS_ONLY -> CarIconFactory.voiceAlertsOnlyIcon
            NavAudioMode.SILENT -> CarIconFactory.voiceMutedIcon
        }
        return Action.Builder()
            .setIcon(icon)
            .setOnClickListener {
                val nextMode = GuidanceState.cycleAudioMode(carContext)
                CarToast.makeText(
                    carContext,
                    "Audio: ${nextMode.titleMs} (Doa kekal aktif)",
                    CarToast.LENGTH_SHORT,
                ).show()
            }
            .build()
    }

    private fun completeJourneyAtCurrentPoint() {
        val synopsis = NavigationTrackingService.completeActiveJourneyAndBuildSynopsis(
            context = carContext,
            musafirModeId = snapshot.musafirModeId,
        )
        if (synopsis != null) {
            if (lastShownSynopsisRef !== synopsis && screenManager.top === this) {
                lastShownSynopsisRef = synopsis
                runCatching {
                    screenManager.push(TripSynopsisCarScreen(carContext, synopsis) { })
                }
            }
        } else {
            GuidanceState.stop()
            runCatching {
                carContext.startService(
                    Intent(carContext, NavigationTrackingService::class.java)
                        .setAction(NavigationTrackingService.ACTION_STOP_NAVIGATION)
                )
            }
        }
    }

    private fun buildBelumLagiBadgeIcon(): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawRoundRect(
            RectF(3f, 5f, 61f, 59f),
            14f,
            14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(37, 99, 235) },
        )
        canvas.drawRoundRect(
            RectF(3f, 5f, 61f, 59f),
            14f,
            14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 2.8f
            },
        )
        val play = Path().apply {
            moveTo(23f, 14f)
            lineTo(44f, 26f)
            lineTo(23f, 38f)
            close()
        }
        canvas.drawPath(play, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL })
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11.5f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        canvas.drawText("BELUM", 32f, 52f, tp)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun formatCarDistance(meters: Double): Distance = SafeCarTemplates.safeCarDistance(meters)

    private fun carManeuver(modifier: String): Int = when (modifier.lowercase().trim()) {
        "slight left" -> Maneuver.TYPE_TURN_SLIGHT_LEFT
        "left" -> Maneuver.TYPE_TURN_NORMAL_LEFT
        "sharp left" -> Maneuver.TYPE_TURN_SHARP_LEFT
        "slight right" -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
        "right" -> Maneuver.TYPE_TURN_NORMAL_RIGHT
        "sharp right" -> Maneuver.TYPE_TURN_SHARP_RIGHT
        "uturn", "u-turn" -> Maneuver.TYPE_U_TURN_RIGHT
        "roundabout", "rotary" -> Maneuver.TYPE_ROUNDABOUT_ENTER_CW
        "off ramp right" -> Maneuver.TYPE_OFF_RAMP_SLIGHT_RIGHT
        "off ramp", "off ramp left" -> Maneuver.TYPE_OFF_RAMP_SLIGHT_LEFT
        "merge" -> Maneuver.TYPE_MERGE_SIDE_UNSPECIFIED
        "arrive", "destination" -> Maneuver.TYPE_DESTINATION
        "depart" -> Maneuver.TYPE_DEPART
        else -> Maneuver.TYPE_STRAIGHT
    }
}
