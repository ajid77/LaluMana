package my.muslimmaps

import android.app.Application
import org.maplibre.android.MapLibre

class LaluManaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // MapLibre must be initialized before any Compose screen creates a MapView.
        MapLibre.getInstance(this)
    }
}
