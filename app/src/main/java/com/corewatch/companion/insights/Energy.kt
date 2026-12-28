package com.corewatch.companion.insights

import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.SleepStage
import com.corewatch.companion.data.toDay
import com.corewatch.companion.sleep.SleepAnalysis
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp

/** Energy from midnight until now, and what is to come until bedtime. */
class EnergyDay(
    val past: List<Energy.Point>, val ahead: List<Energy.Point>,
    /** Last night wasn't recorded, so a usual one was taken. */
    val guessed: Boolean = false,
) {
    val now: Energy.Point? get() = past.lastOrNull()

    /** Everything since getting up. Empty in the small hours, when the day still belongs to the evening before. */
    private val awake: List<Energy.Point> get() = past.indexOfLast { it.asleep }.let { i -> if (i < 0) emptyList() else past.drop(i + 1) + ahead }

    /** The high of this day. It may still be to come. */
    val high: Energy.Point? get() = awake.takeIf { it.size > 12 }?.maxByOrNull { it.level }

    /** From when on it stays low until bedtime, when that is still to come. */
    val lowFrom: Long? get() = ahead.takeIf { l -> l.isNotEmpty() && (now?.level ?: 0.0) >= Energy.MEDIUM && l.last().level < Energy.MEDIUM }?.let { l -> l[l.indexOfLast { it.level >= Energy.MEDIUM } + 1].time }
}

/**
 * How awake the body is, 0 … 100. The need for sleep grows while awake and is slept off, and a daily rhythm lies on top. The
 * numbers are those of the best model in Ingre 2014 (doi 10.1371/journal.pone.0108679), which compared 8,040 ratings of 136 pilots
 * and cabin crew with several versions of the three-process model of alertness. In that study the rhythm of evening types was
 * up to two hours later; here it follows the user's own middle of sleep. The slow first hour was seen there too, but weaker than
 * the original model says. How slow it is, and what effort costs, are the app's own rules of thumb.
 */
object Energy {
    const val STEP = 10 * 60_000L
    const val MEDIUM = 50.0

    // The need for sleep: rested it is near HIGH, awake it sinks towards LOW.
    private const val HIGH = 14.3
    private const val LOW = 2.4
    private const val SINK = 0.0353
    private const val FILL = 0.3813
    /** Below this, sleep makes up for it at a steady pace: a short night helps less than the first hours would suggest. */
    private const val BRAKE = 12.2

    // The daily rhythm, highest at 15:18 for somebody who sleeps from 23:00 to 7:00.
    private const val SWING = 2.5
    private const val PEAK = 15.3
    private const val MIDDLE = 3.0

    private const val SLOW = 2.0
    private const val CLEARS = 1.51

    // In the model people fall asleep by themselves below 8 and wake up by themselves above 13: 30 and 80 on the app's scale.
    private const val SLEEPY = 8.0
    private const val POINTS = 10.0

    /** What a unit of training load costs, so a long walk takes about 15 points, and how many hours that lasts awake and asleep. */
    private const val EFFORT = 0.2
    private const val RECOVER_AWAKE = 6.0
    private const val RECOVER_ASLEEP = 3.0

    class Point(val time: Long, val level: Double, val asleep: Boolean)

    /**
     * From [from] to [to] in steps of 10 minutes, and on until [bed] as it would go without effort. [spans] are all heart-rate
     * samples in that time, asleep or not. A night without the watch counts as a [usual] one.
     */
    fun curve(spans: List<HrSpan>, sleep: List<Reading>, rest: Int, body: Body, from: Long, to: Long, bed: Long, usual: UsualNight?, zone: ZoneId): EnergyDay {
        val loads = HashMap<Long, Double>()
        spans.forEach { s -> loads.merge(s.time / STEP, HeartMath.load(s, rest, body), Double::plus) }
        val stages = sleep.flatMap { it.segments.orEmpty() }.filter { it.end > from }.sortedBy { it.start }
        val whole = sleep.filter { it.segments.isNullOrEmpty() }
        val nights = sleep.filter(SleepAnalysis::isNight).map { it.time..(it.endTime ?: it.time) }
        val guessed = missing(sleep, spans, usual, from, to, zone)
        // −6 to +6 hours around the usual rhythm. Further away the user has just travelled, and the body's clock hasn't.
        val shift = usual?.let { ((it.middle / 60.0 - MIDDLE + 36) % 24 - 12).coerceIn(-6.0, 6.0) } ?: 0.0
        val past = ArrayList<Point>()
        val ahead = ArrayList<Point>()
        var need = 11.0
        var tired = 0.0
        var up = 24.0
        var i = 0
        var t = from / STEP * STEP
        val hours = STEP / 3_600_000.0
        while (t <= maxOf(to, bed)) {
            while (i < stages.size && stages[i].end <= t) i++
            val inNight = t <= to && (nights.any { t in it } || guessed.any { t in it })
            val stage = if (t > to) null else stages.getOrNull(i)?.takeIf { t >= it.start }?.stage ?: SleepStage.LIGHT.takeIf { whole.any { n -> t in n.time until (n.endTime ?: n.time) } || guessed.any { g -> t in g } }
            val asleep = stage != null && stage != SleepStage.AWAKE
            need = when {
                !asleep -> LOW + (need - LOW) * exp(-SINK * hours)
                need < BRAKE -> need + FILL * (HIGH - BRAKE) * hours
                else -> HIGH - (HIGH - need) * exp(-FILL * hours)
            }
            up = if (inNight) 0.0 else up + hours
            tired = tired * exp(-hours / if (asleep) RECOVER_ASLEEP else RECOVER_AWAKE) + (if (asleep) 0.0 else loads[t / STEP] ?: 0.0) * EFFORT
            val slow = if (inNight) 0.0 else SLOW * exp(-CLEARS * up)
            val level = 30 + (need + rhythm(t, shift, zone) - slow - SLEEPY) * POINTS - tired
            (if (t <= to) past else ahead) += Point(t, level.coerceIn(5.0, 100.0), asleep)
            t += STEP
        }
        return EnergyDay(past, ahead, guessed.isNotEmpty())
    }

    private fun rhythm(t: Long, shift: Double, zone: ZoneId): Double {
        val h = Instant.ofEpochMilli(t).atZone(zone).run { hour + minute / 60.0 } - PEAK - shift
        return SWING * cos(2 * PI / 24 * h)
    }

    /** The usual hours of sleep on nights without any record of sleep and mostly without the watch. */
    private fun missing(sleep: List<Reading>, spans: List<HrSpan>, usual: UsualNight?, from: Long, to: Long, zone: ZoneId): List<LongRange> {
        if (usual == null) return emptyList()
        val worn = spans.map { it.time }
        return generateSequence(from.toDay(zone)) { it.plusDays(1) }.takeWhile { it <= to.toDay(zone) }.map { d ->
            val end = d.atTime(usual.wake / 60, usual.wake % 60).atZone(zone).toInstant().toEpochMilli()
            end - usual.length * 60_000L..end
        }.filter { n -> n.last <= to && sleep.none { it.value >= 1 && it.time < n.last && (it.endTime ?: it.time) > n.first } && Wear.share(worn, n.first, n.last) < 50 }.toList()
    }

    /** The part of a curve that began before midnight and belongs to today. */
    fun today(all: EnergyDay, midnight: Long) = EnergyDay(all.past.filter { it.time >= midnight }, all.ahead, all.guessed && all.past.lastOrNull { it.asleep }?.let { it.time >= midnight } == true)

    fun word(level: Double) = when { level >= 75 -> "High"; level >= MEDIUM -> "Medium"; level >= 25 -> "Low"; else -> "Very low" }
}

/** Whether the forecast fits the user. They say now and then how they feel, and the app keeps what it had expected at that moment. */
class EnergyCheck(val answers: Int, /** How well both go together: 1 always, 0 not at all. Null until there are enough answers. */ val fit: Double?) {
    /** With 20 answers a value like this comes up by chance once in 20 times or less. */
    val fits: Boolean? get() = fit?.let { it >= 0.45 }

    companion object {
        const val NEEDED = 20
        val WORDS = listOf("Very tired", "Tired", "So-so", "Awake", "Wide awake")

        fun of(logs: Logs): EnergyCheck {
            val l = logs.of(LogKind.FEELING).mapNotNull { e -> e.extra?.toDoubleOrNull()?.let { it to e.value } }.takeLast(60)
            return EnergyCheck(l.size, if (l.size < NEEDED) null else Stats.together(l))
        }
    }
}
