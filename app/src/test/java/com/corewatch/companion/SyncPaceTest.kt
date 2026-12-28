package com.corewatch.companion

import com.corewatch.companion.ble.SyncPace
import com.corewatch.companion.reminders.NudgeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPaceTest {
    @Test fun `the phone wakes up less often at night`() {
        assertEquals(listOf(0, 3, 5), (0..23).filter { SyncPace.wait(it) == SyncPace.NIGHT_MS }.filter { it in listOf(0, 3, 5, 6, 12, 23) })
        assertEquals(SyncPace.DAY_MS, SyncPace.wait(6))
        assertEquals(SyncPace.DAY_MS, SyncPace.wait(23))
    }

    @Test fun `an alarm that Android puts off by three quarters doesn't count as late`() {
        (0..23).forEach { assertTrue("hour $it", SyncPace.wait(it) * 1.75 + 15 * 60_000 < SyncPace.TOO_LONG_MS) }
    }

    @Test fun `late syncs count only when they come close together`() {
        val day = 86_400_000L
        assertEquals("the first ever", 1, SyncPace.late(0, 0, 400 * day))
        assertEquals("the day after", 2, SyncPace.late(1, 400 * day, 401 * day))
        assertEquals("three a day turn it off", SyncPace.LATE_LIMIT, SyncPace.late(2, 401 * day, 401 * day + 1))
        assertEquals("a month later it starts again", 1, SyncPace.late(2, 401 * day, 431 * day))
    }

    @Test fun `however late the alarms are, one sync falls into the time for the move reminder`() {
        assertTrue((60 - NudgeRules.MOVE_FROM_MINUTE) * 60_000L > SyncPace.DAY_MS * 1.75 + 60_000)
    }
}
