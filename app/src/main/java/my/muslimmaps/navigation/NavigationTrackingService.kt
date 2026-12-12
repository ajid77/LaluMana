package my.muslimmaps.navigation

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/** Keeps GPS route progress, automatic rerouting, and Android Auto audio-ducked TTS alive in background. */
class NavigationTrackingService : Service() {
    private lateinit var client: FusedLocationProviderClient
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var lastSpokenStep = -1
    private var offRouteCount = 0
    private var isRerouting = false
    private var lastRerouteMillis = 0L
    private var cachedRouteRef: RoutePlan? = null
    private var stepGeometryIndices: IntArray = IntArray(0)

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val navAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    override fun onCreate() {
        super.onCreate()
        client = LocationServices.getFusedLocationProviderClient(this)
        audioManager = getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(navAudioAttributes)
                .setAcceptsDelayedFocusGain(false)
                .build()
        }
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.UK
                tts?.setAudioAttributes(navAudioAttributes)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { abandonNavAudioFocus() }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { abandonNavAudioFocus() }
                })
                ttsReady = true
            }
        }
        createNotificationChannel()
    }

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_NAVIGATION) {
            GuidanceState.stop()
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNote = notification("Following your route")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initialNote, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, initialNote)
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
            .setMinUpdateIntervalMillis(1000L)
            .setMinUpdateDistanceMeters(1f)
            .build()

        try {
            client.lastLocation.addOnSuccessListener { fix ->
                if (fix != null) processLocationFix(fix)
            }
            client.requestLocationUpdates(request, callback, mainLooper)
        } catch (_: SecurityException) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val fix = result.lastLocation ?: return
            processLocationFix(fix)
        }
    }

    private fun processLocationFix(fix: Location) {
        val old = GuidanceState.snapshot
        val route = old.route ?: return
        if (!old.active || route.steps.isEmpty()) {
            stopSelf()
            return
        }

        if (route !== cachedRouteRef) {
            cachedRouteRef = route
            lastSpokenStep = -1
            offRouteCount = 0
            stepGeometryIndices = IntArray(route.steps.size) { idx ->
                val pt = route.steps[idx].point
                route.geometry.indices.minByOrNull { GeoMath.distanceMeters(pt, route.geometry[it]) } ?: 0
            }
        }

        val here = RoutePoint(fix.latitude, fix.longitude)
        val nearestGeometry = if (route.geometry.isNotEmpty()) {
            route.geometry.indices.minByOrNull { GeoMath.distanceMeters(here, route.geometry[it]) } ?: 0
        } else 0

        // Semak jika pemandu tersasar jauh daripada laluan (> 70m sebanyak 2 kali berturut-turut)
        val crossTrackDist = route.geometry.getOrNull(nearestGeometry)?.let { GeoMath.distanceMeters(here, it) } ?: 0.0
        if (crossTrackDist > 70.0) {
            offRouteCount++
            val now = System.currentTimeMillis()
            if (offRouteCount >= 2 && !isRerouting && now - lastRerouteMillis > 15_000L) {
                triggerAutoReroute(here, route)
            }
        } else {
            offRouteCount = 0
        }

        var step = old.stepIndex.coerceIn(0, route.steps.lastIndex)
        if (step == 0 && route.steps.size > 1 && route.steps[0].maneuver.equals("depart", ignoreCase = true)) {
            step = 1
        }
        while (step < route.steps.lastIndex && nearestGeometry >= stepGeometryIndices[step] + 2) {
            step++
        }

        val leftMeters = GeoMath.distanceMeters(here, route.steps[step].point).toFloat()
        val remainingMeters = if (route.geometry.size >= 2) {
            GeoMath.remainingPolylineMeters(here, route.geometry, nearestGeometry)
        } else {
            GeoMath.distanceMeters(here, route.destination)
        }

        val ratioDuration = if (route.distanceMeters > 1.0) {
            (route.durationSeconds * (remainingMeters / route.distanceMeters)).toLong()
        } else 0L
        val remainingSeconds = if (fix.hasSpeed() && fix.speed > 4.5f && ratioDuration > 0L) {
            val liveEta = (remainingMeters / fix.speed.toDouble()).toLong()
            ((ratioDuration * 0.65) + (liveEta * 0.35)).toLong().coerceAtLeast(15L)
        } else {
            ratioDuration.coerceAtLeast((remainingMeters / 11.5).toLong())
        }

        val bearing = when {
            fix.hasBearing() && (!fix.hasSpeed() || fix.speed > 1.2f) -> fix.bearing
            nearestGeometry < route.geometry.lastIndex ->
                GeoMath.bearingDegrees(route.geometry[nearestGeometry], route.geometry[nearestGeometry + 1]).toFloat()
            else -> old.bearingDegrees
        }

        GuidanceState.publish(
            old.copy(
                stepIndex = step,
                currentLocation = here,
                distanceToNextMeters = leftMeters,
                bearingDegrees = bearing,
                remainingDistanceMeters = remainingMeters,
                remainingDurationSeconds = remainingSeconds,
            )
        )

        updateForegroundNotification("${leftMeters.toInt()} m • ${route.steps[step].instruction}")

        if (lastSpokenStep != step && leftMeters < 750f) {
            val roundedDist = ((leftMeters.toInt() / 10) * 10).coerceAtLeast(10)
            speakInstruction("In $roundedDist metres, ${route.steps[step].instruction}", "nav-step-$step")
            lastSpokenStep = step
        }

        if (GeoMath.distanceMeters(here, route.destination) < 35.0) {
            speakInstruction("You have arrived at ${route.destinationName}", "nav-arrived")
            GuidanceState.stop()
            stopSelf()
        }
    }

    private fun triggerAutoReroute(here: RoutePoint, oldRoute: RoutePlan) {
        isRerouting = true
        lastRerouteMillis = System.currentTimeMillis()
        speakInstruction("Recalculating route", "nav-reroute")
        serviceScope.launch {
            runCatching {
                CarOsrmRouter.fetchRoute(
                    origin = here,
                    destination = NavigationDestination(
                        name = oldRoute.destinationName,
                        latitude = oldRoute.destination.latitude,
                        longitude = oldRoute.destination.longitude,
                    )
                )
            }.onSuccess { freshPlan ->
                if (GuidanceState.snapshot.active) {
                    GuidanceState.start(freshPlan, here)
                }
            }
            isRerouting = false
            offRouteCount = 0
        }
    }

    private fun speakInstruction(text: String, utteranceId: String) {
        if (!ttsReady || GuidanceState.snapshot.voiceMuted) return
        requestNavAudioFocus()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun requestNavAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
    }

    private fun abandonNavAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        client.removeLocationUpdates(callback)
        abandonNavAudioFocus()
        tts?.stop()
        tts?.shutdown()
        tts = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Navigation", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun updateForegroundNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val stopIntent = Intent(this, NavigationTrackingService::class.java).apply {
            action = ACTION_STOP_NAVIGATION
        }
        val stopPending = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle("LaluMana? navigation")
            .setContentText(text)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "lalumana_navigation"
        private const val NOTIFICATION_ID = 301
        const val ACTION_STOP_NAVIGATION = "my.muslimmaps.navigation.STOP"
    }
}