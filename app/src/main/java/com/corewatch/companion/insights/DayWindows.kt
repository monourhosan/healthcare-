package com.corewatch.companion.insights

import com.corewatch.companion.reminders.ReminderRules
import java.time.LocalDate
import kotlin.math.roundToInt

/** The usual night of the last two weeks. All times in minutes after midnight. */
class UsualNight(val bed: Int, val wake: Int, /** The middle of sleep: the best sign without a blood test of where the body's clock is. */ val middle: Int, val nights: Int) {
    val length get() = Math.floorMod(wake - bed, DAY)

    companion object {
        const val MIN_NIGHTS = 3
        private const val DAYS = 14L
        internal const val DAY = 1440

        fun of(days: List<DayFacts>, today: LocalDate): UsualNight? {
            val l = days.filter { it.date > today.minusDays(DAYS) && it.bedMin != null && it.wakeMin != null }
            if (l.size < MIN_NIGHTS) return null
            // The days count from 18:00 of the evening before, so midnight doesn't cut a night in two.
            fun clock(v: (DayFacts) -> Double) = Math.floorMod(Stats.median(l.map(v))!!.roundToInt() + 18 * 60, DAY)
            return UsualNight(clock { it.bedMin!!.toDouble() }, clock { it.wakeMin!!.toDouble() }, clock { (it.bedMin!! + it.wakeMin!!) / 2.0 }, l.size)
        }
    }
}

/**
 * What the hours of the day are good for, in minutes after midnight. [wake] is when the user gets up, [bed] when to be asleep
 * tonight.
 */
class DayWindows(val wake: Int, val bed: Int) {
    /** Morning light holds the body's clock in place, evening light moves it later. */
    val lightUntil = clock(wake + LIGHT_MIN)

    /**
     * A cup of coffee (107 mg of caffeine) stops costing sleep when it lies this far before bedtime, a strong pre-workout drink
     * (217 mg) needs longer (Gardiner 2023, 24 studies, doi 10.1016/j.smrv.2023.101764).
     */
    val coffee = clock(bed - COFFEE_MIN) / 10 * 10
    val strong = clock(bed - STRONG_MIN) / 10 * 10

    val windDown = clock(bed - ReminderRules.WIND_DOWN_MIN)

    enum class Part { LIGHT, COFFEE, DAY, WIND_DOWN, SLEEP }

    /** Where in the day [minute] is. COFFEE stands for the hours in which coffee is still fine. */
    fun at(minute: Int): Part {
        val since = clock(minute - wake)
        return when {
            since >= clock(bed - wake) -> Part.SLEEP
            since >= clock(windDown - wake) -> Part.WIND_DOWN
            since < LIGHT_MIN -> Part.LIGHT
            // After a very late night the last coffee would have been before getting up.
            clock(bed - wake) > COFFEE_MIN && since < clock(coffee - wake) -> Part.COFFEE
            else -> Part.DAY
        }
    }

    companion object {
        const val LIGHT_MIN = 120
        const val COFFEE_MIN = 528
        const val STRONG_MIN = 792
        private fun clock(m: Int) = Math.floorMod(m, UsualNight.DAY)
    }
}

/**
 * Active minutes of the last 7 days next to a goal that fits the user: a little more than their own usual week, until it
 * reaches the 150 that doctors advise. A personal weekly goal went with a lower risk of death from heart disease (Nes 2017,
 * doi 10.1016/j.amjmed.2016.09.031).
 */
class WeekTarget(val done: Int, /** The usual week, null until one full week lies behind. */ val usual: Int?, val goal: Int) {
    val missing get() = (goal - done).coerceAtLeast(0)

    companion object {
        /** What the WHO advises: 150 to 300 moderate minutes, a vigorous one counts double. */
        const val ADVISED = 150
        const val TOP = 300
        private const val LEAST = 30
        private const val MORE = 1.08

        fun of(days: List<DayFacts>, today: LocalDate): WeekTarget {
            fun week(n: Long) = days.filter { it.date > today.minusDays(7 * (n + 1)) && it.date <= today.minusDays(7 * n) }
            // A week with the watch in the drawer or in bed with a fever says nothing about what is usual.
            val before = (1L..4L).mapNotNull { n -> week(n).filter { it.hrAvg != null && !it.ill }.takeIf { it.size >= 4 }?.let { w -> w.sumOf { it.activeMin } * 7.0 / w.size } }
            val usual = Stats.median(before)?.roundToInt()
            val goal = usual?.let { ((it * MORE / 5).roundToInt() * 5).coerceIn(LEAST, ADVISED) } ?: ADVISED
            return WeekTarget(week(0).sumOf { it.activeMin }, usual, goal)
        }
    }
}
