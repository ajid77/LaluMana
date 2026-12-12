package my.muslimmaps.navigation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import java.util.Locale

/** Keeps GPS route progress and spoken maneuvers alive while the phone UI is backgrounded. */
class NavigationTrackingService : Service() {
    private lateinit var client: FusedLocationProviderClient
    private var tts: TextToSpeech? = null
    private var lastSpokenStep = -1

    override fun onCreate() {
        super.onCreate()
        client = LocationServices.getFusedLocationProviderClient(this)
        tts = TextToSpeech(this) { status -> if (status == TextToSpeech.SUCCESS) tts?.language = Locale.UK }
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = notification("Following your route")
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(NOTIFICATION_ID, notification)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
            .setMinUpdateIntervalMillis(2000L).setMinUpdateDistanceMeters(5f).build()
        try { client.requestLocationUpdates(request, callback, mainLooper) }
        catch (_: SecurityException) { stopSelf() }
        return START_NOT_STICKY
    }

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val fix = result.lastLocation ?: return
            val old = GuidanceState.snapshot
            val route = old.route ?: return
            if (!old.active || route.steps.isEmpty()) { stopSelf(); return }
            val here = RoutePoint(fix.latitude, fix.longitude)
            val nearestGeometry = route.geometry.indices.minByOrNull { distance(here, route.geometry[it]) } ?: 0
            var step = old.stepIndex.coerceIn(0, route.steps.lastIndex)
            while (step < route.steps.lastIndex && nearestGeometry >= route.steps[step].let { s -> route.geometry.indices.minByOrNull { distance(s.point, route.geometry[it]) } ?: 0 } + 2) step++
            val left = distance(here, route.steps[step].point)
            GuidanceState.publish(old.copy(stepIndex = step, currentLocation = here, distanceToNextMeters = left))
            if (lastSpokenStep != step && left < 800f) {
                tts?.speak("In ${left.toInt()} metres, ${route.steps[step].instruction}", TextToSpeech.QUEUE_FLUSH, null, "nav-step-$step")
                lastSpokenStep = step
            }
            if (distance(here, route.destination) < 35f) {
                tts?.speak("You have arrived at ${route.destinationName}", TextToSpeech.QUEUE_FLUSH, null, "nav-arrived")
                GuidanceState.stop()
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        client.removeLocationUpdates(callback)
        tts?.stop(); tts?.shutdown(); tts = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Navigation", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun notification(text: String): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_directions)
        .setContentTitle("LaluMana navigation")
        .setContentText(text)
        .setOngoing(true)
        .build()

    private fun distance(a: RoutePoint, b: RoutePoint): Float {
        val lat1 = Math.toRadians(a.latitude); val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1; val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) + kotlin.math.cos(lat1) * kotlin.math.cos(lat2) * kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        return (12_742_000.0 * kotlin.math.asin(kotlin.math.sqrt(h))).toFloat()
    }

    companion object {
        private const val CHANNEL_ID = "lalumana_navigation"
        private const val NOTIFICATION_ID = 301
    }
}
