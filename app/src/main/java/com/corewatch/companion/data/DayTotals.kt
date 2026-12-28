package com.corewatch.companion.data

import com.corewatch.companion.ble.StepTotals
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * The watch adds up a day's calories and distance itself, and starts again at 0 when it restarts, which every new watch
 * face makes it do. The steps survive that, and so do the workouts. So they say how much it has to be at least.
 */
object DayTotals {
    /** kcal the watch counts for a step outside of recorded workouts (0.020 to 0.025 on ten days). */
    const val KCAL_A_STEP = 0.022

    /** Below this share of what has to be there, something was lost. Smaller differences are rounding. */
    private const val LOST = 0.85

    /** [items] with the day totals of calories and distance raised to what the day's steps and workouts in [data] ask for. */
    fun fix(items: List<Reading>, data: Readings, zone: ZoneId): List<Reading> {
        if (items.none(::isTotal)) return items
        val step = metresAStep(data)
        return items.map { r ->
            if (!isTotal(r)) return@map r
            val day = r.time.toDay(zone)
            val steps = data.on(ReadingType.STEPS, day, zone).sumOf { it.value }
            val works = data.on(ReadingType.EXERCISE, day, zone).mapNotNull { it.workout }
            val least = if (r.type == ReadingType.CALORIES) works.sumOf { it.kcal } + (steps - works.sumOf { it.steps }).coerceAtLeast(0.0) * KCAL_A_STEP else steps * (step ?: 0.0)
            val much = if (r.type == ReadingType.CALORIES) 20 else 300
            if (r.value < least * LOST && least - r.value > much) r.copy(value = least.roundToInt().toDouble()) else r
        }
    }

    private fun isTotal(r: Reading) = r.type == ReadingType.CALORIES || r.type == ReadingType.DISTANCE

    /** The length of a step the watch counts with. It has no GPS: metres are always steps times this. */
    fun metresAStep(data: Readings): Double? {
        val w = data.of(ReadingType.EXERCISE).mapNotNull { it.workout }.filter { it.steps >= 500 && it.meters > 0 }
        return if (w.isEmpty()) null else (w.sumOf { it.meters } / w.sumOf { it.steps }.toDouble()).takeIf { it in 0.3..1.5 }
    }

    private fun Readings.on(type: ReadingType, day: LocalDate, zone: ZoneId): List<Reading> {
        val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return since(type, from).takeWhile { it.time < until }
    }
}

/**
 * Up to version 2.0, ten minutes that the watch had filed twice (see [StepTotals]) got the running total of the whole day
 * as their steps. Such a number is far more than anybody can walk in ten minutes, so it can be found and put right.
 */
object StepRepair {
    class Result(val days: Set<LocalDate>, /** Stretches in which nobody walked. */ val gone: List<String>, val right: List<Reading>)

    fun of(data: Readings, zone: ZoneId): Result {
        val days = mutableSetOf<LocalDate>()
        val gone = mutableListOf<String>()
        val right = mutableListOf<Reading>()
        data.of(ReadingType.STEPS).groupBy { it.time.toDay(zone) }.forEach { (day, list) ->
            var sum = 0.0
            list.sortedBy { it.time }.forEach { r ->
                val most = StepTotals.MOST_A_MINUTE * ((r.endTime ?: (r.time + 600_000L)) - r.time) / 60_000.0
                val steps = if (r.value <= most) r.value else (r.value - sum).takeIf { it in 0.0..most } ?: 0.0
                sum += steps
                if (steps == r.value) return@forEach
                days += day
                if (steps < 1) gone += r.id else right += r.copy(value = steps, synced = false)
            }
        }
        return Result(days, gone, right)
    }
}
