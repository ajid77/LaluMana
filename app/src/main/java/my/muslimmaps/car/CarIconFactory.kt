package my.muslimmaps.car

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.car.app.model.CarIcon
import androidx.car.app.navigation.model.Maneuver
import androidx.core.graphics.drawable.IconCompat
import java.util.concurrent.ConcurrentHashMap

internal object CarIconFactory {
    private val maneuverCache = ConcurrentHashMap<Int, CarIcon>()
    private val symbolCache = ConcurrentHashMap<String, CarIcon>()

    val voiceOnIcon: CarIcon by lazy { buildVoiceIcon(mode = 0) }
    val voiceAlertsOnlyIcon: CarIcon by lazy { buildVoiceIcon(mode = 1) }
    val voiceMutedIcon: CarIcon by lazy { buildVoiceIcon(mode = 2) }
    val mosqueIcon: CarIcon by lazy { buildMosqueIcon() }
    val prayerClockIcon: CarIcon by lazy { buildPrayerClockIcon() }
    val trafficOnIcon: CarIcon by lazy { buildTrafficLightsIcon(active = true) }
    val trafficOffIcon: CarIcon by lazy { buildTrafficLightsIcon(active = false) }

    fun symbolIcon(symbol: String): CarIcon = symbolCache.getOrPut(symbol) {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 42f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val y = (size / 2f) - ((paint.descent() + paint.ascent()) / 2f)
        canvas.drawText(symbol, size / 2f, y, paint)
        CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    fun maneuverIcon(maneuverType: Int): CarIcon = maneuverCache.getOrPut(maneuverType) {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 10f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path()
        when (maneuverType) {
            Maneuver.TYPE_TURN_NORMAL_LEFT, Maneuver.TYPE_TURN_SHARP_LEFT,
            Maneuver.TYPE_TURN_SLIGHT_LEFT, Maneuver.TYPE_OFF_RAMP_SLIGHT_LEFT -> {
                path.moveTo(64f, 80f); path.lineTo(64f, 42f); path.lineTo(24f, 42f)
                path.moveTo(40f, 26f); path.lineTo(22f, 42f); path.lineTo(40f, 58f)
            }
            Maneuver.TYPE_TURN_NORMAL_RIGHT, Maneuver.TYPE_TURN_SHARP_RIGHT,
            Maneuver.TYPE_TURN_SLIGHT_RIGHT, Maneuver.TYPE_OFF_RAMP_SLIGHT_RIGHT -> {
                path.moveTo(32f, 80f); path.lineTo(32f, 42f); path.lineTo(72f, 42f)
                path.moveTo(56f, 26f); path.lineTo(74f, 42f); path.lineTo(56f, 58f)
            }
            Maneuver.TYPE_U_TURN_RIGHT, Maneuver.TYPE_U_TURN_LEFT -> {
                path.moveTo(28f, 80f); path.lineTo(28f, 36f)
                path.cubicTo(28f, 14f, 68f, 14f, 68f, 36f)
                path.lineTo(68f, 68f)
                path.moveTo(54f, 54f); path.lineTo(68f, 70f); path.lineTo(82f, 54f)
            }
            Maneuver.TYPE_ROUNDABOUT_ENTER_CW -> {
                canvas.drawCircle(48f, 46f, 20f, paint)
                path.moveTo(48f, 84f); path.lineTo(48f, 66f)
            }
            Maneuver.TYPE_DESTINATION -> {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(48f, 44f, 18f, paint)
            }
            else -> {
                path.moveTo(48f, 80f); path.lineTo(48f, 20f)
                path.moveTo(30f, 38f); path.lineTo(48f, 18f); path.lineTo(66f, 38f)
            }
        }
        canvas.drawPath(path, paint)
        CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildVoiceIcon(mode: Int): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val tint = when (mode) {
            1 -> Color.rgb(255, 202, 40)   // Amaran sahaja (Amber/Kuning)
            2 -> Color.rgb(255, 112, 67)   // Senyap (Merah-Jingga)
            else -> Color.WHITE            // Notifikasi Penuh
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val speaker = Path().apply {
            moveTo(14f, 25f); lineTo(24f, 25f); lineTo(36f, 14f)
            lineTo(36f, 50f); lineTo(24f, 39f); lineTo(14f, 39f); close()
        }
        canvas.drawPath(speaker, paint)
        when (mode) {
            1 -> {
                // Tanda seru (!) di sebelah pembesar suara untuk "Amaran sahaja"
                canvas.drawLine(48f, 18f, 48f, 36f, paint)
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tint
                    style = Paint.Style.FILL
                }
                canvas.drawCircle(48f, 46f, 3.3f, dotPaint)
            }
            2 -> {
                canvas.drawLine(43f, 23f, 55f, 41f, paint)
                canvas.drawLine(55f, 23f, 43f, 41f, paint)
            }
            else -> {
                canvas.drawArc(34f, 20f, 48f, 44f, -45f, 90f, false, paint)
                canvas.drawArc(38f, 14f, 56f, 50f, -45f, 90f, false, paint)
            }
        }
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildMosqueIcon(): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawArc(12f, 20f, 44f, 50f, 180f, 180f, false, paint)
        canvas.drawRect(12f, 35f, 44f, 52f, paint)
        canvas.drawLine(28f, 12f, 28f, 20f, paint)
        canvas.drawLine(52f, 14f, 52f, 52f, paint)
        canvas.drawLine(8f, 52f, 56f, 52f, paint)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildPrayerClockIcon(): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(129, 199, 132)
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawCircle(32f, 32f, 21f, paint)
        canvas.drawLine(32f, 32f, 32f, 19f, paint)
        canvas.drawLine(32f, 32f, 42f, 37f, paint)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildTrafficLightsIcon(active: Boolean): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val housingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active) Color.WHITE else Color.rgb(158, 158, 158)
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
        }
        canvas.drawRoundRect(RectF(20f, 8f, 44f, 56f), 10f, 10f, housingPaint)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        dotPaint.color = if (active) Color.rgb(229, 57, 53) else Color.rgb(120, 120, 120)
        canvas.drawCircle(32f, 19f, 5.2f, dotPaint)
        dotPaint.color = if (active) Color.rgb(255, 179, 0) else Color.rgb(120, 120, 120)
        canvas.drawCircle(32f, 32f, 5.2f, dotPaint)
        dotPaint.color = if (active) Color.rgb(67, 160, 71) else Color.rgb(120, 120, 120)
        canvas.drawCircle(32f, 45f, 5.2f, dotPaint)
        if (!active) {
            canvas.drawLine(14f, 50f, 50f, 14f, housingPaint)
        }
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }
}
