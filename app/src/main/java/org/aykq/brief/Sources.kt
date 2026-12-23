package org.aykq.brief

import android.app.AlarmManager
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.util.Log
import org.json.JSONObject
import java.util.TimeZone
import java.util.zip.GZIPInputStream

const val TAG = "Brief"
const val BREEZY_PACKAGE = "org.breezyweather"
const val BREEZY_PERMISSION = "org.breezyweather.READ_PROVIDER"
private const val BREEZY_BASE = "content://org.breezyweather.provider.weather"
private const val HOUR = 3_600_000L
const val DAY = 86_400_000L

data class Weather(val tempC: Double, val code: String, val daylight: Boolean, val refreshTime: Long)

data class Event(
    val id: Long,
    val title: String?,
    val rawBegin: Long,
    val rawEnd: Long,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val sameDayExtra: Int = 0,
    val switchAt: Long? = null,
)

object WeatherSource {

    fun read(context: Context, now: Long): Weather? {
        if (context.checkSelfPermission(BREEZY_PERMISSION) != PackageManager.PERMISSION_GRANTED) return null
        val resolver = context.contentResolver
        val id = resolver.query(Uri.parse("$BREEZY_BASE/locations"), null, null, null, null)?.use {
            if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow("id")) else null
        } ?: return null
        val json = resolver.query(Uri.parse("$BREEZY_BASE/weather?temperatureUnit=c"), null, "id = $id", null, null)?.use {
            if (!it.moveToFirst()) return null
            val column = it.getColumnIndex("weather").takeIf { i -> i >= 0 }
                ?: (0 until it.columnCount).firstOrNull { i -> it.getType(i) == Cursor.FIELD_TYPE_BLOB }
                ?: return null
            val bytes = it.getBlob(column) ?: return null
            GZIPInputStream(bytes.inputStream()).bufferedReader().use { r -> r.readText() }
        } ?: return null
        return parse(json, now)
    }

    private fun parse(json: String, now: Long): Weather? {
        val root = JSONObject(json)
        val current = root.optJSONObject("current") ?: return null
        val value = current.optJSONObject("temperature")?.optJSONObject("temperature")?.optDouble("value")
            ?: return null
        if (value.isNaN()) return null

        var code = current.optString("weatherCode", "")
        var daylight: Boolean? = null
        val hourly = root.optJSONArray("hourly")
        if (hourly != null) {
            for (i in 0 until hourly.length()) {
                val h = hourly.optJSONObject(i) ?: continue
                val date = h.optLong("date")
                if (now >= date && now < date + HOUR) {
                    if (h.has("isDaylight")) daylight = h.optBoolean("isDaylight")
                    if (code.isEmpty()) code = h.optString("weatherCode", "")
                    break
                }
            }
        }
        if (daylight == null) {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            daylight = hour in 7..18
        }
        return Weather(value, code, daylight, root.optLong("refreshTime"))
    }
}

object CalendarSource {

    private val PROJECTION = arrayOf(
        CalendarContract.Instances.EVENT_ID,
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY,
    )

    private val SELECTION =
        "${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}" +
            " AND IFNULL(${CalendarContract.Instances.STATUS}, 0) != ${CalendarContract.Events.STATUS_CANCELED}" +
            " AND IFNULL(${CalendarContract.Events.DELETED}, 0) = 0"

    fun next(context: Context, now: Long): Event? {
        if (context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null
        val windowEnd = now + 14 * DAY
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - DAY)
            ContentUris.appendId(it, windowEnd + DAY)
        }.build()
        val tz = TimeZone.getDefault()
        val events = mutableListOf<Event>()
        try {
            context.contentResolver.query(uri, PROJECTION, SELECTION, null, CalendarContract.Instances.BEGIN)?.use { c ->
                while (c.moveToNext()) {
                    val allDay = c.getInt(4) != 0
                    val rawBegin = c.getLong(2)
                    val rawEnd = c.getLong(3)
                    val begin = if (allDay) Logic.allDayToLocal(rawBegin, tz) else rawBegin
                    val end = if (allDay) Logic.allDayToLocal(rawEnd, tz) else rawEnd
                    if (end <= now || begin > windowEnd) continue
                    events += Event(c.getLong(0), c.getString(1), rawBegin, rawEnd, begin, end, allDay)
                }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "calendar query failed", e)
        }
        val candidates = events.map { Candidate(it.begin, it.end, it.allDay) }
        val choice = Logic.choose(candidates, now, tz) ?: return null
        return events[choice.index].copy(
            sameDayExtra = choice.sameDayExtra,
            switchAt = Logic.nextSwitch(candidates, now, tz),
        )
    }
}

object AlarmSource {

    private val CREATOR_HINTS = listOf("clock", "alarm", "sleep")

    fun next(context: Context): AlarmManager.AlarmClockInfo? {
        val info = context.getSystemService(AlarmManager::class.java).nextAlarmClock ?: return null
        val creator = info.showIntent?.creatorPackage ?: return null
        return if (CREATOR_HINTS.any { creator.contains(it, ignoreCase = true) }) info else null
    }
}
