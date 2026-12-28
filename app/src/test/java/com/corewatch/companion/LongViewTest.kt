package com.corewatch.companion

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.Workout
import com.corewatch.companion.insights.Body
import com.corewatch.companion.insights.DayFacts
import com.corewatch.companion.insights.LongView
import com.corewatch.companion.insights.Scores
import com.corewatch.companion.insights.Sex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class LongViewTest {
    private val today = LocalDate.of(2026, 6, 30)
    private val body = Body(40, Sex.MALE, 178f, 74f)

    /** [n] days up to today: the last 30 with [now] steps, those before with [then]. */
    private fun days(n: Int, now: Int, then: Int) = (n - 1 downTo 0).map { i ->
        DayFacts(today.minusDays(i.toLong()).toString(), steps = if (i < 30) now else then, hrAvg = 70, restingHr = if (i < 30) 60 else 68, zones = listOf(0, 20, 0, 0), sleepMin = 450)
    }

    @Test fun `habits against the months before`() {
        val d = days(120, 8000, 4000)
        val l = LongView.of(d, emptySet(), body, Scores.fitness(d, body), today)
        assertEquals(90, l.days)
        val now = Scores.habits(d, body, emptySet()).associateBy { it.name }
        fun way(name: String) = l.way(now.getValue(name), l.before(now.getValue(name))!!)
        assertEquals(LongView.Way.BETTER, way("Steps"))
        assertEquals("4,000 a day", l.before(now.getValue("Steps"))!!.value)
        assertEquals(LongView.Way.BETTER, way("Resting heart rate"))
        assertEquals(LongView.Way.SAME, way("Time asleep"))
        // The weight of those months isn't known, so BMI has nothing to compare with.
        assertNull(l.before(now.getValue(Scores.BMI)))
        assertTrue(l.vo2max!! < Scores.fitness(d, body)!!.vo2max)
        val back = days(120, 4000, 8000).let { b -> LongView.of(b, emptySet(), body, null, today).let { v -> Scores.habits(b, body, emptySet()).first { it.name == "Steps" }.let { p -> v.way(p, v.before(p)!!) } } }
        assertEquals(LongView.Way.WORSE, back)
    }

    @Test fun `nothing is compared with too few days`() {
        val d = days(40, 8000, 4000)
        val l = LongView.of(d, emptySet(), body, null, today)
        assertEquals(10, l.days)
        assertNull(l.before(Scores.habits(d, body, emptySet()).first()))
        // Longer ago than half a year is another life.
        assertEquals(150, LongView.of(days(400, 1, 1), emptySet(), body, null, today).days)
    }

    @Test fun `strength training is counted by days`() {
        fun at(day: Int, hour: Int) = LocalDate.of(2026, 6, day).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val logs = Logs(listOf(
            LogEntry(LogKind.STRENGTH, at(2, 9), 20.0, 10.0, "Squat"), LogEntry(LogKind.STRENGTH, at(2, 10), 20.0, 10.0, "Squat"),
            LogEntry(LogKind.GUIDED, at(5, 9), 14.0, null, "Legs", "legs"), LogEntry(LogKind.GUIDED, at(6, 9), 5.0, null, "Desk break", "desk"),
            LogEntry(LogKind.GUIDED, at(7, 9), 37.0, null, "Fast and easy walk", "walk-fast;1;0;0-300e"),
        ))
        fun workout(day: Int, sport: Int, min: Double) = Reading(type = ReadingType.EXERCISE, time = at(day, 18), endTime = at(day, 18) + (min * 60_000).toLong(), value = min, workout = Workout(sport, 0, 0, 0, 0, 0, 0))
        val data = Readings(listOf(workout(5, 23, 30.0), workout(9, 86, 25.0), workout(10, 11, 60.0), workout(11, 23, 2.0)))
        val s = LongView.strengthDays(logs, data, ZoneOffset.UTC)
        assertEquals(listOf(2, 5, 9), s.map { it.dayOfMonth }.sorted())
        val part = Scores.habits(days(30, 8000, 8000), body, s).first { it.name == "Strength training" }
        assertEquals("0.7 days a week", part.value)
        val none = Scores.habits(days(28, 8000, 8000), body, emptySet()).first { it.name == "Strength training" }
        assertEquals("none" to 0, none.value to none.points)
        assertNotNull(none.explain)
    }
}
