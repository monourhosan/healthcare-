package com.corewatch.companion.insights

import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.SleepStage
import kotlin.math.roundToInt

/** Where a full check stands. While it is [busy] nothing has to be pressed. */
enum class CheckStep(val busy: Boolean) { LINKING(true), READING(true), MEASURING(true), DONE(false), PARTLY(false), NOT_WORN(false), BLUETOOTH_OFF(false), NO_WATCH(false), NO_ANSWER(false) }

/** One press of the button. [next] is when the app looks for the next measurement, [end] when it was over. */
data class CheckRun(val start: Long, val step: CheckStep, val next: Long = 0L, val end: Long? = null)

/** One value for the page. [time] is null when it stands for a night or for the whole day. */
class CheckValue(val name: String, val value: String, val time: Long?, val fresh: Boolean, val note: String?, val page: String)

/**
 * Everything the watch can say about the body, collected with one press. The phone can't make this watch measure: there is
 * no command for it. But the watch measures heart rate, oxygen and blood pressure by itself every ten minutes. So the app
 * reads all that is there, and then fetches the next measurement as soon as it is made.
 */
object FullCheck {
    private const val SLOT_MS = 10 * 60_000L

    /** The watch needs a moment until a measurement can be read. */
    private const val AFTER_MS = 45_000L

    /** About as long as one sync takes. */
    private const val READ_MS = 10_000L

    /** Two measurements may stay empty, for example because the arm was moving. */
    const val LIMIT_MS = 21 * 60_000L

    /** Older values say nothing about now. */
    private const val RECENT_MS = 24 * 3_600_000L

    private val SPOTS = listOf(ReadingType.HEART_RATE, ReadingType.SPO2, ReadingType.BLOOD_PRESSURE)

    /** What only the user can measure or type in. It doesn't come from the watch. */
    private val BY_HAND = setOf("check", "cuff", "weight", "measures", "glucose", "labs", "walktest")

    /** When the next measurement of the watch can be read. */
    fun next(now: Long): Long = ((now - AFTER_MS) / SLOT_MS + 1) * SLOT_MS + AFTER_MS

    /**
     * When everything will probably be there. Only a measurement made after the tap counts, so it is the first full ten
     * minutes after [CheckRun.start], or a later one when the watch left a measurement out.
     */
    fun ready(run: CheckRun, now: Long): Long {
        val first = (run.start / SLOT_MS + 1) * SLOT_MS + AFTER_MS + READ_MS
        return when {
            run.step == CheckStep.MEASURING -> maxOf(first, run.next + READ_MS)
            first > now -> first
            else -> next(now) + READ_MS
        }
    }

    /** True when the first measurement after the tap wasn't complete, so that it takes ten minutes more. */
    fun again(run: CheckRun): Boolean = run.step == CheckStep.MEASURING && run.next + READ_MS > (run.start / SLOT_MS + 1) * SLOT_MS + AFTER_MS + READ_MS

    /** How long it would take, tapped at [now]. */
    fun wait(now: Long): Long = ready(CheckRun(now, CheckStep.LINKING), now) - now

    /** A timer: 7:05. */
    fun timer(ms: Long): String = (ms.coerceAtLeast(0) + 999).div(1000).let { "%d:%02d".format(it / 60, it % 60) }

    /** In words: "45 s", "3 min", "3 min 19 s". */
    fun span(ms: Long): String {
        val s = ms.coerceAtLeast(0) / 1000
        return listOfNotNull("${s / 60} min".takeIf { s >= 60 }, "${s % 60} s".takeIf { s < 60 || s % 60 > 0 }).joinToString(" ")
    }

    fun fresh(data: Readings, start: Long): Int = SPOTS.count { t -> data.latest(t).let { it != null && it.time >= start } }
    fun complete(data: Readings, start: Long) = fresh(data, start) == SPOTS.size

    /** The latest single measurements, and the stress worked out from them. [start] is null when nothing was collected yet. */
    fun now(data: Readings, stress: List<Pair<Long, Double>>, start: Long?, now: Long): List<CheckValue> = buildList {
        fun put(t: ReadingType, name: String, note: String?, page: String, show: (Reading) -> String) {
            val r = data.latest(t)?.takeIf { now - it.time <= RECENT_MS } ?: return
            add(CheckValue(name, show(r), r.time, start != null && r.time >= start, note, page))
        }
        put(ReadingType.HEART_RATE, "Heart rate", null, "vitals") { "${it.value.roundToInt()} bpm" }
        put(ReadingType.SPO2, "Blood oxygen", "In general 95 % or more. A single low value is mostly a loose watch.", "trends:OXYGEN") { "${it.value.roundToInt()} %" }
        put(ReadingType.BLOOD_PRESSURE, "Blood pressure, estimated", "The watch only guesses it. A cuff measures it.", "cuff") { "${it.value.roundToInt()}/${it.value2?.roundToInt() ?: "--"}" }
        stress.lastOrNull()?.takeIf { now - it.first <= RECENT_MS }?.let { (t, v) ->
            add(CheckValue("Stress", "%.1f of 3".format(v), t, start != null && t >= start, "${HeartMath.stressWord(v)}, worked out from your heart rate", "stress"))
        }
    }

    /** Last night and today so far, as far as [Markers] doesn't have it. */
    fun day(data: Readings, today: DayFacts, burned: Int?, now: Long): List<CheckValue> = buildList {
        data.of(ReadingType.SLEEP).lastOrNull { !it.isNap }?.takeIf { now - (it.endTime ?: it.time) <= RECENT_MS }?.stageMinutes()?.let { m ->
            m[SleepStage.DEEP]?.let { add(CheckValue("Deep sleep", Scores.hm(it.toInt()), null, false, "Last night", "trends:SLEEP")) }
            m[SleepStage.REM]?.let { add(CheckValue("REM sleep", Scores.hm(it.toInt()), null, false, "Last night", "trends:SLEEP")) }
        }
        add(CheckValue("Steps", "%,d".format(today.steps), null, false, "Today, ${"%.1f".format(today.meters / 1000.0)} km", "move"))
        burned?.let { add(CheckValue("Calories burned", "%,d kcal".format(it), null, false, "Today so far, estimated", "burn")) }
        add(CheckValue("Effort", "%.1f of 21".format(today.effort), null, false, "Today, from your heart rate", "load"))
    }

    fun fromWatch(m: Markers): List<Marker> = m.all.filter { it.page !in BY_HAND }
}