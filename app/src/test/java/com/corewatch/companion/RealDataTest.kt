package com.corewatch.companion

import com.corewatch.companion.data.Backup
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.toDay
import com.corewatch.companion.insights.Body
import com.corewatch.companion.insights.Coach
import com.corewatch.companion.insights.Energy
import com.corewatch.companion.insights.Goals
import com.corewatch.companion.insights.InsightsBuilder
import com.corewatch.companion.insights.Sex
import com.corewatch.companion.sleep.SleepAnalysis
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * Runs every calculation over a real backup, to see whether the numbers make sense. It does nothing unless the environment
 * variable CORE_HEALTH_BACKUP names a backup file. The results go into a text file next to it and never into the project.
 */
class RealDataTest {
    @Test fun `every calculation over a real backup`() {
        val file = File(System.getenv("CORE_HEALTH_BACKUP") ?: return)
        val c = file.inputStream().use { Backup.read(it) }
        val zone = ZoneId.of(System.getenv("CORE_HEALTH_ZONE") ?: "UTC")
        val set = c.settings.associate { it.key to it.value }
        val body = Body(set["age_years"]?.toIntOrNull() ?: 0, if (set["sex"] == "2") Sex.FEMALE else Sex.MALE, set["height_cm"]?.toFloatOrNull() ?: 0f, set["weight_kg"]?.toFloatOrNull() ?: 0f)
        val goals = Goals(body, set["step_goal"]?.toIntOrNull() ?: 8000, set["sleep_goal_min"]?.toIntOrNull() ?: 480)
        val data = Readings(c.readings.sortedBy { it.time })
        val logs = Logs(c.logs.sortedBy { it.time })
        val out = StringBuilder()
        fun say(s: String) { out.append(s).append('\n') }
        fun clock(t: Long) = Instant.ofEpochMilli(t).atZone(zone).run { "%02d:%02d".format(hour, minute) }
        val last = data.all.maxOf { it.endTime ?: it.time }
        // The last reading, and the evening of the three days before.
        val moments = (3 downTo 1).map { last.toDay(zone).minusDays(it.toLong()).atTime(16, 0).atZone(zone).toInstant().toEpochMilli() } + (last + 60_000)
        moments.forEach { now ->
            val seen = Readings(data.all.filter { (it.endTime ?: it.time) <= now })
            val t = System.nanoTime()
            val x = InsightsBuilder().build(seen, Logs(logs.all.filter { it.time <= now }), emptyMap(), goals, null, now, zone)
            say("==== ${x.date} ${clock(now)} (${(System.nanoTime() - t) / 1_000_000} ms, ${seen.all.size} readings)")
            say("${x.focus.title}: ${x.focus.text}")
            x.focus.tips.forEach { say(" - ${it.text}") }
            say("usual night ${x.usualNight?.let { "${SleepAnalysis.clockOfMinutes(it.bed)} to ${SleepAnalysis.clockOfMinutes(it.wake)}, middle ${SleepAnalysis.clockOfMinutes(it.middle)}, ${it.nights} nights" }}")
            say("plan: asleep by ${SleepAnalysis.clockOfMinutes(x.sleepPlan.bedMinute)}, up ${SleepAnalysis.clockOfMinutes(x.sleepPlan.wakeMinute)}, need ${x.sleepPlan.needMin}, earlier ${x.sleepPlan.earlier}")
            say("windows: light until ${SleepAnalysis.clockOfMinutes(x.windows.lightUntil)}, coffee ${SleepAnalysis.clockOfMinutes(x.windows.coffee)}, strong ${SleepAnalysis.clockOfMinutes(x.windows.strong)}, wind down ${SleepAnalysis.clockOfMinutes(x.windows.windDown)}")
            say("week ${x.week.done} of ${x.week.goal}, usual ${x.week.usual}; still ${x.today.stillMax}; days ${x.days.takeLast(8).map { it.stillMax }}")
            val e = x.energy
            say("energy now ${e.now?.level?.toInt()}, high ${e.high?.let { "${it.level.toInt()} at ${clock(it.time)}" }}, low from ${e.lowFrom?.let(::clock)}, guessed ${e.guessed}")
            say((e.past + e.ahead).filterIndexed { i, _ -> i % 6 == 0 }.joinToString(" ") { "${clock(it.time)}${if (it.asleep) "z" else if (it.time > now) ">" else ""}${it.level.toInt()}" })
            say(x.habits.joinToString("; ") { "${it.name} ${it.points} (${it.value})" + (x.longView.before(it)?.let { b -> " before ${b.value}" } ?: "") } + "; older days ${x.longView.days}, VO2max then ${x.longView.vo2max}")
            if (now == moments.last()) {
                val m = x.moments
                say("moments: " + m.joinToString { "${it.from.toDay(zone)} ${clock(it.from)}-${clock(it.to)} ${it.pulse} (+${it.above})" })
            }
            if (now == moments.last()) say("an experiment finds: " + com.corewatch.companion.insights.Outcome.entries.joinToString { o -> "${o.label} ${com.corewatch.companion.insights.Experiment.findable(x.days, o)?.let(o::amount)}" })
            if (now == moments.last()) Coach.QUESTIONS.indices.forEach { say("? ${Coach.QUESTIONS[it]}\n  ${Coach.answer(it, x)}") }
        }
        File(file.path + ".txt").writeText(out.toString())
        check(Energy.word(80.0) == "High")
    }
}
