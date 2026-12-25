package com.corewatch.companion

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.SleepSegment
import com.corewatch.companion.data.SleepStage
import com.corewatch.companion.insights.Body
import com.corewatch.companion.insights.ChestResult
import com.corewatch.companion.insights.Checks
import com.corewatch.companion.insights.CuffState
import com.corewatch.companion.insights.DayFacts
import com.corewatch.companion.insights.Goals
import com.corewatch.companion.insights.HeartMath
import com.corewatch.companion.insights.HrvState
import com.corewatch.companion.insights.InsightsBuilder
import com.corewatch.companion.insights.Labs
import com.corewatch.companion.insights.MarkState
import com.corewatch.companion.insights.Markers
import com.corewatch.companion.insights.Metric
import com.corewatch.companion.insights.Pressure
import com.corewatch.companion.insights.Scores
import com.corewatch.companion.insights.Sex
import com.corewatch.companion.insights.Signs
import com.corewatch.companion.insights.WalkTest
import com.corewatch.companion.insights.Walking
import com.corewatch.companion.insights.Walks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** All values here are made up. */
class BiomarkersTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val today = LocalDate.of(2026, 12, 23)
    private val man = Body(40, Sex.MALE, 175f, 70f)
    private val min = 60_000L
    private fun ms(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun day(ago: Int, f: DayFacts = DayFacts("")) = f.copy(day = today.minusDays(ago.toLong()).toString())
    private fun check(d: LocalDate, h: Int, hrv: Double, breaths: Double? = 14.0) =
        Checks.entry(ms(d, h), ChestResult(emptyList(), emptyList(), hrv, 58.0, breaths, 2, null))

    // ---- morning check ----

    @Test fun `the first check of the morning counts, and nothing gets lost on the way`() {
        val logs = Logs(listOf(check(today, 1, 80.0), check(today, 7, 41.3), check(today, 8, 60.0), check(today, 20, 20.0), check(today.minusDays(1), 6, 39.0, null)).sortedBy { it.time })
        val m = Checks.mornings(logs, zone)
        assertEquals(41.3, m.getValue(today).hrv, 0.0)
        assertEquals(58.0, m.getValue(today).pulse, 0.0)
        assertEquals(14.0, m.getValue(today).breaths!!, 0.0)
        assertEquals(2, m.getValue(today).bad)
        assertNull("uneven breathing stays unknown", m.getValue(today.minusDays(1)).breaths)
        assertEquals(5, Checks.all(logs).size)
    }

    @Test fun `variability is learned first and then compared by the week`() {
        fun days(vararg v: Double?) = v.mapIndexed { i, h -> day(v.lastIndex - i, DayFacts("", hrv = h)) }
        val new = HrvState.of(days(40.0, 42.0, 38.0))
        assertEquals(MarkState.LEARNING, new.state)
        assertEquals(40.0, new.week!!, 0.1)
        assertEquals(3, new.mornings)
        val steady = List(20) { listOf(38.0, 42.0, 40.0, 44.0, 36.0)[it % 5] }
        assertEquals(MarkState.NORMAL, HrvState.of(days(*steady.toTypedArray())).state)
        val one = HrvState.of(days(*(steady + 25.0).toTypedArray()))
        assertEquals("one low morning is no low week", MarkState.NORMAL, one.state)
        assertEquals(MarkState.LOW, HrvState.of(days(*(steady + List(6) { 27.0 }).toTypedArray())).state)
        assertEquals(MarkState.HIGH, HrvState.of(days(*(steady + List(6) { 60.0 }).toTypedArray())).state)
        assertNull("two mornings are no week", HrvState.of(days(*(steady + listOf(null, null, null, null, null, 40.0, 41.0)).toTypedArray())).week)
    }

    @Test fun `variability joins the readiness only when it is known what is usual`() {
        val good = DayFacts("", sleepMin = 480, sleepScore = 80, nightHr = 55, load = 30.0)
        fun parts(n: Int, last: Double?, before: (Int) -> Double = { 40.0 + it % 3 }) =
            Scores.readiness((n downTo 1).map { day(it, good.copy(hrv = before(it))) } + day(0, good.copy(hrv = last)), n, 480)!!
        val name = "Heart-rate variability"
        assertTrue(parts(5, 40.0).parts.none { it.name == name })
        assertTrue("no check this morning", parts(20, null).parts.none { it.name == name })
        val fine = parts(20, 40.0)
        assertEquals(15, fine.parts.first { it.name == name }.weight)
        val low = parts(20, 24.0) { if (it <= 5) 25.0 else 40.0 + it % 3 }
        assertTrue("${low.score} is less than ${fine.score}", low.score < fine.score)
    }

    @Test fun `faster breathing counts as a second body sign`() {
        fun days(breaths: Double) = (12 downTo 0).map { day(it, DayFacts("", sleepMin = 450, night = if (it < 2) 66.0 else 55.0 + it % 2, nightWorn = 100, breaths = if (it == 0) breaths else 14.0)) }
        assertTrue(Signs.of(days(19.0), 12).reasons.any { it.contains("19 breaths") })
        assertTrue(Signs.of(days(15.0), 12).reasons.none { it.contains("breaths") })
    }

    // ---- cuff ----

    private fun cuff(d: LocalDate, h: Int, sys: Int, dia: Int, m: Int = 0) = LogEntry(LogKind.CUFF, ms(d, h, m), sys.toDouble(), dia.toDouble())
    private fun wrist(t: Long, sys: Int, dia: Int) = Reading("bp-$t", ReadingType.BLOOD_PRESSURE, t, sys.toDouble(), dia.toDouble())

    @Test fun `limits for measuring at home`() {
        assertEquals(Pressure.NORMAL, Pressure.of(119, 69))
        assertEquals(Pressure.ELEVATED, Pressure.of(120, 65))
        assertEquals(Pressure.ELEVATED, Pressure.of(110, 70))
        assertEquals(Pressure.HIGH, Pressure.of(135, 70))
        assertEquals(Pressure.HIGH, Pressure.of(118, 85))
        assertEquals(Pressure.LOW, Pressure.of(88, 62))
    }

    @Test fun `the first day is left out, and it takes twelve readings on three days`() {
        val three = (2 downTo 0).flatMap { a -> val d = today.minusDays(a.toLong()); List(4) { cuff(d, if (it < 2) 7 else 20, if (a == 2) 150 else 124, if (a == 2) 95 else 76, it % 2) } }
        val c = CuffState.of(Logs(three), emptyList(), zone)
        assertEquals(124, c.sys)
        assertEquals(76, c.dia)
        assertTrue(c.enough)
        assertEquals(Pressure.ELEVATED, c.level)
        val one = CuffState.of(Logs(three.take(4)), emptyList(), zone)
        assertEquals("with one day there is nothing to leave out", 150, one.sys)
        assertFalse(one.enough)
        assertNull(CuffState.of(Logs(emptyList()), emptyList(), zone).level)
    }

    @Test fun `the watch is trusted only when it stays close to the cuff`() {
        fun state(n: Int, off: (Int) -> Int): CuffState {
            val c = (0 until n).map { cuff(today.minusDays(it.toLong()), 8, 125, 80) }.sortedBy { it.time }
            return CuffState.of(Logs(c), c.mapIndexed { i, e -> wrist(e.time + 9 * min, 125 + off(i), 80 + off(i) / 2) }, zone)
        }
        assertNull("too few to say", state(5) { 0 }.fits)
        assertEquals(true, state(8) { if (it % 2 == 0) 3 else -1 }.fits)
        assertEquals("always too low", false, state(8) { -12 }.fits)
        assertEquals("right on average, but all over the place", false, state(8) { if (it % 2 == 0) 14 else -14 }.fits)
        val far = CuffState.of(Logs(listOf(cuff(today, 8, 125, 80))), listOf(wrist(ms(today, 9), 125, 80)), zone)
        assertTrue("an hour later is another moment", far.pairs.isEmpty())
    }

    // ---- walk test ----

    @Test fun `the one-mile walk follows the formula`() {
        // 6.9652 + 0.0091 × 154.3 − 0.0257 × 40 + 0.5955 − 0.2240 × 14 − 0.0115 × 140 = 3.191 l/min, for 70 kg 45.6
        assertEquals(45.6, WalkTest.vo2max(man, 14.0, 140)!!, 0.1)
        assertTrue(WalkTest.vo2max(man, 13.0, 140)!! > WalkTest.vo2max(man, 15.0, 140)!!)
        assertNull("nobody walks a mile in five minutes", WalkTest.vo2max(man, 5.0, 140))
        assertNull(WalkTest.vo2max(man.copy(sex = Sex.UNSET), 14.0, 140))
        assertNull(WalkTest.vo2max(man, 14.0, 14))
    }

    @Test fun `a walk test replaces the estimate for three months`() {
        fun test(ago: Long) = WalkTest.latest(Logs(listOf(LogEntry(LogKind.TEST, ms(today.minusDays(ago), 9), 44.0, 14.0, "mile"))), today, zone)
        val days = (5 downTo 0).map { day(it, DayFacts("", restingHr = 60, hrAvg = 70)) }
        val f = Scores.fitness(days, man, test(30))!!
        assertEquals(44.0, f.vo2max, 0.0)
        assertEquals(today.minusDays(30), f.measured)
        assertNull(test(90))
        assertNull(Scores.fitness(days, man, null)!!.measured)
        assertNotNull("a test needs no nights with the watch", Scores.fitness(emptyList(), man, test(1)))
        assertEquals("a typical man of 35 has the fitness age 35", 35, HeartMath.fitnessAge(HeartMath.typicalVo2(35, Sex.MALE), Sex.MALE))
    }

    // ---- blood tests ----

    @Test fun `units turn into each other and back`() {
        val a1c = Labs.ALL.first { it.id == "hba1c" }
        assertEquals("39", a1c.units[1].show(5.7))
        assertEquals("48", a1c.units[1].show(6.5))
        assertEquals("2.6", Labs.ALL.first { it.id == "ldl" }.units[1].show(100.0))
        assertEquals("1.7", Labs.ALL.first { it.id == "trig" }.units[1].show(150.0))
        Labs.ALL.forEach { t -> t.units.forEach { u -> assertEquals(t.id, 42.0, u.base(42.0 * u.factor + u.plus), 1e-9) } }
        assertEquals("ids are stored, so each may exist only once", Labs.ALL.size, Labs.ALL.map { it.id }.distinct().size)
        assertTrue(Labs.ALL.all { it.group in Labs.GROUPS })
    }

    @Test fun `a result keeps the laboratory's own range`() {
        val ldl = Labs.ALL.first { it.id == "ldl" }
        val r = Labs.result(Labs.entry(ldl, ldl.units[1], 3.4, null, 3.0, ms(today, 12)))!!
        assertEquals("3.4 mmol/L", r.text)
        assertEquals(MarkState.HIGH, r.state)
        assertEquals("up to 3.0", r.range.text(r.unit))
        assertEquals(MarkState.PLAIN, Labs.result(Labs.entry(ldl, ldl.units[0], 130.0, null, null, 0))!!.state)
        val hb = Labs.ALL.first { it.id == "hb" }
        assertEquals("only women have 12.5 in range", MarkState.LOW, hb.range(Sex.MALE).state(12.5))
        assertEquals(MarkState.NORMAL, hb.range(Sex.FEMALE).state(12.5))
        assertEquals("without the sex it doesn't stand out", MarkState.NORMAL, hb.range(Sex.UNSET).state(12.5))
        assertNull("a test this version doesn't know", Labs.result(LogEntry(LogKind.LAB, 0, 1.0, text = "later")))
    }

    // ---- from the watch ----

    private fun walk(cadence: List<Int>, pulse: List<Int>): Pair<List<Reading>, List<Reading>> {
        val t = ms(today, 18)
        return cadence.mapIndexed { i, c -> Reading("c$i", ReadingType.CADENCE, t + i * min, c.toDouble(), endTime = t + (i + 1) * min) } to
            pulse.mapIndexed { i, p -> Reading("h$i", ReadingType.HEART_RATE, t + (i + 1) * min, p.toDouble()) }
    }

    @Test fun `the drop after a walk needs two minutes of standing still`() {
        fun drop(c: List<Int>, p: List<Int>) = walk(c, p).let { (a, b) -> Walks.drop(a, b) }
        assertEquals(30, drop(listOf(110, 112, 115, 0, 4), listOf(118, 121, 125, 108, 95)))
        assertNull("still walking slowly", drop(listOf(110, 112, 115, 60, 60), listOf(118, 121, 125, 108, 95)))
        assertNull("the recording ended with the walk", drop(listOf(110, 112, 115), listOf(118, 121, 125)))
        assertNull("a stroll is no effort to recover from", drop(listOf(80, 82, 80, 0, 0), listOf(98, 99, 99, 90, 85)))
        assertEquals("the last stop counts", 20, drop(listOf(110, 110, 110, 0, 0, 110, 110, 110, 0, 0), listOf(110, 115, 120, 100, 90, 105, 112, 118, 104, 98)))
    }

    /** [n] days with a night from 23:00 to 7:00 at 55 bpm and 80 bpm by day, a sample every ten minutes. */
    private fun wearing(n: Int): Readings {
        val out = ArrayList<Reading>()
        for (a in n downTo 0) {
            val d = today.minusDays(a.toLong())
            for (i in 0 until if (a == 0) 126 else 144) { val t = ms(d, 0) + i * 10 * min; val h = i / 6; out += Reading("h$a-$i", ReadingType.HEART_RATE, t, if (h < 7 || h >= 23) 55.0 else 80.0) }
            for (h in 9..18) out += Reading("s$a-$h", ReadingType.STEPS, ms(d, h), 800.0, endTime = ms(d, h, 10))
            val from = ms(d.minusDays(1), 23)
            out += Reading("n$a", ReadingType.SLEEP, from, 8.0, endTime = ms(d, 7), segments = listOf(SleepSegment(from, ms(d, 7), SleepStage.LIGHT)))
        }
        return Readings(out.sortedBy { it.time })
    }

    @Test fun `what is usual for someone is not always in range`() {
        fun marks(f: DayFacts, body: Body = man) = (20 downTo 0).map { day(it, f) }.let { d ->
            Markers.of(d, Logs(emptyList()), body, null, Walking.of(emptyList(), null, today, zone, ms(today, 21), false, null), null, HrvState.of(d), CuffState.of(Logs(emptyList()), emptyList(), zone), today, zone).all.associateBy { it.name }
        }
        val ill = marks(DayFacts("", restingHr = 108, spo2 = 91, sleepMin = 260, breaths = 24.0))
        assertEquals(MarkState.HIGH, ill.getValue("Resting heart rate").state)
        assertEquals("In general: up to 100 bpm", ill.getValue("Resting heart rate").note)
        assertEquals(MarkState.LOW, ill.getValue("Blood oxygen").state)
        assertEquals("In general: 95 % or more", ill.getValue("Blood oxygen").note)
        assertEquals(MarkState.HIGH, ill.getValue("Breathing rate").state)
        assertEquals(MarkState.LOW, ill.getValue("Time asleep").state)
        val well = marks(DayFacts("", restingHr = 60, spo2 = 98, sleepMin = 440, breaths = 14.0))
        assertTrue(well.values.none { it.stands })
        assertEquals("teenagers need more", MarkState.LOW, marks(DayFacts("", sleepMin = 440), man.copy(age = 15)).getValue("Time asleep").state)
    }

    @Test fun `all of it arrives in the insights`() {
        val logs = Logs((14 downTo 0).map { check(today.minusDays(it.toLong()), 7, 40.0 + it % 3) } + cuff(today, 8, 138, 80) + LogEntry(LogKind.MEASURE, ms(today, 8), 95.0, text = "waist"))
        val data = wearing(20)
        val x = InsightsBuilder().build(data, logs, emptyMap(), Goals(man), null, ms(today, 21), zone)
        assertEquals("about 55 against 80 by day", 31.0, x.today.dip!!, 0.6)
        assertEquals(41.0, x.today.hrv!!, 1.1)
        val by = x.markers.all.associateBy { it.name }
        assertEquals(MarkState.NORMAL, by.getValue("Heart-rate variability").state)
        assertEquals(MarkState.NORMAL, by.getValue("Heart rate drop at night").state)
        assertEquals("138/80", by.getValue("Blood pressure, cuff").value)
        assertEquals(MarkState.HIGH, by.getValue("Blood pressure, cuff").state)
        assertEquals("0.54", by.getValue("Waist to height").value)
        // 8 hours at 55 and 16 at 80 are 71.7 on average, over 8,000 steps.
        assertEquals("%.1f bpm".format(71.7 / 8), by.getValue("Heart rate per 1,000 steps").value)
        assertEquals(listOf("Walk test", "Blood tests"), x.markers.gaps.map { it.title })
        assertEquals(x.markers.all.map { it.group }.distinct(), Markers.GROUPS.filter { g -> x.markers.all.any { it.group == g } })
        assertEquals(15, Metric.HRV.series(x, logs).size)
        assertEquals(138.0, Metric.CUFF.series(x, logs).single().second, 0.0)

        val gone = InsightsBuilder().build(data, Logs(emptyList()), x.days.associateBy { it.day }, Goals(man), null, ms(today, 21), zone)
        assertTrue("a deleted check is gone from the days too", gone.days.all { it.hrv == null && it.breaths == null })
        val nobody = InsightsBuilder().build(Readings(emptyList()), Logs(emptyList()), emptyMap(), Goals(), null, ms(today, 12), zone)
        assertTrue(nobody.markers.compared.isEmpty())
        assertTrue(nobody.markers.gaps.isNotEmpty())
    }
}
