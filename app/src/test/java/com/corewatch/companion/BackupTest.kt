package com.corewatch.companion

import com.corewatch.companion.data.Backup
import com.corewatch.companion.data.BackupSetting
import com.corewatch.companion.data.BackupSettings
import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.SleepSegment
import com.corewatch.companion.data.SleepStage
import com.corewatch.companion.data.Workout
import com.corewatch.companion.insights.DayFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupTest {
    private val readings = listOf(
        Reading("hr-1", ReadingType.HEART_RATE, 1_000_000, 61.0, synced = true),
        Reading("sl-1", ReadingType.SLEEP, 2_000_000, 7.25, endTime = 28_000_000, segments = listOf(SleepSegment(2_000_000, 5_000_000, SleepStage.DEEP))),
        Reading("ex-1", ReadingType.EXERCISE, 40_000_000, 45.0, endTime = 42_700_000, workout = Workout(11, 4500, 210, 3400, 112, 131, 84)),
    )
    private val logs = listOf(
        LogEntry(LogKind.WATER, 3_000_000, 250.0, id = "w"),
        LogEntry(LogKind.MOOD, 4_000_000, 4.0, text = "good \"day\", \\ ünïcode\nsecond line", id = "m"),
        LogEntry(LogKind.CUFF, 5_000_000, 121.0, 78.0, extra = "64", id = "c"),
    )
    private val days = listOf(DayFacts("2026-03-01", steps = 9100, night = 55.25, zones = listOf(30, 5, 0, 0)))
    private val settings = listOf(BackupSetting("step_goal", "i", "9000"), BackupSetting("habits", "s", "Coffee after 2 PM\nAlcohol"))

    private fun file() = ByteArrayOutputStream().also { Backup.write(it, "9.9", 77, readings, logs, days, settings) }.toByteArray()
    private fun entries(b: ByteArray) = buildMap { ZipInputStream(ByteArrayInputStream(b)).use { z -> while (true) { val e = z.nextEntry ?: break; put(e.name, z.readBytes().decodeToString()) } } }
    private fun zip(files: Map<String, String>) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> files.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } } }.toByteArray()

    @Test fun `everything comes back as it was`() {
        val c = Backup.read(ByteArrayInputStream(file()))
        assertEquals(readings, c.readings)
        assertEquals(logs, c.logs)
        assertEquals(days, c.days)
        assertEquals(settings, c.settings)
        assertEquals(0, c.broken)
        assertEquals(listOf(3, 3, 1), listOf(c.info.readings, c.info.logs, c.info.days))
        assertEquals(1_000_000L to 40_000_000L, c.info.first to c.info.last)
        assertEquals("9.9", c.info.app)
    }

    @Test fun `a damaged line or an unknown kind costs only itself`() {
        val e = entries(file()).toMutableMap()
        e["readings.jsonl"] = e["readings.jsonl"]!! + "{\"id\":\"x\",\"type\":\"HEART_R\n"
        e["notes.jsonl"] = e["notes.jsonl"]!! + "{\"id\":\"n\",\"kind\":\"FROM_THE_FUTURE\",\"time\":5}\n"
        e["days.jsonl"] = e["days.jsonl"]!! + "{\"day\":\"no date\"}\n"
        val c = Backup.read(ByteArrayInputStream(zip(e)))
        assertEquals(readings, c.readings)
        assertEquals(logs, c.logs)
        assertEquals(days, c.days)
        assertEquals(3, c.broken)
    }

    @Test fun `other files are refused with a sentence for the user`() {
        fun message(b: ByteArray): String = try { Backup.read(ByteArrayInputStream(b)); fail("was read"); "" } catch (e: IOException) { e.message!! }
        assertEquals("This isn't a backup of Core Health.", message("hello".toByteArray()))
        assertEquals("This isn't a backup of Core Health.", message(zip(mapOf("../../evil.txt" to "x"))))
        val e = entries(file()).toMutableMap()
        e["info.json"] = e["info.json"]!!.replace("\"format\":1", "\"format\":2")
        assertTrue(message(zip(e)).startsWith("This backup comes from a newer version"))
    }

    @Test fun `keys and addresses never leave the phone`() {
        val all = mapOf(
            "step_goal" to 9000, "weight_goal" to 70.5f, "nudge_move" to true, "habits" to "a\nb", "people" to "[]", "hc_weights" to setOf("x"),
            "bind_key" to "secret", "watch_address" to "address", "scale_address" to "address", "last_complete_sync" to 5L, "step_totals_v1" to true, "backup_folder" to "content://x",
        )
        val s = BackupSettings.of(all)
        assertEquals(setOf("step_goal", "weight_goal", "nudge_move", "habits", "people"), s.map { it.key }.toSet())
        assertEquals(mapOf("step_goal" to 9000, "weight_goal" to 70.5f, "nudge_move" to true, "habits" to "a\nb", "people" to "[]"), BackupSettings.values(s))
        // Nor can a file that somebody else made put them there, or a value of a wrong type.
        assertTrue(BackupSettings.values(listOf(BackupSetting("bind_key", "s", "x"), BackupSetting("step_goal", "i", "many"), BackupSetting("weight_goal", "f", "NaN"))).isEmpty())
    }
}
