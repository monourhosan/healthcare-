package com.corewatch.companion

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Medicine
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.SleepSegment
import com.corewatch.companion.data.SleepStage
import com.corewatch.companion.insights.Body
import com.corewatch.companion.insights.Goals
import com.corewatch.companion.insights.InsightsBuilder
import com.corewatch.companion.insights.Labs
import com.corewatch.companion.insights.Moments
import com.corewatch.companion.insights.Sex
import com.corewatch.companion.report.DoctorReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Fast moments at rest, and the two pages for the doctor. All values here are made up. */
class MomentsAndDoctorTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val today = LocalDate.of(2026, 6, 20)
    private val min = 60_000L
    private fun ms(ago: Int, h: Int, m: Int = 0) = today.minusDays(ago.toLong()).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private val now = ms(0, 19)

    /** Twelve days: asleep from 23:00 to 7:00 at 60, awake at 75, with a walk at 17:00. [more] changes the pulse. */
    private fun readings(more: (Long) -> Double = { 0.0 }): Readings {
        val out = ArrayList<Reading>()
        for (d in 11 downTo 0) {
            val end = ms(d, 7)
            out += Reading("sleep-$end", ReadingType.SLEEP, ms(d + 1, 23), 480.0, endTime = end, segments = listOf(SleepSegment(ms(d + 1, 23), ms(d, 3), SleepStage.LIGHT), SleepSegment(ms(d, 3), end, SleepStage.DEEP)))
            var t = ms(d + 1, 23)
            while (t < ms(d, 23) && t <= now) {
                val asleep = t < end
                val walking = t in ms(d, 17) until ms(d, 17, 40)
                out += Reading("hr-$t", ReadingType.HEART_RATE, t, (if (asleep) 60.0 else if (walking) 115.0 else 75.0 + (t / (10 * min)) % 3) + more(t))
                if (!asleep) out += Reading("st-$t", ReadingType.STEPS, t, if (walking) 1050.0 else 8.0, endTime = t + 10 * min)
                t += 10 * min
            }
        }
        return Readings(out)
    }

    @Test fun `a fast hour at the desk is found, a walk and its end are not`() {
        assertTrue(Moments.find(readings(), emptyList(), now).isEmpty())
        val r = readings { t -> if (t in ms(1, 14)..ms(1, 14, 50)) 20.0 else 0.0 }
        val m = Moments.find(r, emptyList(), now).single()
        assertEquals(ms(1, 14) to ms(1, 14, 50), m.from to m.to)
        assertEquals(50, m.minutes)
        assertTrue("${m.above} above", m.above in 18..21)
        // Twenty minutes are too short, and ten beats too few.
        assertTrue(Moments.find(readings { t -> if (t in ms(1, 14)..ms(1, 14, 20)) 25.0 else 0.0 }, emptyList(), now).isEmpty())
        assertTrue(Moments.find(readings { t -> if (t in ms(1, 14)..ms(1, 15)) 9.0 else 0.0 }, emptyList(), now).isEmpty())
        // During a recorded workout and in the hour after it nobody is at rest.
        val sport = Reading("ex", ReadingType.EXERCISE, ms(1, 13), 50.0, endTime = ms(1, 13, 50))
        assertTrue(Moments.find(r, listOf(sport), now).isEmpty())
        // The app must know the user for a few days first.
        assertTrue(Moments.find(Readings(r.all.filter { it.time > ms(1, 0) }), emptyList(), now).isEmpty())
    }

    @Test fun `one question a day, in the evening`() {
        val all = Moments.find(readings { t -> if (t in ms(0, 9)..ms(0, 9, 40)) 15.0 else if (t in ms(0, 14)..ms(0, 15)) 25.0 else 0.0 }, emptyList(), now)
        assertEquals(2, all.size)
        fun at(ago: Int, h: Int) = today.minusDays(ago.toLong()).atTime(h, 0).atZone(zone)
        val asked = Moments.ask(all, Logs(emptyList()), at(0, 19))!!
        assertEquals("the stronger one", ms(0, 14), asked.from)
        assertNull("not at noon", Moments.ask(all, Logs(emptyList()), at(0, 15)))
        assertEquals("still in the next morning", asked.from, Moments.ask(all, Logs(emptyList()), at(-1, 8))!!.from)
        assertNull(Moments.ask(all, Logs(emptyList()), at(-1, 19)))
        assertNull("answered", Moments.ask(all, Logs(listOf(Moments.answer(asked, "Stress"))), at(0, 20)))
    }

    @Test fun `what is behind most of them`() {
        fun logs(vararg n: Pair<String, Int>) = Logs(n.flatMap { (c, k) -> List(k) { c } }.mapIndexed { i, c -> LogEntry(LogKind.MOMENT, i.toLong(), 15.0, 40.0, c, id = "moment-$i") })
        assertNull(Moments.mostly(logs("Coffee or tea" to 6, Moments.UNKNOWN to 5)))
        assertEquals(Triple("Coffee or tea", 5, 9), Moments.mostly(logs("Coffee or tea" to 5, "Stress" to 4, Moments.UNKNOWN to 3)))
        assertNull("no clear winner", Moments.mostly(logs("Coffee or tea" to 3, "Stress" to 3, "Heat" to 3)))
    }

    private val pill = Medicine("a", "Iron", "1 tablet", listOf(8 * 60, 20 * 60))
    private val logs = Logs(
        listOf(
            LogEntry(LogKind.CUFF, ms(3, 8), 131.0, 84.0), LogEntry(LogKind.CUFF, ms(2, 8), 125.0, 80.0), LogEntry(LogKind.CUFF, ms(2, 20), 122.0, 79.0),
            LogEntry(LogKind.WEIGHT, ms(9, 7), 71.0), LogEntry(LogKind.WEIGHT, ms(1, 7), 70.4),
            LogEntry(LogKind.MEDICINE, ms(6, 8), text = "Iron", extra = "a", value2 = 480.0), LogEntry(LogKind.MEDICINE, ms(5, 8), text = "Iron", extra = "a", value2 = 480.0), LogEntry(LogKind.MEDICINE, ms(4, 8), text = "Old one", extra = "b", value2 = 480.0),
            Labs.entry(Labs.ALL.first { it.id == "ldl" }, Labs.ALL.first { it.id == "ldl" }.units[0], 128.0, null, 100.0, ms(80, 9)),
        ).sortedBy { it.time },
    )
    private val goals = Goals(Body(40, Sex.MALE, 175f, 70.4f))
    private fun report(logs: Logs, medicines: List<Medicine>, r: Readings = readings()) = DoctorReport.of(InsightsBuilder().build(r, logs, emptyMap(), goals, null, now, zone), logs, medicines)

    @Test fun `the doctor gets what counts, and no scores`() {
        val r = report(logs, listOf(pill))
        assertEquals("40 years · male · 175 cm · 70.4 kg · BMI 23.0", r.person)
        assertEquals(listOf("Resting heart rate", "Heart rate at night"), r.values.take(2).map { it.name })
        assertEquals("60 bpm", r.values[1].week)
        assertEquals("the same every night", "60 bpm", r.values[1].usual)
        assertEquals("60 to 78 bpm", report(logs, listOf(pill), readings { t -> if (t < ms(9, 12)) 18.0 else 0.0 }).values[1].usual)
        assertEquals(listOf("Resting heart rate", "Sleep", "Blood pressure, cuff", "Weight"), r.charts.map { it.title })
        // Two readings on one day become one point, upper and lower.
        assertEquals(listOf(84.0, 79.5) to listOf(131.0, 123.5), r.charts[2].points.map { it.second } to r.charts[2].upper.map { it.second })
        fun rows(t: String) = r.sections.first { it.title.startsWith(t) }.rows
        assertEquals("126/81 mmHg", rows("Blood pressure")[0].second)
        assertEquals("131/84 mmHg", rows("Blood pressure")[1].second)
        // Six full days since the first tick, two times a day.
        assertTrue(rows("Medicines")[0].second, rows("Medicines")[0].second.endsWith("Ticked off 2 of 12 times"))
        assertTrue(rows("Medicines")[1].second.startsWith("no longer planned"))
        assertTrue(rows("Blood tests")[0].second.endsWith("(range up to 100), above"))
        assertEquals("None", rows("Nights with a faster heart")[0].first)
        val all = r.sections.flatMap { s -> s.rows.map { it.first + it.second } + s.title } + r.values.map { it.name + it.week + it.usual }
        listOf("score", "readiness", "stress", "NaN", "null").forEach { w -> assertFalse(w, all.any { w in it.lowercase() }) }
    }

    @Test fun `nights with a fast heart and fast moments are listed`() {
        val r = report(Logs(listOf(LogEntry(LogKind.MOMENT, ms(1, 14), 20.0, 40.0, "Stress"))), emptyList(), readings { t -> if (t in ms(2, 23)..ms(1, 7) || t in ms(1, 23)..ms(0, 7)) 9.0 else if (t in ms(1, 14)..ms(1, 14, 40)) 20.0 else 0.0 })
        fun rows(t: String) = r.sections.first { it.title.startsWith(t) }.rows
        assertTrue(rows("Nights with")[0].toString(), "signs" in rows("Nights with")[0].second)
        assertTrue(rows("Fast heartbeat")[0].toString(), rows("Fast heartbeat")[0].second.endsWith("Stress"))
        assertEquals("None" to "nothing is written down in the app", rows("Medicines").single())
    }

    @Test fun `a new user gets an empty report instead of a crash`() {
        val r = report(Logs(emptyList()), emptyList(), Readings(emptyList()))
        assertTrue(r.values.isEmpty() && r.charts.isEmpty())
        assertEquals(1, r.sections.size)
    }
}
