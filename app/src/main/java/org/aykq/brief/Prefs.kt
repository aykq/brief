package org.aykq.brief

import android.content.Context
import java.util.Locale

enum class TempUnit { AUTO, CELSIUS, FAHRENHEIT }

object Prefs {

    private const val FILE = "brief"
    private const val KEY_WEATHER_APP = "weather_app"
    private const val KEY_TEMP = "w_temp_c"
    private const val KEY_CODE = "w_code"
    private const val KEY_DAYLIGHT = "w_daylight"
    private const val KEY_REFRESH = "w_refresh"
    private const val KEY_SOURCE = "w_source"
    private const val KEY_UNIT = "unit"
    private const val KEY_CITY_NAME = "city_name"
    private const val KEY_CITY_REGION = "city_region"
    private const val KEY_CITY_LAT = "city_lat"
    private const val KEY_CITY_LON = "city_lon"
    private const val KEY_CITY_COUNTRY = "city_country"

    const val SOURCE_BREEZY = "breezy"
    const val SOURCE_OPEN_METEO = "open_meteo"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun weatherApp(context: Context): String = prefs(context).getString(KEY_WEATHER_APP, null) ?: BREEZY_PACKAGE

    fun setWeatherApp(context: Context, pkg: String) {
        prefs(context).edit().putString(KEY_WEATHER_APP, pkg).apply()
    }

    fun saveWeather(context: Context, w: Weather, source: String) {
        prefs(context).edit()
            .putFloat(KEY_TEMP, w.tempC.toFloat())
            .putString(KEY_CODE, w.code)
            .putBoolean(KEY_DAYLIGHT, w.daylight)
            .putLong(KEY_REFRESH, w.refreshTime)
            .putString(KEY_SOURCE, source)
            .apply()
    }

    fun cachedWeather(context: Context): Weather? {
        val p = prefs(context)
        if (!p.contains(KEY_TEMP)) return null
        return Weather(
            p.getFloat(KEY_TEMP, 0f).toDouble(),
            p.getString(KEY_CODE, "") ?: "",
            p.getBoolean(KEY_DAYLIGHT, true),
            p.getLong(KEY_REFRESH, 0),
        )
    }

    fun cachedSource(context: Context): String? = prefs(context).getString(KEY_SOURCE, null)

    fun clearWeather(context: Context) {
        prefs(context).edit().remove(KEY_TEMP).remove(KEY_SOURCE).remove(KEY_REFRESH).apply()
    }

    fun unit(context: Context): TempUnit =
        runCatching { TempUnit.valueOf(prefs(context).getString(KEY_UNIT, null) ?: "AUTO") }.getOrDefault(TempUnit.AUTO)

    fun setUnit(context: Context, unit: TempUnit) {
        prefs(context).edit().putString(KEY_UNIT, unit.name).apply()
    }

    fun fahrenheit(context: Context): Boolean = when (unit(context)) {
        TempUnit.CELSIUS -> false
        TempUnit.FAHRENHEIT -> true
        TempUnit.AUTO -> Logic.autoFahrenheit(Locale.getDefault().getUnicodeLocaleType("mu"), city(context)?.countryCode)
    }

    fun city(context: Context): City? {
        val p = prefs(context)
        val name = p.getString(KEY_CITY_NAME, null) ?: return null
        return City(
            name,
            p.getString(KEY_CITY_REGION, "") ?: "",
            Double.fromBits(p.getLong(KEY_CITY_LAT, 0)),
            Double.fromBits(p.getLong(KEY_CITY_LON, 0)),
            p.getString(KEY_CITY_COUNTRY, "") ?: "",
        )
    }

    fun setCity(context: Context, city: City?) {
        val edit = prefs(context).edit()
        if (city == null) {
            edit.remove(KEY_CITY_NAME).remove(KEY_CITY_REGION).remove(KEY_CITY_LAT).remove(KEY_CITY_LON)
                .remove(KEY_CITY_COUNTRY)
        } else {
            edit.putString(KEY_CITY_NAME, city.name)
                .putString(KEY_CITY_REGION, city.region)
                .putLong(KEY_CITY_LAT, city.latitude.toRawBits())
                .putLong(KEY_CITY_LON, city.longitude.toRawBits())
                .putString(KEY_CITY_COUNTRY, city.countryCode)
        }
        edit.apply()
    }
}
