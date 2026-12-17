package my.muslimmaps

import android.app.Application
import org.maplibre.android.MapLibre
import org.maplibre.android.WellKnownTileServer

class LaluManaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            MapLibre.getInstance(
                this,
                null,
                WellKnownTileServer.MapLibre,
            )
        }
    }
}
