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
import my.muslimmaps.report.HazardSubOption
import my.muslimmaps.report.RoadHazardType

internal class ReportHazardCarScreen(
    carContext: CarContext,
    private val mapRenderer: CarMapRenderer,
    private val parentCategoryForSubMenu: RoadHazardType? = null,
) : Screen(carContext) {

    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        this,
        parentCategoryForSubMenu?.titleMs ?: "Lapor Insiden Jalanan",
    ) {
        val listBuilder = ItemList.Builder()

        if (parentCategoryForSubMenu != null && parentCategoryForSubMenu.subOptions.isNotEmpty()) {
            for (sub in parentCategoryForSubMenu.subOptions) {
                val note = if (sub.isPermanentUntilFixed) {
                    "Kekal di peta sehingga disahkan sudah dibaiki"
                } else {
                    "Aktif selama ${sub.ttlMinutes} minit untuk pemandu sekitar"
                }
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(sub.fullTitleMs)
                        .addText(note)
                        .setImage(CarIconFactory.subOptionBadgeIcon(sub), Row.IMAGE_TYPE_ICON)
                        .setOnClickListener { submitHazard(parentCategoryForSubMenu, sub) }
                        .build()
                )
            }
            return@safeScreenTemplate ListTemplate.Builder()
                .setTitle(parentCategoryForSubMenu.titleMs)
                .setHeaderAction(Action.BACK)
                .setSingleList(listBuilder.build())
                .build()
        }

        val maxItems = carContext.safeListLimit(6)
        val hazards = RoadHazardType.orderedForMenu.take(maxItems)

        for (hazard in hazards) {
            val hasSub = hazard.subOptions.isNotEmpty()
            val suffix = when {
                hazard.requiresMandatoryReroute -> " [KRITIKAL]"
                hasSub -> " ›"
                else -> ""
            }
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("${hazard.titleMs}$suffix")
                    .addText(hazard.subtitleMs)
                    .setImage(CarIconFactory.hazardBadgeIcon(hazard), Row.IMAGE_TYPE_ICON)
                    .setOnClickListener {
                        if (hasSub) {
                            screenManager.push(ReportHazardCarScreen(carContext, mapRenderer, hazard))
                        } else {
                            submitHazard(hazard, null)
                        }
                    }
                    .build()
            )
        }

        ListTemplate.Builder()
            .setTitle("Lapor Insiden Jalanan")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }

    private fun submitHazard(hazard: RoadHazardType, subOption: HazardSubOption?) {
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
            subOption = subOption,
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
        val label = subOption?.fullTitleMs ?: hazard.titleMs
        CarToast.makeText(
            carContext,
            "Laporan '$label' direkodkan",
            CarToast.LENGTH_LONG,
        ).show()
        if (parentCategoryForSubMenu != null) {
            runCatching { screenManager.pop() }
        }
        runCatching { screenManager.pop() }
    }
}
