package com.corewatch.companion

import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.insights.FullCheck
import com.corewatch.companion.insights.MarkState
import com.corewatch.companion.insights.Marker
import com.corewatch.companion.insights.Markers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullCheckTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val start = 1_000 * hour + 3 * minute
    private fun hr(t: Long) = Reading("h$t", ReadingType.HEART_RATE, t, 61.0)
    private fun o2(t: Long) = Reading("o$t", ReadingType.SPO2, t, 97.0)
    private fun bp(t: Long) = Reading("b$t", ReadingType.BLOOD_PRESSURE, t, 118.0, 76.0)

    @Test fun `the next look is shortly after the next ten minutes and always in the future`() {
        assertEquals(1_000 * hour + 10 * minute + 45_000, FullCheck.next(start))
        assertEquals("just measured, but not ready yet", 1_000 * hour + 45_000, FullCheck.next(1_000 * hour + 5_000))
        for (s in 0..3_600) { val t = start + s * 1_000L; assertTrue(FullCheck.next(t) - t in 1..10 * minute) }
    }

    @Test fun `it is complete only when all three were measured after the tap`() {
        val before = start - 3 * minute
        val after = start + 7 * minute
        assertFalse(FullCheck.complete(Readings(emptyList()), start))
        assertEquals(0, FullCheck.fresh(Readings(listOf(hr(before), o2(before), bp(before))), start))
        assertEquals(2, FullCheck.fresh(Readings(listOf(o2(before), hr(after), bp(after))), start))
        assertTrue(FullCheck.complete(Readings(listOf(hr(after), o2(after), bp(after))), start))
    }

    @Test fun `values show whether they are new, and those of yesterday stay out`() {
        val now = start + 8 * minute
        val l = FullCheck.now(Readings(listOf(bp(now - 25 * hour), o2(start - 3 * minute), hr(start + 7 * minute))), listOf(start - 5 * minute to 0.4), start, now)
        assertEquals(listOf("Heart rate" to true, "Blood oxygen" to false, "Stress" to false), l.map { it.name to it.fresh })
        assertFalse("nothing is new before the first tap", FullCheck.now(Readings(listOf(hr(now))), emptyList(), null, now).single().fresh)
    }

    @Test fun `what was typed in isn't shown as a value of the watch`() {
        fun m(page: String) = Marker(page, Markers.HEART, "1", MarkState.PLAIN, "", page)
        assertEquals(listOf("trends:RESTING", "walking"), FullCheck.fromWatch(Markers(listOf("trends:RESTING", "cuff", "check", "labs", "weight", "walking").map(::m), emptyList())).map { it.page })
    }

    @Test fun `tries go on until two measurements could stay empty`() {
        var t = start
        var tries = 0
        while (t - start <= FullCheck.LIMIT_MS) { t = FullCheck.next(t); tries++ }
        assertEquals(3, tries)
        assertNull(Readings(emptyList()).latest(ReadingType.HEART_RATE))
    }
}