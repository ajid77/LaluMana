package my.muslimmaps.car

import android.location.Location
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.mosque.NearbyPrayerPlace
import my.muslimmaps.mosque.NearbyPrayerPlacesRepository
import my.muslimmaps.navigation.GeoMath
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.offline.MalaysiaOfflineMapManager
import my.muslimmaps.places.FavouritePlacesRepository
import my.muslimmaps.places.GoogleHybridSearchEngine
import my.muslimmaps.places.MalaysiaOfflineGazetteer
import my.muslimmaps.places.QuickTagRepository
import my.muslimmaps.places.SearchHistoryRepository
import my.muslimmaps.places.SearchPrecisionRanker
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

internal fun CarContext.safeListLimit(defaultMax: Int = 6): Int {
    if (carAppApiLevel < 2) return defaultMax
    return runCatching {
        getCarService(ConstraintManager::class.java)
            .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
            .coerceAtLeast(4)
    }.getOrDefault(defaultMax)
}

internal fun CarContext.safePlaceListLimit(defaultMax: Int = 6): Int {
    if (carAppApiLevel < 2) return defaultMax
    return runCatching {
        getCarService(ConstraintManager::class.java)
            .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_PLACE_LIST)
            .coerceAtLeast(4)
    }.getOrDefault(defaultMax)
}

private data class CarSearchCandidate(
    val title: String,
    val subtitle: String,
    val destination: NavigationDestination,
    val isMosque: Boolean = false,
)

internal class SearchDestinationCarScreen(
    carContext: CarContext,
    private val mapRenderer: CarMapRenderer,
) : Screen(carContext) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mosqueRepo = NearbyPrayerPlacesRepository(carContext)
    private var searchJob: Job? = null

    private var currentQuery: String = ""
    private var hasSubmittedFullQuery: Boolean = false
    private var isSearching: Boolean = false
    private var nearbyMosques: List<NearbyPrayerPlace> = emptyList()
    private var historySuggestions: List<CarSearchCandidate> = emptyList()
    private var searchResults: List<CarSearchCandidate> = emptyList()

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                searchJob?.cancel()
                scope.cancel()
            }
        })
        refreshHistoryMatches("")
        loadInitialNearbyMosques()
    }

    private fun refreshHistoryMatches(typed: String) {
        val origin = mapRenderer.resolveLiveOrFallbackLocation()
        historySuggestions = SearchHistoryRepository.matchForTyping(
            context = carContext,
            typedQuery = typed,
            origin = origin,
            limit = 6,
        ).map { (entry, distM) ->
            val dStr = distM?.let { m ->
                if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
            }
            val sub = listOfNotNull("Sejarah", dStr, entry.subtitle.takeIf { it.isNotBlank() }).joinToString(" | ")
            CarSearchCandidate(
                title = entry.title,
                subtitle = sub,
                destination = NavigationDestination(entry.title, entry.latitude, entry.longitude),
                isMosque = entry.isMosque,
            )
        }
    }

    private fun openRoutePreviewAndRecordHistory(cand: CarSearchCandidate) {
        SearchHistoryRepository.recordSelection(
            context = carContext,
            title = cand.title,
            subtitle = cand.subtitle,
            latitude = cand.destination.latitude,
            longitude = cand.destination.longitude,
            isMosque = cand.isMosque,
        )
        screenManager.push(RoutePreviewCarScreen(carContext, mapRenderer, cand.destination))
    }

    private fun loadInitialNearbyMosques() {
        val origin = mapRenderer.resolveLiveOrFallbackLocation() ?: return
        scope.launch {
            val loc = Location("car").apply {
                latitude = origin.latitude
                longitude = origin.longitude
            }
            nearbyMosques = runCatching {
                mosqueRepo.findNearby(loc, radiusMeters = 12_000, forceRefresh = false)
            }.getOrDefault(emptyList())
            if (currentQuery.isBlank()) invalidate()
        }
    }

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(this, "Cari Destinasi") {
        val maxItems = carContext.safeListLimit(6)
        val itemList = ItemList.Builder()
        val origin = mapRenderer.resolveLiveOrFallbackLocation()

        if (currentQuery.isBlank()) {
            val quickTags = QuickTagRepository.readAll(carContext).values
                .filter { it.isConfigured && it.latitude != null && it.longitude != null }
                .sortedBy { tag ->
                    origin?.let { GeoMath.distanceMeters(it, RoutePoint(tag.latitude!!, tag.longitude!!)) } ?: Double.MAX_VALUE
                }
            var count = 0

            for (tag in quickTags) {
                if (count >= maxItems) break
                val dest = NavigationDestination(tag.customLabel, tag.latitude!!, tag.longitude!!)
                val distLabel = origin?.let {
                    val m = GeoMath.distanceMeters(it, RoutePoint(dest.latitude, dest.longitude))
                    if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
                }
                val sub = listOfNotNull(distLabel, tag.slot.defaultTitle, tag.addressLine.takeIf { it.isNotBlank() }).joinToString(" | ")
                itemList.addItem(
                    Row.Builder()
                        .setTitle(tag.customLabel)
                        .addText(sub)
                        .setImage(CarIconFactory.quickTagIcon(tag.slot), Row.IMAGE_TYPE_ICON)
                        .setBrowsable(true)
                        .setOnClickListener { screenManager.push(RoutePreviewCarScreen(carContext, mapRenderer, dest)) }
                        .build()
                )
                count++
            }

            val savedFavourites = FavouritePlacesRepository.searchFavourites(carContext, "", origin, limit = 4)
            for ((fav, distM) in savedFavourites) {
                if (count >= maxItems) break
                val dest = NavigationDestination(fav.title, fav.latitude, fav.longitude)
                val dStr = distM?.let { m -> if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m" }
                val sub = listOfNotNull("Kesukaan (${fav.category.labelMs})", dStr, fav.addressLine.takeIf { it.isNotBlank() }).joinToString(" | ")
                itemList.addItem(
                    Row.Builder()
                        .setTitle(fav.title)
                        .addText(sub)
                        .setImage(CarIconFactory.quickTagIcon(my.muslimmaps.places.QuickTagSlot.FAVORITE), Row.IMAGE_TYPE_ICON)
                        .setBrowsable(true)
                        .setOnClickListener { screenManager.push(RoutePreviewCarScreen(carContext, mapRenderer, dest)) }
                        .build()
                )
                count++
            }

            for (hist in historySuggestions) {
                if (count >= maxItems) break
                itemList.addItem(
                    Row.Builder()
                        .setTitle(hist.title)
                        .addText(hist.subtitle)
                        .apply { if (hist.isMosque) setImage(CarIconFactory.mosqueIcon, Row.IMAGE_TYPE_ICON) }
                        .setBrowsable(true)
                        .setOnClickListener { openRoutePreviewAndRecordHistory(hist) }
                        .build()
                )
                count++
            }

            if (count < maxItems) {
                for (mosque in nearbyMosques) {
                    if (count >= maxItems) break
                    val dest = NavigationDestination(mosque.name, mosque.latitude, mosque.longitude)
                    val distLabel = if (mosque.distanceMeters >= 1000) String.format(Locale.US, "%.1f km", mosque.distanceMeters / 1000.0) else "${mosque.distanceMeters} m"
                    itemList.addItem(
                        Row.Builder()
                            .setTitle(mosque.name)
                            .addText("Masjid / Surau terdekat | $distLabel")
                            .setImage(CarIconFactory.mosqueIcon, Row.IMAGE_TYPE_ICON)
                            .setBrowsable(true)
                            .setOnClickListener {
                                openRoutePreviewAndRecordHistory(CarSearchCandidate(mosque.name, "Masjid / Surau", dest, isMosque = true))
                            }
                            .build()
                    )
                    count++
                }
            }

            if (count == 0) {
                itemList.setNoItemsMessage("Taip penuh nama lokasi / masjid & tekan Cari pada papan kekunci.")
            }
        } else if (!hasSubmittedFullQuery) {
            val cappedHist = historySuggestions.take(maxItems)
            if (cappedHist.isEmpty()) {
                itemList.setNoItemsMessage("Teruskan menaip penuh '$currentQuery' kemudian tekan Cari / Enter.")
            } else {
                for (hist in cappedHist) {
                    itemList.addItem(
                        Row.Builder()
                            .setTitle(hist.title)
                            .addText(hist.subtitle)
                            .apply { if (hist.isMosque) setImage(CarIconFactory.mosqueIcon, Row.IMAGE_TYPE_ICON) }
                            .setBrowsable(true)
                            .setOnClickListener { openRoutePreviewAndRecordHistory(hist) }
                            .build()
                    )
                }
            }
        } else {
            val capped = searchResults.take(maxItems)
            if (capped.isEmpty() && !isSearching) {
                itemList.setNoItemsMessage("Tiada lokasi ditemui untuk '$currentQuery'.")
            } else {
                for (cand in capped) {
                    itemList.addItem(
                        Row.Builder()
                            .setTitle(cand.title)
                            .addText(cand.subtitle.ifBlank { "Malaysia" })
                            .apply { if (cand.isMosque) setImage(CarIconFactory.mosqueIcon, Row.IMAGE_TYPE_ICON) }
                            .setBrowsable(true)
                            .setOnClickListener { openRoutePreviewAndRecordHistory(cand) }
                            .build()
                    )
                }
            }
        }

        val builder = SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(searchText: String) {
                val trimmed = searchText.trim()
                currentQuery = trimmed
                searchJob?.cancel()
                refreshHistoryMatches(trimmed)
                if (trimmed.isEmpty()) {
                    hasSubmittedFullQuery = false
                    isSearching = false
                    searchResults = emptyList()
                    invalidate()
                }
            }

            override fun onSearchSubmitted(searchText: String) {
                val trimmed = searchText.trim()
                currentQuery = trimmed
                searchJob?.cancel()
                if (trimmed.isBlank()) {
                    hasSubmittedFullQuery = false
                    isSearching = false
                    searchResults = emptyList()
                    invalidate()
                    return
                }
                hasSubmittedFullQuery = true
                executeFullSubmittedSearch(trimmed)
            }
        })
            .setHeaderAction(Action.BACK)
            .setSearchHint("Taip penuh lokasi & tekan Cari...")
            .setShowKeyboardByDefault(true)
            .setInitialSearchText(currentQuery)

        if (isSearching && hasSubmittedFullQuery) {
            builder.setLoading(true)
        } else {
            builder.setItemList(itemList.build())
        }
        builder.build()
    }

    private fun executeFullSubmittedSearch(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            isSearching = false
            searchResults = emptyList()
            invalidate()
            return
        }

        val origin = mapRenderer.resolveLiveOrFallbackLocation()
        refreshHistoryMatches(query)

        val offlineMosques = MalaysiaOfflineMapManager.searchOfflineMosquesByText(
            context = carContext,
            query = query,
            origin = origin,
            limit = 5,
        ).map { m ->
            val d = if (m.distanceMeters >= 1000) String.format(Locale.US, "%.1f km", m.distanceMeters / 1000.0)
            else if (m.distanceMeters > 0) "${m.distanceMeters} m" else "Malaysia"
            CarSearchCandidate(
                title = m.name,
                subtitle = "Masjid / Surau OSM | $d",
                destination = NavigationDestination(m.name, m.latitude, m.longitude),
                isMosque = true,
            )
        }

        val offlineTowns = MalaysiaOfflineGazetteer.search(query, origin, limit = 5).map { (place, distM) ->
            val dLabel = distM?.let { m ->
                if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
            }
            val sub = listOfNotNull(dLabel, place.stateArea).joinToString(" | ")
            CarSearchCandidate(
                title = place.name,
                subtitle = sub,
                destination = NavigationDestination(place.name, place.latitude, place.longitude),
                isMosque = place.isMosque,
            )
        }

        isSearching = true
        invalidate()

        val favHits = FavouritePlacesRepository.searchFavourites(carContext, query, origin, limit = 4).map { (fav, distM) ->
            val dStr = distM?.let { m -> if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m" }
            CarSearchCandidate(
                title = fav.title,
                subtitle = listOfNotNull("Kesukaan", dStr, fav.addressLine.takeIf { it.isNotBlank() }).joinToString(" | "),
                destination = NavigationDestination(fav.title, fav.latitude, fav.longitude),
                isMosque = fav.category == my.muslimmaps.places.FavouriteCategory.MOSQUE,
            )
        }
        searchJob = scope.launch {
            val googleHybrid = runCatching {
                GoogleHybridSearchEngine.searchMalaysiaHybrid(carContext, query, origin, limit = 6)
            }.getOrDefault(emptyList()).map { g ->
                val dStr = g.distanceMeters?.let { m -> if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m" }
                CarSearchCandidate(
                    title = g.title,
                    subtitle = listOfNotNull(dStr, g.subtitle).joinToString(" | "),
                    destination = NavigationDestination(g.title, g.latitude, g.longitude),
                    isMosque = g.isMosque,
                )
            }
            val nearbyOverpass = withContext(Dispatchers.IO) {
                runCatching { SearchPrecisionRanker.fetchNearbyOverpassPoisIfApplicable(query, origin, limit = 10) }
                    .getOrDefault(emptyList())
                    .map { hit ->
                        val dStr = if (hit.distanceMeters >= 1000.0) String.format(Locale.US, "%.1f km", hit.distanceMeters / 1000.0) else "${hit.distanceMeters.toInt()} m"
                        CarSearchCandidate(
                            title = hit.title,
                            subtitle = "$dStr | ${hit.subtitle}",
                            destination = NavigationDestination(hit.title, hit.latitude, hit.longitude),
                            isMosque = hit.isMosque,
                        )
                    }
            }
            val remote = withContext(Dispatchers.IO) {
                val fullHits = runCatching { queryNominatimMalaysia(query, origin) }.getOrDefault(emptyList())
                val tokens = SearchPrecisionRanker.tokenizeQuery(query)
                if (fullHits.size >= 3 || tokens.size < 2) {
                    fullHits
                } else {
                    val partialHits = ArrayList<CarSearchCandidate>()
                    for (tok in tokens.filter { it.length >= 3 }.take(3)) {
                        partialHits.addAll(runCatching { queryNominatimMalaysia(tok, origin) }.getOrDefault(emptyList()))
                    }
                    fullHits + partialHits
                }
            }
            val combinedAll = (nearbyOverpass + favHits + historySuggestions + offlineMosques + googleHybrid + remote + offlineTowns)
                .distinctBy { "${it.title.lowercase(Locale.US)}|${(it.destination.latitude * 1000).toInt()}|${(it.destination.longitude * 1000).toInt()}" }

            searchResults = SearchPrecisionRanker.rankByKeywordAndNearestCoordinate(
                items = combinedAll,
                origin = origin,
                rawQuery = query,
                extractTitle = { it.title },
                extractSubtitle = { it.subtitle },
                extractPoint = { RoutePoint(it.destination.latitude, it.destination.longitude) },
            )
            isSearching = false
            invalidate()
        }
    }

    private fun queryNominatimMalaysia(query: String, origin: RoutePoint?): List<CarSearchCandidate> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val viewBoxParam = if (origin != null) {
            val minLon = (origin.longitude - 0.35).coerceAtLeast(99.5)
            val maxLon = (origin.longitude + 0.35).coerceAtMost(119.5)
            val minLat = (origin.latitude - 0.35).coerceAtLeast(0.8)
            val maxLat = (origin.latitude + 0.35).coerceAtMost(7.5)
            String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f", minLon, maxLat, maxLon, minLat)
        } else ""
        val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&addressdetails=1&limit=14&countrycodes=my$viewBoxParam"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7_000
            readTimeout = 7_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LaluMana/2.0.0 AndroidAuto")
        }
        return try {
            if (conn.responseCode !in 200..299) return emptyList()
            val arr = JSONArray(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                    val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                    val display = obj.optString("display_name", query)
                    val title = obj.optString("name").ifBlank { display.substringBefore(",").trim() }
                    val area = display.substringAfter(",", "").trim().take(60)
                    val distStr = origin?.let {
                        val m = GeoMath.distanceMeters(it, RoutePoint(lat, lon))
                        if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
                    }
                    val sub = listOfNotNull(distStr, area.takeIf { it.isNotBlank() }).joinToString(" | ")
                    val isMosque = title.contains("masjid", ignoreCase = true) ||
                        title.contains("surau", ignoreCase = true) ||
                        title.contains("musolla", ignoreCase = true) ||
                        obj.optString("type").equals("place_of_worship", ignoreCase = true)
                    add(CarSearchCandidate(title, sub, NavigationDestination(title, lat, lon), isMosque))
                }
            }
        } finally {
            conn.disconnect()
        }
    }
}
