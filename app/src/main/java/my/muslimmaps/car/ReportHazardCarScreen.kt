package my.muslimmaps.car

import android.content.Intent
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.NavigationTrackingService
import my.muslimmaps.report.CommunityHazardRepository
import my.muslimmaps.report.RoadHazardType

/**
 * Skrin Pelaporan Insiden Jalanan (Segi Tiga Kuning Alert) untuk Android Auto,
 * disusun mengikut keutamaan keselamatan pemandu LaluMana?.
 */
internal class ReportHazardCarScreen(
    carContext: CarContext,
    private val mapRenderer: CarMapRenderer,
) : Screen(carContext) {

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(this, "Lapor Insiden Jalanan") {
        val maxItems = carContext.safeListLimit(6)
        val hazards = RoadHazardType.orderedByPriority.take(maxItems)

        val listBuilder = ItemList.Builder()
        for (hazard in hazards) {
            val criticalSuffix = if (hazard.requiresMandatoryReroute) " [KRITIKAL]" else ""
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("${hazard.priorityRank}. ${hazard.titleMs}$criticalSuffix")
                    .addText(hazard.subtitleMs)
                    .setImage(CarIconFactory.hazardBadgeIcon(hazard), Row.IMAGE_TYPE_ICON)
                    .setOnClickListener { submitHazard(hazard) }
                    .build()
            )
        }

        ListTemplate.Builder()
            .setTitle("Lapor Insiden Jalanan")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }

    private fun submitHazard(hazard: RoadHazardType) {
        val pt = GuidanceState.snapshot.currentLocation ?: mapRenderer.resolveLiveOrFallbackLocation()
        if (pt == null) {
            CarToast.makeText(carContext, "Menunggu isyarat GPS untuk merekod lokasi laporan.", CarToast.LENGTH_LONG).show()
            return
        }
        CommunityHazardRepository.submitReport(
            context = carContext,
            hazardType = hazard,
            latitude = pt.latitude,
            longitude = pt.longitude,
        )
        mapRenderer.refreshHazardPins()
        if (GuidanceState.snapshot.active) {
            runCatching {
                carContext.startService(
                    Intent(carContext, NavigationTrackingService::class.java)
                        .setAction(NavigationTrackingService.ACTION_CHECK_HAZARD_REROUTE)
                )
            }
        }
        CarToast.makeText(
            carContext,
            "Laporan '${hazard.titleMs}' dikongsi kepada pengguna jalanan",
            CarToast.LENGTH_LONG,
        ).show()
        screenManager.pop()
    }
}
