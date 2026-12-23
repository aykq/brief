package org.aykq.brief

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class WeatherRefreshTest {

    private val originalLocale = Locale.getDefault()
    private val context = FakeContext()
    private val city = City("İzmir", "Izmir, Turkey", 38.41, 27.14, "TR")
    private val now = 1_800_000_000_000L
    private val minute = 60_000L

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))
        FakeHttps.reset()
        FakeHttps.body = forecast(21.5)
    }

    @After
    fun restoreLocale() = Locale.setDefault(originalLocale)

    private fun forecast(temp: Double) = """{"current":{"temperature_2m":$temp,"weather_code":61,"is_day":1}}"""

    private fun current(at: Long): Weather? =
        Updater::class.java.getDeclaredMethod("currentWeather", android.content.Context::class.java, Long::class.java)
            .apply { isAccessible = true }
            .invoke(Updater, context, at) as Weather?

    @Test
    fun `nothing to show and nothing requested without a city`() {
        assertNull(current(now))
        assertTrue(FakeHttps.requests.isEmpty())
    }

    @Test
    fun `request carries the coordinates with dot decimals on a Turkish phone`() {
        Prefs.setCity(context, city)
        assertEquals(Weather(21.5, "rain", true, now), current(now))
        assertTrue(FakeHttps.requests.single(), "latitude=38.41&longitude=27.14&" in FakeHttps.requests.single())
    }

    @Test
    fun `fresh cache is reused for thirty minutes and then refetched`() {
        Prefs.setCity(context, city)
        current(now)
        FakeHttps.body = forecast(5.0)
        assertEquals(21.5, current(now + 29 * minute)!!.tempC, 1e-6)
        assertEquals(1, FakeHttps.requests.size)
        assertEquals(5.0, current(now + 30 * minute)!!.tempC, 1e-6)
    }

    @Test
    fun `failed refresh keeps the old reading with its old timestamp so it can be dimmed`() {
        Prefs.setCity(context, city)
        current(now)
        val later = now + 5 * 60 * minute
        for (failure in listOf({ FakeHttps.offline = true }, { FakeHttps.status = 500 }, { FakeHttps.body = "<html>" }, { FakeHttps.body = "{}" })) {
            FakeHttps.offline = false
            FakeHttps.status = 200
            FakeHttps.body = forecast(1.0)
            failure()
            assertEquals(Weather(21.5, "rain", true, now), current(later))
        }
    }

    @Test
    fun `error status is not parsed as a forecast`() {
        FakeHttps.status = 429
        assertThrows(java.io.IOException::class.java) { OpenMeteo.fetch(city, now) }
    }

    @Test
    fun `a cached Breezy reading survives a failing Breezy read`() {
        Prefs.saveWeather(context, Weather(10.0, "fog", false, now), Prefs.SOURCE_BREEZY)
        Prefs.setCity(context, city)
        context.breezyGranted = true
        assertEquals(Weather(10.0, "fog", false, now), current(now + 60 * minute))
        assertTrue(FakeHttps.requests.isEmpty())
    }

    @Test
    fun `a Breezy reading is not reused as an Open-Meteo one after access is lost`() {
        Prefs.saveWeather(context, Weather(10.0, "fog", false, now), Prefs.SOURCE_BREEZY)
        Prefs.setCity(context, city)
        FakeHttps.offline = true
        assertNull(current(now + minute))
    }

    @Test
    fun `clearing after a city change forces a new request`() {
        Prefs.setCity(context, city)
        current(now)
        Prefs.setCity(context, City("Oslo", "Norway", 59.91, 10.75, "NO"))
        Prefs.clearWeather(context)
        FakeHttps.offline = true
        assertNull(current(now + minute))
    }

    @Test
    fun `city search encodes Turkish names and asks in the phone language`() {
        FakeHttps.body = """{"results":[{"name":"Iğdır","latitude":39.9,"longitude":44.0,"country":"Türkiye","country_code":"TR"}]}"""
        assertEquals("Iğdır", OpenMeteo.search("  Iğdır ").single().name)
        val url = FakeHttps.requests.single()
        assertTrue(url, "name=I%C4%9Fd%C4%B1r&" in url)
        assertTrue(url, "language=tr&" in url)
    }
}
