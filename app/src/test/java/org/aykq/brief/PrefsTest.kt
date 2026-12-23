package org.aykq.brief

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class PrefsTest {

    private val originalLocale = Locale.getDefault()
    private val context = FakeContext()

    @After
    fun restoreLocale() = Locale.setDefault(originalLocale)

    @Test
    fun `city keeps full coordinate precision including negatives`() {
        val city = City("Lima", "Peru", -12.043181234, -77.028240987, "PE")
        Prefs.setCity(context, city)
        assertEquals(city, Prefs.city(context))
        Prefs.setCity(context, null)
        assertNull(Prefs.city(context))
    }

    @Test
    fun `weather cache round trips and is gone after clearing`() {
        val weather = Weather(-7.5, "snow", false, 1_800_000_000_000L)
        Prefs.saveWeather(context, weather, Prefs.SOURCE_OPEN_METEO)
        assertEquals(weather, Prefs.cachedWeather(context))
        assertEquals(Prefs.SOURCE_OPEN_METEO, Prefs.cachedSource(context))
        Prefs.clearWeather(context)
        assertNull(Prefs.cachedWeather(context))
        assertNull(Prefs.cachedSource(context))
    }

    @Test
    fun `explicit unit beats the city country`() {
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))
        Prefs.setCity(context, City("Boston", "", 42.3, -71.0, "us"))
        assertEquals(true, Prefs.fahrenheit(context))
        Prefs.setUnit(context, TempUnit.CELSIUS)
        assertEquals(false, Prefs.fahrenheit(context))
        Prefs.setCity(context, null)
        Prefs.setUnit(context, TempUnit.FAHRENHEIT)
        assertEquals(true, Prefs.fahrenheit(context))
    }

    @Test
    fun `regional unit preference beats the city country`() {
        Locale.setDefault(Locale.forLanguageTag("en-US-u-mu-celsius"))
        Prefs.setCity(context, City("Boston", "", 42.3, -71.0, "US"))
        assertEquals(false, Prefs.fahrenheit(context))
    }

    @Test
    fun `weather app defaults to Breezy`() {
        assertEquals(BREEZY_PACKAGE, Prefs.weatherApp(context))
        Prefs.setWeatherApp(context, "a.b")
        assertEquals("a.b", Prefs.weatherApp(context))
    }
}
