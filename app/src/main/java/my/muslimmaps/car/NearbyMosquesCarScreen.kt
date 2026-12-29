package my.muslimmaps.car

import android.content.Intent
import android.location.Location
import android.text.SpannableString
import android.text.Spanned
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarLocation
import androidx.car.app.model.Distance
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.ItemList
import androidx.car.app.model.Metadata
import androidx.car.app.model.Place
import androidx.car.app.navigation.model.PlaceListNavigationTemplate
import androidx.car.app.model.PlaceMarker
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.CarOsrmRouter
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.prayer.PrayerScheduleHelper
import androidx.car.app.navigation.NavigationManager
import my.muslimmaps.prayer.PrayerStatusSummary
import my.muslimmaps.prayer.TimeFormat12h

/**
 * Skrin carian Masjid & Surau terdekat pada Android Auto, lengkap dengan info waktu solat JAKIM semasa.
 */
internal class NearbyMosquesCarScreen(
    carContext: CarContext,
    private val mapRenderer: CarMapRenderer,
) : Screen(carContext) {

    private val placesRepo = NearbyPrayerPlacesRepository(carContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var isLoading = true
    private var errorMessage: String? = null
    private var places: List<NearbyPrayerPlace> = emptyList()
    private var prayerSummary: PrayerStatusSummary? = null
    private var userOrigin: RoutePoint? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                mapRenderer.clearMosquePins()
                scope.cancel()
            }
        })
        loadNearby(forceRefresh = false)
    }

    private fun loadNearby(forceRefresh: Boolean) {
        isLoading = true
        errorMessage = null
        invalidate()

        scope.launch {
            val origin = mapRenderer.resolveLiveOrFallbackLocation()
            if (origin == null) {
                isLoading = false
                errorMessage = "Lokasi GPS belum bersedia. Sila pastikan kebenaran lokasi diaktifkan."
                invalidate()
                return@launch
            }
            userOrigin = origin

            val loc = Location("car").apply {
                latitude = origin.latitude
                longitude = origin.longitude
            }

            val prayerDeferred = async {
                runCatching {
                    PrayerScheduleHelper.resolveForCoordinate(carContext, origin.latitude, origin.longitude)
                }.getOrNull()
            }

            val placesResult = runCatching {
                placesRepo.findNearby(location = loc, radiusMeters = 10_000, forceRefresh = forceRefresh)
            }
            prayerSummary = prayerDeferred.await()

            placesResult.onSuccess { result ->
                places = result.take(carContext.safePlaceListLimit(6))
                isLoading = false
                if (places.isEmpty()) {
                    errorMessage = "Tiada masjid atau surau ditemui dalam radius 10 km."
                } else {
                    mapRenderer.showMosquePins(places, origin)
                }
                invalidate()
            }.onFailure { err ->
                isLoading = false
                errorMessage = "Gagal memuatkan senarai masjid (${err.localizedMessage ?: "Ralat rangkaian"})."
                invalidate()
            }
        }
    }

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(this, "Masjid Terdekat") {
        // PlaceListNavigationTemplate membenarkan maks 2 tindakan & maks 1 tajuk teks
        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle("Segar")
                    .setOnClickListener { loadNearby(forceRefresh = true) }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(CarIconFactory.prayerClockIcon)
                    .setOnClickListener {
                        if (screenManager.stackSize >= 3) screenManager.pop() else screenManager.push(PrayerTimesCarScreen(carContext, mapRenderer))
                    }
                    .build()
            )
            .build()

        val headerTitle = prayerSummary?.let { summary ->
            val name = summary.upcomingName
            val clock = summary.upcomingTime?.let { TimeFormat12h.format(it) }
            if (name != null && clock != null) "Masjid | $name $clock" else "Masjid & Surau Terdekat"
        } ?: "Masjid & Surau Terdekat"

        val builder = PlaceListNavigationTemplate.Builder()
            .setTitle(headerTitle)
            .setHeaderAction(Action.BACK)
            .setActionStrip(actionStrip)

        if (isLoading) {
            return@safeScreenTemplate builder.setLoading(true).build()
        }

        val listBuilder = ItemList.Builder()
        val activeSnap = GuidanceState.snapshot
        val aheadRnr = if (activeSnap.active) activeSnap.upcomingHighwayRnr else null
        var addedSlots = 0
        val maxListSlots = carContext.safePlaceListLimit(6)

        if (aheadRnr != null) {
            val rnrDist = SafeCarTemplates.safeCarDistance(aheadRnr.distanceAheadMeters.toDouble())
            val rnrSub = SpannableString("  - Singgah R&R Sehala (${aheadRnr.facilityBadge})").apply {
                setSpan(DistanceSpan.create(rnrDist), 0, 1, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
            }
            val rnrMeta = Metadata.Builder()
                .setPlace(
                    Place.Builder(CarLocation.create(aheadRnr.stop.latitude, aheadRnr.stop.longitude))
                        .setMarker(PlaceMarker.Builder().build())
                        .build()
                )
                .build()
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Singgah: ${aheadRnr.stop.name}")
                    .addText(rnrSub)
                    .setMetadata(rnrMeta)
                    .setBrowsable(false)
                    .setOnClickListener {
                        NavigationTrackingService.requestPitstopDetour(
                            context = carContext,
                            stopName = "${aheadRnr.stop.name} (${aheadRnr.stop.highwayCode})",
                            latitude = aheadRnr.stop.latitude,
                            longitude = aheadRnr.stop.longitude,
                            facilityNote = aheadRnr.facilityBadge,
                        )
                        CarToast.makeText(carContext, "Singgahan ditambah: ${aheadRnr.stop.name}", CarToast.LENGTH_SHORT).show()
                        screenManager.popToRoot()
                    }
                    .build()
            )
            addedSlots++
        }

        if (errorMessage != null && addedSlots == 0) {
            listBuilder.setNoItemsMessage(errorMessage!!)
        } else {
            val minsLeft = prayerSummary?.minutesUntilUpcoming
            val nextName = prayerSummary?.upcomingName
            for (place in places.take((maxListSlots - addedSlots).coerceAtLeast(1))) {
                val dist = SafeCarTemplates.safeCarDistance(place.distanceMeters.toDouble())
                val label = if (place.name.contains("surau", ignoreCase = true) ||
                    place.name.contains("musolla", ignoreCase = true)
                ) "Surau" else "Masjid"

                // Anggaran masa pemanduan jalan raya (~1.35x jarak garis lurus pada ~42 km/j = 700 m/min)
                val estDriveMin = ((place.distanceMeters * 1.35) / 700.0).toInt().coerceAtLeast(1)
                val prayerHint = if (minsLeft != null && nextName != null && minsLeft <= 45L) {
                    if (estDriveMin < minsLeft) " | Sempat sblm $nextName" else " | Masuk $nextName dlm ${minsLeft}m"
                } else ""

                val subtitle = SpannableString("  - $label (~$estDriveMin min)$prayerHint").apply {
                    setSpan(DistanceSpan.create(dist), 0, 1, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
                }

                val metadata = Metadata.Builder()
                    .setPlace(
                        Place.Builder(CarLocation.create(place.latitude, place.longitude))
                            .setMarker(PlaceMarker.Builder().build())
                            .build()
                    )
                    .build()

                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(place.name)
                        .addText(subtitle)
                        .setMetadata(metadata)
                        .setBrowsable(false)
                        .setOnClickListener { startNavigationTo(place) }
                        .build()
                )
            }
        }

        builder
            .setItemList(listBuilder.build())
            .build()
    }

    private fun startNavigationTo(place: NearbyPrayerPlace) {
        val origin = userOrigin ?: mapRenderer.resolveLiveOrFallbackLocation()
        if (origin == null) {
            CarToast.makeText(carContext, "GPS belum bersedia", CarToast.LENGTH_SHORT).show()
            return
        }

        isLoading = true
        invalidate()
        CarToast.makeText(carContext, "Mengira laluan ke ${place.name}...", CarToast.LENGTH_SHORT).show()

        scope.launch {
            runCatching {
                CarOsrmRouter.fetchRoute(
                    origin = origin,
                    destination = NavigationDestination(place.name, place.latitude, place.longitude)
                )
            }.onSuccess { plan ->
                mapRenderer.clearMosquePins()
                CarInProcessNavigator.resetForNewDrive()
                val playDoa = DoaKenderaanManager.evaluateAndConsumeTrigger(carContext, plan.distanceMeters)
                runCatching { carContext.getCarService(NavigationManager::class.java).navigationStarted() }
                GuidanceState.start(plan, origin, showDoaBanner = playDoa)
                runCatching {
                    ContextCompat.startForegroundService(
                        carContext,
                        Intent(carContext, NavigationTrackingService::class.java).putExtra(NavigationTrackingService.EXTRA_PLAY_DOA, playDoa)
                    )
                }.onFailure {
                    if (playDoa) CarInProcessNavigator.playDoaFromCarContext(carContext)
                }
                mapRenderer.recenterOnDriver()
                screenManager.popToRoot()
            }.onFailure {
                isLoading = false
                invalidate()
                CarToast.makeText(carContext, "Gagal mendapatkan laluan OSRM", CarToast.LENGTH_LONG).show()
            }
        }
    }
}
