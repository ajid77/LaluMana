package my.muslimmaps.car

import android.content.Intent
import android.net.Uri
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.muslimmaps.navigation.CarOsrmRouter
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.NavigationDestination
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.places.MalaysiaOfflineGazetteer
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

class MuslimMapsCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(sessionInfo: SessionInfo): Session =
        if (sessionInfo.displayType == SessionInfo.DISPLAY_TYPE_CLUSTER) {
            ClusterCarSession()
        } else {
            MuslimMapsCarSession()
        }

    override fun onCreateSession(): Session = MuslimMapsCarSession()
}

private class ClusterCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen =
        object : Screen(carContext) {
            override fun onGetTemplate(): Template =
                NavigationTemplate.Builder()
                    .setActionStrip(
                        ActionStrip.Builder()
                            .addAction(
                                Action.Builder()
                                    .setIcon(CarIconFactory.recenterIcon)
                                    .setOnClickListener {}
                                    .build()
                            )
                            .build(),
                    )
                    .build()
        }
}

private class MuslimMapsCarSession : Session() {
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mainScreen: MuslimMapsCarScreen? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                runCatching {
                    ContextCompat.startForegroundService(
                        carContext,
                        Intent(carContext, NavigationTrackingService::class.java)
                            .setAction(NavigationTrackingService.ACTION_HOLD_FOR_CAR),
                    )
                }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                runCatching {
                    carContext.startService(
                        Intent(carContext, NavigationTrackingService::class.java)
                            .setAction(NavigationTrackingService.ACTION_RELEASE_CAR),
                    )
                }
            }
        })
    }

    override fun onCreateScreen(intent: Intent): Screen {
        GuidanceState.initAudioMode(carContext)
        GoogleLiveTrafficRepository.initAndReadEnabled(carContext)
        val screen = MuslimMapsCarScreen(carContext)
        mainScreen = screen
        handleNavigateIntent(intent, screen)
        return screen
    }

    override fun onNewIntent(intent: Intent) {
        mainScreen?.let { screen ->
            handleNavigateIntent(intent, screen)
        }
    }

    private fun handleNavigateIntent(intent: Intent, screen: MuslimMapsCarScreen) {
        if (intent.action != CarContext.ACTION_NAVIGATE) return
        val uri: Uri = intent.data ?: return
        val ssp = uri.schemeSpecificPart ?: return

        val coordRegex = Regex("""(-?\d+\.?\d*)\s*,\s*(-?\d+\.?\d*)\s*(?:\((.*)\))?""")
        val qVal = ssp.substringAfter("q=", "").substringBefore('&').takeIf { it.isNotBlank() }
            ?.let { raw -> runCatching { URLDecoder.decode(raw.replace('+', ' '), "UTF-8") }.getOrDefault(raw) }
        val candidate = qVal ?: ssp.substringBefore('?')

        val match = coordRegex.find(candidate)
        if (match != null) {
            val lat = match.groupValues[1].toDoubleOrNull()
            val lon = match.groupValues[2].toDoubleOrNull()
            val label = match.groupValues[3].ifBlank { "Destinasi Kereta" }
            if (lat != null && lon != null && !(qVal == null && lat == 0.0 && lon == 0.0)) {
                routeFromCarIntent(screen, NavigationDestination(label, lat, lon))
                return
            }
        }

        if (!qVal.isNullOrBlank()) {
            CarToast.makeText(carContext, "Mencari $qVal...", CarToast.LENGTH_SHORT).show()
            sessionScope.launch(Dispatchers.IO) {
                val found = runCatching { geocodeMalaysiaQuery(qVal) }.getOrNull()
                launch(Dispatchers.Main) {
                    if (found != null) {
                        routeFromCarIntent(screen, found)
                    } else {
                        CarToast.makeText(carContext, "Lokasi '$qVal' tidak ditemui", CarToast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun routeFromCarIntent(screen: MuslimMapsCarScreen, dest: NavigationDestination) {
        val origin = screen.resolveCurrentCarOrigin()
        if (origin == null) {
            CarToast.makeText(carContext, "Menunggu isyarat GPS kereta...", CarToast.LENGTH_LONG).show()
            return
        }
        CarToast.makeText(carContext, "Mengira laluan ke ${dest.name}...", CarToast.LENGTH_SHORT).show()
        sessionScope.launch {
            runCatching {
                val basePlan = CarOsrmRouter.fetchRoute(origin, dest)
                withContext(Dispatchers.IO) {
                    GoogleLiveTrafficRepository.enrichRoutesWithLiveTraffic(
                        origin = origin,
                        destination = basePlan.destination,
                        plans = listOf(basePlan),
                    ).firstOrNull() ?: basePlan
                }
            }.onSuccess { plan ->
                CarInProcessNavigator.resetForNewDrive()
                val playDoa = DoaKenderaanManager.evaluateAndConsumeTrigger(carContext, plan.distanceMeters)
                GuidanceState.start(plan, origin, showDoaBanner = playDoa)
                runCatching {
                    ContextCompat.startForegroundService(
                        carContext,
                        Intent(carContext, NavigationTrackingService::class.java)
                            .putExtra(NavigationTrackingService.EXTRA_PLAY_DOA, playDoa),
                    )
                }.onFailure {
                    if (playDoa) CarInProcessNavigator.playDoaFromCarContext(carContext)
                }
            }.onFailure {
                CarToast.makeText(carContext, "Gagal mengira laluan", CarToast.LENGTH_LONG).show()
            }
        }
    }

    private fun geocodeMalaysiaQuery(query: String): NavigationDestination? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=1&countrycodes=my"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7_000
            readTimeout = 7_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LaluMana/3.0.0 AndroidAuto")
        }
        val onlineResult = runCatching {
            if (conn.responseCode !in 200..299) return@runCatching null
            val arr = JSONArray(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            if (arr.length() == 0) return@runCatching null
            val obj = arr.getJSONObject(0)
            val lat = obj.optString("lat").toDoubleOrNull() ?: return null
            val lon = obj.optString("lon").toDoubleOrNull() ?: return null
            val name = obj.optString("name").ifBlank {
                obj.optString("display_name", query).substringBefore(",")
            }
            NavigationDestination(name, lat, lon)
        }.getOrNull().also { runCatching { conn.disconnect() } }

        if (onlineResult != null) return onlineResult
        val offlineHit = MalaysiaOfflineGazetteer.search(query, null, limit = 1).firstOrNull()?.first
        return offlineHit?.let { NavigationDestination(it.name, it.latitude, it.longitude) }
    }
}
