package com.corewatch.companion.report

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Medicine
import com.corewatch.companion.data.toDay
import com.corewatch.companion.insights.DayFacts
import com.corewatch.companion.insights.Insights
import com.corewatch.companion.insights.Labs
import com.corewatch.companion.insights.MarkState
import com.corewatch.companion.insights.Scores
import com.corewatch.companion.insights.Sex
import com.corewatch.companion.insights.Signs
import com.corewatch.companion.insights.WeekTarget
import com.corewatch.companion.sleep.SleepAnalysis
import com.corewatch.companion.ui.ticks
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** A value: its average over the last week, and the range in which eight of ten days lie. */
class DoctorLine(val name: String, val week: String, val usual: String, /** Days with this value. */ val days: Int)

/** One value a day over the whole period, or two for blood pressure. */
class DoctorChart(
    val title: String, val note: String, val points: List<Pair<LocalDate, Double>>, val upper: List<Pair<LocalDate, Double>> = emptyList(),
    val band: ClosedFloatingPointRange<Double>? = null, val limits: List<Double> = emptyList(), val bars: Boolean = false,
)

class DoctorSection(val title: String, val note: String?, val rows: List<Pair<String, String>>)

/**
 * Two pages for a visit to the doctor. There is little time there, so only what a doctor can use: values with their usual
 * range, thirty days as charts, medicines, blood pressure from a cuff, nights with a fast heart and blood tests. Scores of
 * the app and the watch's own blood pressure are left out.
 */
class DoctorReport(val from: LocalDate, val to: LocalDate, val person: String, val worn: String, val values: List<DoctorLine>, val charts: List<DoctorChart>, val sections: List<DoctorSection>) {
    companion object {
        const val DAYS = 30
        private val short get() = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
        private val full get() = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

        fun of(x: Insights, logs: Logs, medicines: List<Medicine>): DoctorReport {
            val to = x.date
            val from = to.minusDays(DAYS - 1L)
            val days = x.days.filter { it.date in from..to }
            fun entries(k: LogKind) = logs.of(k).filter { it.time.toDay(x.zone) in from..to }

            /** [over] = today isn't finished, so it can't count for things that add up. */
            fun values(over: Boolean, pick: (DayFacts) -> Double?) = days.filter { !over || it.date < to }.mapNotNull { d -> pick(d)?.let { d to it } }
            val lines = buildList {
                fun line(name: String, unit: String, show: (Double) -> String = { "%,d".format(it.roundToInt()) }, over: Boolean = false, pick: (DayFacts) -> Double?) {
                    val all = values(over, pick).ifEmpty { return }
                    val week = all.filter { it.first.date > to.minusDays(if (over) 8 else 7) }.map { it.second }
                    val usual = usual(all.map { it.second })?.let { r -> listOf(show(r.start), show(r.endInclusive)).distinct().joinToString(" to ") + unit }
                    add(DoctorLine(name, if (week.isEmpty()) "--" else show(week.average()) + unit, usual ?: "too few days", all.size))
                }
                line("Resting heart rate", " bpm") { it.sureRest }
                line("Heart rate at night", " bpm") { it.nightRate }
                line("Blood oxygen, wrist", " %") { it.spo2?.toDouble() }
                line("Breaths a minute, lying down", "") { it.breaths }
                line("Heart-rate variability (RMSSD), lying down", " ms") { it.hrv }
                line("Sleep a night", "", { Scores.hm(it.roundToInt()) }) { it.sleepMin?.toDouble() }
                x.usualNight?.let { add(DoctorLine("Asleep from and to, middle of two weeks", "", "${SleepAnalysis.clockOfMinutes(it.bed)} to ${SleepAnalysis.clockOfMinutes(it.wake)}", it.nights)) }
                line("Steps a day", "", over = true) { it.sureSteps }
                if (days.any { it.activeMin > 0 }) add(DoctorLine("Active minutes a week, hard ones count twice", "${x.week.done} min", "advised: ${WeekTarget.ADVISED} to ${WeekTarget.TOP}", 7))
            }

            fun daily(k: LogKind, value: (com.corewatch.companion.data.LogEntry) -> Double?) =
                entries(k).groupBy { it.time.toDay(x.zone) }.mapNotNull { (d, l) -> l.mapNotNull(value).takeIf { it.isNotEmpty() }?.let { d to it.average() } }.sortedBy { it.first }
            val cuff = entries(LogKind.CUFF).filter { it.value2 != null }
            val weight = daily(LogKind.WEIGHT) { it.value }
            val charts = buildList {
                values(false) { it.sureRest }.takeIf { it.size >= 3 }?.let { v -> add(DoctorChart("Resting heart rate", "bpm, 8 of 10 days shaded", v.map { (d, r) -> d.date to r }, band = usual(v.map { it.second }))) }
                values(false) { it.sleepMin?.toDouble() }.takeIf { it.size >= 3 }?.let { v -> add(DoctorChart("Sleep", "hours a night", v.map { (d, m) -> d.date to m / 60 }, bars = true)) }
                if (cuff.isNotEmpty()) add(DoctorChart("Blood pressure, cuff", "mmHg, day's average. Lines: 135 and 85", daily(LogKind.CUFF) { it.value2 }, daily(LogKind.CUFF) { it.value }, limits = listOf(85.0, 135.0)))
                if (weight.size >= 2) add(DoctorChart("Weight", "kg", weight))
            }

            val sections = buildList {
                val taken = logs.of(LogKind.MEDICINE)
                add(DoctorSection("Medicines", null, buildList {
                    medicines.filter { it.on }.forEach { m ->
                        val own = taken.filter { it.extra == m.id }.map { it.time.toDay(x.zone) }
                        // Only from the day it was first ticked off: before that nobody knows.
                        val since = own.minOrNull()?.let { maxOf(it, from) }
                        val full = since?.let { ChronoUnit.DAYS.between(it, to).toInt() } ?: 0
                        val times = m.times.sorted().joinToString { SleepAnalysis.clockOfMinutes(it) }
                        add(listOf(m.name, m.dose).filter { it.isNotBlank() }.joinToString(", ") to "every day at $times" + if (full >= 3) ". Ticked off ${own.count { it >= since!! && it < to }} of ${full * m.times.size} times" else "")
                    }
                    val now = medicines.filter { it.on }.map { it.id }.toSet()
                    entries(LogKind.MEDICINE).filter { it.extra !in now }.groupBy { it.text }.forEach { (n, l) -> add(n to "no longer planned, last taken on ${l.last().time.toDay(x.zone).format(short)}") }
                }.ifEmpty { listOf("None" to "nothing is written down in the app") }))

                if (cuff.isNotEmpty()) add(DoctorSection("Blood pressure, measured with a cuff", "High when measured at home means 135/85 or more.", buildList {
                    fun text(e: com.corewatch.companion.data.LogEntry) = "${e.value.roundToInt()}/${e.value2!!.roundToInt()} mmHg"
                    val n = cuff.map { it.time.toDay(x.zone) }.distinct().size
                    add("Average of ${cuff.size} ${if (cuff.size == 1) "reading" else "readings on $n ${if (n == 1) "day" else "days"}"}" to "${cuff.map { it.value }.average().roundToInt()}/${cuff.map { it.value2!! }.average().roundToInt()} mmHg")
                    if (cuff.size > 1) {
                        cuff.maxBy { it.value }.let { add("Highest, ${it.time.toDay(x.zone).format(short)}" to text(it)) }
                        cuff.minBy { it.value }.let { add("Lowest, ${it.time.toDay(x.zone).format(short)}" to text(it)) }
                    }
                }))

                val nights = days.count { it.nightRate != null }
                val episodes = Signs.episodes(x.days, logs, x.zone, DAYS)
                if (nights >= 7) add(DoctorSection(
                    "Nights with a faster heart than usual", "Two nights in a row or more, at least ${Signs.STEP.toInt()} beats above this person's usual.",
                    episodes.map { e -> span(e.from, e.to) to (listOf(e.level.word) + (if (e.ill) listOf("felt ill") else emptyList()) + e.causes).joinToString(" · ") }.ifEmpty { listOf("None" to "$nights nights measured") },
                ))
                if (x.moments.isNotEmpty()) {
                    val why = logs.of(LogKind.MOMENT).associate { it.time to it.text }
                    add(DoctorSection("Fast heartbeat while sitting still", "Half an hour or more, measured every ten minutes.", x.moments.sortedByDescending { it.from }.take(6).map { m ->
                        "${m.from.toDay(x.zone).format(short)}, ${clock(m.from, x)} to ${clock(m.to, x)}" to "${m.pulse} bpm, usual ${m.usual}" + (why[m.from]?.let { " · $it" } ?: "")
                    }))
                }
                days.filter { it.ill }.takeIf { it.isNotEmpty() }?.let { l -> add(DoctorSection("Marked as ill", null, listOf("${l.size} ${if (l.size == 1) "day" else "days"}" to span(l.first().date, l.last().date)))) }

                val blood = Labs.results(logs).values.map { it.last() }.sortedByDescending { it.entry.time }
                if (blood.isNotEmpty()) add(DoctorSection("Blood tests, the newest of each", "Typed in by the user.", blood.map { r ->
                    "${r.test.name}, ${r.entry.time.toDay(x.zone).format(full)}" to r.text + (r.range.text(r.unit)?.let { " (range $it)" } ?: "") + when (r.state) { MarkState.HIGH -> ", above"; MarkState.LOW -> ", below"; else -> "" }
                }))
                entries(LogKind.GLUCOSE).groupBy { it.text.ifBlank { "Any time" } }.takeIf { it.isNotEmpty() }?.let { g ->
                    add(DoctorSection("Blood sugar", null, g.map { (w, l) -> "$w, ${l.size} ${if (l.size == 1) "reading" else "readings"}" to "%.1f to %.1f mmol/L, average %.1f".format(l.minOf { it.value }, l.maxOf { it.value }, l.map { it.value }.average()) }))
                }

                val walks = x.walking.walks.filter { it.start.toDay(x.zone) in from..to }
                add(DoctorSection("Exercise", null, buildList {
                    if (walks.isNotEmpty()) add("Walks of ten minutes or more" to "${walks.size}, together ${Scores.hm(days.sumOf { it.walkMin })}, of which ${Scores.hm(days.sumOf { it.briskMin })} brisk")
                    x.walking.usual?.let { add("Heart rate at the usual walking pace" to "$it bpm") }
                    entries(LogKind.STRENGTH).map { it.time.toDay(x.zone) }.distinct().size.takeIf { it > 0 }?.let { add("Strength training" to "on $it days") }
                    x.fitness?.measured?.let { add("Fitness (VO₂max) from a one-mile walk, ${it.format(short)}" to "${x.fitness.vo2max.roundToInt()} ml/kg/min") }
                }).takeIf { it.rows.isNotEmpty() } ?: return@buildList)
            }

            val body = x.goals.body
            val person = listOfNotNull(
                body.age.takeIf { it > 0 }?.let { "$it years" }, when (body.sex) { Sex.MALE -> "male"; Sex.FEMALE -> "female"; Sex.UNSET -> null },
                body.heightCm.takeIf { it > 0 }?.let { "${it.roundToInt()} cm" }, body.weightKg.takeIf { it > 0 }?.let { "%.1f kg".format(it) }, body.bmi?.let { "BMI %.1f".format(it) },
            ).joinToString(" · ")
            return DoctorReport(from, to, person, "Watch worn on ${days.count { it.hrAvg != null || it.spo2 != null }} of $DAYS days and in ${days.count { it.nightRate != null }} nights.", lines, charts, sections)
        }

        /** Where eight of ten days lie. Null with less than a week. */
        private fun usual(v: List<Double>): ClosedFloatingPointRange<Double>? {
            if (v.size < 7) return null
            val s = v.sorted()
            fun at(q: Double): Double { val p = q * (s.size - 1); val i = p.toInt(); return s[i] + (s[minOf(i + 1, s.lastIndex)] - s[i]) * (p - i) }
            return at(0.1)..at(0.9)
        }

        private fun clock(t: Long, x: Insights) = java.time.Instant.ofEpochMilli(t).atZone(x.zone).let { SleepAnalysis.clockOfMinutes(it.hour * 60 + it.minute) }
        private fun span(a: LocalDate, b: LocalDate) = if (a == b) a.format(short) else "${a.format(short)} to ${b.format(short)}"
    }

    /** Writes the pages into the app's cache. [note] is what the user wants to ask or tell. */
    fun writePdf(context: Context, note: String): File {
        val s = Sheet("Values from a wrist watch are estimates. Cuff, scale and laboratory values were entered by the user.")
        s.title("Health summary for the doctor", "${from.format(full)} to ${to.format(full)}")
        if (person.isNotBlank()) s.para(person)
        s.para(worn, s.grey)
        if (note.isNotBlank()) { s.heading("Questions and complaints"); note.trim().lines().forEach { s.para(it) } }
        s.heading("Values", "Usual = the range in which 8 of 10 days lie.")
        val at = listOf(40f, 280f, 375f, 505f)
        s.row(listOf("", "Last 7 days", "Usual, 30 days", "Days"), at, s.grey)
        values.forEach { s.row(listOf(it.name, it.week, it.usual, "${it.days}"), at) }
        charts.chunked(2).forEach { pair ->
            s.room(HEIGHT + 14)
            s.y += 4
            pair.forEachIndexed { i, c -> draw(s, c, 40f + i * 265f, s.y, 250f) }
            s.y += HEIGHT + 10
        }
        sections.forEach { sec ->
            // A short section isn't torn apart.
            s.room(minOf(50f + sec.rows.size * 17, 250f))
            s.heading(sec.title, sec.note)
            sec.rows.forEach { (a, b) -> s.row(listOf(a, b), listOf(40f, 250f)) }
        }
        return s.save(context, "Core Health for the doctor $to.pdf")
    }

    private fun draw(s: Sheet, c: DoctorChart, x: Float, top: Float, width: Float) {
        val canvas = s.canvas
        canvas.drawText(c.title, x, top, s.bold)
        canvas.drawText(c.note, x + s.bold.measureText(c.title) + 6, top, s.small)
        val all = c.points.map { it.second } + c.upper.map { it.second } + c.limits + listOfNotNull(c.band?.start, c.band?.endInclusive)
        val axis = ticks(if (c.bars) 0.0 else all.min(), all.max().let { if (it > all.min()) it else it + 1 })
        val left = x + 24; val right = x + width; val high = top + 12; val low = top + HEIGHT - 18
        val step = (right - left) / DAYS
        fun px(d: LocalDate) = left + step * (ChronoUnit.DAYS.between(from, d) + 0.5f)
        fun py(v: Double) = (low - (v - axis.first()) / (axis.last() - axis.first()) * (low - high)).toFloat()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(228, 236, 246) }
        c.band?.let { canvas.drawRect(left, py(it.endInclusive), right, py(it.start), fill) }
        axis.forEach { v -> canvas.drawLine(left, py(v), right, py(v), s.rule); canvas.drawText(if (axis.all { it % 1.0 == 0.0 }) "%.0f".format(v) else "%.1f".format(v), x, py(v) + 3, s.small) }
        val limit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(190, 90, 60); strokeWidth = 0.8f }
        c.limits.forEach { canvas.drawLine(left, py(it), right, py(it), limit) }
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(35, 90, 160); strokeWidth = 1.4f }
        if (c.bars) c.points.forEach { (d, v) -> canvas.drawRect(px(d) - step * 0.35f, py(v), px(d) + step * 0.35f, low, pen) }
        else listOf(c.points, c.upper).forEach { l ->
            // Days without a value stay a gap in the line.
            l.zipWithNext().forEach { (a, b) -> if (ChronoUnit.DAYS.between(a.first, b.first) <= 3) canvas.drawLine(px(a.first), py(a.second), px(b.first), py(b.second), pen) }
            l.forEach { (d, v) -> canvas.drawCircle(px(d), py(v), 1.9f, pen) }
        }
        listOf(0, DAYS / 2, DAYS - 1).forEach { n -> from.plusDays(n.toLong()).let { d -> d.format(short).let { t -> canvas.drawText(t, (px(d) - s.small.measureText(t) / 2).coerceAtMost(right - s.small.measureText(t)), low + 11, s.small) } } }
    }
}

private const val HEIGHT = 128f
