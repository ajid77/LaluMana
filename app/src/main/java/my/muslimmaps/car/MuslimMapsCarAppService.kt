package my.muslimmaps.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import my.muslimmaps.BuildConfig

/** Android Auto discovery entry point. The map surface and turn cards are the next integration layer. */
class MuslimMapsCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (BuildConfig.DEBUG) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(this)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(): Session = MuslimMapsCarSession()
}

private class MuslimMapsCarSession : Session() {
    override fun onCreateScreen(intent: Intent) = MuslimMapsCarScreen(carContext)
}
