package com.corewatch.companion

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.insights.Fix
import com.corewatch.companion.insights.RouteCode
import com.corewatch.companion.insights.RouteTracker
import com.corewatch.companion.train.PaceReport
import com.corewatch.companion.train.Paced
import com.corewatch.companion.train.PacedPart
import com.corewatch.companion.train.Routines
import com.corewatch.companion.train.Timer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Walks with fast and easy parts that the phone calls out. */
class PacedTest {
    private val start = 1_790_000_000_000L
    private val walk = Routines.walk("walk-fast")!!

    /** The parts of the guided walk, done to the second. */
    private val parts = walk.steps.mapIndexed { i, s -> Timer.startOf(walk.steps, i).let { PacedPart(start + it * 1000L, start + (it + s.seconds) * 1000L, s.rest) } }
    private val entry = LogEntry(LogKind.GUIDED, parts.last().to, 37.0, 1.0, walk.name, Paced.code(walk.id, parts))
    private val end = parts.last().to
    private fun part(t: Long) = parts.first { t < it.to }
    private fun minutes(type: ReadingType, value: (Long) -> Double) = (start until end step 60_000).map { Reading(type = type, time = it, value = value(it)) }

    @Test fun `the parts survive the log`() {
        val p = Paced.of(entry)!!
        assertEquals("walk-fast", p.routine)
        assertEquals(parts, p.parts)
        assertEquals(start to end, p.start to p.end)
        // Workouts that were done with the phone in the hand have no parts, and a broken entry is no reason to crash.
        assertNull(Paced.of(entry.copy(extra = "hiit")))
        assertNull(Paced.of(entry.copy(extra = "walk-fast;1;x;0-3e")))
        assertNull(Paced.of(entry.copy(extra = "walk-fast;1;5;03e")))
        assertEquals(1, Paced.all(Logs(listOf(entry, entry.copy(extra = "hiit", id = "b")))).size)
    }

    @Test fun `the voice says what comes`() {
        assertEquals("Easy walk, 5 minutes. Warm up.", Timer.cue(walk.steps, 0))
        assertEquals("Fast walk, 3 minutes. Number 1 of 5. As fast as you can without running.", Timer.cue(walk.steps, 1))
        assertEquals("Fast walk, 3 minutes. The last one. As fast as you can without running.", Timer.cue(walk.steps, 9))
        assertEquals("Brisk walk, 20 minutes. You can talk, but not sing.", Timer.cue(Routines.walk("walk-brisk")!!.steps, 1))
        assertNull(Routines.walk("hiit"))
        assertNull(Routines.walk(""))
    }

    @Test fun `steps and pulse of the fast and the easy parts`() {
        // The heart follows slowly: in the first half of a part it is still where it was.
        val data = Readings(minutes(ReadingType.CADENCE) { if (part(it).easy) 108.0 else 132.0 } + minutes(ReadingType.HEART_RATE) { t -> part(t).let { p -> if (t - p.from < 60_000) 90.0 else if (p.easy) 104.0 else 131.0 } })
        val r = PaceReport.of(Paced.of(entry)!!, data, emptyList())!!
        assertEquals(5 to 6, r.fast.parts to r.easy.parts)
        assertEquals(132 to 108, r.fast.cadence to r.easy.cadence)
        assertEquals(131 to 104, r.fast.pulse to r.easy.pulse)
        assertNull(r.faster)
        assertFalse(r.tooAlike)
        val same = PaceReport.of(Paced.of(entry)!!, Readings(minutes(ReadingType.CADENCE) { if (part(it).easy) 118.0 else 122.0 }), emptyList())!!
        assertTrue(same.tooAlike)
    }

    @Test fun `GPS tells how much faster the fast parts were`() {
        val t = RouteTracker()
        var lat = 48.0
        for (s in start..end step 2_000) { t.add(Fix(s, lat, 11.0, 5f, null)); lat += (if (part(minOf(s, end - 1)).easy) 1.4 else 1.9) * 2 / 111_195.0 }
        t.close()
        val route = RouteCode.of(RouteCode.entry(t, start, end))!!
        val r = PaceReport.of(Paced.of(entry)!!, Readings(emptyList()), listOf(route))!!
        assertEquals(1000 / 1.9, r.fast.pace!!, 12.0)
        assertEquals(1000 / 1.4, r.easy.pace!!, 12.0)
        assertTrue("${r.faster}", r.faster!! in 32..39)
        assertNull(r.fast.cadence)
        // A route of another walk says nothing about this one.
        val other = RouteCode.of(RouteCode.entry(t, start + 86_400_000, end + 86_400_000))!!
        assertNull(PaceReport.of(Paced.of(entry)!!, Readings(emptyList()), listOf(other)))
    }

    @Test fun `every guided walk and run can be spoken`() {
        (Routines.all.filter { it.group == "Walk" } + com.corewatch.companion.train.Plans.run5k.sessions).forEach { r -> r.steps.indices.forEach { i -> assertNotNull(Timer.cue(r.steps, i).takeIf { it.endsWith(".") && ".." !in it }) } }
    }
}
