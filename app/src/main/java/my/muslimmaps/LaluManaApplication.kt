package my.muslimmaps

import android.app.Application
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import my.muslimmaps.diagnostics.DiagnosticLogRecorder
import my.muslimmaps.navigation.DoaKenderaanManager
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.UnplottedRoadLearner
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
import my.muslimmaps.traffic.GoogleLiveTrafficRepository
import com.google.android.gms.maps.MapsInitializer

object LaluManaAppHolder {
    lateinit var appContext: Context
        internal set
}

class LaluManaApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        LaluManaAppHolder.appContext = applicationContext
        DiagnosticLogRecorder.installCrashHandler(this)
        runCatching {
            MapsInitializer.initialize(applicationContext, MapsInitializer.Renderer.LATEST) {}
        }
        GuidanceState.markAppSessionStarted(SystemClock.elapsedRealtime())
        GuidanceState.initAudioMode(this)
        GoogleLiveTrafficRepository.initAndReadEnabled(this)
        DoaKenderaanManager.precacheQariAudioAsync(this)
        appScope.launch {
            MalaysiaSafetyAlertRepository.syncLatestFromGitHubIfNeeded(applicationContext, force = false)
            UnplottedRoadLearner.syncFromGitHubIfNeeded(applicationContext, force = false)
        }
    }
}
