package com.corewatch.companion.insights

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** What a minute with the phone on the chest says. Without a [problem] the pulse and [rmssd] can be used. */
class ChestResult(
    /** The time of each beat in seconds. */
    val beats: List<Double>,
    /** For each distance between two beats whether it can be trusted. */
    val good: List<Boolean>,
    /** Heart-rate variability in ms: how much the time from beat to beat changes. */
    val rmssd: Double?,
    val pulse: Double?,
    /** Breaths a minute. Null when the breathing was too uneven to count. */
    val breaths: Double?,
    /** Share of the distances that had to be left out, in percent. */
    val bad: Int,
    val problem: Problem?,
) {
    enum class Problem(val title: String, val text: String) {
        SHORT("The measurement was interrupted", "Keep this page open for the whole minute."),
        MOVED("There was too much movement", "Lie still, don't talk, and hold on to the phone as little as possible."),
        NO_HEART("No clear heartbeat", "Lay the phone flat on the middle of your breastbone, with at most a thin shirt in between."),
        UNEVEN("Too many beats were unclear", "Move the phone a little to the left or up, press it down lightly with two fingers, and try again."),
    }
}

/**
 * Finds heartbeats in the acceleration of a phone that lies on the chest (seismocardiography). Every beat shakes the chest
 * a little, twice: when the blood is pushed out and when the valves close again.
 *
 * The beats are found by their shape and not by their height: an average beat is made from the recording itself, and then
 * looked for again. Tried on the 20 people of the open CEBS recordings (PhysioNet), which have an ECG next to the chest
 * movement, see docs/TECHNICAL_NOTES.md.
 */
object ChestPulse {
    /** Samples a second that the calculations work with. */
    const val RATE = 200

    /** More unclear beats than this, in percent, and the result isn't shown. */
    const val MOST_BAD = 10

    private const val BEFORE = 20 // 0.1 s of a beat before its first shake …
    private const val AFTER = 80 // … and 0.4 s after it, so that both shakes are part of the shape
    private const val TIGHT = 2.0
    private const val COST = 0.2

    /** A heartbeat has quiet moments; the hum of a machine under the bed has none. A hum has about 1.5, a heart 7 or more. */
    private const val CONTRAST = 3.0

    /** [t] in nanoseconds, the axes in m/s² as Android gives them: z points out of the screen. */
    fun analyse(t: LongArray, x: FloatArray, y: FloatArray, z: FloatArray): ChestResult {
        if (t.size < 2 || (t.last() - t.first()) < 30e9 || t.asSequence().zipWithNext().any { (a, b) -> b - a > 200_000_000L }) return failed(ChestResult.Problem.SHORT)
        val axes = listOf(z, y, x).map { even(t, it) }
        // The phone lies flat, so the beat is mostly in z. The other two only help out when z is unclear.
        val found = axes.asSequence().map { heart(it) }
        var best = failed(ChestResult.Problem.NO_HEART)
        for (r in found) {
            if (r.problem == null && r.bad <= 3) { best = r; break }
            if (best.beats.isEmpty() || (r.beats.isNotEmpty() && r.bad < best.bad)) best = r
        }
        if (best.problem != null) return if (moved(axes)) failed(ChestResult.Problem.MOVED) else best
        return ChestResult(best.beats, best.good, best.rmssd, best.pulse, breathing(axes), best.bad, null)
    }

    private fun failed(p: ChestResult.Problem) = ChestResult(emptyList(), emptyList(), null, null, null, 100, p)

    /** Beats from one axis with [RATE] samples a second. */
    fun heart(raw: DoubleArray): ChestResult {
        val y = clipped(band(raw, 6.0, 40.0))
        val power = smooth(DoubleArray(y.size) { y[it] * y[it] }, RATE / 10)
        val (b, q) = beats(y, DoubleArray(power.size) { sqrt(power[it].coerceAtLeast(0.0)) })
        val seconds = raw.size / RATE.toDouble()
        if (b.size < 20 || b.last() - b.first() < 0.8 * seconds || contrast(power, b) < CONTRAST) return failed(ChestResult.Problem.NO_HEART)
        return judge(b, q)
    }

    /** Turns beat times and how well each fits the average beat into the result. */
    fun judge(b: List<Double>, q: List<Double>): ChestResult {
        val gaps = b.zipWithNext { a, c -> c - a }
        val least = maxOf(0.5, 0.8 * Stats.median(q)!!)
        val good = gaps.indices.map { i ->
            val near = Stats.median(gaps.subList(maxOf(0, i - 4), minOf(gaps.size, i + 5)))!!
            q[i] >= least && q[i + 1] >= least && gaps[i] in 0.3..2.0 && abs(gaps[i] - near) < 0.35 * near
        }
        val steps = (1 until gaps.size).filter { good[it] && good[it - 1] }.map { gaps[it] - gaps[it - 1] }
        val bad = (100.0 * good.count { !it } / good.size).roundToInt()
        if (bad > MOST_BAD || steps.size < 20) return ChestResult(b, good, null, null, null, bad, ChestResult.Problem.UNEVEN)
        val kept = gaps.filterIndexed { i, _ -> good[i] }
        return ChestResult(b, good, sqrt(steps.sumOf { it * it } / steps.size) * 1000, 60 / kept.average(), null, bad, null)
    }

    private fun beats(y: DoubleArray, loud: DoubleArray): Pair<List<Double>, List<Double>> {
        val none = emptyList<Double>() to emptyList<Double>()
        val sorted = loud.sortedArray()
        val middle = sorted[sorted.size / 2]
        val high = sorted[(sorted.size * 0.95).toInt()]
        if (high - middle < 1e-12) return none
        var period = period(loud)
        // First guess: where it is loud, at an even pace.
        var at = chain(DoubleArray(loud.size) { ((loud[it] - middle) / (high - middle)).coerceIn(-0.5, 1.5) }, period, 6.0)
        var fit = DoubleArray(y.size)
        repeat(3) {
            if (at.size < 10) return none
            period = middleGap(at)
            val shape = shape(y, at) ?: return none
            fit = likeness(y, shape)
            // Every beat costs a little. Without that, a long pause between two beats would be filled with one that isn't there.
            at = chain(DoubleArray(fit.size) { i -> fit[i].coerceIn(0.0, 1.0).let { v -> v * v } - COST }, period, TIGHT)
        }
        if (at.size < 10) return none
        val inside = at.filter { it > 0 && it < fit.size - 1 }
        return inside.map { i ->
            // The top of a curve through three samples is finer than the 5 ms between them.
            val bend = fit[i - 1] - 2 * fit[i] + fit[i + 1]
            (i + if (bend < 0) 0.5 * (fit[i - 1] - fit[i + 1]) / bend else 0.0) / RATE
        } to inside.map { fit[it] }
    }

    private fun middleGap(at: IntArray) = Stats.median((1 until at.size).map { (at[it] - at[it - 1]).toDouble() })!!.toInt()

    /** The time after which the recording repeats itself, between 0.4 and 1.6 s (150 to 37 beats a minute). */
    private fun period(e: DoubleArray): Int {
        val mean = e.average()
        val n = e.size
        val lo = RATE * 2 / 5
        val hi = RATE * 8 / 5
        val same = DoubleArray(2 * hi + 1) { l -> var s = 0.0; for (i in 0 until n - l) s += (e[i] - mean) * (e[i + l] - mean); s / (n - l) }
        return (lo until hi).maxBy { same[it] + 0.5 * same[2 * it] }
    }

    /** The best chain of beats: high [score]s, with distances near [period]. Being off by the same factor costs the same up or down. */
    private fun chain(score: DoubleArray, period: Int, tight: Double): IntArray {
        val n = score.size
        val lo = (period / 2).coerceAtLeast(1)
        val hi = (period * 1.8).toInt()
        val off = DoubleArray(hi - lo + 1) { val l = ln((lo + it) / period.toDouble()); tight * l * l }
        val best = score.copyOf()
        val from = IntArray(n) { -1 }
        for (i in lo until n) {
            var top = 0.0
            for (k in 0..minOf(hi, i) - lo) { val v = best[i - lo - k] - off[k]; if (v > top) { top = v; from[i] = i - lo - k } }
            best[i] += top
        }
        var i = (maxOf(0, n - hi) until n).maxBy { best[it] }
        val out = ArrayList<Int>()
        while (i >= 0) { out += i; i = from[i] }
        return out.asReversed().toIntArray()
    }

    /** The middle value of all beats at each place: single odd beats don't change it. */
    private fun shape(y: DoubleArray, at: IntArray): DoubleArray? {
        val whole = at.filter { it - BEFORE >= 0 && it + AFTER < y.size }
        if (whole.size < 5) return null
        return DoubleArray(BEFORE + AFTER + 1) { k -> Stats.median(whole.map { y[it - BEFORE + k] })!! }
    }

    /** How much the recording looks like [shape] at each place, from -1 to 1, whatever its size. */
    private fun likeness(y: DoubleArray, shape: DoubleArray): DoubleArray {
        val m = shape.size
        val mean = shape.average()
        val size = sqrt(shape.sumOf { (it - mean) * (it - mean) }).coerceAtLeast(1e-12)
        val s = DoubleArray(m) { (shape[it] - mean) / size }
        val out = DoubleArray(y.size)
        var sum = 0.0
        var squares = 0.0
        for (i in 0 until m) { sum += y[i]; squares += y[i] * y[i] }
        for (i in 0..y.size - m) {
            if (i > 0) { sum += y[i + m - 1] - y[i - 1]; squares += y[i + m - 1] * y[i + m - 1] - y[i - 1] * y[i - 1] }
            var dot = 0.0
            for (k in 0 until m) dot += y[i + k] * s[k]
            val spread = squares - sum * sum / m
            out[i + BEFORE] = if (spread > 1e-15) dot / sqrt(spread) else 0.0
        }
        return out
    }

    /** The loudest moment of an average beat against its quietest quarter. */
    private fun contrast(power: DoubleArray, b: List<Double>): Double {
        val gap = Stats.median(b.zipWithNext { a, c -> c - a })!!
        val beat = (0 until 40).map { p -> Stats.median(b.subList(1, b.size - 1).map { t -> power[((t + p / 40.0 * gap) * RATE).toInt().coerceIn(0, power.size - 1)] })!! }
        return beat.max() / beat.sorted().take(10).average().coerceAtLeast(1e-15)
    }

    // ---- breathing ----

    /** Breaths a minute from the slow rise and fall of the chest, which tilts the phone. */
    fun breathing(axes: List<DoubleArray>): Double? {
        val slow = axes.map { a -> DoubleArray(a.size / 20) { i -> var s = 0.0; for (k in 0 until 20) s += a[i * 20 + k]; s / 20 } }.map { band(it, 0.08, 0.7, 10.0) }
        // The direction in which the phone tilts most, whichever way it lies.
        val way = doubleArrayOf(1.0, 1.0, 1.0)
        repeat(30) {
            val next = DoubleArray(slow.size)
            for (i in slow[0].indices) { var p = 0.0; for (a in slow.indices) p += slow[a][i] * way[a]; for (a in slow.indices) next[a] += p * slow[a][i] }
            val size = sqrt(next.sumOf { it * it }); if (size < 1e-15) return null
            for (a in slow.indices) way[a] = next[a] / size
        }
        return count(DoubleArray(slow[0].size) { i -> slow.indices.sumOf { slow[it][i] * way[it] } }.copyOfRange(10, slow[0].size - 10))
    }

    /** Counts the waves in [v] (10 samples a second). Null when two ways to count don't agree. */
    private fun count(v: DoubleArray): Double? {
        val level = 0.3 * sqrt(v.sumOf { it * it } / v.size)
        val ups = ArrayList<Double>()
        var low = false
        var cross = 0
        for (i in 1 until v.size) {
            if (v[i - 1] < 0 && v[i] >= 0) cross = i
            if (v[i] < -level) low = true
            if (low && v[i] > level) { ups += cross.toDouble(); low = false }
        }
        if (ups.size < 5) return null
        val counted = 600.0 * (ups.size - 1) / (ups.last() - ups.first())
        val middle = 600.0 / Stats.median(ups.zipWithNext { a, b -> b - a })!!
        return ((counted + middle) / 2).takeIf { abs(counted - middle) <= 2.5 && it in 4.0..35.0 }
    }

    // ---- tools ----

    /** Movement far beyond a heartbeat or a breath, in more than two of the seconds. */
    private fun moved(axes: List<DoubleArray>): Boolean = axes.any { a ->
        val y = band(a, 0.7, 40.0)
        (RATE until y.size - RATE step RATE).count { s -> var p = 0.0; for (i in s until minOf(s + RATE, y.size)) p += y[i] * y[i]; sqrt(p / RATE) > 0.4 } > 2
    }

    /** The samples as they would have been at an even pace. */
    fun even(t: LongArray, v: FloatArray): DoubleArray {
        val n = ((t.last() - t.first()) / 1e9 * RATE).toInt()
        var j = 0
        return DoubleArray(n) { i ->
            val at = t.first() + (i * 1e9 / RATE).toLong()
            while (j < t.size - 2 && t[j + 1] <= at) j++
            val f = ((at - t[j]).toDouble() / (t[j + 1] - t[j]).coerceAtLeast(1)).coerceIn(0.0, 1.0)
            v[j] + (v[j + 1] - v[j]) * f
        }
    }

    private fun clipped(y: DoubleArray): DoubleArray {
        val most = 12 * 1.4826 * Stats.median(y.map { abs(it) })!!
        return DoubleArray(y.size) { y[it].coerceIn(-most, most) }
    }

    /** The mean of [n] samples around each place. */
    private fun smooth(v: DoubleArray, n: Int): DoubleArray {
        val sums = DoubleArray(v.size + 1)
        for (i in v.indices) sums[i + 1] = sums[i] + v[i]
        return DoubleArray(v.size) { i -> val a = maxOf(0, i - n / 2); val b = minOf(v.size, i - n / 2 + n); (sums[b] - sums[a]) / n }
    }

    /** Keeps what swings between [lo] and [hi] times a second. Run forwards and backwards, so nothing moves in time. */
    fun band(v: DoubleArray, lo: Double, hi: Double, rate: Double = RATE.toDouble()): DoubleArray {
        val start = v.first()
        var y = DoubleArray(v.size) { v[it] - start }
        repeat(2) { y = Biquad.high(lo, rate).run(y); y = Biquad.low(hi, rate).run(y); y.reverse() }
        return y
    }
}

/** A simple filter for one stream of samples. */
class Biquad private constructor(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun next(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }

    fun run(v: DoubleArray) = DoubleArray(v.size) { next(v[it]) }

    companion object {
        fun low(hz: Double, rate: Double) = make(hz, rate, false)
        fun high(hz: Double, rate: Double) = make(hz, rate, true)

        /** Butterworth, second order. */
        private fun make(hz: Double, rate: Double, high: Boolean): Biquad {
            val w = 2 * PI * hz / rate
            val c = cos(w)
            val alpha = sin(w) / sqrt(2.0)
            val a0 = 1 + alpha
            val k = if (high) (1 + c) / 2 else (1 - c) / 2
            return Biquad(k / a0, (if (high) -2 * k else 2 * k) / a0, k / a0, -2 * c / a0, (1 - alpha) / a0)
        }
    }
}
