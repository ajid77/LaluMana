package my.muslimmaps.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import my.muslimmaps.safety.SafetyAlertCategory

internal object SafetyMarkerIcons {

    private val cache = HashMap<String, Bitmap>()

    fun safetyAlertBitmap(category: SafetyAlertCategory, speedLimitKmh: Int?): Bitmap {
        val key = "safety_${category.id}_${speedLimitKmh ?: "none"}"
        cache[key]?.let { return it }

        val bgColor = when (category) {
            SafetyAlertCategory.AWAS_AES -> Color.parseColor("#D32F2F")
            SafetyAlertCategory.RED_LIGHT_CAMERA -> Color.parseColor("#6A1B9A")
            SafetyAlertCategory.TRAFFIC_CAMERA -> Color.parseColor("#1565C0")
            SafetyAlertCategory.POLICE_OPS_ZONE -> Color.parseColor("#1565C0")
            SafetyAlertCategory.FLOOD_PRONE_RAIN -> Color.parseColor("#00838F")
            SafetyAlertCategory.ACCIDENT_BLACKSPOT -> Color.parseColor("#E65100")
            SafetyAlertCategory.POTHOLE -> Color.parseColor("#7C2D12")
        }

        val label = when {
            category == SafetyAlertCategory.AWAS_AES && speedLimitKmh != null -> "$speedLimitKmh"
            category == SafetyAlertCategory.AWAS_AES -> "AES"
            category == SafetyAlertCategory.RED_LIGHT_CAMERA -> "RLC"
            category == SafetyAlertCategory.TRAFFIC_CAMERA -> "CAM"
            category == SafetyAlertCategory.POLICE_OPS_ZONE -> "POL"
            category == SafetyAlertCategory.FLOOD_PRONE_RAIN -> "BJR"
            category == SafetyAlertCategory.ACCIDENT_BLACKSPOT -> "!"
            category == SafetyAlertCategory.POTHOLE -> "LUB"
            else -> "!"
        }

        val bmp = renderCircularBadge(label = label, bgColor = bgColor, highlightRingColor = Color.WHITE)
        cache[key] = bmp
        return bmp
    }

    fun hazardPinBitmap(label: String, colorHex: String): Bitmap {
        val key = "hazard_${colorHex}_${label.take(14)}"
        cache[key]?.let { return it }

        val low = label.lowercase()
        val (shortCode, bgColor, ringColor) = when {
            "kemalangan" in low || "accident" in low -> Triple("⚠", Color.parseColor("#C62828"), Color.parseColor("#FDE047"))
            "kenderaan" in low || "rosak" in low || "bahu" in low -> Triple("ROS", Color.parseColor("#EF6C00"), Color.parseColor("#FDE047"))
            "objek" in low || "halangan" in low -> Triple("OBJ", Color.parseColor("#D97706"), Color.WHITE)
            "banjir" in low || "bencana" in low -> Triple("BJR", Color.parseColor("#00838F"), Color.parseColor("#FDE047"))
            "kerja" in low -> Triple("KRJ", Color.parseColor("#B45309"), Color.WHITE)
            "tutup" in low || "lorong" in low -> Triple("TTP", Color.parseColor("#AD1457"), Color.parseColor("#FDE047"))
            "lubang" in low || "lobang" in low -> Triple("LUB", Color.parseColor("#7C2D12"), Color.WHITE)
            "polis" in low || "speed" in low -> Triple("POL", Color.parseColor("#1565C0"), Color.WHITE)
            else -> Triple("!", runCatching { Color.parseColor(colorHex) }.getOrDefault(Color.parseColor("#D84315")), Color.parseColor("#FDE047"))
        }

        val bmp = renderCircularBadge(label = shortCode, bgColor = bgColor, highlightRingColor = ringColor)
        cache[key] = bmp
        return bmp
    }

    private fun renderCircularBadge(label: String, bgColor: Int, highlightRingColor: Int): Bitmap {
        val size = 88
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 0, 0, 0)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy + 2.5f, 35f, shadowPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = highlightRingColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, 34f, ringPaint)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, 28.5f, fillPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = if (label.length >= 3) 20f else 25f
        }
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, textY, textPaint)
        return bmp
    }
}
