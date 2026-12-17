package my.muslimmaps.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator
import my.muslimmaps.navigation.GuidanceState
import my.muslimmaps.navigation.RoutePoint
import my.muslimmaps.report.CommunityHazardRepository
import my.muslimmaps.report.RoadHazardSubType
import my.muslimmaps.report.RoadHazardType

class LaluManaCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen {
            GuidanceState.refreshAutoDayNightTheme(carContext)
            return CarHazardReportScreen(carContext)
        }
    }
}

private class CarHazardReportScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        screen = this,
        fallbackTitle = "Lapor Insiden",
    ) {
        val listBuilder = ItemList.Builder()
        for (type in RoadHazardType.orderedForMenu.take(carContext.safeListLimit(6))) {
            val icon = when (type) {
                RoadHazardType.POLICE_SPEED_TRAP -> CarIconFactory.speedVisibleIcon
                RoadHazardType.ROAD_CLOSED, RoadHazardType.NATURAL_DISASTER -> CarIconFactory.warningTriangleIcon
                else -> CarIconFactory.routeBranchIcon
            }
            listBuilder.addItem(
                Row.Builder()
                    .setImage(icon)
                    .setTitle(type.titleMs)
                    .addText(type.subtitleMs)
                    .setOnClickListener {
                        if (type.subTypes().isNotEmpty()) {
                            screenManager.push(CarHazardSubTypeScreen(carContext, type))
                        } else {
                            submitCarHazard(carContext, type, null)
                        }
                    }
                    .build()
            )
        }

        val closeAction = Action.Builder()
            .setTitle("Tutup")
            .setOnClickListener { finish() }
            .build()

        ListTemplate.Builder()
            .setTitle("Lapor Insiden Jalanan")
            .setHeaderAction(Action.BACK)
            .setActionStrip(ActionStrip.Builder().addAction(closeAction).build())
            .setSingleList(listBuilder.build())
            .build()
    }
}

private class CarHazardSubTypeScreen(
    carContext: CarContext,
    private val parentType: RoadHazardType,
) : Screen(carContext) {
    override fun onGetTemplate(): Template = SafeCarTemplates.safeScreenTemplate(
        screen = this,
        fallbackTitle = parentType.titleMs,
    ) {
        val listBuilder = ItemList.Builder()
        for (sub in parentType.subTypes()) {
            val icon = when (sub) {
                RoadHazardSubType.SPEED_TRAP_VISIBLE -> CarIconFactory.speedVisibleIcon
                RoadHazardSubType.SPEED_TRAP_HIDDEN -> CarIconFactory.speedHiddenIcon
                else -> CarIconFactory.warningTriangleIcon
            }
            listBuilder.addItem(
                Row.Builder()
                    .setImage(icon)
                    .setTitle(sub.labelMs)
                    .addText(parentType.titleMs)
                    .setOnClickListener {
                        submitCarHazard(carContext, parentType, sub)
                        runCatching { screenManager.pop() }
                    }
                    .build()
            )
        }

        ListTemplate.Builder()
            .setTitle(parentType.titleMs)
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}

private fun submitCarHazard(carContext: CarContext, type: RoadHazardType, sub: RoadHazardSubType?) {
    val pt = GuidanceState.snapshot.route?.origin ?: RoutePoint(3.1390, 101.6869)
    CommunityHazardRepository.submitReport(carContext, type, sub, pt.latitude, pt.longitude)
    GuidanceState.recordReportedHazard(type, sub)
    val label = sub?.labelMs?.let { "${type.titleMs} ($it)" } ?: type.titleMs
    runCatching {
        CarToast.makeText(carContext, "Direkodkan: $label", CarToast.LENGTH_SHORT).show()
    }
}
