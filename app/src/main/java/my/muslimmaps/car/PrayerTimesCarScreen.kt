package my.muslimmaps.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import my.muslimmaps.prayer.PrayerScheduleHelper
import my.muslimmaps.prayer.PrayerStatusSummary
import my.muslimmaps.prayer.TimeFormat12h

/**
 * Memaparkan jadual 5 waktu solat wajib JAKIM pada Android Auto / HUR (LaluMana? v3.0):
 * - Setiap solat wajib memaparkan Waktu Mula & Waktu Tamat:
 *   * Subuh: Tamat sejurus masuk Syuruk (disertakan maklumat waktu Imsak!)
 *   * Zohor -> Tamat masuk Asar | Asar -> Tamat masuk Maghrib | Maghrib -> Tamat masuk Isyak | Isyak -> Tamat masuk Subuh
 * - Mengekalkan tepat 5 baris (patuh had maksimum 6 baris Android Auto semasa memandu).
 */
internal class PrayerTimesCarScreen(
    carContext: CarContext,
    private val mapRenderer: CarMapRenderer,
) : Screen(carContext) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loading = true
    private var errorText: String? = null
    private var summary: PrayerStatusSummary? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                scope.cancel()
            }
        })
        loadPrayerTimes()
    }

    private fun loadPrayerTimes() {
        loading = true
        errorText = null
        invalidate()

        scope.launch {
            val pos = mapRenderer.resolveLiveOrFallbackLocation()
            if (pos == null) {
                loading = false
                errorText = "Menunggu isyarat GPS untuk mengesan zon JAKIM..."
                invalidate()
                return@launch
            }

            val resolved = runCatching {
                PrayerScheduleHelper.resolveForCoordinate(carContext, pos.latitude, pos.longitude)
            }.getOrNull()

            loading = false
            if (resolved == null) {
                errorText = "Zon waktu solat JAKIM tidak dapat dimuatkan di lokasi ini."
            } else {
                summary = resolved
            }
            invalidate()
        }
    }

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(this, "Waktu Solat JAKIM") {
        val currentSummary = summary
        val title = currentSummary?.let { "Waktu Solat | ${it.zone.code} (${it.zone.name})" } ?: "Waktu Solat JAKIM"

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle("Masjid")
                    .setOnClickListener {
                        if (screenManager.stackSize >= 3) screenManager.pop() else screenManager.push(NearbyMosquesCarScreen(carContext, mapRenderer))
                    }
                    .build()
            )
            .build()

        val builder = ListTemplate.Builder()
            .setTitle(title)
            .setHeaderAction(Action.BACK)
            .setActionStrip(actionStrip)

        if (loading) {
            return@safeScreenTemplate builder.setLoading(true).build()
        }

        val itemList = ItemList.Builder()
        if (currentSummary == null) {
            itemList.setNoItemsMessage(errorText ?: "Data waktu solat tidak tersedia.")
        } else {
            val activeName = currentSummary.activeWindow?.name
            for (win in currentSummary.allTodayWindows) {
                val startClock = TimeFormat12h.format(win.startTime)
                val endClock = TimeFormat12h.format(win.endTime)
                val isCurrentActive = win.name == activeName
                val isNext = win.name == currentSummary.upcomingName

                val statusSuffix = when {
                    isCurrentActive -> {
                        val rem = currentSummary.minutesUntilActiveEnd ?: 0L
                        val d = if (rem >= 60) "${rem / 60}j ${rem % 60}m" else "${rem}m"
                        " [Aktif • Baki $d]"
                    }
                    isNext -> {
                        val m = currentSummary.minutesUntilUpcoming ?: 0L
                        val d = if (m >= 60) "${m / 60}j ${m % 60}m" else "${m}m"
                        " [Seterusnya dlm $d]"
                    }
                    else -> ""
                }

                val subLine = if (win.name == "Subuh") {
                    val imsakStr = win.imsakTime?.let { "Imsak ${TimeFormat12h.format(it)} | " }
                        ?: "Imsak ${TimeFormat12h.formatRaw24hClock(currentSummary.today.imsak)} | "
                    "${imsakStr}Tamat masuk Syuruk: $endClock"
                } else {
                    "Tamat masuk ${win.endBoundaryName}: $endClock"
                }

                itemList.addItem(
                    Row.Builder()
                        .setTitle("${win.name}: $startClock$statusSuffix")
                        .addText(subLine)
                        .build()
                )
            }
        }

        builder.setSingleList(itemList.build()).build()
    }
}
