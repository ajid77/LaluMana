package my.muslimmaps.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template

object SafeCarTemplates {
    fun safeScreenTemplate(
        screen: Screen,
        fallbackTitle: String,
        builderBlock: () -> Template,
    ): Template {
        return runCatching { builderBlock() }.getOrElse {
            MessageTemplate.Builder("Sedia paparan $fallbackTitle pada skrin kenderaan.")
                .setTitle(fallbackTitle)
                .setHeaderAction(Action.BACK)
                .build()
        }
    }
}

fun CarContext.safeListLimit(desiredMax: Int): Int {
    val apiLimit = runCatching { contentLimitConstraints.getContentLimit(0) }.getOrDefault(desiredMax)
    return if (apiLimit > 0) minOf(desiredMax, apiLimit) else desiredMax
}
