package my.muslimmaps.navigation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class NavigationTrackingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_NAVIGATION -> {
                ensureChannel()
                startForeground(NOTIF_ID, buildNotification())
            }
            ACTION_SNOOZE_ARRIVAL -> {
                GuidanceState.snoozeArrivalConfirmation()
            }
            ACTION_STOP_NAVIGATION -> {
                GuidanceState.stopNavigationImmediate()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(CHANNEL_ID, "Navigasi LaluMana?", NotificationManager.IMPORTANCE_LOW)
            mgr?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val dest = GuidanceState.snapshot.destination?.name ?: "Destinasi Aktif"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("LaluMana? • Navigasi Aktif")
            .setContentText("Menuju ke $dest")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "lalumana_nav_channel"
        const val NOTIF_ID = 3501
        const val ACTION_START_NAVIGATION = "my.muslimmaps.nav.START"
        const val ACTION_STOP_NAVIGATION = "my.muslimmaps.nav.STOP"
        const val ACTION_SNOOZE_ARRIVAL = "my.muslimmaps.nav.SNOOZE_ARRIVAL"
    }
}
