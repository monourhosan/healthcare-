package com.corewatch.companion.data

import com.corewatch.companion.insights.DayFacts
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What a backup file says about itself. */
@Serializable
data class BackupInfo(
    val format: Int, /** Version of the app that wrote it. */ val app: String, val made: Long,
    val readings: Int, val logs: Int, val days: Int, /** Time of the first and the last reading. */ val first: Long? = null, val last: Long? = null,
)

/** One setting of the app: its type is b, i, l, f, s or t (a set of texts, one on each line). */
@Serializable
data class BackupSetting(val key: String, val type: String, val value: String)

/** Everything the app knows. */
class BackupContent(
    val info: BackupInfo, val readings: List<Reading>, val logs: List<LogEntry>, val days: List<DayFacts>, val settings: List<BackupSetting>,
    /** Lines that can't be read. A damaged line costs itself and nothing else. */
    val broken: Int = 0,
)

/**
 * The backup file: a zip with text files in it, one line for each reading, note and day. So it can still be read in ten
 * years, with or without this app. No Android code, so it can be tested on its own.
 */
object Backup {
    const val FORMAT = 1
    const val MIME = "application/zip"

    /** Far more than decades of readings. A file that unpacks to more than this isn't one of ours. */
    private const val MOST_BYTES = 1_000_000_000L

    private const val INFO = "info.json"
    private const val READINGS = "readings.jsonl"
    private const val LOGS = "notes.jsonl"
    private const val DAYS = "days.jsonl"
    private const val SETTINGS = "settings.jsonl"
    private const val README = "readme.txt"

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    /** [LogEntry] with the kind as text, so that a kind this version doesn't know loses one line and not the file. */
    @Serializable
    private class Note(val id: String, val kind: String, val time: Long, val value: Double = 0.0, val value2: Double? = null, val text: String = "", val extra: String? = null)

    fun name(day: java.time.LocalDate) = "Core Health backup $day.zip"

    fun write(out: OutputStream, app: String, made: Long, readings: List<Reading>, logs: List<LogEntry>, days: List<DayFacts>, settings: List<BackupSetting>): BackupInfo {
        val info = BackupInfo(FORMAT, app, made, readings.size, logs.size, days.size, readings.minOfOrNull { it.time }, readings.maxOfOrNull { it.time })
        ZipOutputStream(out.buffered()).use { zip ->
            fun lines(name: String, l: Sequence<String>) {
                zip.putNextEntry(ZipEntry(name))
                l.forEach { zip.write(it.toByteArray()); zip.write('\n'.code) }
                zip.closeEntry()
            }
            // First, so that it can be shown without unpacking the rest.
            lines(INFO, sequenceOf(json.encodeToString(info)))
            lines(README, sequenceOf("A backup of the Core Health app. Each line of the .jsonl files is one reading, note, day or setting. Times are milliseconds since 1970 (UTC).", "This file isn't encrypted. Whoever has it can read your health data."))
            lines(READINGS, readings.asSequence().map { json.encodeToString(it) })
            lines(LOGS, logs.asSequence().map { json.encodeToString(Note(it.id, it.kind.name, it.time, it.value, it.value2, it.text, it.extra)) })
            lines(DAYS, days.asSequence().map { json.encodeToString(it) })
            lines(SETTINGS, settings.asSequence().map { json.encodeToString(it) })
        }
        return info
    }

    /** Throws an [IOException] with a sentence for the user when [input] isn't a backup of this app. */
    fun read(input: InputStream): BackupContent {
        var info: BackupInfo? = null
        val readings = ArrayList<Reading>()
        val logs = ArrayList<LogEntry>()
        val days = ArrayList<DayFacts>()
        val settings = ArrayList<BackupSetting>()
        var broken = 0
        ZipInputStream(input.buffered()).use { zip ->
            val text = Limited(zip, MOST_BYTES)
            fun lines(use: (String) -> Unit) = text.reader().buffered().let { r ->
                while (true) { val s = r.readLine() ?: break; if (s.isNotBlank()) runCatching { use(s) }.onFailure { if (it is IOException) throw it; broken++ } }
            }
            while (true) {
                val e = zip.nextEntry ?: break
                // Files with other names are passed over; nothing is ever unpacked to the phone.
                when (e.name) {
                    INFO -> lines { info = json.decodeFromString(it) }
                    READINGS -> lines { readings += json.decodeFromString<Reading>(it) }
                    LOGS -> lines { s -> json.decodeFromString<Note>(s).let { n -> logs += LogEntry(LogKind.valueOf(n.kind), n.time, n.value, n.value2, n.text, n.extra, n.id) } }
                    DAYS -> lines { s -> days += json.decodeFromString<DayFacts>(s).also { it.date } }
                    SETTINGS -> lines { settings += json.decodeFromString<BackupSetting>(it) }
                }
            }
        }
        val i = info ?: throw IOException("This isn't a backup of Core Health.")
        if (i.format > FORMAT) throw IOException("This backup comes from a newer version of the app. Update the app first.")
        return BackupContent(i, readings, logs, days, settings, broken)
    }

    /** Stops a file that unpacks to an absurd size before it fills the memory. */
    private class Limited(private val from: InputStream, private var left: Long) : InputStream() {
        override fun read(): Int = from.read().also { if (it >= 0) count(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = from.read(b, off, len).also { if (it > 0) count(it) }
        private fun count(n: Int) { left -= n; if (left < 0) throw IOException("This file is far too big to be a backup.") }
    }
}

/**
 * The settings that go into a backup. The watch's key and address, the scale's address, and notes about what was already sent
 * or repaired are left out on purpose: they belong to this phone.
 */
object BackupSettings {
    private val KEYS = setOf(
        "step_goal", "sleep_goal_min", "age_years", "height_cm", "weight_kg", "sex", "own_max_hr", "water_goal", "kcal_goal", "weight_goal", "free_days", "wake_minute", "wake_fixed",
        "medicines", "habits", "hidden_tools", "tools_used", "people", "glucose_mg", "theme_mode", "twelve_hour", "fav_faces", "last_sport", "fast_hours", "scale_always",
        "remind_morning", "remind_battery", "remind_bedtime", "remind_signs", "remind_signs_minor", "alarm_on", "alarm_minute", "alarm_days", "badges_started",
        "island_on", "island_lock", "island_tap", "walk_route", "walk_voice", "walk_how", "doctor_note",
    )
    private fun known(key: String) = key in KEYS || key.startsWith("nudge_")

    fun of(all: Map<String, *>): List<BackupSetting> = all.entries.filter { known(it.key) }.sortedBy { it.key }.mapNotNull { (k, v) ->
        when (v) {
            is Boolean -> BackupSetting(k, "b", "$v")
            is Int -> BackupSetting(k, "i", "$v")
            is Long -> BackupSetting(k, "l", "$v")
            is Float -> BackupSetting(k, "f", "$v")
            is String -> BackupSetting(k, "s", v)
            is Set<*> -> BackupSetting(k, "t", v.joinToString("\n"))
            else -> null
        }
    }

    /** The values to store, without anything this app doesn't back up itself or that doesn't fit its type. */
    fun values(l: List<BackupSetting>): Map<String, Any> = l.filter { known(it.key) }.mapNotNull { s ->
        val v: Any? = when (s.type) {
            "b" -> s.value.toBooleanStrictOrNull()
            "i" -> s.value.toIntOrNull()
            "l" -> s.value.toLongOrNull()
            "f" -> s.value.toFloatOrNull()?.takeIf { it.isFinite() }
            "s" -> s.value
            "t" -> s.value.split('\n').filter { it.isNotEmpty() }.toSet()
            else -> null
        }
        v?.let { s.key to it }
    }.toMap()
}
