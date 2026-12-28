package com.corewatch.companion.insights

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.toDay
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/** A stretch in which the heart beat clearly faster than usual although the user hardly moved. */
class Moment(val from: Long, val to: Long, /** Beats a minute, on average. */ val pulse: Int, /** While sitting still, over four weeks. */ val usual: Int) {
    val above: Int get() = pulse - usual
    val minutes: Int get() = ((to - from) / 60_000).toInt()
}

/**
 * Finds the moments worth asking about: "What was it?" The watch measures every ten minutes, so anything shorter than half
 * an hour can't be told from a few faster beats.
 */
object Moments {
    private const val MIN = 60_000L
    private const val SHORTEST = 30 * MIN
    /** The next sample is this far away at most, or something was in between. */
    private const val GAP = 16 * MIN
    /** Beats above the usual that the whole stretch, and each sample in it, must have. */
    private const val ABOVE = 12
    private const val EACH = 6
    /** Samples at rest before the usual pulse is known: about four days. */
    private const val ENOUGH = 200
    private const val DAYS = 30

    /** Answers that say something about the cause. */
    val CAUSES = listOf("Coffee or tea", "A meal", "Stress", "Excitement", "Heat", "Not feeling well", "Something else")
    const val UNKNOWN = "Don't know"

    /** The moments of the last 30 days. After a walk or a workout the heart needs a while, so that time doesn't count. */
    fun find(data: Readings, workouts: List<Reading>, now: Long): List<Moment> {
        val since = now - DAYS * 86_400_000L
        val steps = data.since(ReadingType.STEPS, since)
        val times = LongArray(steps.size) { steps[it].time }
        val sums = DoubleArray(steps.size + 1).also { s -> steps.forEachIndexed { i, r -> s[i + 1] = s[i] + r.value } }
        fun index(t: Long) = times.binarySearch(t).let { if (it < 0) -it - 1 else it }
        fun walked(a: Long, b: Long) = sums[index(b)] - sums[index(a)]
        val nights = data.of(ReadingType.SLEEP).filter { (it.endTime ?: it.time) >= since }
        val sport = workouts.filter { (it.endTime ?: it.time) >= since }
        val quiet = data.since(ReadingType.HEART_RATE, since).filter { r ->
            val t = r.time
            t <= now && walked(t - 40 * MIN, t + 5 * MIN) < 150 && nights.none { t in it.time..((it.endTime ?: it.time) + 20 * MIN) } && sport.none { t in it.time..((it.endTime ?: it.time) + 60 * MIN) }
        }
        if (quiet.size < ENOUGH) return emptyList()
        val usual = Stats.median(quiet.map { it.value })!!
        val out = mutableListOf<Moment>()
        val run = mutableListOf<Reading>()
        fun close() {
            if (run.isNotEmpty() && run.last().time - run.first().time >= SHORTEST) run.sumOf { it.value }.let { it / run.size }.let { mean -> if (mean >= usual + ABOVE) out += Moment(run.first().time, run.last().time, mean.roundToInt(), usual.roundToInt()) }
            run.clear()
        }
        for (r in quiet) {
            if (run.isNotEmpty() && (r.time - run.last().time > GAP || r.value < usual + EACH)) close()
            if (r.value >= usual + EACH) run += r
        }
        close()
        return out
    }

    /** What to ask about now: in the evening the strongest moment of the day, still until noon of the next day. One a day at most. */
    fun ask(all: List<Moment>, logs: Logs, now: ZonedDateTime): Moment? {
        val day = when (now.hour) { in 0 until 12 -> now.toLocalDate().minusDays(1); in 18..23 -> now.toLocalDate(); else -> return null }
        if (logs.on(LogKind.MOMENT, day, now.zone).isNotEmpty()) return null
        return all.filter { it.from.toDay(now.zone) == day }.maxByOrNull { it.above * it.minutes }
    }

    fun id(m: Moment) = "moment-${m.from}"
    fun answer(m: Moment, cause: String) = LogEntry(LogKind.MOMENT, m.from, m.above.toDouble(), m.minutes.toDouble(), cause, id = id(m))

    /** Answers that say something, before there is a pattern to see. */
    const val ANSWERS = 8
    fun known(logs: Logs) = logs.of(LogKind.MOMENT).filter { it.text in CAUSES && it.text != CAUSES.last() }

    /** What is behind most of them, once there are enough answers: the cause, how often, and of how many. */
    fun mostly(logs: Logs): Triple<String, Int, Int>? {
        val known = known(logs)
        if (known.size < ANSWERS) return null
        val (cause, n) = known.groupingBy { it.text }.eachCount().maxBy { it.value }
        return if (n >= known.size * 0.4) Triple(cause, n, known.size) else null
    }
}
