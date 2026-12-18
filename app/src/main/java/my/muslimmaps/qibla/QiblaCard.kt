package my.muslimmaps.qibla

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact floating Qibla compass overlay positioned on the left corner of the map.
 * Rotates smoothly with the phone's orientation sensor and glows emerald when aligned with Makkah.
 */
@Composable
fun QiblaCompassOverlay(
    location: Location?,
    compactHeaderMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var smoothedHeading by remember { mutableStateOf<Double?>(null) }

    DisposableEffect(location?.latitude, location?.longitude) {
        val manager = context.getSystemService(SensorManager::class.java)
        val rotationSensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        var sinAcc = 0.0
        var cosAcc = 0.0
        var initialized = false

        val listener = object : SensorEventListener {
            private val rotation = FloatArray(9)
            private val orientation = FloatArray(3)

            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)
                val magnetic = Math.toDegrees(orientation[0].toDouble())
                val declination = location?.let {
                    GeomagneticField(
                        it.latitude.toFloat(),
                        it.longitude.toFloat(),
                        it.altitude.toFloat(),
                        System.currentTimeMillis(),
                    ).declination.toDouble()
                } ?: 0.0
                val rawHeading = normalize(magnetic + declination)
                val rad = Math.toRadians(rawHeading)
                if (!initialized) {
                    sinAcc = sin(rad)
                    cosAcc = cos(rad)
                    initialized = true
                } else {
                    sinAcc = sinAcc * 0.82 + sin(rad) * 0.18
                    cosAcc = cosAcc * 0.82 + cos(rad) * 0.18
                }
                smoothedHeading = normalize(Math.toDegrees(atan2(sinAcc, cosAcc)))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (rotationSensor != null) {
            manager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { manager?.unregisterListener(listener) }
    }

    val qiblaBearing = location?.let { QiblaBearing.from(it.latitude, it.longitude) }
    val heading = smoothedHeading
    val relativeQibla = when {
        qiblaBearing != null && heading != null -> signedAngle(qiblaBearing - heading)
        qiblaBearing != null -> qiblaBearing
        else -> null
    }
    val isAligned = relativeQibla != null && heading != null && abs(relativeQibla) <= 6.0
    val ringColor = if (isAligned) Color(0xFF00E676) else Color.White.copy(alpha = 0.78f)

    if (compactHeaderMode) {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(20.dp),
            color = Color(0xE616202A),
            border = BorderStroke(if (isAligned) 2.dp else 1.2.dp, ringColor),
            shadowElevation = 5.dp,
        ) {
            Row(
                modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(30.dp)) {
                        val c = center
                        val r = size.minDimension / 2f
                        val northRotation = -(heading?.toFloat() ?: 0f)
                        rotate(degrees = northRotation, pivot = c) {
                            for (deg in listOf(0f, 90f, 180f, 270f)) {
                                rotate(degrees = deg, pivot = c) {
                                    drawLine(
                                        color = if (deg == 0f) Color(0xFFFF5252) else Color.White.copy(alpha = 0.35f),
                                        start = Offset(c.x, c.y - r + 2.dp.toPx()),
                                        end = Offset(c.x, c.y - r + 5.dp.toPx()),
                                        strokeWidth = if (deg == 0f) 2.dp.toPx() else 1.1.dp.toPx(),
                                    )
                                }
                            }
                        }
                        if (relativeQibla != null) {
                            rotate(degrees = relativeQibla.toFloat(), pivot = c) {
                                val tipY = c.y - r + 4.dp.toPx()
                                val tailY = c.y + r - 6.dp.toPx()
                                val halfW = 3.6.dp.toPx()
                                drawLine(
                                    color = Color(0xFF00E676),
                                    start = Offset(c.x, tailY),
                                    end = Offset(c.x, tipY + 4.dp.toPx()),
                                    strokeWidth = 2.1.dp.toPx(),
                                )
                                val arrowHead = Path().apply {
                                    moveTo(c.x, tipY)
                                    lineTo(c.x - halfW, tipY + 6.5.dp.toPx())
                                    lineTo(c.x + halfW, tipY + 6.5.dp.toPx())
                                    close()
                                }
                                drawPath(
                                    path = arrowHead,
                                    color = if (isAligned) Color(0xFFFFD54F) else Color(0xFF00E676),
                                )
                            }
                        }
                        drawCircle(color = Color(0xFFFFD54F), radius = 1.9.dp.toPx(), center = c)
                    }
                }
                Text(
                    text = if (qiblaBearing != null) "${qiblaBearing.toInt()}°" else "...",
                    color = if (isAligned) Color(0xFF00E676) else Color.White,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        return
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Surface(
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(26.dp),
            color = Color(0xD916202A),
            border = BorderStroke(if (isAligned) 2.2.dp else 1.3.dp, ringColor),
            shadowElevation = 5.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(52.dp)) {
                    val c = center
                    val r = size.minDimension / 2f

                    // Penanda arah Utara (N) berputar mengikut kompas telefon
                    val northRotation = -(heading?.toFloat() ?: 0f)
                    rotate(degrees = northRotation, pivot = c) {
                        for (deg in listOf(0f, 90f, 180f, 270f)) {
                            rotate(degrees = deg, pivot = c) {
                                drawLine(
                                    color = if (deg == 0f) Color(0xFFFF5252) else Color.White.copy(alpha = 0.35f),
                                    start = Offset(c.x, c.y - r + 5.dp.toPx()),
                                    end = Offset(c.x, c.y - r + 9.5.dp.toPx()),
                                    strokeWidth = if (deg == 0f) 2.4.dp.toPx() else 1.3.dp.toPx(),
                                )
                            }
                        }
                    }

                    // Jarum arah Kiblat (hijau zamrud + mata emas menghala ke Kaabah)
                    if (relativeQibla != null) {
                        rotate(degrees = relativeQibla.toFloat(), pivot = c) {
                            val tipY = c.y - r + 8.dp.toPx()
                            val tailY = c.y + r - 13.dp.toPx()
                            val halfWidth = 5.2.dp.toPx()

                            drawLine(
                                color = Color(0xFF00E676),
                                start = Offset(c.x, tailY),
                                end = Offset(c.x, tipY + 6.dp.toPx()),
                                strokeWidth = 2.6.dp.toPx(),
                            )

                            val arrowHead = Path().apply {
                                moveTo(c.x, tipY)
                                lineTo(c.x - halfWidth, tipY + 10.dp.toPx())
                                lineTo(c.x + halfWidth, tipY + 10.dp.toPx())
                                close()
                            }
                            drawPath(
                                path = arrowHead,
                                color = if (isAligned) Color(0xFFFFD54F) else Color(0xFF00E676),
                            )
                        }
                    }

                    drawCircle(
                        color = Color(0xFFFFD54F),
                        radius = 2.6.dp.toPx(),
                        center = c,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xCC16202A),
            shadowElevation = 3.dp,
        ) {
            Text(
                text = if (qiblaBearing != null) "Kiblat ${qiblaBearing.toInt()}\u00B0" else "Kiblat ...",
                color = if (isAligned) Color(0xFF00E676) else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

/** Kept as lightweight wrapper for backwards compatibility if referenced elsewhere. */
@Composable
fun QiblaCard(location: Location?) {
    QiblaCompassOverlay(location = location)
}

private fun normalize(degrees: Double): Double = (degrees % 360.0 + 360.0) % 360.0

private fun signedAngle(degrees: Double): Double {
    val normalized = normalize(degrees)
    return if (normalized > 180.0) normalized - 360.0 else normalized
}
