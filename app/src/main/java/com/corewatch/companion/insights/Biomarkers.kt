package com.corewatch.companion.insights

import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.toDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

// ---------------------------------------------------------------- the morning check

/** One measurement with the phone on the chest. */
class Check(val id: String, val time: Long, /** RMSSD in ms */ val hrv: Double, val pulse: Double, val breaths: Double?, /** Unclear beats in percent. */ val bad: Int)

object Checks {
    private const val EARLY = 3
    private const val LATE = 12

    fun entry(time: Long, r: ChestResult) = LogEntry(
        LogKind.HRV, time, (r.rmssd!! * 10).roundToInt() / 10.0, (r.pulse!! * 10).roundToInt() / 10.0,
        extra = "${r.breaths?.let { (it * 10).roundToInt() / 10.0 } ?: ""};${r.bad}",
    )

    fun all(logs: Logs): List<Check> = logs.of(LogKind.HRV).map { e ->
        val more = e.extra.orEmpty().split(';')
        Check(e.id, e.time, e.value, e.value2 ?: 0.0, more.getOrNull(0)?.toDoubleOrNull(), more.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    /**
     * The check that counts for each day: the first one of the morning. Coffee, food and moving around change the
     * variability a lot, so later ones can't be compared.
     */
    fun mornings(logs: Logs, zone: ZoneId): Map<LocalDate, Check> = all(logs)
        .filter { Instant.ofEpochMilli(it.time).atZone(zone).hour in EARLY until LATE }.groupBy { it.time.toDay(zone) }.mapValues { (_, l) -> l.first() }

    /** How far the pulse was from the watch's own reading within ten minutes, over the last ten checks. The watch isn't exact either. */
    fun againstWatch(checks: List<Check>, heart: List<Reading>): List<Double> = checks.takeLast(10).mapNotNull { c ->
        heart.filter { abs(it.time - c.time) <= 10 * 60_000L }.minByOrNull { abs(it.time - c.time) }?.let { c.pulse - it.value }
    }
}

/**
 * Where the variability stands. Single mornings jump up and down, so the average of seven days is compared with what is
 * usual. On the logarithm, because a change from 30 to 40 means as much as one from 60 to 80.
 */
class HrvState(
    val today: Double?,
    /** The average of the last seven days, from three mornings on. */
    val week: Double?,
    val usual: ClosedFloatingPointRange<Double>?,
    val mornings: Int,
    /** How far the week is from usual, in ordinary day-to-day differences. */
    val off: Double?,
) {
    val state: MarkState get() = if (week == null || usual == null) MarkState.LEARNING else if (week < usual.start) MarkState.LOW else if (week > usual.endInclusive) MarkState.HIGH else MarkState.NORMAL

    companion object {
        /** An average of a week moves less than a single day, so its range is narrower. */
        private const val SHARE = 0.75

        /** Never narrower than about 10 %: the method itself is only exact to a few ms, and one odd morning shouldn't colour a week. */
        private const val SLACK = 0.10

        fun of(days: List<DayFacts>, index: Int = days.lastIndex): HrvState {
            val today = days[index]
            val week = days.subList(0, index + 1).filter { it.date > today.date.minusDays(7) }.mapNotNull { it.hrv }.map { ln(it) }.takeIf { it.size >= 3 }?.average()
            val base = Baseline.before(days, index) { d -> d.hrv?.let { ln(it) } }
            val wide = base?.let { maxOf(SLACK, SHARE * it.spread) }
            return HrvState(
                today.hrv, week?.let { exp(it) }, base?.let { exp(it.usual - wide!!)..exp(it.usual + wide) },
                days.subList(0, index + 1).count { it.hrv != null }, if (week != null && base != null) (week - base.usual) / maxOf(SLACK, base.spread) else null,
            )
        }
    }
}

// ---------------------------------------------------------------- blood pressure from a cuff

/** The limits of the European guideline of 2024 for measuring at home. */
enum class Pressure(val word: String) {
    LOW("Low"), NORMAL("Not raised"), ELEVATED("Elevated"), HIGH("High");

    companion object {
        fun of(sys: Int, dia: Int) = when { sys >= 135 || dia >= 85 -> HIGH; sys >= 120 || dia >= 70 -> ELEVATED; sys < 90 || dia < 60 -> LOW; else -> NORMAL }
    }
}

/** Readings from a cuff on the upper arm, and what they say about the watch. */
class CuffState(
    /** The readings of the seven days up to the last one, without the first day when there are three or more. */
    val sys: Int?, val dia: Int?, val readings: Int, val days: Int, val last: Long?,
    /** Watch minus cuff, for readings within half an hour of each other (upper, lower). */
    val pairs: List<Pair<Double, Double>>,
) {
    val level get() = if (sys != null && dia != null) Pressure.of(sys, dia) else null

    /** Guidelines ask for two readings in the morning and two in the evening, on three to seven days. */
    val enough get() = days >= 3 && readings >= WANTED

    val off: Pair<Double, Double>? get() = if (pairs.isEmpty()) null else pairs.map { it.first }.average() to pairs.map { it.second }.average()
    val spread: Double? get() = if (pairs.size < 2) null else maxOf(sd(pairs.map { it.first }), sd(pairs.map { it.second }))

    /** The watch is as close to the cuff as a tested device has to be (ISO 81060-2). Null with too few pairs to say. */
    val fits: Boolean? get() = if (pairs.size < PAIRS) null else off!!.let { (a, b) -> abs(a) <= 5 && abs(b) <= 5 } && spread!! <= 8

    private fun sd(v: List<Double>): Double { val m = v.average(); return sqrt(v.sumOf { (it - m) * (it - m) } / (v.size - 1)) }

    companion object {
        const val WANTED = 12
        const val PAIRS = 8

        fun of(logs: Logs, watch: List<Reading>, zone: ZoneId): CuffState {
            val all = logs.of(LogKind.CUFF).filter { it.value2 != null }
            val pairs = all.mapNotNull { c ->
                watch.filter { it.value2 != null && abs(it.time - c.time) <= 30 * 60_000L }.minByOrNull { abs(it.time - c.time) }?.let { it.value - c.value to it.value2!! - c.value2!! }
            }
            val end = all.lastOrNull()?.time?.toDay(zone) ?: return CuffState(null, null, 0, 0, null, pairs)
            val week = all.filter { it.time.toDay(zone) > end.minusDays(7) }
            val days = week.map { it.time.toDay(zone) }.distinct()
            // Everybody is a little nervous on the first day.
            val used = if (days.size >= 3) week.filter { it.time.toDay(zone) != days.first() } else week
            return CuffState(used.map { it.value }.average().roundToInt(), used.map { it.value2!! }.average().roundToInt(), week.size, days.size, all.last().time, pairs)
        }
    }
}

// ---------------------------------------------------------------- the one-mile walk

object WalkTest {
    const val METERS = 1609

    /** Fitness changes slowly, but it does change. */
    const val VALID_DAYS = 90L

    /** The people it was made with were 30 to 69 years old. */
    val AGES = 30..69

    /**
     * VO₂max in ml/kg/min from the time for one mile, walked as fast as possible, and the heart rate at its end
     * (Kline 1987). Null when the numbers can't come from such a walk.
     */
    fun vo2max(body: Body, minutes: Double, pulse: Int): Double? {
        if (body.age <= 0 || body.sex == Sex.UNSET || body.weightKg <= 0 || minutes !in 8.0..30.0 || pulse !in 70..220) return null
        val litres = 6.9652 + 0.0091 * body.weightKg * 2.20462 - 0.0257 * body.age + (if (body.sex == Sex.MALE) 0.5955 else 0.0) - 0.2240 * minutes - 0.0115 * pulse
        return (litres * 1000 / body.weightKg).takeIf { it in 10.0..80.0 }
    }

    /** The newest test that still counts, with its day. */
    fun latest(logs: Logs, today: LocalDate, zone: ZoneId): Pair<LocalDate, Double>? =
        logs.of(LogKind.TEST).lastOrNull { it.text == "mile" }?.let { it.time.toDay(zone) to it.value }?.takeIf { it.first > today.minusDays(VALID_DAYS) }
}

// ---------------------------------------------------------------- blood tests

/** A unit in which a laboratory may print a result: value = base × [factor] + [plus]. */
class LabUnit(val name: String, val factor: Double = 1.0, val plus: Double = 0.0, val digits: Int = 0) {
    fun show(base: Double) = "%.${digits}f".format(base * factor + plus)
    fun base(shown: Double) = (shown - plus) / factor
}

/** A range that is open at one end or both. */
class LabRange(val lo: Double? = null, val hi: Double? = null) {
    fun state(v: Double) = when { lo == null && hi == null -> MarkState.PLAIN; lo != null && v < lo -> MarkState.LOW; hi != null && v > hi -> MarkState.HIGH; else -> MarkState.NORMAL }
    fun text(u: LabUnit): String? = when { lo != null && hi != null -> "${u.show(lo)} to ${u.show(hi)}"; hi != null -> "up to ${u.show(hi)}"; lo != null -> "from ${u.show(lo)}"; else -> null }
}

/** A value from a blood test. The ranges are general ones for adults; laboratories differ, so the user can enter their own. */
class LabTest(val id: String, val name: String, val group: String, val units: List<LabUnit>, private val men: LabRange, private val women: LabRange, val about: String) {
    fun range(sex: Sex) = when (sex) {
        Sex.MALE -> men
        Sex.FEMALE -> women
        // Without the sex only what is outside for both stands out.
        Sex.UNSET -> LabRange(if (men.lo == null || women.lo == null) null else minOf(men.lo, women.lo), if (men.hi == null || women.hi == null) null else maxOf(men.hi, women.hi))
    }
}

/** One result, with the range that counts for it. */
class LabResult(val entry: LogEntry, val test: LabTest, val unit: LabUnit, val range: LabRange) {
    val state get() = range.state(entry.value)
    val text get() = "${unit.show(entry.value)} ${unit.name}"
}

object Labs {
    private fun both(lo: Double?, hi: Double?) = LabRange(lo, hi)
    private fun one(id: String, name: String, group: String, units: List<LabUnit>, r: LabRange, about: String) = LabTest(id, name, group, units, r, r, about)
    private val CHOL = listOf(LabUnit("mg/dL"), LabUnit("mmol/L", 1 / 38.67, digits = 1))

    const val FATS = "Heart and blood fats"
    const val SUGAR = "Blood sugar and inflammation"
    const val BLOOD = "Blood and vitamins"
    const val ORGANS = "Kidneys, liver and thyroid"
    val GROUPS = listOf(FATS, SUGAR, BLOOD, ORGANS)

    /** The ids are stored with the results: never rename them. */
    val ALL = listOf(
        one("ldl", "LDL cholesterol", FATS, CHOL, both(null, 100.0), "It builds up in the arteries over the years. After a heart attack or with diabetes the goal is lower."),
        LabTest("hdl", "HDL cholesterol", FATS, CHOL, both(40.0, null), both(50.0, null), "It goes up a little with regular exercise."),
        one("chol", "Total cholesterol", FATS, CHOL, both(null, 200.0), "LDL and ApoB say more than the total."),
        one("trig", "Triglycerides", FATS, listOf(LabUnit("mg/dL"), LabUnit("mmol/L", 1 / 88.57, digits = 1)), both(null, 150.0), "Best measured without breakfast. Walking, less sugar and less alcohol bring them down."),
        one("apob", "ApoB", FATS, listOf(LabUnit("mg/dL"), LabUnit("g/L", 0.01, digits = 2)), both(null, 100.0), "Counts the particles that carry cholesterol into the arteries."),
        one("hba1c", "HbA1c", SUGAR, listOf(LabUnit("%", digits = 1), LabUnit("mmol/mol", 10.93, -23.5)), both(null, 5.6), "Your average blood sugar over about three months. From 5.7 % on it is called prediabetes in the USA, from 6.5 % on diabetes."),
        one("crp", "hs-CRP", SUGAR, listOf(LabUnit("mg/L", digits = 1)), both(null, 3.0), "Inflammation in the body. A cold raises it for a week or two, so don't measure it then."),
        LabTest("hb", "Haemoglobin", BLOOD, listOf(LabUnit("g/dL", digits = 1), LabUnit("g/L", 10.0), LabUnit("mmol/L", 0.6206, digits = 1)), both(13.0, 17.5), both(12.0, 16.0), "It carries oxygen. When it is low you get tired and out of breath sooner."),
        LabTest("ferritin", "Ferritin", BLOOD, listOf(LabUnit("ng/mL"), LabUnit("µg/L")), both(15.0, 200.0), both(12.0, 150.0), "Your iron store. Inflammation raises it."),
        one("vitd", "Vitamin D", BLOOD, listOf(LabUnit("ng/mL"), LabUnit("nmol/L", 2.496)), both(20.0, null), "Lowest at the end of winter."),
        one("b12", "Vitamin B12", BLOOD, listOf(LabUnit("pg/mL"), LabUnit("pmol/L", 0.738)), both(200.0, 800.0), "Often low without meat, eggs and milk, and with some medicines."),
        one("creatinine", "Creatinine", ORGANS, listOf(LabUnit("mg/dL", digits = 2), LabUnit("µmol/L", 88.42)), both(0.6, 1.2), "Kidneys. Much muscle or meat raises it a little."),
        one("egfr", "eGFR", ORGANS, listOf(LabUnit("ml/min")), both(60.0, null), "How well the kidneys filter, worked out from creatinine."),
        one("alt", "ALT", ORGANS, listOf(LabUnit("U/L")), both(null, 40.0), "Liver. Hard strength training raises it for some days."),
        one("tsh", "TSH", ORGANS, listOf(LabUnit("mIU/L", digits = 2)), both(0.4, 5.0), "Thyroid. High means it is too slow, low that it is too fast."),
    )
    private val byId = ALL.associateBy { it.id }

    /** [value], [lo] and [hi] as they are printed in [unit]. */
    fun entry(test: LabTest, unit: LabUnit, value: Double, lo: Double?, hi: Double?, time: Long) =
        LogEntry(LogKind.LAB, time, unit.base(value), text = test.id, extra = "${unit.name};${lo?.let(unit::base) ?: ""};${hi?.let(unit::base) ?: ""}")

    fun result(e: LogEntry): LabResult? {
        val test = byId[e.text] ?: return null
        val more = e.extra.orEmpty().split(';')
        return LabResult(e, test, test.units.firstOrNull { it.name == more[0] } ?: test.units[0], LabRange(more.getOrNull(1)?.toDoubleOrNull(), more.getOrNull(2)?.toDoubleOrNull()))
    }

    /** All results by test, oldest first. */
    fun results(logs: Logs): Map<LabTest, List<LabResult>> = logs.of(LogKind.LAB).mapNotNull(::result).groupBy { it.test }
}

// ---------------------------------------------------------------- all of them together

/** [PLAIN]: there is nothing to compare it with. */
enum class MarkState(val word: String) { NORMAL("In range"), HIGH("Higher"), LOW("Lower"), LEARNING("Learning"), PLAIN("") }

/** One value that says something about the body, with what is normal for this person or in general. */
class Marker(
    val name: String,
    val group: String,
    val value: String,
    val state: MarkState,
    /** What it is compared with, or how sure it is. */
    val note: String,
    val page: String,
    /** The values of the last weeks for a small line, oldest first. */
    val points: List<Double> = emptyList(),
    val band: ClosedFloatingPointRange<Double>? = null,
) {
    /** Outside what is normal. */
    val stands get() = state == MarkState.HIGH || state == MarkState.LOW
}

/** Something worth measuring next. */
class Gap(val title: String, val text: String, val page: String)

class Markers(val all: List<Marker>, val gaps: List<Gap>) {
    val compared get() = all.filter { it.state != MarkState.PLAIN && it.state != MarkState.LEARNING }
    val outside get() = all.filter { it.stands }

    companion object {
        const val HEART = "Heart"
        const val FITNESS = "Fitness"
        const val BREATH = "Breathing and oxygen"
        const val SLEEP = "Sleep"
        const val BODY = "Body"
        const val BLOOD = "Blood"
        val GROUPS = listOf(HEART, FITNESS, BREATH, SLEEP, BODY, BLOOD)

        private const val LINE = 30L

        fun of(
            days: List<DayFacts>, logs: Logs, body: Body, fitness: Fitness?, walking: Walking, regularity: Int?, hrv: HrvState, cuff: CuffState, today: LocalDate, zone: ZoneId,
        ): Markers {
            val out = ArrayList<Marker>()

            /** A value of the day against the user's own last four weeks, and against [general]: what is usual for someone isn't always healthy. */
            fun own(name: String, group: String, page: String, slack: Double, general: LabRange, show: (Double) -> String, pick: (DayFacts) -> Double?) {
                val i = days.indexOfLast { pick(it) != null }
                if (i < 0 || days[i].date < today.minusDays(2)) return
                val v = pick(days[i])!!
                val base = Baseline.before(days, i, pick = pick)
                val usual = base?.range(slack)
                val beyond = general.state(v).takeIf { it == MarkState.HIGH || it == MarkState.LOW }
                val state = when { beyond != null -> beyond; usual == null -> MarkState.LEARNING; v > usual.endInclusive -> MarkState.HIGH; v < usual.start -> MarkState.LOW; else -> MarkState.NORMAL }
                val note = if (beyond != null) "In general: " + (if (beyond == MarkState.HIGH) "up to ${show(general.hi!!)}" else "${show(general.lo!!)} or more") else if (usual != null) "Usual for you: ${span(usual, show)}" else "Learning: ${(0 until i).count { !days[it].ill && pick(days[it]) != null }} of ${Baseline.MIN} days"
                out += Marker(name, group, show(v), state, note, page, days.filter { it.date > today.minusDays(LINE) }.mapNotNull(pick), usual)
            }

            // ---- heart ----
            own("Resting heart rate", HEART, "trends:RESTING", 3.0, LabRange(hi = 100.0), { "${it.roundToInt()} bpm" }) { it.sureRest }
            own("Heart rate at night", HEART, "trends:NIGHT", 3.0, LabRange(hi = 100.0), { "${it.roundToInt()} bpm" }) { it.nightRate }
            if (hrv.today != null || hrv.week != null) out += Marker(
                "Heart-rate variability", HEART, "${(hrv.week ?: hrv.today!!).roundToInt()} ms", hrv.state,
                if (hrv.usual != null && hrv.week != null) "7-day average, usual for you: ${span(hrv.usual) { "${it.roundToInt()} ms" }}" else if (hrv.week == null && hrv.usual != null) "Fewer than 3 mornings this week" else "Learning: ${hrv.mornings} of ${Baseline.MIN} mornings",
                "check", days.filter { it.date > today.minusDays(LINE) }.mapNotNull { it.hrv }, hrv.usual,
            )
            val dips = days.filter { it.date > today.minusDays(14) }.mapNotNull { it.dip }
            if (dips.size >= Baseline.MIN) Stats.median(dips)!!.let { d ->
                out += Marker("Heart rate drop at night", HEART, "${d.roundToInt()} %", if (d < 10) MarkState.LOW else MarkState.NORMAL, "Middle of ${dips.size} nights. 10 % or more is good.", "trends:DIP", days.filter { it.date > today.minusDays(LINE) }.mapNotNull { it.dip })
            }
            if (cuff.sys != null && cuff.last!!.toDay(zone) > today.minusDays(90)) out += Marker(
                "Blood pressure, cuff", HEART, "${cuff.sys}/${cuff.dia}", when (cuff.level) { Pressure.HIGH, Pressure.ELEVATED -> MarkState.HIGH; Pressure.LOW -> MarkState.LOW; else -> MarkState.NORMAL },
                "${cuff.level!!.word}, " + if (cuff.enough) "from ${cuff.days} days" else "only ${cuff.readings} of ${CuffState.WANTED} readings", "cuff", logs.of(LogKind.CUFF).takeLast(14).map { it.value },
            )

            // ---- fitness ----
            fitness?.let { f ->
                val tests = logs.of(LogKind.TEST).filter { it.text == "mile" }.map { it.value }
                val typical = if (body.age > 0) HeartMath.typicalVo2(body.age, body.sex) else null
                val state = when { f.measured == null || typical == null -> MarkState.PLAIN; f.vo2max < typical * 0.85 -> MarkState.LOW; else -> MarkState.NORMAL }
                out += Marker("VO₂max", FITNESS, "${f.vo2max.roundToInt()}", state, (if (f.measured != null) "From your walk test" else "Estimated, can be off by 15 %") + (typical?.let { ". Typical at ${body.age}: ${it.roundToInt()}" } ?: ""), if (f.measured != null) "walktest" else "fitness", tests)
            }
            walking.last?.pulse?.let { p ->
                val u = walking.usual
                out += Marker(
                    "Heart rate at walking pace", FITNESS, "$p bpm", if (u == null) MarkState.LEARNING else walking.odd?.let { if (it > 0) MarkState.HIGH else MarkState.LOW } ?: MarkState.NORMAL,
                    if (u != null) "Usual for you: ${u - Walking.ODD + 1} to ${u + Walking.ODD - 1} bpm" else "Learning: ${walking.measured.size - 1} of ${Walking.ENOUGH} walks", "walking", walking.measured.takeLast(20).map { it.pulse!!.toDouble() }, u?.let { (it - Walking.ODD + 1.0)..(it + Walking.ODD - 1.0) },
                )
            }
            perStep(days, today, 0)?.let { now ->
                val before = perStep(days, today, 30)
                val change = before?.let { ((now / it - 1) * 100).roundToInt() }
                out += Marker("Heart rate per 1,000 steps", FITNESS, "%.1f bpm".format(now), MarkState.PLAIN, when { change == null -> "Average of 30 days. Lower is fitter."; abs(change) < 5 -> "The same as in the 30 days before"; else -> "${abs(change)} % ${if (change < 0) "lower, so better," else "higher"} than in the 30 days before" }, "trends:PER_STEP", days.filter { it.date > today.minusDays(LINE) && it.date < today }.mapNotNull { it.perStep })
            }
            days.filter { it.date > today.minusDays(60) }.mapNotNull { it.walkDrop }.takeIf { it.isNotEmpty() }?.let { l ->
                out += Marker("Heart rate drop after a walk", FITNESS, "${l.last()} bpm", MarkState.PLAIN, "Two minutes after the last brisk stretch. More is better.", "trends:WALK_DROP", l.map { it.toDouble() })
            }

            // ---- breathing, sleep, body ----
            own("Blood oxygen", BREATH, "trends:OXYGEN", 1.5, LabRange(lo = 95.0), { "${it.roundToInt()} %" }) { it.spo2?.toDouble() }
            own("Breathing rate", BREATH, "check", 2.0, LabRange(hi = 20.0), { "%.0f a minute".format(it) }) { it.breaths }
            // One night says little, and someone who always sleeps too little must not read "in range".
            val nights = days.filter { it.date > today.minusDays(7) }.mapNotNull { it.sleepMin }
            if (nights.isNotEmpty()) {
                val need = if (body.age in 1..17) 8 else 7
                out += Marker(
                    "Time asleep", SLEEP, Scores.hm(nights.average().roundToInt()), if (nights.size < 3) MarkState.LEARNING else if (nights.average() < need * 60) MarkState.LOW else MarkState.NORMAL,
                    if (nights.size < 3) "Learning: ${nights.size} of 3 nights" else "7-day average. In general: $need hours or more", "trends:SLEEP", days.filter { it.date > today.minusDays(LINE) }.mapNotNull { it.sleepMin?.toDouble() },
                )
            }
            regularity?.let { out += Marker("Regular sleep", SLEEP, "$it of 100", MarkState.PLAIN, "The same hours every day. Higher is better.", "regular", days.filter { d -> d.date > today.minusDays(LINE) }.mapNotNull { d -> d.sri?.toDouble() }) }
            body.bmi?.let { b ->
                out += Marker("BMI", BODY, "%.1f".format(b), LabRange(18.5, 25.0).state(b), "In general: 18.5 to 25", "weight", logs.of(LogKind.WEIGHT).filter { it.time.toDay(zone) > today.minusDays(90) }.map { it.value })
            }
            val waist = logs.of(LogKind.MEASURE).filter { it.text == "waist" }
            if (waist.isNotEmpty() && body.heightCm > 0) (waist.last().value / body.heightCm).let { r ->
                // NICE: from 0.5 on the health risk is higher, from 0.6 on higher still.
                out += Marker("Waist to height", BODY, "%.2f".format(r), if (r >= 0.495) MarkState.HIGH else MarkState.NORMAL, "Your waist should be less than half your height", "measures", waist.takeLast(12).map { it.value / body.heightCm })
            }

            // ---- blood ----
            logs.of(LogKind.GLUCOSE).filter { it.text == "Fasting" }.let { l ->
                l.lastOrNull()?.takeIf { it.time.toDay(zone) > today.minusDays(365) }?.let { out += Marker("Blood sugar, fasting", BLOOD, "%.1f mmol/L".format(it.value), LabRange(3.9, 5.5).state(it.value), "In general: 3.9 to 5.5, ${ago(it.time.toDay(zone), today)}", "glucose", l.takeLast(20).map { e -> e.value }) }
            }
            Labs.results(logs).forEach { (test, l) ->
                val r = l.last()
                val day = r.entry.time.toDay(zone)
                if (day > today.minusDays(730)) out += Marker(test.name, BLOOD, r.text, r.state, listOfNotNull(r.range.text(r.unit)?.let { "Range: $it" }, ago(day, today)).joinToString(", "), "labs", l.map { it.entry.value })
            }
            return Markers(out.sortedBy { GROUPS.indexOf(it.group) }, gaps(days, logs, body, hrv, today, zone))
        }

        private fun gaps(days: List<DayFacts>, logs: Logs, body: Body, hrv: HrvState, today: LocalDate, zone: ZoneId): List<Gap> = buildList {
            fun old(k: LogKind, length: Long, which: (LogEntry) -> Boolean = { true }) = (logs.of(k).lastOrNull(which)?.time?.toDay(zone) ?: LocalDate.MIN) <= today.minusDays(length)
            if (days.last().hrv == null) add(
                Gap("Morning check", if (hrv.mornings in 1 until Baseline.MIN) "${Baseline.MIN - hrv.mornings} more mornings until the app knows your usual heart-rate variability." else "One minute with the phone on your chest, right after waking: heart-rate variability and breathing.", "check"),
            )
            if (body.age > 0 && body.sex != Sex.UNSET && body.weightKg > 0 && old(LogKind.TEST, WalkTest.VALID_DAYS) { it.text == "mile" }) add(Gap("Walk test", "One brisk mile measures your VO₂max instead of guessing it.", "walktest"))
            if (old(LogKind.CUFF, 90)) add(Gap("Blood pressure", "The watch only guesses it. A cuff from the pharmacy measures it.", "cuff"))
            if (old(LogKind.MEASURE, 60) { it.text == "waist" }) add(Gap("Waist", "It says more about your heart than weight alone.", "measures"))
            if (old(LogKind.LAB, 365)) add(Gap("Blood tests", "Type in your last results to see them next to everything else.", "labs"))
        }

        /** Average heart rate for every 1,000 steps a day, over 30 days that ended [skip] days ago. */
        fun perStep(days: List<DayFacts>, today: LocalDate, skip: Long): Double? {
            val l = days.filter { !it.ill && it.date < today.minusDays(skip) && it.date >= today.minusDays(skip + 30) && it.perStep != null }
            // Averages first and the division last, or a single lazy day would count as much as all others together.
            return if (l.size < 10) null else l.map { it.hrMean!! }.average() / l.map { it.steps }.average() * 1000
        }

        /** "49 to 55 bpm": the unit only once. */
        private fun span(r: ClosedFloatingPointRange<Double>, show: (Double) -> String): String {
            val a = show(r.start)
            val b = show(r.endInclusive)
            val unit = b.substringAfter(' ', "")
            return if (unit.isNotEmpty() && b.count { it == ' ' } == 1 && a.endsWith(" $unit")) "${a.removeSuffix(" $unit")} to $b" else if (b.endsWith(" a minute")) "${a.removeSuffix(" a minute")} to $b" else "$a to $b"
        }

        fun ago(day: LocalDate, today: LocalDate): String = ChronoUnit.DAYS.between(day, today).let { d -> when { d <= 0L -> "today"; d == 1L -> "yesterday"; d < 60 -> "$d days ago"; d < 730 -> "${(d / 30.4).roundToInt()} months ago"; else -> "${d / 365} years ago" } }
    }
}