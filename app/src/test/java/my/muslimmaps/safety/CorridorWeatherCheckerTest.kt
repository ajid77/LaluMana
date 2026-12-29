package my.muslimmaps.safety

import org.junit.Assert.assertEquals
import org.junit.Test

class CorridorWeatherCheckerTest {
    @Test
    fun formatWeatherSummaryIncludesTempAndMalayLabel() {
        val clear = WeatherPointSnapshot(
            precipitationMm = 0.0,
            rainMm = 0.0,
            weatherCode = 0,
            severity = WeatherSeverity.NONE,
            temperatureC = 32.4,
        )
        assertEquals("☀️ 32°C Cerah", CorridorWeatherChecker.formatWeatherSummary(clear))

        val storm = WeatherPointSnapshot(
            precipitationMm = 8.2,
            rainMm = 8.2,
            weatherCode = 95,
            severity = WeatherSeverity.HEAVY_STORM,
            temperatureC = 25.1,
        )
        assertEquals("⛈️ 25°C Ribut Petir", CorridorWeatherChecker.formatWeatherSummary(storm))
    }

    @Test
    fun parseOpenMeteoReadsTemperature2m() {
        val raw = """
            [
              {"current":{"temperature_2m":30.8,"precipitation":0.0,"rain":0.0,"weather_code":3}},
              {"current":{"temperature_2m":26.2,"precipitation":3.4,"rain":3.4,"weather_code":63}}
            ]
        """.trimIndent()
        val parsed = CorridorWeatherChecker.parseOpenMeteoResponse(raw)
        assertEquals(2, parsed.size)
        assertEquals("☁️ 31°C Mendung", CorridorWeatherChecker.formatWeatherSummary(parsed[0]))
        assertEquals("🌧️ 26°C Hujan", CorridorWeatherChecker.formatWeatherSummary(parsed[1]))
    }
}
