package org.aykq.brief

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenMeteoTest {

    @Test
    fun wmoCodesMapToIconCodes() {
        assertEquals("clear", OpenMeteo.iconCode(0))
        assertEquals("clear", OpenMeteo.iconCode(1))
        assertEquals("partly_cloudy", OpenMeteo.iconCode(2))
        assertEquals("cloudy", OpenMeteo.iconCode(3))
        assertEquals("fog", OpenMeteo.iconCode(48))
        assertEquals("rain", OpenMeteo.iconCode(53))
        assertEquals("sleet", OpenMeteo.iconCode(57))
        assertEquals("rain", OpenMeteo.iconCode(63))
        assertEquals("sleet", OpenMeteo.iconCode(66))
        assertEquals("snow", OpenMeteo.iconCode(75))
        assertEquals("snow", OpenMeteo.iconCode(77))
        assertEquals("rain", OpenMeteo.iconCode(81))
        assertEquals("snow", OpenMeteo.iconCode(86))
        assertEquals("thunderstorm", OpenMeteo.iconCode(95))
        assertEquals("hail", OpenMeteo.iconCode(99))
        assertEquals("cloudy", OpenMeteo.iconCode(42))
    }

    @Test
    fun parsesCurrentWeather() {
        val json = """{"latitude":52.52,"current_units":{"temperature_2m":"°C"},
            "current":{"time":"2026-12-08T00:30","interval":900,"temperature_2m":-3.4,"weather_code":3,"is_day":0}}"""
        assertEquals(Weather(-3.4, "cloudy", false, 1_000L), OpenMeteo.parseCurrent(json, 1_000L))
    }

    @Test
    fun missingTemperatureIsNoWeather() {
        assertNull(OpenMeteo.parseCurrent("""{"current":{"weather_code":3,"is_day":1}}""", 0L))
        assertNull(OpenMeteo.parseCurrent("""{"error":true,"reason":"bad"}""", 0L))
    }

    @Test
    fun parsesCitySearch() {
        val json = """{"results":[
            {"name":"Berlin","latitude":52.52,"longitude":13.41,"country":"Germany","country_code":"DE","admin1":"Land Berlin"},
            {"name":"Berlin","latitude":44.47,"longitude":-71.18,"country":"United States","country_code":"US","admin1":"New Hampshire"},
            {"name":"Nowhere"}]}"""
        val cities = OpenMeteo.parseCities(json)
        assertEquals(2, cities.size)
        assertEquals(City("Berlin", "Land Berlin, Germany", 52.52, 13.41, "DE"), cities[0])
        assertEquals("US", cities[1].countryCode)
        assertEquals(emptyList<City>(), OpenMeteo.parseCities("""{"generationtime_ms":0.5}"""))
    }

    @Test
    fun samsungResizeRatioIsUndone() {
        assertEquals(1.4f, Logic.contentScale(0.71428573f), 1e-4f)
        assertEquals(1f, Logic.contentScale(null), 0f)
        assertEquals(1f, Logic.contentScale(1f), 0f)
        assertEquals(1f, Logic.contentScale(0f), 0f)
    }

    @Test
    fun temperatureUnits() {
        assertEquals(-3, Logic.displayTemp(-3.4, false))
        assertEquals(26, Logic.displayTemp(-3.4, true))
        assertEquals(32, Logic.displayTemp(0.0, true))
        assertEquals(true, Logic.autoFahrenheit("fahrenhe", "TR"))
        assertEquals(false, Logic.autoFahrenheit("celsius", "US"))
        assertEquals(true, Logic.autoFahrenheit(null, "US"))
        assertEquals(false, Logic.autoFahrenheit(null, "TR"))
        assertEquals(false, Logic.autoFahrenheit(null, null))
    }
}
