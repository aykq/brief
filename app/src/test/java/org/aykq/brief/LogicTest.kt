package org.aykq.brief

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

class LogicTest {

    private val istanbul = TimeZone.getTimeZone("Europe/Istanbul")
    private val berlin = TimeZone.getTimeZone("Europe/Berlin")

    private fun local(s: String, tz: TimeZone = istanbul) =
        LocalDateTime.parse(s).atZone(ZoneId.of(tz.id)).toInstant().toEpochMilli()

    private fun utc(s: String) = LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli()

    private val now = local("2026-12-07T20:00")

    @Test
    fun allDayUtcMidnightBecomesLocalMidnight() {
        assertEquals(local("2026-12-08T00:00"), Logic.allDayToLocal(utc("2026-12-08T00:00"), istanbul))
    }

    @Test
    fun birthdayTomorrowIsTomorrowAndLosesToTodaysAllDayEvent() {
        val begin = Logic.allDayToLocal(utc("2026-12-08T00:00"), istanbul)
        val end = Logic.allDayToLocal(utc("2026-12-09T00:00"), istanbul)
        assertEquals(EventBucket.TOMORROW, Logic.eventBucket(begin, true, now, istanbul))
        val startedToday = Logic.allDayToLocal(utc("2026-12-07T00:00"), istanbul)
        val choice = Logic.choose(listOf(Candidate(begin, end, true), Candidate(startedToday, startedToday + DAY, true)), now, istanbul)
        assertEquals(1, choice?.index)
    }

    @Test
    fun allDayTodayAlreadyStartedIsToday() {
        val begin = Logic.allDayToLocal(utc("2026-12-07T00:00"), istanbul)
        assertEquals(EventBucket.TODAY, Logic.eventBucket(begin, true, now, istanbul))
    }

    @Test
    fun timedBuckets() {
        assertEquals(EventBucket.TODAY, Logic.eventBucket(local("2026-12-07T22:00"), false, now, istanbul))
        assertEquals(EventBucket.NOW, Logic.eventBucket(local("2026-12-07T19:58"), false, now, istanbul))
        assertEquals(EventBucket.TOMORROW, Logic.eventBucket(local("2026-12-08T23:59"), false, now, istanbul))
        assertEquals(EventBucket.LATER, Logic.eventBucket(local("2026-12-09T00:00"), false, now, istanbul))
    }

    private fun timedAt(begin: Long, end: Long) = Candidate(begin, end, false)

    private val hour = 3_600_000L
    private val minute = 60_000L

    @Test
    fun justStartedBeatsLaterEventButNotImminentOne() {
        val started = timedAt(now - minute, now + hour)
        val inThreeHours = timedAt(now + 3 * hour, now + 4 * hour)
        val inOneMinute = timedAt(now + minute, now + hour)
        assertEquals(0, Logic.choose(listOf(started, inThreeHours), now, istanbul)?.index)
        assertEquals(1, Logic.choose(listOf(started, inOneMinute), now, istanbul)?.index)
    }

    @Test
    fun startedTwoMinutesAgoBeatsEventInThreeHours() {
        val events = listOf(timedAt(now + 3 * hour, now + 4 * hour), timedAt(now - 2 * minute, now + hour))
        assertEquals(1, Logic.choose(events, now, istanbul)?.index)
    }

    @Test
    fun upcomingWinsDistanceTieAgainstRecentlyStarted() {
        val events = listOf(timedAt(now - minute, now + hour), timedAt(now + minute, now + hour))
        assertEquals(1, Logic.choose(events, now, istanbul)?.index)
    }

    @Test
    fun longRunningEventLosesToUpcomingOne() {
        val events = listOf(timedAt(now - 30 * minute, now + hour), timedAt(now + 45 * minute, now + 2 * hour))
        assertEquals(1, Logic.choose(events, now, istanbul)?.index)
    }

    @Test
    fun amongLongRunningEventsTheOneEndingFirstWins() {
        val events = listOf(timedAt(now - 2 * hour, now + 3 * hour), timedAt(now - 3 * hour, now + hour))
        assertEquals(1, Logic.choose(events, now, istanbul)?.index)
    }

    private fun allDay(dateUtc: String, days: Int = 1): Candidate {
        val begin = Logic.allDayToLocal(utc("${dateUtc}T00:00"), istanbul)
        return Candidate(begin, begin + days * DAY, true)
    }

    private fun timed(start: String, minutes: Int = 60) =
        Candidate(local(start), local(start) + minutes * 60_000L, false)

    @Test
    fun todaysBirthdayBeatsTomorrowsBirthday() {
        val at = local("2026-12-08T00:10")
        val choice = Logic.choose(listOf(allDay("2026-12-08"), allDay("2026-12-09")), at, istanbul)
        assertEquals(Choice(0, 0), choice)
    }

    @Test
    fun todaysBirthdayBeatsTimedEventLaterToday() {
        val at = local("2026-12-08T09:00")
        val choice = Logic.choose(listOf(allDay("2026-12-08"), timed("2026-12-08T14:00")), at, istanbul)
        assertEquals(0, choice?.index)
    }

    @Test
    fun timedEventWithinAnHourOrRunningBeatsTodaysBirthday() {
        val soon = Logic.choose(listOf(allDay("2026-12-08"), timed("2026-12-08T09:50")), local("2026-12-08T09:00"), istanbul)
        assertEquals(1, soon?.index)
        val running = Logic.choose(listOf(allDay("2026-12-08"), timed("2026-12-08T08:00", 120)), local("2026-12-08T09:00"), istanbul)
        assertEquals(1, running?.index)
    }

    @Test
    fun severalAllDayEventsOnTheShownDayAreCounted() {
        val at = local("2026-12-08T09:00")
        val events = listOf(allDay("2026-12-08"), allDay("2026-12-08"), allDay("2026-12-09"))
        assertEquals(Choice(0, 1), Logic.choose(events, at, istanbul))
        val tomorrowOnly = listOf(allDay("2026-12-09"), allDay("2026-12-09"), timed("2026-12-10T10:00"))
        assertEquals(Choice(0, 1), Logic.choose(tomorrowOnly, at, istanbul))
    }

    @Test
    fun multiDayEventCoveringTodayCountsAsToday() {
        val at = local("2026-12-08T09:00")
        val trip = allDay("2026-12-07", 3)
        assertEquals(0, Logic.choose(listOf(trip, allDay("2026-12-09")), at, istanbul)?.index)
    }

    @Test
    fun withoutTodayEventsTheClosestUpcomingWins() {
        val at = local("2026-12-08T09:00")
        val events = listOf(allDay("2026-12-10"), timed("2026-12-09T10:00"), timed("2026-12-08T08:00", 30))
        assertEquals(1, Logic.choose(events, at, istanbul)?.index)
        assertEquals(null, Logic.choose(emptyList(), at, istanbul))
    }

    @Test
    fun alarmDays() {
        assertEquals(AlarmDay.TODAY, Logic.alarmDay(local("2026-12-07T23:30"), now, istanbul))
        assertEquals(AlarmDay.TOMORROW, Logic.alarmDay(local("2026-12-08T07:00"), now, istanbul))
        assertEquals(AlarmDay.WEEKDAY, Logic.alarmDay(local("2026-12-10T07:00"), now, istanbul))
        assertEquals(AlarmDay.WEEKDAY, Logic.alarmDay(local("2026-12-13T23:59"), now, istanbul))
        assertEquals(AlarmDay.DATE, Logic.alarmDay(local("2026-12-14T00:00"), now, istanbul))
    }

    @Test
    fun startOfDayHandlesDaylightSaving() {
        val beforeSwitch = local("2026-03-28T12:00", berlin)
        assertEquals(local("2026-03-29T00:00", berlin), Logic.startOfDay(beforeSwitch, 1, berlin))
        assertEquals(local("2026-03-30T00:00", berlin), Logic.startOfDay(beforeSwitch, 2, berlin))
    }

    @Test
    fun nextRefreshPicksEarliestFutureBoundary() {
        val midnight = local("2026-12-08T00:00") + 5_000
        assertEquals(midnight, Logic.nextRefresh(now, istanbul, null, null, null))
        val begin = local("2026-12-07T21:00")
        assertEquals(begin, Logic.nextRefresh(now, istanbul, begin, begin + 3_600_000, null))
        val started = now - 60_000
        assertEquals(started + 600_000, Logic.nextRefresh(now, istanbul, started, now + 3_600_000, null))
        val alarm = local("2026-12-07T20:30")
        assertEquals(alarm + 60_000, Logic.nextRefresh(now, istanbul, null, null, alarm))
    }

    @Test
    fun fitScaleShrinksOnlyWhenContentOverflows() {
        val oneUi = Logic.contentScale(0.71428573f)
        assertEquals(oneUi, Logic.fitScale(oneUi, 214, 1), 0f)
        val twoLines = Logic.fitScale(oneUi, 214, 2)
        assertEquals(true, twoLines < oneUi && twoLines > 1.2f)
        assertEquals(oneUi, Logic.fitScale(oneUi, null, 2), 0f)
    }
}
