package com.corewatch.companion.insights

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.sleep.SleepAnalysis
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * What can be tried out. The ids are stored, so they never change. Never a medicine, never "drink alcohol", never less
 * sleep or less food: the lot may only ask for what can't do harm.
 */
enum class Trial(
    val id: String, val title: String, val on: String, val off: String, /** The answer is yes after a night with [on]. */ val question: String,
    /** "Nights after ..." */ val after: String, val why: String,
) {
    EARLY_WALK(
        "early_walk", "Walk earlier in the day", "Be back from your walk four hours before bed or earlier.", "Take your walk in the evening, as late as you usually do.",
        "Was your walk over four hours before bed?", "an early walk", "A long walk late in the evening can keep the heart busy into the night. For many people it makes no difference.",
    ),
    COFFEE(
        "coffee", "No coffee after 2 PM", "No coffee, tea or cola after 2 PM.", "Have your coffee or tea in the afternoon, as usual.",
        "Did you stay away from coffee, tea and cola after 2 PM?", "an afternoon without coffee", "Half of the caffeine is still in the blood after about five hours, but people differ a lot.",
    ),
    DINNER(
        "dinner", "Dinner three hours before bed", "Nothing to eat in the last three hours before bed.", "Eat dinner as late as you usually do.",
        "Did you eat nothing in the last three hours before bed?", "an early dinner", "Digesting keeps the heart rate up in the first hours of the night.",
    ),
    PHONE(
        "phone", "No phone in bed", "Put the phone away before you go to bed.", "Use your phone in bed as usual.",
        "Did you leave the phone alone in bed?", "a bed without a phone", "Mostly it is not the light but the time: the phone keeps people awake.",
    ),
    BREATHE(
        "breathe", "Slow breathing before bed", "Breathe slowly for ten minutes before bed. The app has a page that leads you.", "Go to bed without the breathing.",
        "Did you do ten minutes of slow breathing before bed?", "slow breathing", "Six breaths a minute calm the heart for the moment. Whether that lasts into the night is the question.",
    ),
    MORNING_WALK(
        "morning_walk", "Morning walk", "Walk outside for 20 minutes within two hours of getting up.", "No walk in the morning. Later is fine.",
        "Did you walk outside within two hours of getting up yesterday?", "a morning walk", "Daylight in the morning sets the body clock.",
    );

    /** Minute of the day for the reminder: early enough to do it, late enough to remember it. */
    fun remindAt(bed: Int, wake: Int): Int = Math.floorMod(
        when (this) {
            EARLY_WALK -> bed - 9 * 60
            COFFEE -> 12 * 60
            DINNER -> bed - 5 * 60
            PHONE, BREATHE -> bed - 45
            MORNING_WALK -> wake + 10
        }, 1440,
    )

    companion object {
        /** The trial that answers what a habit of the journal only hints at. */
        fun of(habit: String): Trial? = when (habit) { "Caffeine after 2 pm" -> COFFEE; "Late meal" -> DINNER; "Screen in bed" -> PHONE; "Meditated" -> BREATHE; else -> null }
    }
}

/** What a trial is judged by: one thing, chosen before it starts. Who looks at everything always finds something. */
enum class Outcome(val id: String, val label: String, private val one: String, private val many: String, private val more: String, private val less: String, private val pick: (DayFacts) -> Double?) {
    HEART("heart", "Night heart rate", "beat", "beats", "higher", "lower", { it.night ?: it.nightHr?.toDouble() }),
    ASLEEP("asleep", "Time asleep", "minute", "minutes", "more", "less", { it.sleepMin?.toDouble() }),
    AWAKE("awake", "Time awake at night", "minute", "minutes", "more", "less", { it.awakeMin?.toDouble() }),
    RESTED("rested", "How rested you feel", "point", "points", "more", "less", { null });

    fun of(d: DayFacts): Double? = if (d.ill || (d.nightWorn ?: 100) < Wear.ENOUGH) null else pick(d)

    /** "4 beats", "0.8 points". */
    fun amount(v: Double): String = if (this == RESTED) "%.1f %s".format(abs(v), many) else abs(v).roundToInt().let { "$it ${if (it == 1) one else many}" }

    /** "4 beats lower", "23 minutes more". */
    fun change(v: Double): String = "${amount(v)} ${if (v > 0) more else less}"
}

/** A fair test on oneself: the lot decides on which of two nights in a row something is done. */
class Experiment(
    val id: String, val trial: Trial, val outcome: Outcome, /** The day before the first night. */ val start: LocalDate,
    /** By lot, one of every two: true = do it. */ val draw: List<Boolean>, /** When the user ended it early. */ val stopped: LocalDate?, val answers: Map<Int, Answer>,
) {
    /** [did] is null for a night that doesn't count. */
    class Answer(val did: Boolean?, val rested: Int?)

    private fun index(day: LocalDate) = ChronoUnit.DAYS.between(start, day).toInt()

    /** Which night follows [day], null outside of the trial. */
    fun night(day: LocalDate): Int? = index(day).takeIf { stopped == null && it in draw.indices }

    /** The night that ended on [day], as long as it waits for an answer. */
    fun asked(day: LocalDate): Int? = (index(day) - 1).takeIf { stopped == null && it in draw.indices && it !in answers }

    /** Every night is over and the last answer is in, or it is too late for it. */
    fun finished(day: LocalDate): Boolean = stopped == null && index(day).let { it > draw.size || it == draw.size && draw.lastIndex in answers }
    fun running(day: LocalDate): Boolean = stopped == null && !finished(day)

    /** The answers that go into a comparison: from pairs in which both nights went as drawn. */
    fun result(days: List<DayFacts>): TrialResult {
        val by = days.associateBy { it.date }
        fun value(n: Int): Double? {
            val a = answers[n]?.takeIf { it.did == draw[n] } ?: return null
            return if (outcome == Outcome.RESTED) a.rested?.toDouble() else by[start.plusDays(n + 1L)]?.let(outcome::of)
        }
        val d = (draw.indices step 2).mapNotNull { n -> value(n)?.let { a -> value(n + 1)?.let { b -> if (draw[n]) a - b else b - a } } }
        return TrialResult.of(d, draw.size / 2)
    }

    companion object {
        const val PAIRS = 14
        private const val VERSION = "1"

        /** A day begins at five in the morning here: who goes to bed at one still means the evening before. */
        fun dayOf(now: ZonedDateTime): LocalDate = now.minusHours(DAWN).toLocalDate()
        private const val DAWN = 5L

        /** The first day: today, unless it is too late for that. */
        fun firstDay(trial: Trial, now: ZonedDateTime, bed: Int, wake: Int): LocalDate {
            fun sinceDawn(m: Int) = Math.floorMod(m - DAWN.toInt() * 60, 1440)
            return dayOf(now).let { if (sinceDawn(now.hour * 60 + now.minute) <= sinceDawn(trial.remindAt(bed, wake))) it else it.plusDays(1) }
        }

        fun lots(random: Random = Random.Default): List<Boolean> = List(PAIRS) { random.nextBoolean() }.flatMap { listOf(it, !it) }

        fun entry(id: String, trial: Trial, outcome: Outcome, start: LocalDate, draw: List<Boolean>, time: Long, stopped: LocalDate? = null) =
            LogEntry(LogKind.EXPERIMENT, time, text = trial.title, extra = listOf(VERSION, trial.id, outcome.id, start, draw.joinToString("") { if (it) "1" else "0" }, stopped ?: "").joinToString(";"), id = id)

        fun answer(e: Experiment, night: Int, did: Boolean?, rested: Int?, time: Long) =
            LogEntry(LogKind.EXPERIMENT, time, when (did) { true -> 1.0; false -> 0.0; null -> -1.0 }, rested?.toDouble(), "", "${e.id};$night", "${e.id};$night")

        fun all(logs: Logs): List<Experiment> {
            val (answers, starts) = logs.of(LogKind.EXPERIMENT).partition { ';' in it.id }
            val by = answers.groupBy { it.id.substringBefore(';') }
            return starts.mapNotNull { s ->
                val x = s.extra?.split(';')?.takeIf { it.size == 6 && it[0] == VERSION } ?: return@mapNotNull null
                val draw = x[4].map { it == '1' }.takeIf { it.isNotEmpty() && it.size % 2 == 0 } ?: return@mapNotNull null
                Experiment(
                    s.id, Trial.entries.firstOrNull { it.id == x[1] } ?: return@mapNotNull null, Outcome.entries.firstOrNull { it.id == x[2] } ?: return@mapNotNull null,
                    runCatching { LocalDate.parse(x[3]) }.getOrNull() ?: return@mapNotNull null, draw, runCatching { LocalDate.parse(x[5]) }.getOrNull(),
                    by[s.id].orEmpty().mapNotNull { a -> a.id.substringAfter(';').toIntOrNull()?.let { n -> n to Answer(if (a.value < 0) null else a.value > 0, a.value2?.toInt()) } }.toMap(),
                )
            }
        }

        fun running(logs: Logs, day: LocalDate): Experiment? = all(logs).lastOrNull { it.running(day) }

        /**
         * How big a difference has to be so that a whole trial finds it four times out of five, from how much the user's own
         * nights go up and down. Null with fewer than seven nights.
         */
        fun findable(days: List<DayFacts>, outcome: Outcome): Double? {
            val v = days.takeLast(28).mapNotNull(outcome::of)
            if (v.size < 7) return null
            val mean = v.average()
            return sqrt(v.sumOf { (it - mean) * (it - mean) } / (v.size - 1)) * 3.0 * sqrt(2.0 / PAIRS)
        }
    }
}

/** What came out of a trial. */
class TrialResult(/** Pairs that count, and all there were. */ val pairs: Int, val of: Int, /** With minus without, on average. */ val diff: Double, val range: ClosedFloatingPointRange<Double>, val chance: Double) {
    enum class Verdict { CLEAR, UNCLEAR, TOO_FEW }

    val verdict: Verdict get() = if (pairs < ENOUGH) Verdict.TOO_FEW else if (chance < 0.05) Verdict.CLEAR else Verdict.UNCLEAR

    fun title(o: Outcome): String = when (verdict) { Verdict.CLEAR -> "Clear: ${o.change(diff)}"; Verdict.UNCLEAR -> "No clear difference"; Verdict.TOO_FEW -> "Too few nights to tell" }

    fun text(t: Trial, o: Outcome): String = when (verdict) {
        Verdict.TOO_FEW -> "$pairs of $of pairs went as drawn and were measured. It takes $ENOUGH."
        Verdict.CLEAR -> "${o.label} after ${t.after}: ${o.change(diff)} than otherwise, on average of $pairs pairs of nights. The true difference is probably between ${o.change(range.start)} and ${o.change(range.endInclusive)}."
        Verdict.UNCLEAR -> "${o.label} after ${t.after}: ${o.change(diff)} than otherwise, on average of $pairs pairs. By chance alone, a difference like that comes out ${if (chance > 0.95) "nearly always" else "${(chance * 100).roundToInt()} times in 100"}. If there is one, it is probably no bigger than ${o.amount(maxOf(abs(range.start), abs(range.endInclusive)))}."
    }

    companion object {
        /** Pairs that a verdict needs. */
        const val ENOUGH = 8

        /** Student's t for 95 %, for 7 to 13 degrees of freedom. */
        private val T = listOf(2.365, 2.306, 2.262, 2.228, 2.201, 2.179, 2.160)

        fun of(d: List<Double>, pairs: Int): TrialResult {
            if (d.size < 2) return TrialResult(d.size, pairs, d.firstOrNull() ?: 0.0, 0.0..0.0, 1.0)
            val mean = d.average()
            val half = T[(d.size - ENOUGH).coerceIn(T.indices)] * sqrt(d.sumOf { (it - mean) * (it - mean) } / (d.size - 1) / d.size)
            return TrialResult(d.size, pairs, mean, (mean - half)..(mean + half), chance(d))
        }

        /**
         * How often a difference at least this big comes out when what was done makes none: the lot could just as well have
         * fallen the other way in every pair, and all those ways are tried.
         */
        fun chance(d: List<Double>): Double {
            val seen = abs(d.sum()) - 1e-9
            val ways = 1 shl d.size
            var as_ = 0
            for (w in 0 until ways) {
                var s = 0.0
                for (i in d.indices) s += if (w shr i and 1 == 0) d[i] else -d[i]
                if (abs(s) >= seen) as_++
            }
            return as_ / ways.toDouble()
        }
    }
}

/** "By 9:30 PM" for a time that depends on the bedtime. */
internal fun Trial.reminder(bed: Int, wake: Int): String = SleepAnalysis.clockOfMinutes(remindAt(bed, wake))
