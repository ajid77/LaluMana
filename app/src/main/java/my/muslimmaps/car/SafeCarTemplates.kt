package my.muslimmaps.car

import android.util.Log
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Distance
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate

/**
 * Pelindung Anti-Crash Templat Android Auto & HeadUnit Reloaded (HUR) untuk LaluMana? v1.3.0:
 * Memastikan sebarang ralat data / kekangan host pada mana-mana Screen.onGetTemplate() ditangkap dengan selamat
 * dan memaparkan templat pemulihan mesra pemandu (tanpa menjatuhkan sesi kereta ke skrin hitam "Exit").
 */
internal object SafeCarTemplates {
    private const val TAG = "LaluManaCar"

    fun safeNavigationTemplate(
        onRetryOrOpenSearch: () -> Unit,
        block: () -> NavigationTemplate,
    ): NavigationTemplate = try {
        block()
    } catch (t: Throwable) {
        Log.e(TAG, "Recovered NavigationTemplate error on car host", t)
        NavigationTemplate.Builder()
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setIcon(CarIconFactory.searchIcon)
                            .setOnClickListener { runCatching { onRetryOrOpenSearch() } }
                            .build()
                    )
                    .build()
            )
            .build()
    }

    fun safeScreenTemplate(
        screen: Screen,
        fallbackTitle: String,
        block: () -> Template,
    ): Template = try {
        block()
    } catch (t: Throwable) {
        Log.e(TAG, "Recovered Screen template error in $fallbackTitle", t)
        MessageTemplate.Builder("Skrin sedang diselaraskan semula. Sila tekan Kembali.")
            .setTitle(fallbackTitle.take(40).ifBlank { "LaluMana?" })
            .setHeaderAction(Action.BACK)
            .addAction(
                Action.Builder()
                    .setTitle("Kembali")
                    .setOnClickListener {
                        runCatching {
                            if (screen.screenManager.stackSize > 1) {
                                screen.screenManager.pop()
                            } else {
                                screen.invalidate()
                            }
                        }
                    }
                    .build()
            )
            .build()
    }

    fun safeCarDistance(meters: Double): Distance {
        val clean = if (meters.isNaN() || meters.isInfinite() || meters < 0.0) 0.0 else meters
        return when {
            clean >= 10_000.0 -> Distance.create(clean / 1000.0, Distance.UNIT_KILOMETERS)
            clean >= 1_000.0 -> Distance.create(clean / 1000.0, Distance.UNIT_KILOMETERS_P1)
            else -> {
                val rounded = ((clean / 10.0).toInt() * 10).coerceAtLeast(10).toDouble()
                Distance.create(rounded, Distance.UNIT_METERS)
            }
        }
    }
}
