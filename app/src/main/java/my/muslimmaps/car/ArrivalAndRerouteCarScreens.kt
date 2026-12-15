package my.muslimmaps.car

import android.content.Intent
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.MandatoryRerouteNotice
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.TripSynopsisReport
import java.util.Locale

/**
 * Pengesahan ketibaan di Android Auto ("Anda telah sampai?") sepadan dengan dialog di telefon.
 */
internal class ArrivalCarScreen(
    carContext: CarContext,
    private val destinationName: String,
    private val onFinished: () -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val yesAction = Action.Builder()
            .setTitle("Ya")
            .setBackgroundColor(CarColor.GREEN)
            .setOnClickListener {
                GuidanceState.confirmArrivalAndShowSynopsis()
                runCatching { carContext.startService(Intent(carContext, NavigationTrackingService::class.java).setAction(NavigationTrackingService.ACTION_STOP_NAVIGATION)) }
                val synopsis = GuidanceState.snapshot.completedTripSynopsis
                if (synopsis != null) {
                    screenManager.pop()
                    screenManager.push(TripSynopsisCarScreen(carContext, synopsis, onFinished))
                } else {
                    onFinished()
                    screenManager.pop()
                }
            }
            .build()

        val notYetAction = Action.Builder()
            .setTitle("Belum")
            .setOnClickListener {
                carContext.startService(
                    Intent(carContext, NavigationTrackingService::class.java)
                        .setAction(NavigationTrackingService.ACTION_SNOOZE_ARRIVAL)
                )
                onFinished()
                screenManager.pop()
            }
            .build()

        return MessageTemplate.Builder("Destinasi: $destinationName. Tekan 'Ya' untuk menamatkan pemanduan dan melihat Sinopsis Perjalanan penuh anda.")
            .setTitle("Anda telah sampai?")
            .setIcon(CarIconFactory.mosqueIcon)
            .addAction(yesAction)
            .addAction(notYetAction)
            .build()
    }
}

/**
 * Paparan Sinopsis Perjalanan penuh di Android Auto selepas pemandu mengesahkan ketibaan.
 */
internal class TripSynopsisCarScreen(
    carContext: CarContext,
    private val synopsis: TripSynopsisReport,
    private val onClosed: () -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val distText = if (synopsis.totalDistanceMeters >= 1000.0) {
            String.format(Locale.US, "%.1f km", synopsis.totalDistanceMeters / 1000.0)
        } else {
            "${synopsis.totalDistanceMeters.toInt()} m"
        }
        val movingHms = formatHms(synopsis.movingDurationSeconds)
        val incidentSummary = if (synopsis.incidentCountsByTitle.isEmpty()) {
            "Tiada laporan insiden sepanjang laluan"
        } else {
            synopsis.incidentCountsByTitle.entries.joinToString(", ") { "${it.key}: ${it.value}" }
        }

        val rows = listOf(
            Row.Builder()
                .setTitle("Jumlah Jarak: $distText")
                .addText("Tempoh Bergerak: $movingHms")
                .build(),
            Row.Builder()
                .setTitle(String.format(Locale.US, "Kelajuan Purata: %.1f km/j", synopsis.averageSpeedKmh))
                .addText(String.format(Locale.US, "Kelajuan Maksima: %.1f km/j", synopsis.maxSpeedKmh))
                .build(),
            Row.Builder()
                .setTitle("Berhenti 0 km/j (> 1m): ${synopsis.zeroSpeedStopsOverOneMinCount}x | Had Laju: ${synopsis.speedLimitExceedCount}x")
                .addText(synopsis.worstOverspeedSummary ?: "Tiada pelanggaran had laju direkodkan")
                .build(),
            Row.Builder()
                .setTitle("Ringkasan Insiden Dilaporkan")
                .addText(incidentSummary)
                .build(),
            Row.Builder()
                .setTitle("Alhamdulillah, selamat tiba di ${synopsis.destinationName}")
                .addText("\"Ijazah terbaik datangnya dari jalanan\"")
                .build(),
        )

        val itemList = ItemList.Builder()
        rows.take(carContext.safeListLimit(6)).forEach { itemList.addItem(it) }

        val doneAction = Action.Builder()
            .setTitle("Selesai")
            .setBackgroundColor(CarColor.GREEN)
            .setOnClickListener {
                GuidanceState.dismissTripSynopsis()
                onClosed()
                screenManager.pop()
            }
            .build()

        return ListTemplate.Builder()
            .setTitle("Sinopsis Perjalanan")
            .setHeaderAction(Action.BACK)
            .setActionStrip(ActionStrip.Builder().addAction(doneAction).build())
            .setSingleList(itemList.build())
            .build()
    }

    private fun formatHms(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    }
}

/**
 * Skrin Pilihan Laluan Alternatif apabila berlaku Lencongan Wajib (Jalan Tutup / Tanah Runtuh / Banjir).
 */
internal class RerouteChoiceCarScreen(
    carContext: CarContext,
    private val notice: MandatoryRerouteNotice,
    private val onDismissed: () -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val fastestSec = notice.alternativeRoutes.minOfOrNull { it.effectiveDurationSeconds } ?: 0.0
        val listBuilder = ItemList.Builder()

        for ((idx, alt) in notice.alternativeRoutes.take(carContext.safeListLimit(6)).withIndex()) {
            val isApplied = idx == notice.appliedRouteIndex
            val deltaMin = ((alt.effectiveDurationSeconds - fastestSec) / 60.0).toInt()
            val deltaText = if (deltaMin <= 0) "Terpantas" else "+$deltaMin min"
            val mins = (alt.effectiveDurationSeconds / 60.0).toInt().coerceAtLeast(1)
            val km = if (alt.distanceMeters >= 1000.0) {
                String.format(Locale.US, "%.1f km", alt.distanceMeters / 1000.0)
            } else {
                "${alt.distanceMeters.toInt()} m"
            }
            val road = alt.summaryRoad.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
            val status = if (isApplied) " [AKTIF]" else ""

            listBuilder.addItem(
                Row.Builder()
                    .setTitle("${alt.routeBadge}$road$status")
                    .addText("$mins min | $km ($deltaText)")
                    .setOnClickListener {
                        GuidanceState.selectRerouteAlternative(alt)
                        onDismissed()
                        screenManager.pop()
                    }
                    .build()
            )
        }

        val keepAction = Action.Builder()
            .setTitle("Kekal Laluan")
            .setOnClickListener {
                GuidanceState.dismissRerouteNotice()
                onDismissed()
                screenManager.pop()
            }
            .build()

        return ListTemplate.Builder()
            .setTitle(notice.reasonTitle)
            .setHeaderAction(Action.BACK)
            .setActionStrip(ActionStrip.Builder().addAction(keepAction).build())
            .setSingleList(listBuilder.build())
            .build()
    }
}
