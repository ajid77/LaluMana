package my.muslimmaps.car

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.core.graphics.drawable.IconCompat

object CarIconFactory {
    val mosqueIcon: CarIcon by lazy { buildBadgeIcon("#0E7490", "M") }
    val warningTriangleIcon: CarIcon by lazy { buildBadgeIcon("#C2410C", "!") }
    val routeBranchIcon: CarIcon by lazy { buildBadgeIcon("#1D4ED8", "R") }
    val shieldIcon: CarIcon by lazy { buildBadgeIcon("#4338CA", "S") }
    val emailIcon: CarIcon by lazy { buildBadgeIcon("#0369A1", "@") }
    val speedVisibleIcon: CarIcon by lazy { buildBadgeIcon("#1D4ED8", "V") }
    val speedHiddenIcon: CarIcon by lazy { buildBadgeIcon("#6D28D9", "H") }

    private fun buildBadgeIcon(hex: String, glyph: String): CarIcon {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 4f, bg)

        val tri = Path().apply {
            moveTo(size * 0.5f, size * 0.16f)
            lineTo(size * 0.84f, size * 0.78f)
            lineTo(size * 0.16f, size * 0.78f)
            close()
        }
        canvas.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 4f
        })

        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        canvas.drawText(glyph, size / 2f, size * 0.68f, txt)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp))
            .setTint(CarColor.DEFAULT)
            .build()
    }
}
