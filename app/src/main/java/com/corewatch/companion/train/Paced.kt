package com.corewatch.companion.train

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.insights.Route
import kotlin.math.roundToInt

/** A part of a guided walk or run, as it was really done. */
data class PacedPart(val from: Long, val to: Long, val easy: Boolean)

/** A walk or run through which the phone led with its voice. */
class Paced(val id: String, val routine: String, val name: String, val parts: List<PacedPart>) {
    val start: Long get() = parts.first().from
    val end: Long get() = parts.last().to

    companion object {
        private const val VERSION = "1"

        /** For the log: the routine, then every part in seconds since the first one began, with e for easy and f for fast. */
        fun code(routine: String, parts: List<PacedPart>): String {
            val start = parts.first().from
            return "$routine;$VERSION;$start;" + parts.joinToString(",") { "${(it.from - start) / 1000}-${(it.to - start) / 1000}${if (it.easy) "e" else "f"}" }
        }

        /** Null for a workout that was done with the phone in the hand; the log knows only its name. */
        fun of(e: LogEntry): Paced? {
            val x = e.extra?.split(';')?.takeIf { it.size == 4 && it[1] == VERSION } ?: return null
            val start = x[2].toLongOrNull() ?: return null
            val parts = x[3].split(',').map { p ->
                val (a, b) = p.dropLast(1).split('-').takeIf { it.size == 2 } ?: return null
                PacedPart(start + (a.toLongOrNull() ?: return null) * 1000, start + (b.toLongOrNull() ?: return null) * 1000, p.endsWith("e"))
            }
            return Paced(e.id, x[0], e.text, parts)
        }

        fun all(logs: Logs): List<Paced> = logs.of(LogKind.GUIDED).mapNotNull(::of)
    }
}

/** How the fast and the easy parts of a walk differed, from the phone's GPS and from what the watch measured by the minute. */
class PaceReport(val paced: Paced, val fast: Side, val easy: Side) {
    class Side(val parts: Int, /** Seconds for a kilometre. */ val pace: Double?, /** Steps a minute. */ val cadence: Int?, val pulse: Int?)

    /** By how many percent the fast parts were faster. */
    val faster: Int? get() = fast.pace?.let { f -> easy.pace?.let { ((it / f - 1) * 100).roundToInt() } }
    private val more: Int? get() = fast.cadence?.let { f -> easy.cadence?.let { f - it } }

    /** Fast and easy were nearly the same, and then the walk trains no more than any other. */
    val tooAlike: Boolean get() = faster?.let { it < 10 } ?: more?.let { it < 8 } ?: false

    companion object {
        /** Null when neither the watch nor GPS measured the walk, or when it had no fast or no easy parts. */
        fun of(p: Paced, data: Readings, routes: List<Route>): PaceReport? {
            val route = routes.filter { it.whole }.maxByOrNull { it.shared(p.start, p.end) }?.takeIf { it.shared(p.start, p.end) >= (p.end - p.start) * 0.9 }
            val steps = data.of(ReadingType.CADENCE).filter { it.time in p.start..p.end }
            val beats = data.of(ReadingType.HEART_RATE).filter { it.time in p.start..p.end }
            fun side(easy: Boolean): Side? {
                val own = p.parts.filter { it.easy == easy && it.to - it.from >= 45_000 }.ifEmpty { return null }
                val km = route?.line?.let { l -> own.sumOf { l.metresAt(it.to) - l.metresAt(it.from) } / 1000 }
                // Only minutes that lie wholly in a part, and the pulse of its second half: the heart needs a while to follow.
                val whole = steps.filter { s -> own.any { s.time >= it.from && s.time + 60_000 <= it.to } }
                val late = beats.filter { b -> own.any { b.time > (it.from + it.to) / 2 && b.time < it.to } }
                return Side(
                    own.size, km?.takeIf { it >= 0.1 }?.let { own.sumOf { p -> p.to - p.from } / 1000.0 / it },
                    whole.takeIf { it.size >= 3 }?.let { l -> l.sumOf { it.value } / l.size }?.roundToInt(), late.takeIf { it.size >= 2 }?.let { l -> l.sumOf { it.value } / l.size }?.roundToInt(),
                )
            }
            val r = PaceReport(p, side(false) ?: return null, side(true) ?: return null)
            return r.takeIf { (it.fast.pace != null && it.easy.pace != null) || (it.fast.cadence != null && it.easy.cadence != null) }
        }
    }
}
