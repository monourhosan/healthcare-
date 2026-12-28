package com.corewatch.companion.ble

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Steps in one stretch of time; [from] and [to] in epoch seconds. */
data class StepCount(val from: Long, val to: Long, val steps: Long)

/**
 * The watch files its running step total of the day every ten minutes. This turns the totals into steps for each stretch.
 *
 * Every new watch face restarts the watch, and that leaves marks in the record: the same ten minutes twice (once with 0),
 * a total that starts again at 0, or one that goes back a little. None of them may count steps twice.
 */
object StepTotals {
    /** Nobody takes more steps in a minute; what is above is a mistake in the record. */
    const val MOST_A_MINUTE = 250

    /**
     * [samples] are (time, total since midnight), in any order; one stamped t covers the [interval] seconds that end at t.
     * The one stamped 00:00 still holds the total of the day before. Only stretches with steps are returned.
     */
    fun counts(samples: List<Pair<Long, Long>>, interval: Long, zone: ZoneId): List<StepCount> {
        val byTime = java.util.TreeMap<Long, Long>()
        samples.forEach { (t, v) -> byTime.merge(t, v) { a, b -> maxOf(a, b) } }
        val out = mutableListOf<StepCount>()
        var day: LocalDate? = null
        var before = 0L
        // [last] is what the watch said last, [total] what was really walked since midnight.
        var last = 0L
        var total = 0L
        for ((t, v) in byTime) {
            val d = Instant.ofEpochSecond(t - 1).atZone(zone).toLocalDate()
            if (d != day) {
                val midnight = d.atStartOfDay(zone).toEpochSecond()
                // The first sample of a day counts from midnight. In an answer that begins somewhere in the day it says nothing.
                val known = day != null || t - midnight <= interval * 2
                day = d
                before = midnight; last = 0; total = 0
                if (!known) { before = t; last = v; total = v; continue }
            }
            val most = MOST_A_MINUTE * (t - before) / 60
            val steps = when {
                // The usual case, and the total coming back after a gap: only what was added.
                v - total in 0..most -> v - total
                v - last in 0..most -> v - last
                // A little less than before: an older total was restored, nobody walked backwards.
                v > last * 0.8 -> 0
                // The watch counts from 0 again.
                else -> v.takeIf { it <= most } ?: 0
            }
            if (steps > 0) out += StepCount(if (steps <= MOST_A_MINUTE * interval / 60) t - interval else before, t, steps)
            total += steps
            last = v
            before = t
        }
        return out
    }
}
