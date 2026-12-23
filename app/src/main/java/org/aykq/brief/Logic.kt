package org.aykq.brief

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

enum class EventBucket { NOW, TODAY, TOMORROW, LATER }

enum class AlarmDay { TODAY, TOMORROW, WEEKDAY, DATE }

data class Candidate(val begin: Long, val end: Long, val allDay: Boolean)

data class Choice(val index: Int, val sameDayExtra: Int)

private const val URGENT_WINDOW = 3_600_000L

// nextRefresh must wake exactly when this window ends, or a stale event stays shown.
private const val RECENT_START_WINDOW = 600_000L

object Logic {

    fun startOfDay(now: Long, plusDays: Int, tz: TimeZone): Long = Calendar.getInstance(tz).apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, plusDays)
    }.timeInMillis

    // All-day instances are stored at UTC midnight; shift to local midnight or birthdays move a day.
    fun allDayToLocal(utc: Long, tz: TimeZone): Long {
        val date = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
        return GregorianCalendar(tz).apply {
            clear()
            set(date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    private fun best(events: List<Candidate>, candidates: List<Int>, now: Long): Int {
        fun key(i: Int): Triple<Long, Long, Long> {
            val e = events[i]
            val d = e.begin - now
            return when {
                d >= 0 -> Triple(0L, d, 0L)
                -d <= RECENT_START_WINDOW -> Triple(0L, -d, 1L)
                else -> Triple(1L, e.end, 0L)
            }
        }
        return candidates.minWith(compareBy<Int>({ key(it).first }, { key(it).second }, { key(it).third }, { it }))
    }

    private val FAHRENHEIT_COUNTRIES = setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW", "FM", "MH")

    fun contentScale(hostRatio: Float?): Float =
        if (hostRatio != null && hostRatio > 0.3f && hostRatio < 1f) 1f / hostRatio else 1f

    // Measured on device: a line of the "sec" font is ~1.34x its text size; lower values clip the last line.
    private const val LINE_HEIGHT = 1.34f

    fun fitScale(scale: Float, heightDp: Int?, lines: Int): Float {
        if (heightDp == null || heightDp <= 0) return scale
        val contentAtOne = 72f * LINE_HEIGHT - 8f + 20f * LINE_HEIGHT + lines * (14f * LINE_HEIGHT + 6f)
        val available = heightDp - 8f
        return minOf(scale, available / contentAtOne)
    }

    fun autoFahrenheit(regionalUnit: String?, cityCountry: String?): Boolean = when (regionalUnit) {
        "fahrenhe" -> true
        "celsius", "kelvin" -> false
        else -> cityCountry?.uppercase() in FAHRENHEIT_COUNTRIES
    }

    fun displayTemp(celsius: Double, fahrenheit: Boolean): Int =
        Math.round(if (fahrenheit) celsius * 9 / 5 + 32 else celsius).toInt()

    fun choose(events: List<Candidate>, now: Long, tz: TimeZone): Choice? {
        val live = events.indices.filter { events[it].end > now }
        if (live.isEmpty()) return null
        val urgent = live.filter { !events[it].allDay && events[it].begin <= now + URGENT_WINDOW }
        if (urgent.isNotEmpty()) {
            return Choice(best(events, urgent, now), 0)
        }
        val tomorrow = startOfDay(now, 1, tz)
        val pick = live.firstOrNull { events[it].allDay && events[it].begin < tomorrow }
            ?: best(events, live, now)
        val event = events[pick]
        if (!event.allDay) return Choice(pick, 0)
        val dayStart = maxOf(event.begin, startOfDay(now, 0, tz))
        val dayEnd = startOfDay(dayStart, 1, tz)
        val extra = live.count { it != pick && events[it].allDay && events[it].begin < dayEnd && events[it].end > dayStart }
        return Choice(pick, extra)
    }

    fun nextSwitch(events: List<Candidate>, now: Long, tz: TimeZone): Long? {
        val times = sortedSetOf(startOfDay(now, 1, tz))
        for (e in events) {
            times.add(e.begin - URGENT_WINDOW)
            times.add(e.begin)
            times.add(e.begin + RECENT_START_WINDOW + 1)
            times.add(e.end)
        }
        // A just-started event loses to the next one halfway between their starts.
        val begins = events.map { it.begin }.sorted()
        for (i in begins.indices) {
            var j = i + 1
            while (j < begins.size && begins[j] - begins[i] <= 2 * RECENT_START_WINDOW) {
                times.add((begins[i] + begins[j] + 1) / 2)
                j++
            }
        }
        val shown = choose(events, now, tz)
        return times.tailSet(now + 1).firstOrNull { choose(events, it, tz) != shown }?.coerceAtLeast(now + 1_001)
    }

    fun eventBucket(begin: Long, allDay: Boolean, now: Long, tz: TimeZone): EventBucket {
        val bucket = when {
            begin < now -> EventBucket.NOW
            begin >= startOfDay(now, 2, tz) -> EventBucket.LATER
            begin >= startOfDay(now, 1, tz) -> EventBucket.TOMORROW
            else -> EventBucket.TODAY
        }
        return if (allDay && bucket == EventBucket.NOW) EventBucket.TODAY else bucket
    }

    fun alarmDay(trigger: Long, now: Long, tz: TimeZone): AlarmDay = when {
        trigger < startOfDay(now, 1, tz) -> AlarmDay.TODAY
        trigger < startOfDay(now, 2, tz) -> AlarmDay.TOMORROW
        trigger < startOfDay(now, 7, tz) -> AlarmDay.WEEKDAY
        else -> AlarmDay.DATE
    }

    fun nextRefresh(
        now: Long,
        tz: TimeZone,
        eventBegin: Long?,
        eventEnd: Long?,
        alarmTime: Long?,
        switchAt: Long? = null,
    ): Long? {
        val candidates = mutableListOf(startOfDay(now, 1, tz) + 5_000)
        if (eventBegin != null) {
            candidates += eventBegin
            candidates += eventBegin + RECENT_START_WINDOW
        }
        if (eventEnd != null) candidates += eventEnd
        if (alarmTime != null) candidates += alarmTime + 60_000
        if (switchAt != null) candidates += switchAt
        val next = candidates.filter { it > now + 1_000 }.minOrNull() ?: return null
        // One wake, not two a moment apart, when the switch is right after another boundary.
        return if (switchAt != null && switchAt - next in 0..1_000) switchAt else next
    }
}
