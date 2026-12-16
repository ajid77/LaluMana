package my.muslimmaps.car

import android.content.Intent
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import my.muslimmaps.analytics.TripAnalyticsJournal
import androidx.car.app.CarToast
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.HabitualRouteManager
import my.muslimmaps.safety.MalaysiaSafetyAlertPoint
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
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
                val completedRoute = GuidanceState.snapshot.route
                GuidanceState.confirmArrivalAndShowSynopsis()
                runCatching { HabitualRouteManager.finalizeAndLearnDriveSession(carContext, completedRoute) }
                runCatching {
                    carContext.startService(
                        Intent(carContext, NavigationTrackingService::class.java)
                            .setAction(NavigationTrackingService.ACTION_STOP_NAVIGATION)
                    )
                }
                val synopsis = GuidanceState.snapshot.completedTripSynopsis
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

        MessageTemplate.Builder("Destinasi: $destinationName. Tekan 'Ya' untuk menamatkan pemanduan dan melihat Sinopsis Perjalanan penuh anda.")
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
        val safeTotalDist = synopsis.totalDistanceMeters.takeIf { !it.isNaN() && !it.isInfinite() && it >= 0.0 } ?: 0.0
        val distText = if (safeTotalDist >= 1000.0) {
            String.format(Locale.US, "%.1f km", safeTotalDist / 1000.0)
        } else {
            "${safeTotalDist.toInt()} m"
        }
        val movingHms = formatHms(synopsis.movingDurationSeconds)
        val incidentSummary = if (synopsis.incidentCountsByTitle.isEmpty()) {
            "Tiada laporan insiden sepanjang laluan"
        } else {
            synopsis.incidentCountsByTitle.entries.joinToString(", ") { "${it.key}: ${it.value}" }
        }

        val safeAvg = synopsis.averageSpeedKmh.takeIf { !it.isNaN() && !it.isInfinite() } ?: 0.0
        val safeMax = synopsis.maxSpeedKmh.takeIf { !it.isNaN() && !it.isInfinite() } ?: 0.0

        val rows = listOf(
            Row.Builder()
                .setTitle("Jumlah Jarak: $distText")
                .addText("Tempoh Bergerak: $movingHms")
                .build(),
            Row.Builder()
                .setTitle(String.format(Locale.US, "Kelajuan Purata: %.1f km/j", safeAvg))
                .addText(String.format(Locale.US, "Kelajuan Maksima: %.1f km/j", safeMax))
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

    private fun formatHms(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return String.format(Locale.US, "%d:%02d:%02d", h, m, s)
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
            val safeMeters = alt.distanceMeters.takeIf { !it.isNaN() && !it.isInfinite() && it >= 0.0 } ?: 0.0
            val km = if (safeMeters >= 1000.0) {
                String.format(Locale.US, "%.1f km", safeMeters / 1000.0)
            } else {
                "${safeMeters.toInt()} m"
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
                        runCatching { screenManager.pop() }
                    }
                    .build()
            )
        }

        val keepLabel = if (notice.isAdvisoryOnlyForHabitual) "Kekal Kebiasaan" else "Kekal Laluan"
        val keepAction = Action.Builder()
            .setTitle(keepLabel)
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


internal class SafetyVerifyCarScreen(
    carContext: CarContext,
    private val alert: MalaysiaSafetyAlertPoint,
    private val onDone: () -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        screen = this,
        fallbackTitle = "Sahkan Data Alert",
    ) {
        val yesAction = Action.Builder()
            .setTitle("Ya, Masih Ada")
            .setOnClickListener {
                MalaysiaSafetyAlertRepository.recordVerificationVote(carContext, alert.id, stillActive = true)
                GuidanceState.dismissSafetyVerification()
                runCatching { CarToast.makeText(carContext, "Terima kasih! Disahkan aktif.", CarToast.LENGTH_SHORT).show() }
                onDone()
                runCatching { screenManager.pop() }
            }
            .build()

        val noAction = Action.Builder()
            .setTitle("Tiada")
            .setOnClickListener {
                MalaysiaSafetyAlertRepository.recordVerificationVote(carContext, alert.id, stillActive = false)
                GuidanceState.dismissSafetyVerification()
                runCatching { CarToast.makeText(carContext, "Rekod dikemas kini.", CarToast.LENGTH_SHORT).show() }
                onDone()
                runCatching { screenManager.pop() }
            }
            .build()

        val spdText = alert.speedLimitKmh?.let { " (Had $it km/j)" }.orEmpty()
        MessageTemplate.Builder("${alert.title}$spdText di ${alert.highwayOrRoad}. Adakah lokasi ini masih tepat / aktif?")
            .setTitle("Pengesahan Komuniti LaluMana?")
            .setHeaderAction(Action.BACK)
            .setIcon(CarIconFactory.warningTriangleIcon)
            .addAction(yesAction)
            .addAction(noAction)
            .build()
    }
}
