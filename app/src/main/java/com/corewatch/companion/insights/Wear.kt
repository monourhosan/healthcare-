package com.corewatch.companion.insights

import com.corewatch.companion.data.Reading
import kotlin.math.roundToInt

/**
 * How long the watch was on the wrist. It looks for a pulse every 10 minutes and gives no sample when it finds none, so a
 * longer gap means that it was taken off (or that its battery was empty).
 */
object Wear {
    /** A gap longer than this is time without the watch. */
    const val GAP = 15 * 60_000L

    /** What a sample before such a gap still counts for. */
    private const val ONE = 10 * 60_000L

    /** Days and nights worn for a smaller share than this say too little about what is usual. */
    const val ENOUGH = 60

    /** The stretches in which the watch was worn. [times] are the moments with a heart-rate sample, oldest first. */
    fun spans(times: List<Long>): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Long, Long>>()
        var start = times.firstOrNull() ?: return out
        times.forEachIndexed { i, t ->
            val next = times.getOrNull(i + 1)
            if (next == null || next - t > GAP) {
                out += start to t + ONE
                if (next != null) start = next
            }
        }
        return out
    }

    /** The share of the time between [from] and [until] in which the watch was worn, 0 … 100. */
    fun share(times: List<Long>, from: Long, until: Long): Int {
        if (until <= from) return 0
        // The hour around it is needed too: a sample at 23:55 also covers the first minutes of the next day.
        val near = times.filter { it in (from - GAP)..until }
        val worn = spans(near).sumOf { (a, b) -> (minOf(b, until) - maxOf(a, from)).coerceAtLeast(0) }
        return (worn * 100.0 / (until - from)).roundToInt().coerceIn(0, 100)
    }

    /** The usual time between two measurements in minutes, from the last [n] of them. Null with too few to tell. */
    fun pace(times: List<Long>, n: Int = 200): Int? {
        val gaps = times.takeLast(n).zipWithNext { a, b -> (b - a) / 60_000.0 }.filter { it > 0 }
        return if (gaps.size < 5) null else Stats.median(gaps)!!.roundToInt()
    }
}

/** Long sitting: the longest time awake without steps. */
object Still {
    private const val SLOT = 10 * 60_000L

    /** Fewer steps than this in ten minutes are moves at the desk and no break. */
    private const val BREAK = 20

    /** Less waking time than this with the watch on (in slots, six hours) says little about a day. */
    private const val KNOWN = 36

    /** In minutes, null when too little of the day is known. [steps] are counts of ten minutes, [pulse] the moments with a heart-rate sample. */
    fun longest(steps: List<Reading>, pulse: List<Long>, nights: List<Reading>, from: Long, until: Long): Int? {
        val worn = Wear.spans(pulse)
        val count = HashMap<Long, Double>()
        steps.forEach { count.merge(it.time / SLOT, it.value, Double::plus) }
        var run = 0
        var best = 0
        var known = 0
        for (slot in from / SLOT until until / SLOT) {
            val middle = slot * SLOT + SLOT / 2
            val on = worn.any { (a, b) -> middle in a..b } && !DayFactsBuilder.asleep(nights, middle)
            if (on) known++
            run = if (on && (count[slot] ?: 0.0) < BREAK) run + 1 else 0
            best = maxOf(best, run)
        }
        return if (known < KNOWN) null else best * 10
    }
}
