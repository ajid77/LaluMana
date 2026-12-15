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
import my.muslimmaps.places.QuickTagSlot
import my.muslimmaps.report.RoadHazardType
import java.util.concurrent.ConcurrentHashMap

internal object CarIconFactory {
    private val maneuverCache = ConcurrentHashMap<Int, CarIcon>()
    private val symbolCache = ConcurrentHashMap<String, CarIcon>()
    private val hazardCache = ConcurrentHashMap<String, CarIcon>()
    private val quickTagCache = ConcurrentHashMap<QuickTagSlot, CarIcon>()

    val voiceOnIcon: CarIcon by lazy { buildVoiceIcon(mode = 0) }
    val voiceAlertsOnlyIcon: CarIcon by lazy { buildVoiceIcon(mode = 1) }
    val voiceMutedIcon: CarIcon by lazy { buildVoiceIcon(mode = 2) }
    val mosqueIcon: CarIcon by lazy { buildMosqueIcon() }
    val prayerClockIcon: CarIcon by lazy { buildPrayerClockIcon() }
    val trafficOnIcon: CarIcon by lazy { buildTrafficLightsIcon(active = true) }
    val trafficOffIcon: CarIcon by lazy { buildTrafficLightsIcon(active = false) }
    val searchIcon: CarIcon by lazy { buildSearchIcon() }
    val warningTriangleIcon: CarIcon by lazy { buildWarningTriangleIcon() }
    val settingsIcon: CarIcon by lazy { buildSettingsIcon() }
    val recenterIcon: CarIcon by lazy { buildRecenterIcon() }
    val stopNavIcon: CarIcon by lazy { buildStopNavIcon() }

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

    fun quickTagIcon(slot: QuickTagSlot): CarIcon = quickTagCache.getOrPut(slot) {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgColor = when (slot) {
            QuickTagSlot.HOME -> Color.rgb(5, 150, 105)
            QuickTagSlot.OFFICE -> Color.rgb(29, 78, 216)
            QuickTagSlot.FAVORITE -> Color.rgb(217, 119, 6)
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(4f, 4f, 60f, 60f), 16f, 16f, bgPaint)

        val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path()
        when (slot) {
            QuickTagSlot.HOME -> {
                path.moveTo(14f, 32f); path.lineTo(32f, 16f); path.lineTo(50f, 32f)
                path.moveTo(20f, 28f); path.lineTo(20f, 48f); path.lineTo(44f, 48f); path.lineTo(44f, 28f)
            }
            QuickTagSlot.OFFICE -> {
                path.addRect(15f, 24f, 49f, 48f, Path.Direction.CW)
                path.moveTo(25f, 24f); path.lineTo(25f, 17f); path.lineTo(39f, 17f); path.lineTo(39f, 24f)
                path.moveTo(15f, 35f); path.lineTo(49f, 35f)
            }
            QuickTagSlot.FAVORITE -> {
                path.moveTo(32f, 14f); path.lineTo(37f, 26f); path.lineTo(50f, 27f)
                path.lineTo(40f, 36f); path.lineTo(43f, 49f); path.lineTo(32f, 42f)
                path.lineTo(21f, 49f); path.lineTo(24f, 36f); path.lineTo(14f, 27f)
                path.lineTo(27f, 26f); path.close()
            }
        }
        canvas.drawPath(path, fg)
        CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    fun hazardBadgeIcon(hazard: RoadHazardType): CarIcon = hazardCache.getOrPut(hazard.id) {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val badgeColor = runCatching { Color.parseColor(hazard.badgeColorHex) }.getOrDefault(Color.rgb(216, 67, 21))
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(4f, 4f, 60f, 60f), 14f, 14f, fill)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(4f, 4f, 60f, 60f), 14f, 14f, border)

        val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 4.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        when (hazard) {
            RoadHazardType.ROAD_CLOSED -> {
                canvas.drawCircle(32f, 32f, 15f, fg)
                canvas.drawLine(21f, 32f, 43f, 32f, fg)
            }
            RoadHazardType.LANDSLIDE -> {
                val p = Path().apply {
                    moveTo(15f, 47f); lineTo(15f, 19f); lineTo(42f, 47f); close()
                }
                canvas.drawPath(p, fg)
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
                canvas.drawCircle(42f, 24f, 3.8f, dot)
                canvas.drawCircle(49f, 36f, 4.2f, dot)
            }
            RoadHazardType.FLOOD -> {
                for (y in listOf(24f, 34f, 44f)) {
                    val w = Path().apply {
                        moveTo(14f, y)
                        cubicTo(22f, y - 6f, 28f, y + 6f, 36f, y)
                        cubicTo(42f, y - 5f, 47f, y + 4f, 50f, y)
                    }
                    canvas.drawPath(w, fg)
                }
            }
            RoadHazardType.ACCIDENT -> {
                canvas.drawCircle(32f, 32f, 16f, fg)
                canvas.drawLine(22f, 22f, 42f, 42f, fg)
                canvas.drawLine(42f, 22f, 22f, 42f, fg)
            }
            RoadHazardType.POLICE_SPEED_TRAP -> {
                val s = Path().apply {
                    moveTo(32f, 14f); lineTo(47f, 21f); lineTo(44f, 39f)
                    lineTo(32f, 50f); lineTo(20f, 39f); lineTo(17f, 21f); close()
                }
                canvas.drawPath(s, fg)
            }
            RoadHazardType.OBJECT_ON_ROAD -> {
                val b = Path().apply {
                    moveTo(32f, 16f); lineTo(47f, 24f); lineTo(47f, 41f)
                    lineTo(32f, 49f); lineTo(17f, 41f); lineTo(17f, 24f); close()
                }
                canvas.drawPath(b, fg)
            }
            RoadHazardType.DEAD_ANIMAL -> {
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
                canvas.drawCircle(32f, 38f, 7f, dot)
                for (x in listOf(19f, 27f, 37f, 45f)) {
                    canvas.drawCircle(x, 24f, 3.2f, dot)
                }
            }
            RoadHazardType.GHOST -> {
                val g = Path().apply {
                    moveTo(20f, 48f); lineTo(20f, 28f)
                    cubicTo(20f, 15f, 44f, 15f, 44f, 28f)
                    lineTo(44f, 48f); lineTo(38f, 42f); lineTo(32f, 48f); lineTo(26f, 42f); close()
                }
                canvas.drawPath(g, fg)
            }
        }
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

    private fun buildSearchIcon(): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawCircle(27f, 27f, 14f, paint)
        canvas.drawLine(37f, 37f, 51f, 51f, paint)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildWarningTriangleIcon(): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val tri = Path().apply {
            moveTo(32f, 7f)
            lineTo(58f, 54f)
            lineTo(6f, 54f)
            close()
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 214, 0)
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(31, 41, 55)
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeJoin = Paint.Join.ROUND
        }
        val excl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            style = Paint.Style.STROKE
            strokeWidth = 5.2f
            strokeCap = Paint.Cap.ROUND
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            style = Paint.Style.FILL
        }
        canvas.drawPath(tri, fill)
        canvas.drawPath(tri, stroke)
        canvas.drawLine(32f, 23f, 32f, 39f, excl)
        canvas.drawCircle(32f, 47f, 3f, dot)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildSettingsIcon(): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(14f, 18f, 50f, 18f, paint)
        canvas.drawLine(14f, 32f, 50f, 32f, paint)
        canvas.drawLine(14f, 46f, 50f, 46f, paint)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildStopNavIcon(): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(211, 47, 47)
            style = Paint.Style.FILL
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        val xPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawCircle(32f, 32f, 24f, bg)
        canvas.drawCircle(32f, 32f, 24f, ring)
        canvas.drawLine(22f, 22f, 42f, 42f, xPaint)
        canvas.drawLine(42f, 22f, 22f, 42f, xPaint)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildRecenterIcon(): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 231, 183)
            style = Paint.Style.STROKE
            strokeWidth = 4.8f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawCircle(32f, 32f, 14f, paint)
        canvas.drawLine(32f, 10f, 32f, 18f, paint)
        canvas.drawLine(32f, 46f, 32f, 54f, paint)
        canvas.drawLine(10f, 32f, 18f, 32f, paint)
        canvas.drawLine(46f, 32f, 54f, 32f, paint)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        canvas.drawCircle(32f, 32f, 4.5f, dot)
        return CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
    }

    private fun buildVoiceIcon(mode: Int): CarIcon {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val tint = when (mode) {
            1 -> Color.rgb(255, 202, 40)
            2 -> Color.rgb(255, 112, 67)
            else -> Color.WHITE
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
