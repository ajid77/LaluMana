package my.muslimmaps.safety

import my.muslimmaps.navigation.RoutePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CorridorWeatherCheckerTest {

    @Test
    fun classifyWeatherSeverity_distinguishesDryLightRainAndHeavyStorm() {
        assertEquals(
            WeatherSeverity.NONE,
            CorridorWeatherChecker.classifyWeatherSeverity(0.0, 0.0, 3),
        )
        assertEquals(
            WeatherSeverity.LIGHT_RAIN,
            CorridorWeatherChecker.classifyWeatherSeverity(1.2, 1.2, 61),
        )
        assertEquals(
            WeatherSeverity.HEAVY_STORM,
            CorridorWeatherChecker.classifyWeatherSeverity(6.5, 6.5, 63),
        )
        assertEquals(
            WeatherSeverity.HEAVY_STORM,
            CorridorWeatherChecker.classifyWeatherSeverity(0.5, 0.5, 95),
        )
    }

    @Test
    fun parseOpenMeteoResponse_handlesSingleAndBatchResponses() {
        val singleJson = """{"current":{"precipitation":0.0,"rain":0.0,"weather_code":2}}"""
        val single = CorridorWeatherChecker.parseOpenMeteoResponse(singleJson)
        assertEquals(1, single.size)
        assertEquals(WeatherSeverity.NONE, single[0].severity)

        val batchJson = """
            [
              {"current":{"precipitation":0.0,"rain":0.0,"weather_code":1}},
              {"current":{"precipitation":1.5,"rain":1.5,"weather_code":61}},
              {"current":{"precipitation":8.4,"rain":8.4,"weather_code":95}}
            ]
        """.trimIndent()
        val batch = CorridorWeatherChecker.parseOpenMeteoResponse(batchJson)
        assertEquals(3, batch.size)
        assertEquals(WeatherSeverity.NONE, batch[0].severity)
        assertEquals(WeatherSeverity.LIGHT_RAIN, batch[1].severity)
        assertEquals(WeatherSeverity.HEAVY_STORM, batch[2].severity)
    }

    @Test
    fun sampleRouteAheadPoints_picksPointsAtTargetDistances() {
        val here = RoutePoint(3.0000, 101.6000)
        // Roughly 0.1 deg lat ~ 11.1 km per step -> 5 steps ~ 55.5 km
        val route = listOf(
            RoutePoint(3.0000, 101.6000),
            RoutePoint(3.1000, 101.6000),
            RoutePoint(3.2500, 101.6000), // ~27.8 km
            RoutePoint(3.4000, 101.6000),
            RoutePoint(3.5000, 101.6000), // ~55.6 km
        )
        val sampled = CorridorWeatherChecker.sampleRouteAheadPoints(here, route, 0)
        assertEquals(3, sampled.size)
        assertEquals(here, sampled[0])
        assertTrue(sampled[1].latitude >= 3.25)
        assertTrue(sampled[2].latitude >= 3.50)
    }

    @Test
    fun parseMetMalaysiaWarningTitles_extractsHeadingsSafely() {
        val json = """
            [
              {"heading_ms":"Amaran Ribut Petir","heading_en":"Thunderstorm Warning"},
              {"heading_en":"Continuous Rain Warning"}
            ]
        """.trimIndent()
        val titles = CorridorWeatherChecker.parseMetMalaysiaWarningTitles(json)
        assertEquals(listOf("Amaran Ribut Petir", "Continuous Rain Warning"), titles)
    }
}
