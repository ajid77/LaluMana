package my.muslimmaps

import android.app.Application
import android.os.SystemClock
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import org.maplibre.android.MapLibre

class LaluManaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        GuidanceState.markAppSessionStarted(SystemClock.elapsedRealtime())
        GuidanceState.initAudioMode(this)
        GoogleLiveTrafficRepository.initAndReadEnabled(this)
        DoaKenderaanManager.precacheQariAudioAsync(this)
    }
}
