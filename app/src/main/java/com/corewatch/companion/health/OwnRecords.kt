package com.corewatch.companion.health

import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.BloodGlucose
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Pressure
import androidx.health.connect.client.units.Volume
import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import java.time.Instant
import java.time.ZoneId
import kotlin.reflect.KClass

/** What the user writes down or measures with the phone, as Health Connect records. Weights are written on their own. */
object OwnRecords {
    val KINDS: Map<LogKind, KClass<out Record>> = mapOf(
        LogKind.WATER to HydrationRecord::class,
        LogKind.FOOD to NutritionRecord::class,
        LogKind.CUFF to BloodPressureRecord::class,
        LogKind.GLUCOSE to BloodGlucoseRecord::class,
        LogKind.HRV to HeartRateVariabilityRmssdRecord::class,
        LogKind.TEST to Vo2MaxRecord::class,
    )

    /** Null for values outside of what Health Connect takes; one of them would make it refuse the whole batch. */
    fun of(e: LogEntry, version: Long, zone: ZoneId): Record? {
        val t = Instant.ofEpochMilli(e.time)
        val z = zone.rules.getOffset(t)
        // Drinking and eating take a while, and Health Connect wants an end.
        val end = t.plusSeconds(60)
        val meta = Metadata.manualEntry(clientRecordId = e.id, clientRecordVersion = version)
        return when (e.kind) {
            LogKind.WATER -> if (e.value !in 1.0..20_000.0) null else HydrationRecord(t, z, end, zone.rules.getOffset(end), Volume.milliliters(e.value), meta)
            LogKind.FOOD -> {
                val g = e.extra?.split(';')?.map { it.toDoubleOrNull()?.takeIf { v -> v > 0 && v < 10_000 } }.orEmpty()
                if (e.value !in 0.0..50_000.0) null else NutritionRecord(
                    startTime = t, startZoneOffset = z, endTime = end, endZoneOffset = zone.rules.getOffset(end), metadata = meta,
                    name = e.text.ifEmpty { null }, energy = Energy.kilocalories(e.value),
                    protein = g.getOrNull(0)?.let(Mass::grams), totalCarbohydrate = g.getOrNull(1)?.let(Mass::grams), totalFat = g.getOrNull(2)?.let(Mass::grams),
                    mealType = when (e.value2?.toInt()) { 0 -> MealType.MEAL_TYPE_BREAKFAST; 1 -> MealType.MEAL_TYPE_LUNCH; 2 -> MealType.MEAL_TYPE_DINNER; 3 -> MealType.MEAL_TYPE_SNACK; else -> MealType.MEAL_TYPE_UNKNOWN },
                )
            }
            LogKind.CUFF -> {
                val low = e.value2 ?: return null
                if (e.value !in 20.0..200.0 || low !in 10.0..180.0) null
                else BloodPressureRecord(time = t, zoneOffset = z, metadata = meta, systolic = Pressure.millimetersOfMercury(e.value), diastolic = Pressure.millimetersOfMercury(low))
            }
            LogKind.GLUCOSE -> if (e.value !in 0.1..50.0) null else BloodGlucoseRecord(
                time = t, zoneOffset = z, metadata = meta, level = BloodGlucose.millimolesPerLiter(e.value),
                relationToMeal = e.text.lowercase().let { w ->
                    if ("fasting" in w) BloodGlucoseRecord.RELATION_TO_MEAL_FASTING else if ("before" in w) BloodGlucoseRecord.RELATION_TO_MEAL_BEFORE_MEAL else if ("after" in w) BloodGlucoseRecord.RELATION_TO_MEAL_AFTER_MEAL else BloodGlucoseRecord.RELATION_TO_MEAL_UNKNOWN
                },
            )
            LogKind.HRV -> if (e.value !in 1.0..200.0) null else HeartRateVariabilityRmssdRecord(time = t, zoneOffset = z, heartRateVariabilityMillis = e.value, metadata = meta)
            LogKind.TEST -> if (e.value !in 1.0..100.0) null else Vo2MaxRecord(time = t, zoneOffset = z, metadata = meta, vo2MillilitersPerMinuteKilogram = e.value, measurementMethod = Vo2MaxRecord.MEASUREMENT_METHOD_ROCKPORT_FITNESS_TEST)
            else -> null
        }
    }

    /** Tells an entry from an older version of itself: its kind, id and content. */
    fun key(e: LogEntry): String = "${e.kind}|${e.id}|${listOf(e.time, e.value, e.value2, e.text, e.extra).hashCode()}"
    fun kindOf(key: String): LogKind? = LogKind.entries.firstOrNull { it.name == key.substringBefore('|') }
    fun idOf(key: String): String = key.substringAfter('|').substringBeforeLast('|')
}
