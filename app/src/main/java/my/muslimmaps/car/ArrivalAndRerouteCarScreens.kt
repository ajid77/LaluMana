package my.muslimmaps.car

import android.content.Intent
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import my.muslimmaps.analytics.TripAnalyticsJournal
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.MandatoryRerouteNotice
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.TripSynopsisReport
import java.util.Locale

internal class ArrivalCarScreen(
    carContext: CarContext,
    private val destinationName: String,
    private val onFinished: () -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        screen = this,
        fallbackTitle = "Anda telah sampai?",
    ) {
        val yesAction = Action.Builder()
            .setTitle("Ya")
            .setOnClickListener {
                val synopsis = GuidanceState.confirmArrivalAndBuildSynopsis(carContext)
                runCatching {
                    carContext.startService(
                        Intent(carContext, NavigationTrackingService::class.java)
                            .setAction(NavigationTrackingService.ACTION_STOP_NAVIGATION)
                    )
                }
                if (synopsis != null) {
                    runCatching {
                        TripAnalyticsJournal.recordCompletedTrip(
                            context = carContext,
                            synopsis = synopsis,
                            musafirMode = GuidanceState.snapshot.musafirModeId,
                        )
                    }
                    runCatching { screenManager.pop() }
                    runCatching { screenManager.push(TripSynopsisCarScreen(carContext, synopsis, onFinished)) }
                } else {
                    onFinished()
                    runCatching { screenManager.pop() }
                }
            }
            .build()

        val notYetAction = Action.Builder()
            .setTitle("Belum")
            .setOnClickListener {
                runCatching {
                    carContext.startService(
                        Intent(carContext, NavigationTrackingService::class.java)
                            .setAction(NavigationTrackingService.ACTION_SNOOZE_ARRIVAL)
                    )
                }
                onFinished()
                runCatching { screenManager.pop() }
            }
            .build()

        MessageTemplate.Builder("Destinasi: $destinationName. Sahkan ketibaan untuk sinopsis.")
            .setTitle("Anda telah sampai?")
            .setHeaderAction(Action.BACK)
            .setIcon(CarIconFactory.mosqueIcon)
            .addAction(yesAction)
            .addAction(notYetAction)
            .build()
    }
}

internal class TripSynopsisCarScreen(
    carContext: CarContext,
    private val synopsis: TripSynopsisReport,
    private val onClosed: () -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        screen = this,
        fallbackTitle = "Sinopsis Perjalanan",
    ) {
        val kmText = String.format(Locale.US, "%.1f km", synopsis.totalDistanceMeters / 1000.0)
        val minText = "${(synopsis.totalElapsedSeconds / 60L).coerceAtLeast(1L)} min"
        val avgText = String.format(Locale.US, "%.0f km/j", synopsis.averageSpeedKmh)

        val compSummary = synopsis.benchmarksCompared.firstOrNull()?.let { first ->
            "${first.label}: ${first.badgeText}"
        } ?: synopsis.chosenRouteModeLabel

        val rows = listOf(
            Row.Builder()
                .setImage(CarIconFactory.mosqueIcon)
                .setTitle("Tiba: ${synopsis.destinationName}")
                .addText("$kmText • $minText • Purata $avgText")
                .build(),
            Row.Builder()
                .setImage(CarIconFactory.routeBranchIcon)
                .setTitle(synopsis.chosenRouteModeLabel)
                .addText(compSummary)
                .build(),
            Row.Builder()
                .setImage(CarIconFactory.shieldIcon)
                .setTitle(synopsis.worstOverspeedSummary ?: "Patuh Had Laju")
                .addText("Hentian Jam (>1m): ${synopsis.zeroSpeedStopsOverOneMinCount}x")
                .build(),
            Row.Builder()
                .setImage(CarIconFactory.emailIcon)
                .setTitle("Emel Grafik (.PNG) & Data (.CSV)")
                .addText("Ketik untuk sedia lampiran kajian")
                .setOnClickListener {
                    val savedEmail = TripAnalyticsJournal.readRecipientEmail(carContext)
                    TripAnalyticsJournal.launchDualAttachmentEmail(
                        context = carContext,
                        recipientEmail = savedEmail,
                        latestSynopsis = synopsis,
                        isMonthly = false,
                    )
                    runCatching {
                        CarToast.makeText(carContext, "Draf emel grafik & CSV dibuka", CarToast.LENGTH_SHORT).show()
                    }
                }
                .build(),
        )

        val itemList = ItemList.Builder()
        rows.take(minOf(4, carContext.safeListLimit(6))).forEach { itemList.addItem(it) }

        val doneAction = Action.Builder()
            .setTitle("Selesai")
            .setOnClickListener {
                GuidanceState.dismissTripSynopsis()
                onClosed()
                runCatching { screenManager.pop() }
            }
            .build()

        ListTemplate.Builder()
            .setTitle("Sinopsis Perjalanan")
            .setHeaderAction(Action.BACK)
            .setActionStrip(ActionStrip.Builder().addAction(doneAction).build())
            .setSingleList(itemList.build())
            .build()
    }
}

internal class RerouteChoiceCarScreen(
    carContext: CarContext,
    private val notice: MandatoryRerouteNotice,
    private val onDismissed: () -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        screen = this,
        fallbackTitle = notice.reasonTitle,
    ) {
        val fastestSec = notice.alternativeRoutes.minOfOrNull { it.effectiveDurationSeconds } ?: 0.0
        val listBuilder = ItemList.Builder()

        for ((idx, alt) in notice.alternativeRoutes.take(carContext.safeListLimit(6)).withIndex()) {
            val isApplied = idx == notice.appliedRouteIndex
            val deltaMin = ((alt.effectiveDurationSeconds - fastestSec) / 60.0).toInt()
            val deltaText = if (deltaMin <= 0) "Terpantas" else "+$deltaMin min"
            val mins = (alt.effectiveDurationSeconds / 60.0).toInt().coerceAtLeast(1)
            val km = String.format(Locale.US, "%.1f km", alt.distanceMeters / 1000.0)
            val status = if (isApplied) " [AKTIF]" else ""

            listBuilder.addItem(
                Row.Builder()
                    .setImage(CarIconFactory.routeBranchIcon)
                    .setTitle("${alt.routeBadge}$status")
                    .addText("$mins min • $km ($deltaText)")
                    .setOnClickListener {
                        GuidanceState.selectRerouteAlternative(alt)
                        onDismissed()
                        runCatching { screenManager.pop() }
                    }
                    .build()
            )
        }

        val keepAction = Action.Builder()
            .setTitle("Kekal Laluan")
            .setOnClickListener {
                GuidanceState.dismissRerouteNotice()
                onDismissed()
                runCatching { screenManager.pop() }
            }
            .build()

        ListTemplate.Builder()
            .setTitle(notice.reasonTitle)
            .setHeaderAction(Action.BACK)
            .setActionStrip(ActionStrip.Builder().addAction(keepAction).build())
            .setSingleList(listBuilder.build())
            .build()
    }
}
