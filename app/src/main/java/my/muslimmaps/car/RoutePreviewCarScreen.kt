package my.muslimmaps.car

import android.content.Context
import android.content.Intent
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.HabitualRouteManager
import my.muslimmaps.navigation.LiveTrafficGrade
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.OsrmRoutingRepository
import my.muslimmaps.navigation.RoutePlan
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.prayer.JakimPrayerTimesRepository
import my.muslimmaps.prayer.JakimZoneCatalog
import my.muslimmaps.prayer.JakimZoneResolver
import my.muslimmaps.prayer.JourneyPrayerAdvice
import my.muslimmaps.prayer.MusafirPrayerMode
import my.muslimmaps.prayer.MusafirTravelPrefs
import my.muslimmaps.prayer.PrayerJourneyPlanner
import my.muslimmaps.prayer.PrayerScheduleHelper
import java.time.ZonedDateTime
import java.util.Locale

internal class RoutePreviewCarScreen(
    carContext: CarContext,
    private val mapRenderer: CarMapRenderer,
    private val destination: NavigationDestination,
) : Screen(carContext) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val routingRepo = OsrmRoutingRepository()
    private val zones by lazy { JakimZoneCatalog.read(carContext) }
    private val zoneResolver by lazy { JakimZoneResolver(carContext) }
    private val prayerRepo by lazy { JakimPrayerTimesRepository(carContext.applicationContext) }
    private val mosqueRepo by lazy { NearbyPrayerPlacesRepository(carContext) }
    private val prefs by lazy { carContext.getSharedPreferences("user_settings", Context.MODE_PRIVATE) }

    private var loading = true
    private var errorText: String? = null
    private var baseDirectRoutes: List<RoutePlan> = emptyList()
    private var combinedRoutes: List<RoutePlan> = emptyList()
    private var advice: JourneyPrayerAdvice? = null
    private var musafirMode: MusafirPrayerMode = MusafirPrayerMode.fromId(
        prefs.getString("musafir_prayer_mode", MusafirPrayerMode.MUKIM_TAMAM.id)
    )

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (!GuidanceState.snapshot.active) {
                    mapRenderer.clearRoutePreview()
                }
                scope.cancel()
            }
        })
        loadRoutes()
    }

    private fun loadRoutes() {
        loading = true
        errorText = null
        invalidate()

        val origin = mapRenderer.resolveLiveOrFallbackLocation()
        if (origin == null) {
            loading = false
            errorText = "Menunggu isyarat GPS semasa anda..."
            invalidate()
            return
        }

        scope.launch {
            runCatching {
                val destPt = RoutePoint(destination.latitude, destination.longitude)
                val habitualCorridor = HabitualRouteManager.findMatchingCorridor(carContext, origin, destPt)
                val direct = withContext(Dispatchers.IO) {
                    val standard = routingRepo.routes(
                        start = origin,
                        end = destPt,
                        destinationName = destination.name,
                        profile = GuidanceState.snapshot.routeProfile,
                    )
                    val habitualPlan = habitualCorridor?.let {
                        HabitualRouteManager.buildHabitualBypassRoutePlan(it, origin, destination, routingRepo)
                    }
                    if (habitualPlan != null) listOf(habitualPlan) + standard else standard
                }
                if (direct.isEmpty()) error("Tiada laluan pemanduan ditemui.")
                baseDirectRoutes = direct
                rebuildWithFiqh(origin, direct)
            }.onFailure { err ->
                loading = false
                errorText = err.localizedMessage ?: "Gagal mengira laluan."
                invalidate()
            }
        }
    }

    private suspend fun rebuildWithFiqh(origin: RoutePoint, direct: List<RoutePlan>) {
        val thresholdKm = prefs.getInt("musafir_threshold_km", 81).coerceIn(40, 300)
        val manualOverride = prefs.getBoolean("manual_musafir_override", false)
        val optInMusafir = MusafirTravelPrefs.isMusafirEnabled(carContext)
        val evaluated = runCatching {
            PrayerJourneyPlanner.evaluateJourney(
                origin = origin,
                destination = destination,
                fastestRoute = direct.first(),
                selectedMode = musafirMode,
                manualMusafirOverride = manualOverride,
                musafirOptInForEligibleDistance = optInMusafir,
                musafirThresholdKm = thresholdKm,
                now = ZonedDateTime.now(PrayerScheduleHelper.MALAYSIA_ZONE),
                zones = zones,
                zoneResolver = zoneResolver,
                prayerRepo = prayerRepo,
                mosqueRepo = mosqueRepo,
                routingRepo = routingRepo,
            )
        }.getOrNull()

        advice = evaluated
        val prayerPlan = evaluated?.recommendedPrayerRoute
        combinedRoutes = buildList {
            if (prayerPlan != null) {
                add(direct.first())
                add(prayerPlan)
                addAll(direct.drop(1))
            } else {
                addAll(direct)
            }
        }.take(carContext.safeListLimit(6))

        combinedRoutes.firstOrNull()?.let { firstPlan ->
            mapRenderer.showRoutePreviewOnMap(firstPlan, origin)
        }
        loading = false
        invalidate()
    }

    private fun cycleFiqhMode() {
        val canUseMusafirOption = (advice?.isTwoMarhalah == true) || prefs.getBoolean("manual_musafir_override", false)
        if (!canUseMusafirOption) {
            runCatching {
                CarToast.makeText(
                    carContext,
                    "Jarak belum cukup had Musafir - Solat Tamam (Qasar tidak diaktifkan).",
                    CarToast.LENGTH_LONG,
                ).show()
            }
            return
        }
        val currentlyOptIn = MusafirTravelPrefs.isMusafirEnabled(carContext)
        val nextMode: MusafirPrayerMode
        if (!currentlyOptIn) {
            MusafirTravelPrefs.setMusafirEnabled(carContext, true)
            nextMode = MusafirPrayerMode.JAMAK_TAKDIM
        } else {
            nextMode = when (musafirMode) {
                MusafirPrayerMode.MUKIM_TAMAM -> MusafirPrayerMode.JAMAK_TAKDIM
                MusafirPrayerMode.JAMAK_TAKDIM -> MusafirPrayerMode.JAMAK_TAKHIR
                MusafirPrayerMode.JAMAK_TAKHIR -> MusafirPrayerMode.SOLAT_BIASA
                MusafirPrayerMode.SOLAT_BIASA -> MusafirPrayerMode.MUKIM_TAMAM
            }
            if (nextMode == MusafirPrayerMode.MUKIM_TAMAM) {
                MusafirTravelPrefs.setMusafirEnabled(carContext, false)
            }
        }
        musafirMode = nextMode
        prefs.edit().putString("musafir_prayer_mode", nextMode.id).apply()
        GuidanceState.setMusafirMode(nextMode.id)
        runCatching {
            CarToast.makeText(carContext, "Mod Solat: ${nextMode.shortTitle}", CarToast.LENGTH_SHORT).show()
        }
        val origin = mapRenderer.resolveLiveOrFallbackLocation()
        if (origin != null && baseDirectRoutes.isNotEmpty()) {
            loading = true
            invalidate()
            scope.launch { rebuildWithFiqh(origin, baseDirectRoutes) }
        } else {
            invalidate()
        }
    }

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        screen = this,
        fallbackTitle = "Laluan ke ${destination.name}",
    ) {
        val actionStrip = ActionStrip.Builder()
            .apply {
                combinedRoutes.firstOrNull()?.let { topPlan ->
                    addAction(
                        Action.Builder()
                            .setTitle("Mula")
                            .setOnClickListener { startNavigationWithPlan(topPlan) }
                            .build()
                    )
                }
            }
            .addAction(
                Action.Builder()
                    .setIcon(CarIconFactory.mosqueIcon)
                    .setOnClickListener { cycleFiqhMode() }
                    .build()
            )
            .build()

        val title = advice?.headlineBadge?.let { "${destination.name} | $it" }
            ?: "Laluan ke ${destination.name}"

        val builder = ListTemplate.Builder()
            .setTitle(title)
            .setHeaderAction(Action.BACK)
            .setActionStrip(actionStrip)

        if (loading) {
            return@safeScreenTemplate builder.setLoading(true).build()
        }

        val maxRows = carContext.safeListLimit(6)
        val listBuilder = ItemList.Builder()
        if (errorText != null || combinedRoutes.isEmpty()) {
            listBuilder.setNoItemsMessage(errorText ?: "Tiada pilihan laluan tersedia.")
        } else {
            val routeSlots = (maxRows - 1).coerceAtLeast(3)
            for (plan in combinedRoutes.take(routeSlots)) {
                val durText = formatMinutesDuration(plan.effectiveDurationSeconds)
                val distText = formatKm(plan.distanceMeters)
                val trafficText = when (plan.trafficGrade) {
                    LiveTrafficGrade.HEAVY -> "Sesak"
                    LiveTrafficGrade.MODERATE -> "Sederhana"
                    LiveTrafficGrade.LIGHT -> "Lancar"
                    null -> ""
                }
                val roadPart = plan.summaryRoad.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                val titleLine = "${plan.routeBadge}$roadPart"
                val detailLine = listOfNotNull(
                    "$durText | $distText",
                    trafficText.takeIf { it.isNotBlank() },
                    plan.prayerStopDetail?.takeIf { it.isNotBlank() },
                ).joinToString(" | ")

                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(titleLine)
                        .addText(detailLine)
                        .apply {
                            if (plan.isPrayerStopRoute) {
                                setImage(CarIconFactory.mosqueIcon, Row.IMAGE_TYPE_ICON)
                            }
                        }
                        .setOnClickListener { startNavigationWithPlan(plan) }
                        .build()
                )
            }
            if (routeSlots < maxRows) {
                val activeAdvice = advice
                val activeDisplayTitle = when {
                    activeAdvice?.isMusafirActive == true -> "Mod Musafir: ${activeAdvice.activeMode.shortTitle} (Ketik tukar/OFF)"
                    activeAdvice?.isTwoMarhalah == true -> "Solat Tamam (Ketik untuk aktifkan pilihan Musafir/Qasar)"
                    else -> "Mod Mukim: Solat Tamam Penuh (Tiada Qasar)"
                }
                val fiqhNote = activeAdvice?.fiqhGuidanceText?.take(90) ?: musafirMode.subtitle
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(activeDisplayTitle)
                        .addText(fiqhNote)
                        .setImage(CarIconFactory.prayerClockIcon, Row.IMAGE_TYPE_ICON)
                        .setOnClickListener { cycleFiqhMode() }
                        .build()
                )
            }
        }

        builder.setSingleList(listBuilder.build()).build()
    }

    private fun startNavigationWithPlan(plan: RoutePlan) {
        val origin = mapRenderer.resolveLiveOrFallbackLocation() ?: plan.geometry.firstOrNull()
        if (origin == null) {
            CarToast.makeText(carContext, "Menunggu isyarat GPS...", CarToast.LENGTH_SHORT).show()
            return
        }
        mapRenderer.clearMosquePins()
        mapRenderer.clearRoutePreview()
        CarInProcessNavigator.resetForNewDrive()
        val playDoa = DoaKenderaanManager.evaluateAndConsumeTrigger(carContext, plan.distanceMeters)
        runCatching {
            carContext.getCarService(NavigationManager::class.java).navigationStarted()
        }
        GuidanceState.start(
            plan = plan,
            origin = origin,
            showDoaBanner = playDoa,
            musafirModeId = musafirMode.id,
            candidateRoutes = combinedRoutes.ifEmpty { baseDirectRoutes },
        )
        runCatching {
            ContextCompat.startForegroundService(
                carContext,
                Intent(carContext, NavigationTrackingService::class.java)
                    .putExtra(NavigationTrackingService.EXTRA_PLAY_DOA, playDoa),
            )
        }.onFailure {
            if (playDoa) {
                CarInProcessNavigator.playDoaFromCarContext(carContext)
            }
        }
        mapRenderer.recenterOnDriver()
        screenManager.popToRoot()
    }

    private fun formatMinutesDuration(seconds: Double): String {
        val totalMin = (seconds / 60.0).toInt().coerceAtLeast(1)
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "${h}j ${m}m" else "$m min"
    }

    private fun formatKm(meters: Double): String =
        if (meters >= 1000.0) String.format(Locale.US, "%.1f km", meters / 1000.0) else "${meters.toInt()} m"
}
