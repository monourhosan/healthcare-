package com.corewatch.companion.insights

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Routes: where a walk went, from the phone's GPS. The watch has none. Nothing in this file needs Android.

/** A position from the phone. [accuracy] in metres: two times in three the true place is closer than that. */
data class Fix(val time: Long, val lat: Double, val lon: Double, val accuracy: Float, val altitude: Double? = null)

/** A corner of the stored line. With [starts] a new piece begins, because the way from the corner before isn't known. */
data class RoutePoint(val time: Long, val lat: Double, val lon: Double, val altitude: Int? = null, val starts: Boolean = false)

object Geo {
    private const val RADIUS = 6_371_008.8

    /** Metres between two places that are not further apart than a day's walk. */
    fun metres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val east = (lon2 - lon1).let { if (it > 180) it - 360 else if (it < -180) it + 360 else it }
        val x = Math.toRadians(east) * cos(Math.toRadians((lat1 + lat2) / 2))
        val y = Math.toRadians(lat2 - lat1)
        return sqrt(x * x + y * y) * RADIUS
    }
}

/**
 * Turns positions into a line and its length, while somebody walks. GPS wanders by some metres even when nobody moves, and
 * adding up every small step would make a walk 5 to 15 % too long. So the line gets a new corner only [STEP] metres away
 * from the last one.
 */
class RouteTracker {
    private val corners = ArrayList<RoutePoint>()
    private val along = ArrayList<Double>()
    val points: List<RoutePoint> get() = corners
    val metres: Double get() = along.lastOrNull() ?: 0.0

    /** Milliseconds in motion: waiting at a crossing doesn't count. */
    var moving = 0L
        private set
    var last: Fix? = null
        private set
    private var first: Fix? = null

    /** The positions of the last ten seconds: over a single second the errors of GPS hide how fast somebody really is. */
    private val recent = ArrayDeque<Fix>()

    /** In a bus or a car, or GPS has lost its way. Nothing counts until the pace is one for feet again. */
    var riding = false
        private set

    /** Returns false for a position that can't be right or doesn't belong to the walk. */
    fun add(f: Fix): Boolean {
        val l = last
        if (f.accuracy > (if (corners.isEmpty()) GOOD else POOR) || l != null && f.time <= l.time) return false
        while (recent.size > 1 && f.time - recent[1].time >= WINDOW) recent.removeFirst()
        val from = recent.firstOrNull()
        val fast = l != null && tooFast(l, f) || from != null && tooFast(from, f)
        if (riding) {
            recent += f
            last = f
            if (fast || from == null || f.time - from.time < WINDOW) return false
            riding = false
            corner(f, 0.0, starts = true)
            return true
        }
        if (fast) {
            // One wild position is an error. When it goes on, the walker really is somewhere else.
            if (f.time - l!!.time >= PATIENCE) { riding = true; recent.clear(); recent += f; last = f }
            return false
        }
        recent += f
        last = f
        val p = corners.lastOrNull()
        when {
            p == null -> { first = f; corner(f, 0.0, starts = true) }
            // The first position after switching on is often a poor one. A much better one soon after replaces it.
            corners.size == 1 && f.time - p.time < 30_000 && f.accuracy < (first?.accuracy ?: 0f) * 0.6f -> { first = f; corners[0] = p.copy(lat = f.lat, lon = f.lon, altitude = f.altitude?.roundToInt()) }
            else -> Geo.metres(p.lat, p.lon, f.lat, f.lon).let { d -> if (d >= maxOf(STEP, f.accuracy * 0.7)) corner(f, d) }
        }
        return true
    }

    /** The last few metres, up to where the walker stands now. */
    fun close() {
        val f = last?.takeIf { !riding } ?: return
        val p = corners.last()
        val d = Geo.metres(p.lat, p.lon, f.lat, f.lon)
        if (d >= 3 && f.time > p.time) corner(f, d)
    }

    private fun corner(f: Fix, d: Double, starts: Boolean = false) {
        if (!starts) moving += moved(d, f.time - corners.last().time)
        along += metres + d
        corners += RoutePoint(f.time, f.lat, f.lon, f.altitude?.roundToInt(), starts)
    }

    /** Metres a second over the last minute, 0 when standing. */
    fun speed(now: Long): Double {
        val end = corners.lastOrNull() ?: return 0.0
        if (now - end.time > 25_000) return 0.0
        val i = corners.indexOfFirst { it.time >= end.time - 60_000 }
        val s = (end.time - corners[i].time) / 1000.0
        return if (s < 10) 0.0 else (along.last() - along[i]) / s
    }

    companion object {
        const val STEP = 10.0
        /** What a position must have to begin with, and to count at all, in metres. */
        const val GOOD = 20f
        const val POOR = 30f
        /** Metres a second: a fast run. Whoever is faster isn't on foot. */
        const val FASTEST = 7.0
        private const val WINDOW = 10_000L
        private const val PATIENCE = 15_000L
        private fun tooFast(a: Fix, b: Fix) = Geo.metres(a.lat, a.lon, b.lat, b.lon) > FASTEST * (b.time - a.time) / 1000.0 + a.accuracy + b.accuracy

        /** Slower than this is standing around. */
        private const val SLOWEST = 0.5

        /** The part of [ms] in which somebody who got [d] metres further was walking. */
        fun moved(d: Double, ms: Long): Long = minOf(ms, (d / SLOWEST * 1000).toLong())
    }
}

/** One kilometre of a route; the last one can be shorter. */
class Split(val number: Int, val metres: Double, /** In motion, ms. */ val moving: Long, val from: Long, val to: Long) {
    /** Seconds for a kilometre. */
    val pace: Double get() = moving / metres
}

/** Distance and time along the corners of a route. */
class RouteLine(val points: List<RoutePoint>) {
    private val at = DoubleArray(points.size)
    private val moved = LongArray(points.size)

    init {
        for (i in 1 until points.size) {
            val (a, b) = points[i - 1] to points[i]
            val d = if (b.starts) 0.0 else Geo.metres(a.lat, a.lon, b.lat, b.lon)
            at[i] = at[i - 1] + d
            moved[i] = moved[i - 1] + if (b.starts) 0 else RouteTracker.moved(d, b.time - a.time)
        }
    }

    val metres: Double get() = at.lastOrNull() ?: 0.0

    /** How far the walker had got at [time]. */
    fun metresAt(time: Long): Double {
        val i = points.indexOfFirst { it.time >= time }
        return when {
            i < 0 -> metres
            i == 0 -> 0.0
            else -> at[i - 1] + (at[i] - at[i - 1]) * (time - points[i - 1].time) / (points[i].time - points[i - 1].time).coerceAtLeast(1)
        }
    }

    /** The same the other way round: clock time and time in motion when [d] metres were done. */
    private fun timesAt(d: Double): Pair<Long, Long> {
        val i = at.indexOfFirst { it >= d }.let { if (it < 0) at.lastIndex else it }
        if (i == 0) return points[0].time to 0L
        val share = if (at[i] > at[i - 1]) ((d - at[i - 1]) / (at[i] - at[i - 1])).coerceIn(0.0, 1.0) else 1.0
        return (points[i - 1].time + ((points[i].time - points[i - 1].time) * share).toLong()) to (moved[i - 1] + ((moved[i] - moved[i - 1]) * share).toLong())
    }

    /** Clock time at which [d] metres had been done since [from], null when it isn't that far yet. */
    fun timeAfter(from: Long, d: Double): Long? = (metresAt(from) + d).let { if (points.isEmpty() || it > metres) null else timesAt(it).first }

    /** Latitude and longitude after [d] metres. */
    fun place(d: Double): Pair<Double, Double> {
        val i = at.indexOfFirst { it >= d }.let { if (it < 0) at.lastIndex else it }
        if (i == 0) return points[0].lat to points[0].lon
        val (a, b) = points[i - 1] to points[i]
        val share = if (at[i] > at[i - 1]) ((d - at[i - 1]) / (at[i] - at[i - 1])).coerceIn(0.0, 1.0) else 1.0
        return (a.lat + (b.lat - a.lat) * share) to (a.lon + (b.lon - a.lon) * share)
    }

    /** Kilometre by kilometre, with what is left over at the end when it is long enough to say something. */
    fun splits(every: Double = 1000.0): List<Split> {
        if (points.size < 2) return emptyList()
        val marks = generateSequence(every) { it + every }.takeWhile { it <= metres }.toList() + listOfNotNull(metres.takeIf { it % every >= every * 0.2 })
        var before = 0.0
        return marks.mapIndexed { i, m ->
            val (a, ma) = timesAt(before)
            val (b, mb) = timesAt(m)
            Split(i + 1, m - before, mb - ma, a, b).also { before = m }
        }
    }

    /** Metres a second at every corner, over about a minute around it. */
    fun speeds(): List<Double> = points.indices.map { i ->
        var a = i; var b = i
        while (a > 0 && !points[a].starts && points[i].time - points[a].time < 30_000) a--
        while (b < points.lastIndex && !points[b + 1].starts && points[b].time - points[i].time < 30_000) b++
        val s = (points[b].time - points[a].time) / 1000.0
        if (s > 0) (at[b] - at[a]) / s else 0.0
    }

    /**
     * Metres of climbing, null when there were none worth telling. The height from GPS is off by 10 metres and more and
     * drifts for minutes, so it is smoothed over some 250 metres, and only a rise of [RISE] metres counts. Small hills
     * are lost with that, but flat ground stays flat.
     */
    fun climb(): Int? {
        val h = points.mapNotNull { it.altitude?.toDouble() }
        if (h.size < 20 || h.size < points.size * 0.8) return null
        val smooth = h.indices.map { i -> h.subList((i - 12).coerceAtLeast(0), (i + 13).coerceAtMost(h.size)).average() }
        var low = smooth[0]; var high = smooth[0]; var sum = 0.0
        for (v in smooth) {
            if (v > high) high = v
            else if (high - v >= RISE / 2) { if (high - low >= RISE) sum += high - low; low = v; high = v }
            if (v < low && high - low < RISE) { low = v; high = v }
        }
        if (high - low >= RISE) sum += high - low
        return (sum / 5).roundToInt().times(5).takeIf { it >= RISE }
    }

    private companion object { const val RISE = 25.0 }
}

/** A finished route from the log. The line itself is only worked out when somebody looks at it. */
class Route(
    val id: String, val start: Long, val end: Long, val metres: Double, /** In motion, ms. */ val moving: Long,
    /** More than one when the way was lost in between, by a bus ride or without GPS. */ val pieces: Int, private val code: String,
) {
    val line: RouteLine by lazy { RouteLine(RouteCode.decode(code, start)) }
    val whole: Boolean get() = pieces == 1

    /** Seconds for a kilometre. */
    val pace: Double get() = if (metres > 0) moving / metres else 0.0

    /** Milliseconds that this route and the time from [a] to [b] have in common. */
    fun shared(a: Long, b: Long): Long = (minOf(b, end) - maxOf(a, start)).coerceAtLeast(0)
}

/**
 * Routes as text, in one entry of the log. Each corner is written as its difference to the one before, in the way of Google's
 * polylines: five bits a character, so eight kilometres take about 6,000 characters. A corner is right to a metre.
 */
object RouteCode {
    private const val VERSION = "1"

    /** Before a corner that begins a new piece. The numbers use the characters from 63 to 126 only. */
    private const val PIECE = '!'
    private const val HEIGHTS = 'h'
    private const val FLAT = '-'

    fun encode(points: List<RoutePoint>, start: Long): String = buildString {
        val heights = points.all { it.altitude != null }
        append(if (heights) HEIGHTS else FLAT)
        var t = 0; var lat = 0; var lon = 0; var h = 0
        points.forEach { p ->
            if (p.starts) append(PIECE)
            val a = intArrayOf(((p.time - start) / 1000.0).roundToInt(), (p.lat * 1e5).roundToInt(), (p.lon * 1e5).roundToInt(), if (heights) p.altitude!! else 0)
            put(a[0] - t); put(a[1] - lat); put(a[2] - lon)
            if (heights) put(a[3] - h)
            t = a[0]; lat = a[1]; lon = a[2]; h = a[3]
        }
    }

    fun decode(code: String, start: Long): List<RoutePoint> {
        val out = ArrayList<RoutePoint>()
        if (code.isEmpty()) return out
        val heights = code[0] == HEIGHTS
        var i = 1
        fun next(): Int {
            var v = 0; var shift = 0
            while (true) { val b = code[i++].code - 63; v = v or ((b and 0x1f) shl shift); shift += 5; if (b < 0x20) break }
            return if (v and 1 != 0) (v ushr 1).inv() else v ushr 1
        }
        var t = 0; var lat = 0; var lon = 0; var h = 0
        while (i < code.length) {
            val starts = code[i] == PIECE
            if (starts) i++
            t += next(); lat += next(); lon += next()
            if (heights) h += next()
            out += RoutePoint(start + t * 1000L, lat / 1e5, lon / 1e5, h.takeIf { heights }, starts)
        }
        return out
    }

    private fun StringBuilder.put(n: Int) {
        var v = if (n < 0) (n shl 1).inv() else n shl 1
        while (v ushr 5 != 0) { append(((v and 0x1f or 0x20) + 63).toChar()); v = v ushr 5 }
        append((v + 63).toChar())
    }

    fun entry(t: RouteTracker, start: Long, end: Long) = LogEntry(
        LogKind.ROUTE, start, t.metres, t.moving / 60_000.0, extra = "$VERSION;$end;${t.points.count { it.starts }};${encode(t.points, start)}", id = "route-$start",
    )

    fun of(e: LogEntry): Route? {
        val x = e.extra?.split(';', limit = 4)?.takeIf { it.size == 4 && it[0] == VERSION } ?: return null
        return Route(e.id, e.time, x[1].toLongOrNull() ?: return null, e.value, ((e.value2 ?: 0.0) * 60_000).toLong(), x[2].toIntOrNull() ?: 1, x[3])
    }

    fun all(logs: Logs): List<Route> = logs.of(LogKind.ROUTE).mapNotNull(::of)

    /** The route in the format that maps and sport apps read. */
    fun gpx(r: Route): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"Core Health\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n<trk><name>Walk</name><type>walking</type>")
        r.line.points.forEachIndexed { i, p ->
            if (p.starts || i == 0) append(if (i == 0) "\n<trkseg>" else "\n</trkseg>\n<trkseg>")
            append(String.format(Locale.US, "\n<trkpt lat=\"%.5f\" lon=\"%.5f\">", p.lat, p.lon))
            // Without the height: the phone's is measured from another zero than the sea level that a GPX file means.
            append("<time>${Instant.ofEpochMilli(p.time)}</time></trkpt>")
        }
        append("\n</trkseg></trk>\n</gpx>\n")
    }
}

/**
 * The length of the user's steps: metres from the phone's GPS for steps the watch counted on the same way. The watch itself
 * takes a length from the height, the same for everybody of that height.
 */
class Stride(val metres: Double, /** What the watch counts with. */ val watch: Double, /** Walks it was measured on. */ val walks: Int) {
    /** What the watch's distances have to be multiplied with. */
    val factor: Double get() = metres / watch
    val cm: Int get() = (metres * 100).roundToInt()

    /** By how many percent the watch's distances are too long, below 0 too short. */
    val off: Int get() = ((watch / metres - 1) * 100).roundToInt()

    companion object {
        const val SHORTEST = 1000.0

        fun of(routes: List<Route>, data: Readings): Stride? {
            val watch = Walks.watchStep(data) ?: return null
            val own = routes.filter { it.whole && it.metres >= SHORTEST }.mapNotNull { r -> steps(r, data)?.let { r.metres / it } }.filter { it in 0.35..1.2 }.takeLast(10)
            return Stats.median(own)?.let { Stride(it, watch, own.size) }
        }

        /** The steps the watch counted from start to end of a route, null when it wasn't recording all the time. */
        fun steps(r: Route, data: Readings): Double? {
            val min = 60_000L
            val minutes = data.of(ReadingType.CADENCE).filter { it.time < r.end && it.time + min > r.start }
            val known = minutes.sumOf { r.shared(it.time, it.time + min) }
            if (known < (r.end - r.start) * 0.95) return null
            return minutes.sumOf { it.value * r.shared(it.time, it.time + min) / min }.takeIf { it >= 1000 }
        }
    }
}

/** Seconds for a kilometre as people say it: 11:32. */
fun paceText(seconds: Double): String = seconds.roundToInt().let { "%d:%02d".format(it / 60, it % 60) }

/** What the phone says aloud after a kilometre. */
fun kilometreText(km: Int, moving: Long, lastPace: Double): String {
    fun time(s: Int, full: Boolean) = listOfNotNull(
        (s / 3600).takeIf { it > 0 }?.let { "$it ${if (it == 1) "hour" else "hours"}" }, (s / 60 % 60).takeIf { it > 0 || s < 3600 }?.let { "$it ${if (it == 1) "minute" else "minutes"}" },
        (s % 60).takeIf { full && it > 0 }?.let { "$it ${if (it == 1) "second" else "seconds"}" },
    ).joinToString(" ")
    return "$km ${if (km == 1) "kilometre" else "kilometres"} in ${time((moving / 1000).toInt(), false)}. " + (if (km > 1) "The last one took ${time(lastPace.roundToInt(), true)}." else "")
}

/** Minutes at a brisk pace or faster on a route that only the phone recorded. */
internal fun Route.briskMinutes(step: Double): Int {
    val speeds = line.speeds()
    val p = line.points
    return (1 until p.size).sumOf { i -> if (!p[i].starts && speeds[i] * 60 / step >= Walks.BRISK) minOf(p[i].time - p[i - 1].time, 60_000L) else 0L }.let { (abs(it) / 60_000.0).roundToInt() }
}
