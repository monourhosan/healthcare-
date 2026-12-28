package com.corewatch.companion

import com.corewatch.companion.ble.StepCount
import com.corewatch.companion.ble.StepTotals
import com.corewatch.companion.data.DayTotals
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.StepRepair
import com.corewatch.companion.data.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Steps, calories and distance when the watch files something twice or starts to count again. All values are made up. */
class StepTotalsTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val ten = 600L
    private fun s(text: String) = LocalDateTime.parse(text).atZone(zone).toEpochSecond()

    /** Samples every ten minutes from [start] on; null leaves one out. */
    private fun totals(start: String, vararg v: Long?) = v.mapIndexedNotNull { i, x -> x?.let { (s(start) + i * ten) to it } }
    private fun counts(samples: List<Pair<Long, Long>>) = StepTotals.counts(samples, ten, zone)
    private fun steps(samples: List<Pair<Long, Long>>) = counts(samples).map { it.steps }

    @Test fun `running totals become steps for each ten minutes`() {
        val got = counts(totals("2026-03-10T00:10:00", 0, 40, 40, 900))
        assertEquals(listOf(StepCount(s("2026-03-10T00:10:00"), s("2026-03-10T00:20:00"), 40), StepCount(s("2026-03-10T00:30:00"), s("2026-03-10T00:40:00"), 860)), got)
    }

    @Test fun `the sample at midnight belongs to the day before`() {
        val got = counts(totals("2026-03-10T23:40:00", 5000, 5100, 5130, 25, 60))
        assertEquals(listOf(100L, 30L, 25L, 35L), got.map { it.steps })
        assertEquals("the first steps of the new day", s("2026-03-11T00:00:00"), got[2].from)
    }

    @Test fun `an answer that begins in the middle of a day says nothing about its first sample`() {
        assertEquals(listOf(50L), steps(totals("2026-03-10T14:00:00", 5000, 5050)))
        assertTrue(steps(totals("2026-03-10T14:00:00", 5000)).isEmpty())
        // The day before is in the answer too, so there was nothing earlier: the watch was switched on in the morning.
        assertEquals(listOf(10L, 300L, 50L), steps(totals("2026-03-09T23:50:00", 7000, 7010) + totals("2026-03-10T08:00:00", 300, 350)))
    }

    @Test fun `the same ten minutes filed twice count once`() {
        val right = totals("2026-03-10T17:00:00", 3000, 3000, 3000, 3400, 4300)
        val zeros = right.drop(1).map { it.first to 0L }
        val expected = listOf(400L, 900L)
        assertEquals(expected, steps(right + zeros))
        assertEquals(expected, steps(zeros + right))
        assertEquals("in turns", expected, steps(right.zip(right.map { it.first to 0L }).flatMap { listOf(it.second, it.first) }))
    }

    @Test fun `zeros in between and then the old total again`() = assertEquals(listOf(200L, 350L), steps(totals("2026-03-10T17:00:00", 3000, 3200, 0, 0, 3550)))

    @Test fun `a counter that starts again goes on from there`() {
        assertEquals(listOf(200L, 80L, 300L, 400L), steps(totals("2026-03-10T17:00:00", 3000, 3200, 80, 380, 780)))
        // Also when it later climbs above the old total.
        val day = totals("2026-03-10T17:00:00", 900, 1000, 0, 600, 1200, 1800, 2400)
        assertEquals(100L + 2400, steps(day).sum())
    }

    @Test fun `an older total that was restored is no new walk`() = assertEquals(listOf(100L, 100L), steps(totals("2026-03-10T17:00:00", 700, 800, 780, 900)))

    @Test fun `numbers nobody can walk are left out, and what follows still counts`() {
        assertEquals("one wild value", listOf(100L, 100L), steps(totals("2026-03-10T17:00:00", 3000, 3100, 150_000, 3200)))
        assertEquals("the watch's total was put up by itself", listOf(100L, 100L), steps(totals("2026-03-10T17:00:00", 3000, 3100, 20_000, 20_100)))
    }

    @Test fun `many steps after a gap are spread over the gap`() {
        val got = counts(totals("2026-03-10T17:00:00", 3000, null, null, null, null, null, 9000)).single()
        assertEquals(StepCount(s("2026-03-10T17:00:00"), s("2026-03-10T18:00:00"), 6000), got)
    }

    // ---- what earlier versions stored ----

    private fun slot(time: String, n: Int) = Reading("sp-${s(time)}", ReadingType.STEPS, s(time) * 1000, n.toDouble(), endTime = (s(time) + ten) * 1000, synced = true)

    @Test fun `stored running totals are turned back into steps`() {
        val fine = listOf(slot("2026-03-09T10:00:00", 1200), slot("2026-03-10T10:00:00", 1000), slot("2026-03-10T10:10:00", 1900))
        val broken = listOf(slot("2026-03-10T18:00:00", 2900), slot("2026-03-10T18:10:00", 3300), slot("2026-03-10T18:20:00", 4250))
        val later = slot("2026-03-10T18:30:00", 980)
        val r = StepRepair.of(Readings(fine + broken + later), zone)
        assertEquals(setOf(LocalDate.parse("2026-03-10")), r.days)
        assertEquals("nobody walked there", listOf(broken[0].id), r.gone)
        assertEquals(listOf(400.0, 950.0), r.right.map { it.value })
        assertTrue(r.right.none { it.synced })
        val again = StepRepair.of(Readings(fine + r.right + later), zone)
        assertTrue("a second run changes nothing", again.days.isEmpty() && again.gone.isEmpty() && again.right.isEmpty())
    }

    // ---- calories and distance ----

    private val day = "2026-03-10"
    private val walk = Reading("ex", ReadingType.EXERCISE, s("${day}T18:00:00") * 1000, 60.0, endTime = s("${day}T19:00:00") * 1000, workout = Workout(11, 6000, 350, 4500, 115, 140, 80))
    private fun total(type: ReadingType, v: Double) = Reading(if (type == ReadingType.CALORIES) "kc-$day" else "di-$day", type, s("${day}T00:00:00") * 1000, v, endTime = s("2026-03-11T00:00:00") * 1000)
    private val data = Readings((listOf(walk) + (0 until 10).map { slot("${day}T08:${"%02d".format(it * 5)}:00", 1000) }).sortedBy { it.time })

    @Test fun `day totals of a watch that restarted are raised to what was walked`() {
        val (kcal, metres) = DayTotals.fix(listOf(total(ReadingType.CALORIES, 3.0), total(ReadingType.DISTANCE, 90.0)), data, zone)
        assertEquals("the workout and 4,000 other steps", 350 + 88.0, kcal.value, 0.0)
        assertEquals("10,000 steps of 75 cm", 7500.0, metres.value, 0.0)
    }

    @Test fun `right totals and small differences stay as they are`() {
        val same = listOf(total(ReadingType.CALORIES, 420.0), total(ReadingType.DISTANCE, 7480.0), total(ReadingType.CALORIES, 900.0))
        assertEquals(same, DayTotals.fix(same, data, zone))
        val quiet = Readings(listOf(walk.copy(time = 0, endTime = 3_600_000), slot("${day}T08:00:00", 140)))
        val few = listOf(total(ReadingType.CALORIES, 1.0), total(ReadingType.DISTANCE, 50.0))
        assertEquals("a day in bed", few, DayTotals.fix(few, quiet, zone))
        assertEquals("nothing to go by", few, DayTotals.fix(few, Readings(emptyList()), zone))
        assertFalse(DayTotals.metresAStep(Readings(emptyList())) != null)
    }
}
