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
import my.muslimmaps.navigation.HabitualRouteManager
import my.muslimmaps.navigation.MandatoryRerouteNotice
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.navigation.TripSynopsisReport
import my.muslimmaps.safety.MalaysiaSafetyAlertPoint
import my.muslimmaps.safety.MalaysiaSafetyAlertRepository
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
                val prepared = GuidanceState.snapshot.arrivalConfirmationPrompt?.preparedSynopsis
                val learnedNow = runCatching {
                    HabitualRouteManager.finalizeAndLearnDriveSession(carContext, completedRoute)
                }.getOrDefault(false)
                val enrichedSynopsis = prepared?.copy(patternLearned = prepared.patternLearned || learnedNow)
                GuidanceState.confirmArrivalAndShowSynopsis(enrichedSynopsis)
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
                    runCatching { screenManager.popToRoot() }
                    runCatching { screenManager.push(TripSynopsisCarScreen(carContext, synopsis, onFinished)) }
                } else {
                    onFinished()
                    runCatching { screenManager.popToRoot() }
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

        MessageTemplate.Builder("Destinasi: $destinationName. Tekan 'Ya' untuk menamatkan pemanduan dan melihat Sinopsis Perjalanan ringkas anda.")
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
        val safeTotalDist = synopsis.totalDistanceMeters.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val distText = if (safeTotalDist >= 1000.0) {
            String.format(Locale.US, "%.1f km", safeTotalDist / 1000.0)
        } else {
            "${safeTotalDist.toInt()} m"
        }
        val elMin = (synopsis.totalElapsedSeconds / 60L).coerceAtLeast(1L)
        val safeAvg = synopsis.averageSpeedKmh.takeIf { it.isFinite() } ?: 0.0

        val compareText = if (synopsis.routeComparisons.isEmpty()) {
            if (synopsis.patternLearned) "Corak laluan pilihan anda telah dipelajari" else "Tiada laluan alternatif direkodkan"
        } else {
            synopsis.routeComparisons.take(2).joinToString(" | ") { cmp ->
                val shortName = cmp.label.take(18)
                "$shortName: ${TripAnalyticsJournal.formatComparisonDeltaBadge(cmp)}"
            }
        }

        val disciplineLine = buildString {
            if (synopsis.speedLimitExceedCount == 0) append("Patuh Had Laju")
            else append("Had Laju: ${synopsis.speedLimitExceedCount}x")
            append(" • Jam >1m: ${synopsis.zeroSpeedStopsOverOneMinCount}x")
        }

        val patternTag = if (synopsis.patternLearned) " [Corak Dipelajari]" else ""
        val rows = listOf(
            Row.Builder()
                .setTitle("Tiba: ${synopsis.destinationName.take(28)}")
                .addText(String.format(Locale.US, "%s • %d min • Purata %.0f km/j", distText, elMin, safeAvg))
                .setImage(CarIconFactory.arrivalFlagIcon, Row.IMAGE_TYPE_ICON)
                .build(),
            Row.Builder()
                .setTitle("${synopsis.chosenRouteLabel.take(26)}$patternTag")
                .addText(compareText)
                .setImage(CarIconFactory.routeCompareIcon, Row.IMAGE_TYPE_ICON)
                .build(),
            Row.Builder()
                .setTitle("Disiplin & Aliran Trafik")
                .addText(disciplineLine)
                .setImage(CarIconFactory.safetyShieldIcon, Row.IMAGE_TYPE_ICON)
                .build(),
            Row.Builder()
                .setTitle("Emel Grafik & Data Kajian")
                .addText("Ketik untuk buka draf emel Infografik PNG + CSV di telefon")
                .setImage(CarIconFactory.emailStudyIcon, Row.IMAGE_TYPE_ICON)
                .setOnClickListener {
                    TripAnalyticsJournal.markPendingEmailFromCar(carContext, true)
                    TripAnalyticsJournal.launchSingleTripEmailReport(carContext, synopsis)
                        .onSuccess {
                            CarToast.makeText(carContext, "Draf emel kajian dibuka pada telefon anda.", CarToast.LENGTH_LONG).show()
                        }
                        .onFailure {
                            CarToast.makeText(carContext, "Laporan ditanda untuk emel di telefon.", CarToast.LENGTH_LONG).show()
                        }
                }
                .build(),
        )

        val itemList = ItemList.Builder()
        rows.take(carContext.safeListLimit(4)).forEach { itemList.addItem(it) }

        val doneAction = Action.Builder()
            .setTitle("Selesai")
            .setOnClickListener {
                GuidanceState.dismissTripSynopsis()
                onClosed()
                runCatching { screenManager.popToRoot() }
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

    private var dismissed = false
    private val verifyObserver: (my.muslimmaps.navigation.GuidanceSnapshot) -> Unit = { snap ->
        if (!dismissed && snap.safetyVerificationPrompt == null && screenManager.top === this) {
            dismissed = true
            onDone()
            runCatching { screenManager.pop() }
        }
    }

    init {
        lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                GuidanceState.observe(verifyObserver)
            }

            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
                GuidanceState.remove(verifyObserver)
            }
        })
    }

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        screen = this,
        fallbackTitle = "Sahkan Data Alert",
    ) {
        val yesAction = Action.Builder()
            .setTitle("Ya, Masih Ada")
            .setOnClickListener {
                dismissed = true
                MalaysiaSafetyAlertRepository.recordVerificationVote(carContext, alert.id, stillActive = true)
                GuidanceState.dismissSafetyVerification()
                runCatching { CarToast.makeText(carContext, "Terima kasih! Disahkan aktif.", CarToast.LENGTH_SHORT).show() }
                onDone()
                runCatching { screenManager.pop() }
            }
            .build()

        val noAction = Action.Builder()
            .setTitle("Sudah Dibaiki / Tiada")
            .setOnClickListener {
                dismissed = true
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
