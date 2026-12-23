package org.aykq.brief

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BreezyParseTest {

    private val hour = 3_600_000L
    private val now = 1_800_000_000_000L

    private fun parse(json: String): Weather? =
        WeatherSource::class.java.getDeclaredMethod("parse", String::class.java, Long::class.java)
            .apply { isAccessible = true }
            .invoke(WeatherSource, json, now) as Weather?

    private fun json(current: String, hourly: String = "") =
        """{"refreshTime":123,"current":$current,"hourly":[$hourly]}"""

    private val temperature = """"temperature":{"temperature":{"value":4.5}}"""

    private fun slot(date: Long, daylight: Boolean, code: String) =
        """{"date":$date,"isDaylight":$daylight,"weatherCode":"$code"}"""

    @Test
    fun `missing or partial data is no weather`() {
        assertNull(parse("{}"))
        assertNull(parse(json("{}")))
        assertNull(parse(json("""{"temperature":{}}""")))
        assertNull(parse(json("""{"temperature":{"temperature":{}}}""")))
    }

    @Test
    fun `daylight and missing condition come from the hour that contains now`() {
        val hourly = listOf(
            slot(now - hour, true, "rain"),
            slot(now, false, "snow"),
            slot(now + hour, true, "fog"),
        ).joinToString()
        assertEquals(Weather(4.5, "snow", false, 123), parse(json("{$temperature}", hourly)))
    }

    @Test
    fun `current condition wins over the hourly one`() {
        val weather = parse(json("""{"weatherCode":"clear",$temperature}""", slot(now - 1, false, "rain")))!!
        assertEquals("clear", weather.code)
        assertEquals(false, weather.daylight)
    }
}
