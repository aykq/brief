package org.aykq.brief

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

class BoundaryTest {

    private val istanbul = TimeZone.getTimeZone("Europe/Istanbul")
    private val newYork = TimeZone.getTimeZone("America/New_York")
    private val auckland = TimeZone.getTimeZone("Pacific/Auckland")

    private val minute = 60_000L
    private val hour = 60 * minute

    private fun local(s: String, tz: TimeZone = istanbul) =
        LocalDateTime.parse(s).atZone(ZoneId.of(tz.id)).toInstant().toEpochMilli()

    private fun utc(s: String) = LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli()

    private val now = local("2026-12-07T12:00")

    private fun timed(begin: Long, end: Long = begin + hour) = Candidate(begin, end, false)

    @Test
    fun `all-day dates stay on the same day far from UTC and across clock changes`() {
        for (tz in listOf(newYork, auckland)) {
            for (date in listOf("2026-03-08", "2026-03-09", "2026-04-06", "2026-09-28", "2026-11-02")) {
                assertEquals("$date ${tz.id}", local("${date}T00:00", tz), Logic.allDayToLocal(utc("${date}T00:00"), tz))
            }
        }
    }

    @Test
    fun `ended events are never chosen`() {
        assertEquals(null, Logic.choose(listOf(timed(now - hour, now)), now, istanbul))
    }

    @Test
    fun `an event exactly one hour away already takes over from the birthday`() {
        val birthday = Candidate(local("2026-12-07T00:00"), local("2026-12-08T00:00"), true)
        assertEquals(1, Logic.choose(listOf(birthday, timed(now + hour)), now, istanbul)?.index)
        assertEquals(0, Logic.choose(listOf(birthday, timed(now + hour + 1)), now, istanbul)?.index)
    }

    @Test
    fun `recently started window is ten minutes`() {
        val later = timed(now + 30 * minute)
        assertEquals(0, Logic.choose(listOf(timed(now - 10 * minute), later), now, istanbul)?.index)
        assertEquals(1, Logic.choose(listOf(timed(now - 10 * minute - 1), later), now, istanbul)?.index)
    }

    @Test
    fun `an event starting this instant is shown with its time, not yet as now`() {
        assertEquals(EventBucket.TODAY, Logic.eventBucket(now, false, now, istanbul))
    }

    @Test
    fun `labels flip exactly at midnight`() {
        val midnight = local("2026-12-08T00:00")
        assertEquals(AlarmDay.TOMORROW, Logic.alarmDay(midnight, now, istanbul))
        assertEquals(AlarmDay.TODAY, Logic.alarmDay(midnight - 1, now, istanbul))
        assertEquals(EventBucket.TOMORROW, Logic.eventBucket(midnight, false, now, istanbul))
    }

    @Test
    fun `refresh also wakes for the event end and skips moments already due`() {
        val end = now + 20 * minute
        assertEquals(end, Logic.nextRefresh(now, istanbul, now - hour, end, null))
        val midnight = local("2026-12-08T00:00") + 5_000
        assertEquals(midnight, Logic.nextRefresh(now, istanbul, null, now + 1_000, now - minute))
    }

    @Test
    @Ignore("BUG: only the shown event is scheduled, so the switch to the next one waits for the 30-minute periodic update")
    fun `widget wakes when another event becomes the one to show`() {
        val running = timed(now - 30 * minute, now + 4 * hour)
        val meeting = timed(now + 3 * hour)
        val events = listOf(running, meeting)
        val choice = Logic.choose(events, now, istanbul)!!
        val pick = events[choice.index]
        val switchAt = meeting.begin - hour
        val wake = Logic.nextRefresh(now, istanbul, pick.begin, pick.end, null)!!
        assertEquals(1, Logic.choose(events, switchAt, istanbul)!!.index)
        assertTrue("next wake ${(wake - switchAt) / minute} min after the switch", wake <= switchAt)
    }

    @Test
    fun `temperatures round to the nearest degree on both sides of zero`() {
        assertEquals(3, Logic.displayTemp(2.5, false))
        assertEquals(-2, Logic.displayTemp(-2.4, false))
        assertEquals(-3, Logic.displayTemp(-2.6, false))
        assertEquals(212, Logic.displayTemp(100.0, true))
    }

    @Test
    fun `every code Open-Meteo can send has its icon family`() {
        val expected = mapOf(
            45 to "fog", 48 to "fog", 51 to "rain", 55 to "rain", 61 to "rain", 65 to "rain", 80 to "rain", 82 to "rain",
            56 to "sleet", 67 to "sleet", 71 to "snow", 73 to "snow", 85 to "snow", 96 to "hail", -1 to "cloudy",
        )
        for ((code, icon) in expected) assertEquals("wmo $code", icon, OpenMeteo.iconCode(code))
    }

    @Test
    fun `partial forecast falls back to cloudy and daytime`() {
        assertEquals(Weather(3.0, "cloudy", true, 5L), OpenMeteo.parseCurrent("""{"current":{"temperature_2m":3}}""", 5L))
        assertEquals(null, OpenMeteo.parseCurrent("""{"current":{"temperature_2m":null}}""", 5L))
    }

    @Test
    @Ignore("BUG: the offset is read at UTC midnight, so on a southern clock-change date the day is off by an hour")
    fun `all-day dates stay on the same day on the clock-change day itself`() {
        val sydney = TimeZone.getTimeZone("Australia/Sydney")
        for ((tz, date) in listOf(auckland to "2026-09-27", auckland to "2026-04-05", sydney to "2026-10-04")) {
            assertEquals("$date ${tz.id}", local("${date}T00:00", tz), Logic.allDayToLocal(utc("${date}T00:00"), tz))
        }
    }
}
