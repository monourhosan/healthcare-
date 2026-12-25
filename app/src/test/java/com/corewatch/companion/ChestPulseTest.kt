package com.corewatch.companion

import com.corewatch.companion.insights.ChestPulse
import com.corewatch.companion.insights.ChestResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.random.asJavaRandom

/** All signals here are made up. The check against real recordings is described in docs/TECHNICAL_NOTES.md. */
class ChestPulseTest {
    private class Made(val t: LongArray, val x: FloatArray, val y: FloatArray, val z: FloatArray, val rmssd: Double, val pulse: Double)

    /** Two shakes a beat, breathing that tilts the phone and changes the pulse, and the noise of a phone's sensor. */
    private fun chest(gap: Double = 1.0, swing: Double = 0.04, breaths: Double = 14.0, noise: Double = 0.01, seconds: Int = 62, beat: Double = 0.15, seed: Int = 1, pause: Int = -1): Made {
        val r = Random(seed).asJavaRandom()
        val beats = ArrayList<Double>()
        var at = 0.3
        while (at < seconds + 1) { beats += at; at += gap + swing * sin(2 * PI * breaths / 60 * at) + 0.004 * r.nextGaussian() + if (beats.size == pause) 0.45 * gap else 0.0 }
        // The real sensor isn't exactly even either.
        val t = LongArray(seconds * 200) { i -> (i * 5_000_000L) + (r.nextGaussian() * 200_000).toLong() }.also { it.sort() }
        val z = FloatArray(t.size)
        val y = FloatArray(t.size)
        val x = FloatArray(t.size)
        fun shake(d: Double, hz: Double) = if (d < -0.1 || d > 0.2) 0.0 else sin(2 * PI * hz * d) * exp(-(d * d) / (2 * 0.03 * 0.03))
        var j = 0
        for (i in t.indices) {
            val s = t[i] / 1e9
            while (j < beats.size - 2 && beats[j + 1] < s - 0.6) j++
            var v = 0.0
            for (k in j..minOf(j + 2, beats.size - 1)) v += beat * shake(s - beats[k], 14.0) + 0.5 * beat * shake(s - beats[k] - 0.3, 18.0)
            val tilt = sin(2 * PI * breaths / 60 * s)
            z[i] = (9.7 + v + 0.02 * tilt + noise * r.nextGaussian()).toFloat()
            y[i] = (1.0 + 0.12 * tilt + noise * r.nextGaussian()).toFloat()
            x[i] = (noise * r.nextGaussian()).toFloat()
        }
        val gaps = beats.filter { it < seconds }.zipWithNext { a, b -> b - a }
        return Made(t, x, y, z, sqrt(gaps.zipWithNext { a, b -> (b - a) * (b - a) }.average()) * 1000, 60 / gaps.average())
    }

    private fun Made.result() = ChestPulse.analyse(t, x, y, z)

    @Test fun `pulse, variability and breathing come out as they went in`() {
        listOf(Triple(1.0, 0.04, 14.0), Triple(0.75, 0.015, 17.0), Triple(1.25, 0.08, 9.0)).forEach { (gap, swing, breaths) ->
            val m = chest(gap, swing, breaths)
            val r = m.result()
            assertNull("gap $gap: ${r.problem} bad ${r.bad}", r.problem)
            assertEquals(m.pulse, r.pulse!!, 0.3)
            assertEquals(m.rmssd, r.rmssd!!, 3.0)
            assertEquals(breaths, r.breaths!!, 0.7)
        }
    }

    @Test fun `a noisy sensor still gives the pulse`() {
        val m = chest(noise = 0.03)
        val r = m.result()
        assertNull(r.problem)
        assertEquals(m.pulse, r.pulse!!, 0.5)
        assertEquals(m.rmssd, r.rmssd!!, 6.0)
    }

    @Test fun `a long pause is not filled with a beat that isn't there`() {
        val r = chest(pause = 25).result()
        assertNull(r.problem)
        val gaps = r.beats.zipWithNext { a, b -> b - a }
        assertEquals(1, gaps.count { it > 1.35 })
        assertTrue("the pause doesn't count for the variability", !r.good[gaps.indexOf(gaps.max())])
    }

    @Test fun `nothing on a table, under a hum or with taps`() {
        fun phone(f: (Double, java.util.Random) -> Double): ChestResult {
            val r = Random(3).asJavaRandom()
            val t = LongArray(62 * 200) { it * 5_000_000L }
            val still = FloatArray(t.size) { (0.01 * r.nextGaussian()).toFloat() }
            return ChestPulse.analyse(t, still, still.copyOf(), FloatArray(t.size) { (9.8 + 0.01 * r.nextGaussian() + f(t[it] / 1e9, r)).toFloat() })
        }
        assertNotNull("table", phone { _, _ -> 0.0 }.problem)
        listOf(8.0, 12.0, 25.0).forEach { hz -> assertNotNull("hum of $hz", phone { s, _ -> 0.05 * sin(2 * PI * hz * s) }.problem) }
        assertNotNull("taps", phone { _, r -> if (r.nextInt(400) == 0) r.nextGaussian() else 0.0 }.problem)
        assertEquals("walking around", ChestResult.Problem.MOVED, phone { s, r -> 3 * abs(sin(2 * PI * 1.7 * s)) + r.nextGaussian() }.problem)
    }

    @Test fun `an interrupted or short recording says so`() {
        val m = chest()
        val cut = m.t.copyOf().also { t -> for (i in 6000 until t.size) t[i] += 2_000_000_000L }
        assertEquals(ChestResult.Problem.SHORT, ChestPulse.analyse(cut, m.x, m.y, m.z).problem)
        val n = 20 * 200
        assertEquals(ChestResult.Problem.SHORT, ChestPulse.analyse(m.t.copyOf(n), m.x.copyOf(n), m.y.copyOf(n), m.z.copyOf(n)).problem)
    }

    @Test fun `many unclear beats are refused`() {
        val times = List(60) { it.toDouble() }
        val fine = List(60) { 0.95 }
        assertNull(ChestPulse.judge(times, fine).problem)
        assertEquals(ChestResult.Problem.UNEVEN, ChestPulse.judge(times, fine.mapIndexed { i, q -> if (i % 10 == 0) 0.2 else q }).problem)
    }
}
