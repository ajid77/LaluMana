package my.muslimmaps.qibla

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Initial great-circle bearing from a point to the Kaaba, measured clockwise from true north. */
object QiblaBearing {
    private const val KAABA_LATITUDE = 21.422487
    private const val KAABA_LONGITUDE = 39.826206

    fun from(latitude: Double, longitude: Double): Double {
        val fromLat = Math.toRadians(latitude)
        val toLat = Math.toRadians(KAABA_LATITUDE)
        val deltaLng = Math.toRadians(KAABA_LONGITUDE - longitude)
        val y = sin(deltaLng)
        val x = cos(fromLat) * kotlin.math.tan(toLat) - sin(fromLat) * cos(deltaLng)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}
