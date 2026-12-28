package com.corewatch.companion.insights

import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.Sports
import com.corewatch.companion.data.toDay
import com.corewatch.companion.train.Routines
import java.time.LocalDate
import java.time.ZoneId

/**
 * The long-term habits in the months before the last 30 days, to see where they are going. No "body age": it would be one
 * exact number made from many rough ones.
 */
class LongView(
    /** Days with data from 31 to 180 days ago. */ val days: Int, private val habits: List<Part>,
    /** Estimated VO₂max of those months, null when it can't be compared with today's. */ val vo2max: Double?,
) {
    enum class Way { BETTER, SAME, WORSE }

    /** The same habit in the months before, null while there is too little to compare with. */
    fun before(p: Part): Part? = if (days < ENOUGH) null else habits.firstOrNull { it.name == p.name }

    fun way(now: Part, before: Part): Way = (now.points - before.points).let { if (it >= CLEAR) Way.BETTER else if (it <= -CLEAR) Way.WORSE else Way.SAME }

    companion object {
        const val RECENT = 30
        const val MONTHS = 180

        /** Days that the months before need. */
        const val ENOUGH = 14

        /** Points that a habit has to differ by. A habit that was good and still is hasn't changed. */
        private const val CLEAR = 6

        fun of(days: List<DayFacts>, strength: Set<LocalDate>, body: Body, fitness: Fitness?, today: LocalDate): LongView {
            val older = days.filter { it.date <= today.minusDays(RECENT.toLong()) && it.date > today.minusDays(MONTHS.toLong()) }
            // The weight of those months isn't known here, so nothing that depends on it is compared.
            val habits = Scores.habits(older, body, strength, MONTHS).filter { it.name != Scores.BMI }
            return LongView(older.count { it.hasData }, habits, if (fitness == null || fitness.measured != null) null else Scores.fitness(older, body)?.vo2max)
        }

        /** Days with strength training: sets from the log, guided workouts, and what the watch recorded as such. */
        fun strengthDays(logs: Logs, data: Readings, zone: ZoneId): Set<LocalDate> = (
            logs.of(LogKind.STRENGTH).map { it.time } +
                logs.of(LogKind.GUIDED).filter { e -> e.extra?.let { Routines.byId(it.substringBefore(';')) }?.group == "Strength" }.map { it.time } +
                data.of(ReadingType.EXERCISE).filter { it.value >= 10 && Sports.isStrength(it.workout?.sportType ?: -1) }.map { it.time }
            ).map { it.toDay(zone) }.toSet()
    }
}
