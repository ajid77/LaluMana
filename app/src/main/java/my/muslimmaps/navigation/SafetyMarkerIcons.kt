package my.muslimmaps.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import my.muslimmaps.safety.SafetyAlertCategory

internal object SafetyMarkerIcons {

    private val cache = HashMap<String, Bitmap>()

    fun safetyAlertBitmap(category: SafetyAlertCategory, speedLimitKmh: Int?): Bitmap {
        val key = "safety_${category.id}_${speedLimitKmh ?: "none"}"
        cache[key]?.let { return it }

        val bmp = when (category) {
            SafetyAlertCategory.AWAS_AES -> renderSpeedCameraBadge(
                bgColor = Color.parseColor("#D32F2F"),
                ringColor = Color.WHITE,
                speedText = speedLimitKmh?.toString() ?: "AES",
            )
            SafetyAlertCategory.RED_LIGHT_CAMERA -> renderSpeedCameraBadge(
                bgColor = Color.parseColor("#6A1B9A"),
                ringColor = Color.WHITE,
                speedText = "RLC",
            )
            SafetyAlertCategory.TRAFFIC_CAMERA -> renderSpeedCameraBadge(
                bgColor = Color.parseColor("#1565C0"),
                ringColor = Color.WHITE,
                speedText = "CAM",
            )
            SafetyAlertCategory.POLICE_OPS_ZONE -> renderCircularBadge(
                label = "POL",
                bgColor = Color.parseColor("#1565C0"),
                highlightRingColor = Color.WHITE,
            )
            SafetyAlertCategory.FLOOD_PRONE_RAIN -> renderCircularBadge(
                label = "BJR",
                bgColor = Color.parseColor("#00838F"),
                highlightRingColor = Color.WHITE,
            )
            SafetyAlertCategory.ACCIDENT_BLACKSPOT -> renderCircularBadge(
                label = "!",
                bgColor = Color.parseColor("#E65100"),
                highlightRingColor = Color.WHITE,
            )
            SafetyAlertCategory.POTHOLE -> renderCircularBadge(
                label = "LUB",
                bgColor = Color.parseColor("#7C2D12"),
                highlightRingColor = Color.WHITE,
            )
        }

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

    private fun renderSpeedCameraBadge(bgColor: Int, ringColor: Int, speedText: String): Bitmap {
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
            color = ringColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, 34f, ringPaint)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, 28.5f, fillPaint)

        // Iconic speed camera silhouette (top half)
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val lensCutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }

        // Camera housing
        canvas.drawRoundRect(RectF(cx - 15f, cy - 17f, cx + 6f, cy - 2f), 3.5f, 3.5f, whitePaint)
        // Camera lens cone pointing right
        val cone = Path().apply {
            moveTo(cx + 5f, cy - 13f)
            lineTo(cx + 15f, cy - 16f)
            lineTo(cx + 15f, cy - 3f)
            lineTo(cx + 5f, cy - 6f)
            close()
        }
        canvas.drawPath(cone, whitePaint)
        // Flash / sensor dot on top
        canvas.drawRoundRect(RectF(cx - 10f, cy - 21f, cx - 2f, cy - 17.5f), 1.5f, 1.5f, whitePaint)
        // Lens inner circle
        canvas.drawCircle(cx - 4.5f, cy - 9.5f, 4.2f, lensCutPaint)
        canvas.drawCircle(cx - 4.5f, cy - 9.5f, 2.0f, whitePaint)

        // Speed limit / camera label (bottom half)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = if (speedText.length >= 3) 17f else 19f
        }
        canvas.drawText(speedText, cx, cy + 17.5f, textPaint)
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
