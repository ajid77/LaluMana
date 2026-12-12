package my.muslimmaps.qibla

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.rotate

@Composable
fun QiblaCard(location: Location?) {
    val context = LocalContext.current
    var trueHeading by remember { mutableStateOf<Double?>(null) }
    DisposableEffect(location) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            private val rotation = FloatArray(9)
            private val orientation = FloatArray(3)

            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)
                val magnetic = Math.toDegrees(orientation[0].toDouble())
                val declination = location?.let {
                    GeomagneticField(
                        it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), System.currentTimeMillis(),
                    ).declination.toDouble()
                } ?: 0.0
                trueHeading = normalize(magnetic + declination)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager?.unregisterListener(listener) }
    }

    val bearing = location?.let { QiblaBearing.from(it.latitude, it.longitude) }
    val relative = if (bearing != null && trueHeading != null) signedAngle(bearing - trueHeading!!) else null
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Qibla", style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.Start))
            if (bearing == null) {
                Text("Allow location to calculate the Kaabah direction from your position.")
            } else {
                Text("${bearing.toInt()}° from true north", style = MaterialTheme.typography.bodyMedium)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("↑", modifier = Modifier.rotate((relative ?: 0.0).toFloat()), fontSize = 64.sp)
                }
                Text(
                    when {
                        relative == null -> "Compass sensor unavailable"
                        relative >= 0.0 -> "Turn ${relative.toInt()}° clockwise from the phone's top edge"
                        else -> "Turn ${-relative.toInt()}° counterclockwise from the phone's top edge"
                    },
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun normalize(degrees: Double): Double = (degrees % 360.0 + 360.0) % 360.0

private fun signedAngle(degrees: Double): Double {
    val normalized = normalize(degrees)
    return if (normalized > 180.0) normalized - 360.0 else normalized
}
