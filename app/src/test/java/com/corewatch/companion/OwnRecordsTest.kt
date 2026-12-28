package com.corewatch.companion

import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.health.OwnRecords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/** Entries of the log on their way to Health Connect. */
class OwnRecordsTest {
    private val time = 1_790_000_000_000L
    private fun of(e: LogEntry) = OwnRecords.of(e, 7, ZoneOffset.UTC)

    @Test fun `every kind becomes its record`() {
        val water = of(LogEntry(LogKind.WATER, time, 250.0, id = "w")) as HydrationRecord
        assertEquals(250.0, water.volume.inMilliliters, 1e-6)
        assertEquals("w" to 7L, water.metadata.clientRecordId to water.metadata.clientRecordVersion)
        assertTrue(water.endTime > water.startTime)
        val food = of(LogEntry(LogKind.FOOD, time, 205.0, 1.0, "Rice", "4;45;0")) as NutritionRecord
        assertEquals(205.0, food.energy!!.inKilocalories, 1e-6)
        assertEquals(4.0 to 45.0, food.protein!!.inGrams to food.totalCarbohydrate!!.inGrams)
        assertNull(food.totalFat)
        assertEquals("Rice" to MealType.MEAL_TYPE_LUNCH, food.name to food.mealType)
        assertNull((of(LogEntry(LogKind.FOOD, time, 100.0)) as NutritionRecord).name)
        val cuff = of(LogEntry(LogKind.CUFF, time, 121.0, 78.0, extra = "64")) as BloodPressureRecord
        assertEquals(121.0 to 78.0, cuff.systolic.inMillimetersOfMercury to cuff.diastolic.inMillimetersOfMercury)
        assertEquals(BloodGlucoseRecord.RELATION_TO_MEAL_FASTING, (of(LogEntry(LogKind.GLUCOSE, time, 5.1, text = "Fasting")) as BloodGlucoseRecord).relationToMeal)
        assertEquals(42.0, (of(LogEntry(LogKind.HRV, time, 42.0, 61.0)) as HeartRateVariabilityRmssdRecord).heartRateVariabilityMillis, 1e-6)
        assertEquals(44.0, (of(LogEntry(LogKind.TEST, time, 44.0, 13.5, "mile")) as Vo2MaxRecord).vo2MillilitersPerMinuteKilogram, 1e-6)
    }

    @Test fun `impossible values are left out instead of making the whole batch fail`() {
        assertNull(of(LogEntry(LogKind.WATER, time, 0.0)))
        assertNull(of(LogEntry(LogKind.CUFF, time, 260.0, 90.0)))
        assertNull(of(LogEntry(LogKind.CUFF, time, 120.0)))
        assertNull(of(LogEntry(LogKind.HRV, time, 400.0)))
        assertNull(of(LogEntry(LogKind.FOOD, time, -5.0)))
    }

    @Test fun `private kinds have no way out`() {
        listOf(LogKind.PERIOD, LogKind.MEDICINE, LogKind.MOOD, LogKind.ROUTE, LogKind.LAB, LogKind.HABIT, LogKind.GUEST_WEIGHT).forEach { k ->
            assertNull(of(LogEntry(k, time, 1.0)))
            assertTrue(k !in OwnRecords.KINDS)
        }
    }

    @Test fun `a changed entry is recognised by its content`() {
        val e = LogEntry(LogKind.WATER, time, 250.0, id = "a|b")
        val k = OwnRecords.key(e)
        assertEquals(LogKind.WATER to "a|b", OwnRecords.kindOf(k) to OwnRecords.idOf(k))
        assertEquals(k, OwnRecords.key(e.copy()))
        assertNotEquals(k, OwnRecords.key(e.copy(value = 300.0)))
    }
}
