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
 * Memaparkan jadual 5 waktu solat JAKIM mengikut zon GPS semasa pemandu di skrin Android Auto.
 * Hanya 5 baris dipaparkan (patuh had maksimum 6 baris Android Auto semasa memandu).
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
        val title = currentSummary?.let { "Waktu Solat | ${it.zone.code}" } ?: "Waktu Solat JAKIM"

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
            val day = currentSummary.today
            val prayers = listOf(
                "Subuh" to "${TimeFormat12h.formatRaw24hClock(day.subuh)} (Syuruk ${TimeFormat12h.formatRaw24hClock(day.syuruk)})",
                "Zohor" to TimeFormat12h.formatRaw24hClock(day.zohor),
                "Asar" to TimeFormat12h.formatRaw24hClock(day.asar),
                "Maghrib" to TimeFormat12h.formatRaw24hClock(day.maghrib),
                "Isyak" to TimeFormat12h.formatRaw24hClock(day.isyak),
            )
            for ((name, timeLabel) in prayers) {
                val isNext = name == currentSummary.upcomingName
                val countdown = if (isNext && currentSummary.minutesUntilUpcoming != null) {
                    val m = currentSummary.minutesUntilUpcoming
                    val dur = if (m >= 60) "${m / 60}j ${m % 60}m" else "${m} min"
                    "  - Seterusnya (dalam $dur)"
                } else ""

                val zoneSubtitle = if (isNext) {
                    "${currentSummary.zone.name} | Hijri ${day.hijriDate}"
                } else {
                    currentSummary.zone.name
                }

                itemList.addItem(
                    Row.Builder()
                        .setTitle("$name - $timeLabel$countdown")
                        .addText(zoneSubtitle)
                        .build()
                )
            }
        }

        builder.setSingleList(itemList.build()).build()
    }
}
