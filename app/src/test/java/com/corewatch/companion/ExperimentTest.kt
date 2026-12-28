package com.corewatch.companion

import com.corewatch.companion.data.Logs
import com.corewatch.companion.insights.DayFacts
import com.corewatch.companion.insights.Experiment
import com.corewatch.companion.insights.Outcome
import com.corewatch.companion.insights.Trial
import com.corewatch.companion.insights.TrialResult
import com.corewatch.companion.insights.TrialResult.Verdict
import com.corewatch.companion.reminders.NudgeKind
import com.corewatch.companion.reminders.NudgeRules
import com.corewatch.companion.reminders.NudgeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.random.Random

class ExperimentTest {
    private val start = LocalDate.of(2026, 3, 1)
    private val bed = 23 * 60
    private val wake = 7 * 60

    /** A trial of which every night was answered as drawn, except where [did] says otherwise. */
    private fun trial(draw: List<Boolean>, outcome: Outcome = Outcome.HEART, did: (Int) -> Boolean? = { draw[it] }): Experiment {
        val empty = Experiment.all(Logs(listOf(Experiment.entry("trial-1", Trial.COFFEE, outcome, start, draw, 1L)))).single()
        return Experiment.all(Logs(listOf(Experiment.entry("trial-1", Trial.COFFEE, outcome, start, draw, 1L)) + draw.indices.map { Experiment.answer(empty, it, did(it), 3, 2L + it) })).single()
    }

    private fun nights(draw: List<Boolean>, r: Random, effect: Double, ill: Set<Int> = emptySet()) = draw.indices.map { n ->
        DayFacts(start.plusDays(n + 1L).toString(), night = 62 + r.nextDouble(-4.0, 4.0) + if (draw[n]) effect else 0.0, nightWorn = 95, ill = n in ill)
    }

    @Test fun `the lot is fair and everything survives the log`() {
        val draw = Experiment.lots(Random(5))
        assertEquals(28, draw.size)
        assertTrue(draw.chunked(2).all { it[0] != it[1] })
        val e = trial(draw)
        assertEquals(listOf(Trial.COFFEE, Outcome.HEART, start, draw, null), listOf(e.trial, e.outcome, e.start, e.draw, e.stopped))
        assertEquals(28, e.answers.size)
        assertEquals(3, e.answers[5]!!.rested)
        // Unknown or broken entries are left alone.
        val ok = Experiment.entry("trial-1", Trial.COFFEE, Outcome.HEART, start, draw, 1L)
        assertTrue(Experiment.all(Logs(listOf(ok.copy(extra = "2;coffee;heart;2026-03-01;10;"), ok.copy(extra = "1;tea;heart;2026-03-01;10;"), ok.copy(extra = null)))).isEmpty())
    }

    @Test fun `days, questions and the end`() {
        val e = Experiment.all(Logs(listOf(Experiment.entry("trial-1", Trial.COFFEE, Outcome.HEART, start, Experiment.lots(Random(1)), 1L)))).single()
        assertNull(e.night(start.minusDays(1)))
        assertNull(e.asked(start))
        assertEquals(0, e.night(start))
        assertEquals(0, e.asked(start.plusDays(1)))
        assertEquals(27, e.asked(start.plusDays(28)))
        assertNull(e.night(start.plusDays(28)))
        assertTrue(e.running(start.plusDays(28)))
        assertTrue(e.finished(start.plusDays(29)))
        // With the last answer the result is there at once.
        assertTrue(trial(e.draw).finished(start.plusDays(28)))
        val ended = Experiment.all(Logs(listOf(Experiment.entry("trial-1", Trial.COFFEE, Outcome.HEART, start, e.draw, 1L, start.plusDays(3))))).single()
        assertFalse(ended.running(start.plusDays(4)) || ended.finished(start.plusDays(40)))
        assertNull(ended.asked(start.plusDays(3)))
        // At one in the morning it is still the evening before.
        assertEquals(start, Experiment.dayOf(ZonedDateTime.of(2026, 3, 2, 1, 0, 0, 0, ZoneOffset.UTC)))
        assertEquals(start, Experiment.firstDay(Trial.COFFEE, start.atTime(9, 0).atZone(ZoneOffset.UTC), bed, wake))
        assertEquals(start.plusDays(1), Experiment.firstDay(Trial.COFFEE, start.atTime(15, 0).atZone(ZoneOffset.UTC), bed, wake))
        // Who goes to bed at half past one gets the reminder after midnight.
        assertEquals(45, Trial.PHONE.remindAt(90, wake))
        assertEquals(start, Experiment.firstDay(Trial.PHONE, start.atTime(23, 30).atZone(ZoneOffset.UTC), 90, wake))
    }

    @Test fun `a real effect is found, and none where there is none`() {
        val r = Random(3)
        var found = 0; var wrong = 0
        repeat(200) {
            val draw = Experiment.lots(r)
            val e = trial(draw)
            val good = e.result(nights(draw, r, -5.0))
            if (good.verdict == Verdict.CLEAR && good.diff < 0) found++
            if (e.result(nights(draw, r, 0.0)).verdict == Verdict.CLEAR) wrong++
        }
        assertTrue("$found of 200 found", found >= 195)
        assertTrue("$wrong of 200 wrong", wrong <= 18)
    }

    @Test fun `only pairs that went as drawn count`() {
        val draw = Experiment.lots(Random(4))
        val days = nights(draw, Random(9), -6.0, ill = setOf(26))
        // One night against the lot and one that doesn't count: two pairs less. The ill night takes a third.
        val r = trial(draw) { if (it == 0) !draw[0] else if (it == 5) null else draw[it] }.result(days)
        assertEquals(11 to 14, r.pairs to r.of)
        assertEquals(Verdict.CLEAR, r.verdict)
        assertTrue(r.title(Outcome.HEART).startsWith("Clear: ") && r.title(Outcome.HEART).endsWith("beats lower"))
        assertTrue(r.diff in r.range)
        val few = trial(draw) { if (it < 14) null else draw[it] }.result(days)
        assertEquals(Verdict.TOO_FEW, few.verdict)
        // How rested somebody felt comes from the answers, and the same answer every day is no difference.
        val rested = trial(draw, Outcome.RESTED).result(emptyList())
        assertEquals(14 to Verdict.UNCLEAR, rested.pairs to rested.verdict)
        listOf(r, few, rested).forEach { x -> Outcome.entries.forEach { o -> assertFalse(x.text(Trial.COFFEE, o).contains("NaN")) } }
    }

    @Test fun `the chance is exact`() {
        assertEquals(2.0 / 256, TrialResult.chance(List(8) { 1.0 }), 1e-12)
        assertEquals(1.0, TrialResult.chance(listOf(1.0, -1.0)), 1e-12)
        assertEquals(1.0, TrialResult.chance(List(14) { 0.0 }), 1e-12)
    }

    @Test fun `what can be found depends on the own nights`() {
        val calm = (0 until 28).map { DayFacts(start.plusDays(it.toLong()).toString(), night = 60 + (it % 3 - 1) * 1.0) }
        val wild = (0 until 28).map { DayFacts(start.plusDays(it.toLong()).toString(), night = 60 + (it % 7 - 3) * 3.0) }
        assertTrue(Experiment.findable(calm, Outcome.HEART)!! < Experiment.findable(wild, Outcome.HEART)!!)
        assertNull(Experiment.findable(calm.take(6), Outcome.HEART))
    }

    @Test fun `the reminder comes only while one is running`() {
        assertTrue(NudgeRules.events(NudgeSettings(), emptyList()).none { it.kind == NudgeKind.TRIAL })
        assertEquals(750, NudgeRules.events(NudgeSettings(trialMinute = 750), emptyList()).single { it.kind == NudgeKind.TRIAL }.minute)
        Trial.entries.forEach { t -> (0 until 1440 step 30).forEach { b -> assertTrue(t.remindAt(b, wake) in 0 until 1440) } }
    }
}
