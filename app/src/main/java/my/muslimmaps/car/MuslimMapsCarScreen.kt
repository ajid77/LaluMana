package my.muslimmaps.car

import android.content.Intent
import android.os.Handler
import android.os.Looper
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
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import my.muslimmaps.navigation.GuidanceSnapshot
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.NavigationTrackingService
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Skrin navigasi utama Android Auto untuk LaluMana.
 * Mematuhi kekangan ActionsConstraints.ACTIONS_CONSTRAINTS_NAVIGATION (maks 4 butang, maks 1 tajuk teks).
 */
internal class MuslimMapsCarScreen(carContext: CarContext) : Screen(carContext) {
    private val mapRenderer = CarMapRenderer(carContext)
    private var navReported = false
    private var snapshot = GuidanceState.snapshot
    private val mainHandler = Handler(Looper.getMainLooper())
    private val navManager by lazy { carContext.getCarService(NavigationManager::class.java) }

    private val observer: (GuidanceSnapshot) -> Unit = { update ->
        snapshot = update
        mainHandler.post {
            if (update.active && !navReported) {
                navManager.navigationStarted()
                navReported = true
            } else if (!update.active && navReported) {
                navManager.navigationEnded()
                navReported = false
            }
            mapRenderer.renderSnapshot(update)
            invalidate()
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
                navManager.setNavigationManagerCallback(object : NavigationManagerCallback {
                    override fun onStopNavigation() {
                        stopNavigation()
                    }

                    override fun onAutoDriveEnabled() {
                        CarToast.makeText(carContext, "Auto-drive aktif", CarToast.LENGTH_SHORT).show()
                    }
                })
                GuidanceState.observe(observer)
            }

            override fun onStop(owner: LifecycleOwner) {
                GuidanceState.remove(observer)
                if (navReported && !GuidanceState.snapshot.active) {
                    navManager.navigationEnded()
                    navReported = false
                }
                navManager.clearNavigationManagerCallback()
            }

            override fun onDestroy(owner: LifecycleOwner) {
                if (navReported) {
                    navManager.navigationEnded()
                    navReported = false
                }
                mapRenderer.detachAndDestroy()
            }
        })
    }

    override fun onGetTemplate(): NavigationTemplate {
        // NavigationTemplate membenarkan maksimum 4 tindakan dan HANYA 1 tindakan bertajuk teks (custom title).
        val actionStripBuilder = ActionStrip.Builder()
        if (!snapshot.active) {
            // Mod memandu bebas: "Masjid" (1 teks), Waktu Solat (ikon), Suara (ikon)
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Masjid")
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
            actionStripBuilder.addAction(buildVoiceToggleAction())
        } else {
            // Mod navigasi aktif: Masjid (ikon), Waktu Solat (ikon), Suara (ikon), "Tamat" (1 teks merah)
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
            actionStripBuilder.addAction(buildVoiceToggleAction())
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Tamat")
                    .setBackgroundColor(CarColor.RED)
                    .setOnClickListener { stopNavigation() }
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
                        .setIcon(CarIconFactory.symbolIcon("−"))
                        .setOnClickListener { mapRenderer.adjustZoom(-1.0) }
                        .build()
                )
                .apply {
                    if (mapRenderer.isPanMode) {
                        addAction(
                            Action.Builder()
                                .setIcon(CarIconFactory.symbolIcon("◎"))
                                .setOnClickListener {
                                    mapRenderer.isPanMode = false
                                    mapRenderer.renderSnapshot(snapshot)
                                    invalidate()
                                }
                                .build()
                        )
                    }
                }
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
                .setCurrentStep(step, formatCarDistance(snapshot.distanceToNextMeters.toDouble()))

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
                route.durationSeconds.toLong()
            }

            if (remMeters > 0.0) {
                val etaMillis = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(remSeconds.coerceAtLeast(0L))
                val estimateBuilder = TravelEstimate.Builder(
                    formatCarDistance(remMeters),
                    DateTimeWithZone.create(etaMillis, TimeZone.getDefault())
                )
                    .setRemainingTimeSeconds(remSeconds.coerceAtLeast(0L))
                    .setRemainingTimeColor(CarColor.GREEN)

                // setTripText memerlukan Car API Level 5+
                if (carContext.carAppApiLevel >= 5 && route.destinationName.isNotBlank()) {
                    estimateBuilder.setTripText(CarText.create(route.destinationName))
                }
                builder.setDestinationTravelEstimate(estimateBuilder.build())
            }
        }
        return builder.build()
    }

    private fun buildVoiceToggleAction(): Action =
        Action.Builder()
            .setIcon(if (snapshot.voiceMuted) CarIconFactory.voiceMutedIcon else CarIconFactory.voiceOnIcon)
            .setOnClickListener {
                GuidanceState.toggleVoiceMute()
                val msg = if (GuidanceState.snapshot.voiceMuted) "Suara dimatikan" else "Suara diaktifkan"
                CarToast.makeText(carContext, msg, CarToast.LENGTH_SHORT).show()
            }
            .build()

    private fun stopNavigation() {
        GuidanceState.stop()
        carContext.stopService(Intent(carContext, NavigationTrackingService::class.java))
    }

    private fun formatCarDistance(meters: Double): Distance {
        val safe = meters.coerceAtLeast(0.0)
        return when {
            safe >= 10_000.0 -> Distance.create(safe / 1000.0, Distance.UNIT_KILOMETERS)
            safe >= 1_000.0 -> Distance.create(safe / 1000.0, Distance.UNIT_KILOMETERS_P1)
            else -> {
                val rounded = ((safe / 10.0).toInt() * 10).coerceAtLeast(10).toDouble()
                Distance.create(rounded, Distance.UNIT_METERS)
            }
        }
    }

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
