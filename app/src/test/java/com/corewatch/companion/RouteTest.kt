package com.corewatch.companion

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.Workout
import com.corewatch.companion.insights.Body
import com.corewatch.companion.insights.Fix
import com.corewatch.companion.insights.Geo
import com.corewatch.companion.insights.Goals
import com.corewatch.companion.insights.InsightsBuilder
import com.corewatch.companion.insights.Route
import com.corewatch.companion.insights.RouteCode
import com.corewatch.companion.insights.RouteLine
import com.corewatch.companion.insights.RouteTracker
import com.corewatch.companion.insights.Sex
import com.corewatch.companion.insights.Stride
import com.corewatch.companion.insights.Walks
import com.corewatch.companion.insights.kilometreText
import com.corewatch.companion.insights.paceText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sqrt

/** Routes from made-up walks around a point in the middle of an ocean. */
class RouteTest {
    private val t0 = 1_800_000_000_000L
    private val lat0 = -20.0
    private val lon0 = -150.0
    private val mLat = 111_195.08
    private val mLon = 111_195.08 * cos(Math.toRadians(lat0))
    private val min = 60_000L

    /** A position [x] metres east and [y] metres north of the start. */
    private fun fix(s: Int, x: Double, y: Double, acc: Float = 5f, h: Double? = null) = Fix(t0 + s * 1000L, lat0 + y / mLat, lon0 + x / mLon, acc, h)

    /** GPS errors: a few metres that come and go slowly, as they do in reality. */
    private class Noise(seed: Long, val sigma: Double, val fades: Double = 40.0) {
        private val r = Random(seed); private var v = r.nextGaussian() * sigma
        fun next(): Double { val k = exp(-1 / fades); v = v * k + r.nextGaussian() * sigma * sqrt(1 - k * k); return v }
    }

    /** Walks along [corners] (metres east and north) at [speed], one position a second. */
    private fun walk(corners: List<Pair<Double, Double>>, speed: Double = 1.35, sigma: Double = 0.0, seed: Long = 1, height: (Double) -> Double? = { null }, from: Int = 0): List<Fix> {
        val nx = Noise(seed, sigma); val ny = Noise(seed + 99, sigma)
        val out = ArrayList<Fix>()
        var s = from; var done = 0.0; var walked = 0.0
        corners.zipWithNext { a, b ->
            val len = sqrt((b.first - a.first) * (b.first - a.first) + (b.second - a.second) * (b.second - a.second))
            while (walked <= done + len) {
                val k = (walked - done) / len
                out += fix(s++, a.first + (b.first - a.first) * k + nx.next(), a.second + (b.second - a.second) * k + ny.next(), 5f, height(walked))
                walked += speed
            }
            done += len
        }
        return out
    }

    private val blocks = listOf(0.0 to 0.0, 600.0 to 0.0, 600.0 to 400.0, 1300.0 to 400.0, 1300.0 to -300.0, 200.0 to -300.0, 0.0 to 0.0)
    private val blocksLength = 600 + 400 + 700 + 700 + 1100 + sqrt(200.0 * 200 + 300 * 300)
    private fun track(f: List<Fix>) = RouteTracker().apply { f.forEach { add(it) }; close() }

    @Test fun `distances on the globe`() {
        assertEquals(111_195.0, Geo.metres(0.0, 0.0, 0.0, 1.0), 5.0)
        assertEquals(111_195.0 / 2, Geo.metres(60.0, 10.0, 60.0, 11.0), 30.0)
        assertEquals("across the date line", 2 * 111_195.0, Geo.metres(0.0, 179.0, 0.0, -179.0), 10.0)
    }

    @Test fun `the length of a walk is right although GPS wanders`() {
        assertEquals(blocksLength, track(walk(blocks)).metres, blocksLength * 0.01)
        // Five walks with errors of about four metres to every side.
        val errors = (1L..5L).map { track(walk(blocks, sigma = 3.0, seed = it)).metres / blocksLength - 1 }
        assertTrue("$errors", errors.all { abs(it) < 0.04 })
        // Adding up every position would be far off.
        val naive = walk(blocks, sigma = 3.0).zipWithNext { a, b -> Geo.metres(a.lat, a.lon, b.lat, b.lon) }.sum()
        assertTrue(naive > blocksLength * 1.1)
    }

    @Test fun `standing still adds next to nothing, and no time in motion`() {
        val n = Noise(5, 2.5); val m = Noise(6, 2.5)
        val a = walk(listOf(0.0 to 0.0, 500.0 to 0.0))
        val end = ((a.last().time - t0) / 1000).toInt()
        val still = (1..900).map { fix(end + it, 500 + n.next(), m.next()) }
        val b = walk(listOf(500.0 to 0.0, 1000.0 to 0.0), from = end + 901)
        val t = track(a + still + b)
        assertEquals(1000.0, t.metres, 45.0)
        assertEquals("a quarter of an hour of waiting", 1000 / 1.35 / 60, t.moving / 60_000.0, 1.5)
    }

    @Test fun `one wild position is ignored, a bus ride begins a new piece`() {
        val a = walk(listOf(0.0 to 0.0, 300.0 to 0.0)).toMutableList()
        a.add(100, a[99].copy(time = a[99].time + 500, lat = a[99].lat + 0.01))
        assertEquals(300.0, track(a).metres, 5.0)
        val end = ((a.last().time - t0) / 1000).toInt()
        val bus = (1..120).map { fix(end + it, 300.0 + it * 15, 0.0) }
        val c = walk(listOf(2100.0 to 0.0, 2400.0 to 0.0), from = end + 121)
        val t = track(a + bus + c)
        assertTrue("the ride itself isn't counted: ${t.metres}", t.metres in 570.0..700.0)
        assertEquals("one piece before the ride and one after it", 2, t.points.count { it.starts })
        assertTrue("a slow bus counts for a moment only", track(a + (1..200).map { fix(end + it, 300.0 + it * 9, 0.0) }).metres in 290.0..420.0)
        // Stopping the recording in the bus doesn't add the ride either, only its first seconds.
        val stopped = track(a + bus).metres
        assertTrue("$stopped", stopped < 380)
    }

    @Test fun `positions that jump to the other side of the street don't tear the route`() {
        val a = walk(listOf(0.0 to 0.0, 1500.0 to 0.0)).mapIndexed { i, f -> if (i in 300..340) f.copy(lat = f.lat + 45 / mLat) else f }
        val t = track(a)
        assertEquals(1, t.points.count { it.starts })
        assertEquals("there and back is all it adds", 1500.0, t.metres, 100.0)
    }

    @Test fun `without GPS for a while the way between is a straight line`() {
        val all = walk(listOf(0.0 to 0.0, 900.0 to 0.0))
        val t = track(all.filterIndexed { i, _ -> i !in 200..350 })
        assertEquals(900.0, t.metres, 6.0)
        assertEquals(1, t.points.count { it.starts })
    }

    @Test fun `poor positions don't begin a walk, and a better one replaces the first`() {
        val t = RouteTracker()
        assertFalse(t.add(fix(0, 0.0, 0.0, acc = 45f)))
        assertTrue(t.add(fix(1, 14.0, 9.0, acc = 18f)))
        assertTrue(t.add(fix(5, 1.0, 0.0, acc = 4f)))
        assertEquals("no metres from a better look at the same place", 0.0, t.metres, 0.0)
        assertEquals(1, t.points.size)
        assertFalse("the same moment twice", t.add(fix(5, 2.0, 0.0)))
    }

    @Test fun `the speed of the last minute, and standing`() {
        val f = walk(listOf(0.0 to 0.0, 400.0 to 0.0))
        val t = track(f)
        assertEquals(1.35, t.speed(f.last().time), 0.08)
        assertEquals(0.0, t.speed(f.last().time + 40_000), 0.0)
        assertEquals(0.0, RouteTracker().speed(t0), 0.0)
    }

    @Test fun `kilometre by kilometre`() {
        val slow = walk(listOf(0.0 to 0.0, 1000.0 to 0.0), speed = 1.0)
        val fast = walk(listOf(1000.0 to 0.0, 2300.0 to 0.0), speed = 1.6, from = slow.size)
        val s = RouteLine(track(slow + fast).points).splits()
        assertEquals(listOf(1, 2, 3), s.map { it.number })
        assertEquals(1000.0, s[0].pace, 15.0)
        assertEquals(1000 / 1.6, s[1].pace, 15.0)
        assertEquals(300.0, s[2].metres, 6.0)
        assertEquals("16:40", paceText(1000.0))
        assertEquals("a short rest is left out", 2, RouteLine(track(walk(listOf(0.0 to 0.0, 2100.0 to 0.0))).points).splits().size)
        assertTrue(RouteLine(emptyList()).splits().isEmpty())
    }

    @Test fun `climbing counts only when it is real`() {
        fun climb(seed: Long, sigma: Double, h: (Double) -> Double) = Noise(seed, sigma, 60.0).let { n -> RouteLine(track(walk(blocks, height = { h(it) + n.next() })).points).climb() }
        (1L..20L).forEach { assertNull("flat, seed $it", climb(it, 5.0) { 8.0 }) }
        val hills = (1L..10L).map { climb(it, 5.0) { d -> 20 + 60 * (1 - abs(d - 1500) / 1500).coerceAtLeast(0.0) } }
        assertTrue("one hill of 60 m: $hills", hills.all { it != null && it in 45..80 })
        assertNull("no heights at all", RouteLine(track(walk(blocks)).points).climb())
    }

    @Test fun `a route survives being stored`() {
        val t = track(walk(blocks, sigma = 2.0, height = { 12.0 }).filterIndexed { i, _ -> i !in 900..1000 })
        val end = t.last!!.time
        val e = RouteCode.entry(t, t0, end)
        assertTrue("${e.extra!!.length} characters for ${t.metres.toInt()} m", e.extra!!.length < t.metres * 1.2)
        val r = RouteCode.of(e)!!
        assertEquals(t.metres, r.metres, 0.0)
        assertEquals(t.moving.toDouble(), r.moving.toDouble(), 1.0)
        assertEquals(end, r.end)
        assertEquals(t.points.size, r.line.points.size)
        t.points.zip(r.line.points).forEach { (a, b) ->
            assertTrue(Geo.metres(a.lat, a.lon, b.lat, b.lon) < 0.9)
            assertTrue(abs(a.time - b.time) <= 500)
            assertEquals(a.altitude, b.altitude); assertEquals(a.starts, b.starts)
        }
        assertEquals("the stored line is as long as the walk", t.metres, r.line.metres, t.metres * 0.005)
        assertNull(RouteCode.of(e.copy(extra = "9;1;1;x")))
        assertNull(RouteCode.of(e.copy(extra = null)))
        val gpx = RouteCode.gpx(r)
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(gpx.byteInputStream())
        assertEquals(r.line.points.size, doc.getElementsByTagName("trkpt").length)
    }

    @Test fun `what the phone says`() {
        assertEquals("1 kilometre in 11 minutes. ", kilometreText(1, 11 * min + 20_000, 680.0))
        assertEquals("6 kilometres in 1 hour 7 minutes. The last one took 11 minutes 1 second.", kilometreText(6, 67 * min, 661.0))
    }

    // ---- together with the watch ----

    private val body = Body(35, Sex.MALE, 175f, 75f)

    /** A walk of the watch with 110 steps a minute that it takes for 80 cm each. */
    private fun watch(start: Long, minutes: Int): List<Reading> =
        (0 until minutes).map { Reading("cad-$start-$it", ReadingType.CADENCE, start + it * min, 110.0, 88.0, start + (it + 1) * min) } +
            Reading("ex-$start", ReadingType.EXERCISE, start, minutes.toDouble(), endTime = start + minutes * min, workout = Workout(11, 110 * minutes, 200, 88 * minutes, 110, 125, 80))

    /** The same way by GPS: 110 steps of 70 cm a minute. */
    private fun gps(start: Long, minutes: Int): LogEntry {
        val f = walk(listOf(0.0 to 0.0, 77.0 * minutes to 0.0), speed = 77.0 / 60).map { it.copy(time = it.time - t0 + start) }
        return RouteCode.entry(track(f), start, start + minutes * min)
    }

    @Test fun `GPS and steps together give the own step length`() {
        val data = Readings((watch(t0, 30) + watch(t0 + 90 * min, 40)).sortedBy { it.time })
        val r = RouteCode.of(gps(t0, 30))!!
        val s = Stride.of(listOf(r), data)!!
        assertEquals(0.70, s.metres, 0.01)
        assertEquals(0.80, s.watch, 0.001)
        assertEquals(1, s.walks)
        assertEquals(14, s.off)
        assertNull("the watch recorded only half of the way", Stride.of(listOf(r), Readings(watch(t0, 15))))
        assertNull("too short", Stride.of(listOf(RouteCode.of(gps(t0, 10))!!), Readings(watch(t0, 10))))
        // The walk with a route has its real length, the other one uses the own steps.
        val (a, b) = Walks.find(data, body, t0 + 300 * min, listOf(r), s)
        assertEquals(r.id, a.route)
        assertEquals(2310.0, a.meters.toDouble(), 30.0)
        assertNull(b.route)
        assertEquals(40 * 77.0, b.meters.toDouble(), 40.0)
        // Without any route everything stays as the watch says.
        assertEquals(listOf(2640, 3520), Walks.find(data, body, t0 + 300 * min).map { it.meters })
    }

    @Test fun `a walk without the watch counts too`() {
        val e = gps(t0, 30)
        val logs = Logs(listOf(e))
        val x = InsightsBuilder().build(Readings(emptyList()), logs, emptyMap(), Goals(body), null, t0 + 60 * min, ZoneOffset.UTC)
        val w = x.walking.walks.single()
        assertEquals(e.id, w.route)
        assertNull(w.id)
        assertEquals(30.0, w.minutes.toDouble(), 1.0)
        assertEquals(2310.0, w.meters.toDouble(), 30.0)
        assertNotNull(w.kcal)
        // A walk that the watch only noticed in its steps is the same one, not a second.
        val steps = (0 until 3).map { Reading("sp-$it", ReadingType.STEPS, t0 + it * 10 * min, 1100.0, endTime = t0 + (it + 1) * 10 * min) }
        val y = InsightsBuilder().build(Readings(steps), logs, emptyMap(), Goals(body), null, t0 + 60 * min, ZoneOffset.UTC)
        assertEquals(1, y.walking.walks.size)
        assertEquals(3300, y.walking.walks.single().steps)
        assertEquals(e.id, y.walking.walks.single().route)
    }

    @Test fun `routes are found in the log`() {
        val l = Logs(listOf(LogEntry(LogKind.WATER, 1), gps(t0, 12)))
        val r: List<Route> = RouteCode.all(l)
        assertEquals(1, r.size)
        assertTrue(r.single().whole)
    }
}
