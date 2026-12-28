package com.corewatch.companion

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.insights.Body
import com.corewatch.companion.insights.DayFacts
import com.corewatch.companion.insights.DayWindows
import com.corewatch.companion.insights.DayWindows.Part
import com.corewatch.companion.insights.Energy
import com.corewatch.companion.insights.EnergyCheck
import com.corewatch.companion.insights.EnergyDay
import com.corewatch.companion.insights.HeartMath
import com.corewatch.companion.insights.HrSpan
import com.corewatch.companion.insights.Scores
import com.corewatch.companion.insights.Sex
import com.corewatch.companion.insights.Stats
import com.corewatch.companion.insights.Still
import com.corewatch.companion.insights.UsualNight
import com.corewatch.companion.insights.WeekTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The day dial, the energy forecast, the weekly goal and the time without steps. */
class YourDayTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val today = LocalDate.of(2026, 3, 18)
    private val man = Body(30, Sex.MALE, 175f, 70f)
    private fun ms(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun clock(t: Long) = Instant.ofEpochMilli(t).atZone(zone).run { hour + minute / 60.0 }
    private fun day(ago: Int, f: DayFacts = DayFacts("")) = f.copy(day = today.minusDays(ago.toLong()).toString())

    /** Minutes after 18:00 of the evening before, as the days store them. */
    private fun nightDay(ago: Int, bed: Int, wake: Int) = day(ago, DayFacts("", bedMin = bed, wakeMin = wake))
    private fun night(end: LocalDate, bedHour: Int, wakeHour: Int): Reading {
        val a = if (bedHour > 12) ms(end.minusDays(1), bedHour) else ms(end, bedHour)
        val b = ms(end, wakeHour)
        return Reading("n-$end", ReadingType.SLEEP, a, (b - a) / 3_600_000.0, endTime = b)
    }

    // ---- the usual night and the windows ----

    @Test fun `the usual night is the middle one, also across midnight`() {
        assertNull(UsualNight.of(listOf(nightDay(0, 300, 780), nightDay(1, 300, 780)), today))
        // 23:30, 0:10 and 2:00 to 7:00, 8:00 and 11:00.
        val u = UsualNight.of(listOf(nightDay(2, 330, 780), nightDay(1, 370, 840), nightDay(0, 480, 1020)), today)!!
        assertEquals(10, u.bed)
        assertEquals(8 * 60, u.wake)
        assertEquals("0:10 to 8:00", 4 * 60 + 5, u.middle)
        assertEquals(470, u.length)
        assertNull("nights from three weeks ago don't count", UsualNight.of((20..24).map { nightDay(it, 300, 780) }, today))
    }

    @Test fun `every hour of the day has its window`() {
        val w = DayWindows(wake = 8 * 60, bed = 30) // up at 8:00, asleep by 0:30
        assertEquals(10 * 60, w.lightUntil)
        assertEquals("8.8 hours before, to the ten minutes", 15 * 60 + 40, w.coffee)
        assertEquals(11 * 60 + 10, w.strong)
        assertEquals(23 * 60 + 30, w.windDown)
        mapOf(8 * 60 to Part.LIGHT, 9 * 60 + 59 to Part.LIGHT, 10 * 60 to Part.COFFEE, 15 * 60 + 39 to Part.COFFEE, 15 * 60 + 40 to Part.DAY, 23 * 60 + 29 to Part.DAY, 23 * 60 + 30 to Part.WIND_DOWN, 29 to Part.WIND_DOWN, 30 to Part.SLEEP, 7 * 60 + 59 to Part.SLEEP)
            .forEach { (m, p) -> assertEquals("at $m", p, w.at(m)) }
        // Up at noon after a late night, to bed at 20:00: the time for coffee was over before the day began.
        val short = DayWindows(12 * 60, 20 * 60)
        assertEquals(Part.DAY, short.at(15 * 60))
        assertTrue((0 until 1440).all { short.at(it) != Part.COFFEE })
    }

    @Test fun `tonight's plan says how far it is from the usual time`() {
        val u = UsualNight(bed = 90, wake = 8 * 60 + 40, middle = 5 * 60, nights = 14)
        val p = Scores.sleepPlan(listOf(day(0, DayFacts("", sleepMin = 480))), today, 480, 7 * 60, u)
        assertEquals("23:00 instead of 1:30", 150, p.earlier)
        assertEquals("later than usual", -30, Scores.sleepPlan(emptyList(), today, 420, 9 * 60, u).earlier)
        assertNull(Scores.sleepPlan(emptyList(), today, 420, 9 * 60).earlier)
    }

    // ---- energy ----

    private fun energy(sleep: List<Reading>, to: Long, bed: Long = to, usual: UsualNight? = null, spans: List<HrSpan> = emptyList()) = Energy.curve(spans, sleep, 60, man, ms(today.minusDays(3), 0), to, bed, usual, zone)
    private val regular = (0..3).map { night(today.minusDays(it.toLong()), 23, 7) }
    private fun EnergyDay.at(h: Int, m: Int = 0) = (past + ahead).last { it.time <= ms(today, h, m) }.level

    @Test fun `an ordinary day rises in the morning, peaks in the afternoon and ends sleepy`() {
        val e = energy(regular, ms(today, 12), ms(today, 23))
        val high = Energy.today(e, ms(today, 0)).high!!
        assertTrue("high at ${clock(high.time)}", clock(high.time) in 12.0..15.0)
        assertTrue("slow in the first minutes", e.at(7, 10) < e.at(8, 30) - 10)
        assertTrue(high.level > 80)
        // The model lets people fall asleep at 30, which is just what these did at 23:00.
        assertEquals(30.0, e.at(23), 5.0)
        assertTrue(e.past.last().time <= ms(today, 12) && e.ahead.first().time > ms(today, 12))
        assertTrue(clock(Energy.today(e, ms(today, 0)).lowFrom!!) in 20.0..22.0)
        assertTrue((e.past + e.ahead).all { it.level in 5.0..100.0 })
    }

    @Test fun `a short night costs energy all day`() {
        val tired = energy(regular.drop(1) + night(today, 3, 7), ms(today, 12))
        val fresh = energy(regular, ms(today, 12))
        assertTrue(fresh.at(12) - tired.at(12) > 8)
    }

    @Test fun `who sleeps late has the high later`() {
        val late = (0..3).map { night(today.minusDays(it.toLong()), 2, 10) }
        val e = Energy.today(energy(late, ms(today, 14), ms(today.plusDays(1), 2), UsualNight(120, 600, 6 * 60, 4)), ms(today, 0))
        assertTrue("high at ${clock(e.high!!.time)}", clock(e.high!!.time) in 15.0..18.0)
        assertEquals(30.0, e.ahead.last().level, 5.0)
    }

    @Test fun `effort costs energy and wears off`() {
        val walk = (0 until 9).map { HrSpan(ms(today, 16) + it * 600_000L, 125.0, 10.0) }
        val load = walk.sumOf { HeartMath.load(it, 60, man) }
        val with = energy(regular, ms(today, 22), spans = walk)
        val without = energy(regular, ms(today, 22))
        val now = without.at(17, 30) - with.at(17, 30)
        assertTrue("$now points for a load of $load", now in 5.0..25.0)
        assertTrue(without.at(22) - with.at(22) < now * 0.6)
    }

    @Test fun `a night without the watch counts as a usual one`() {
        val u = UsualNight(23 * 60, 7 * 60, 3 * 60, 10)
        val gap = energy(regular.drop(1), ms(today, 12), usual = u)
        assertTrue(Energy.today(gap, ms(today, 0)).guessed)
        assertEquals(energy(regular, ms(today, 12)).at(12), gap.at(12), 3.0)
        // Worn all night without any sleep: the app must not make some up.
        val awake = (0 until 60).map { HrSpan(ms(today.minusDays(1), 22) + it * 600_000L, 70.0, 10.0) }
        val up = energy(regular.drop(1), ms(today, 12), usual = u, spans = awake)
        assertFalse(Energy.today(up, ms(today, 0)).guessed)
        assertTrue(up.at(12) < gap.at(12) - 20)
    }

    @Test fun `in the small hours the day before isn't over yet`() {
        val e = Energy.today(energy(regular.drop(1), ms(today, 0, 40), ms(today, 1)), ms(today, 0))
        assertNull(e.high)
        assertNotNull(e.now)
    }

    @Test fun `twenty answers show whether the forecast fits`() {
        fun logs(n: Int, feel: (Int) -> Int) = Logs((0 until n).map { LogEntry(LogKind.FEELING, it * 3_600_000L, feel(it).toDouble(), extra = "${20 + it % 5 * 15}") })
        assertNull(EnergyCheck.of(logs(19) { 1 + it % 5 }).fits)
        assertEquals(true, EnergyCheck.of(logs(20) { 1 + it % 5 }).fits)
        assertEquals("the same answer every time", false, EnergyCheck.of(logs(20) { 3 }).fits)
        assertEquals("the other way round", false, EnergyCheck.of(logs(40) { 5 - it % 5 }).fits)
        assertEquals(1.0, Stats.together(listOf(1.0 to 2.0, 2.0 to 4.0, 3.0 to 6.0)), 1e-9)
    }

    // ---- the goal for the week ----

    private fun weeks(vararg active: Int, worn: Int = 7) = active.reversed().flatMapIndexed { w, m ->
        (0 until 7).map { d -> day(w * 7 + d, DayFacts("", hrAvg = if (d < worn) 70 else null, zones = listOf(0, if (d == 0) m else 0, 0, 0))) }
    }.sortedBy { it.day }

    @Test fun `the goal is a little more than the usual week, until 150`() {
        assertEquals("new here", 150, WeekTarget.of(weeks(20), today).goal)
        // Oldest first, this week last.
        val w = WeekTarget.of(weeks(60, 80, 100, 90, 40), today)
        assertEquals(40, w.done)
        assertEquals(85, w.usual)
        assertEquals("8 % more, to the five minutes", 90, w.goal)
        assertEquals(50, w.missing)
        assertEquals("never less than half an hour", 30, WeekTarget.of(weeks(0, 5, 0), today).goal)
        assertEquals("never more than advised", 150, WeekTarget.of(weeks(500, 600, 550), today).goal)
        assertEquals(0, WeekTarget.of(weeks(500, 600, 550), today).missing)
        assertNull("weeks without the watch say nothing", WeekTarget.of(weeks(100, 100, 20, worn = 3), today).usual)
    }

    // ---- without steps ----

    @Test fun `the longest time without steps counts only with the watch on and awake`() {
        val from = ms(today, 0)
        val pulse = (0 until 144).map { from + it * 600_000L }
        fun steps(vararg hours: Int) = hours.map { Reading("s$it", ReadingType.STEPS, ms(today, it), 300.0) }
        val sleep = listOf(night(today, 23, 7))
        // Up at 7, steps at 9, 11, 16 and 20 o'clock: still from 11:10 to 16:00.
        assertEquals(290, Still.longest(steps(9, 11, 16, 20), pulse, sleep, from, ms(today, 21)))
        // The same, but the watch lay on the table from 13:00 to 14:00.
        val off = pulse.filter { it !in ms(today, 13)..ms(today, 14) }
        assertTrue(Still.longest(steps(9, 11, 16, 20), off, sleep, from, ms(today, 21))!! < 240)
        assertNull("too early to say", Still.longest(steps(9), pulse, sleep, from, ms(today, 11)))
        val desk = (7 until 21).map { Reading("d$it", ReadingType.STEPS, ms(today, it), 8.0) }
        assertEquals("a few steps at the desk are no break", 14 * 60, Still.longest(desk, pulse, sleep, from, ms(today, 21)))
    }
}
