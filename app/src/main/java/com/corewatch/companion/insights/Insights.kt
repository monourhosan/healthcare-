package com.corewatch.companion.insights

import com.corewatch.companion.ble.TodaySummary
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.data.ReadingRepository
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.Readings
import com.corewatch.companion.data.toDay
import com.corewatch.companion.reminders.ReminderRules
import com.corewatch.companion.sleep.Regularity
import com.corewatch.companion.sleep.SleepAnalysis
import com.corewatch.companion.sleep.SleepRegularity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** The user's details and goals, as the calculations need them. */
data class Goals(
    val body: Body = Body(),
    val steps: Int = 8000,
    val sleepMin: Int = 480,
    val wakeMinute: Int = 420,
    /** The user chose [wakeMinute]. Otherwise the usual time counts as soon as it is known. */
    val wakeFixed: Boolean = false,
    val waterMl: Int = 2000,
    /** The days without work, bit 0 = Monday … bit 6 = Sunday. */
    val freeDays: Int = 0b1100000,
)

class Tip(val text: String, val page: String? = null)

/** What today is good for: [title] in a word or two, [text] with the reason first and then what to do. */
class Focus(val title: String, val text: String, val effort: ClosedFloatingPointRange<Double>, val tips: List<Tip>)

/** All results at one moment. Worked out in the background and never changed afterwards. */
class Insights(
    val now: Long,
    val zone: ZoneId,
    val goals: Goals,
    /** Oldest first; the last one is today. */
    val days: List<DayFacts>,
    val readiness: Readiness?,
    val energy: EnergyDay,
    val stressToday: List<Pair<Long, Double>>,
    val hourlySteps: IntArray,
    val training: Training,
    val vitals: List<Vital>,
    val sleepPlan: SleepPlan,
    val fitness: Fitness?,
    val habits: List<Part>,
    val records: List<Record>,
    val streaks: List<Streak>,
    val badges: List<Badge>,
    val challenges: List<Challenge>,
    val effects: List<HabitEffect>,
    val focus: Focus,
    /** The usual resting heart rate, which zones, load and stress count from. */
    val rest: Int,
    /** Body signs of this morning, and what else could be behind them. */
    val signs: BodySigns,
    val causes: List<String>,
    val restMode: RestMode,
    /** How regular the last two weeks of sleep were. It only counts from [SleepRegularity.MIN_DAYS] days on. */
    val regularity: Regularity,
    /** Minutes that sleep is later on free days than on workdays, null with too few nights. */
    val shift: Int?,
    /** Everything that stands out, the most important first. [Headlines.pick] chooses from it. */
    val headlines: List<Headline>,
    /** How fast the body burns calories today. Null until age, sex, height and weight are known. */
    val burn: Burn?,
    val walking: Walking,
    /** Heart-rate variability from the morning checks, the cuff, and everything together. */
    val hrv: HrvState,
    val cuff: CuffState,
    val markers: Markers,
    /** The own step length, measured with the phone's GPS. Null until the first walk of a kilometre with a route. */
    val stride: Stride? = null,
    /** Active minutes of the last 7 days and the goal for them. */
    val week: WeekTarget,
    /** The usual night of two weeks, null with too few nights. */
    val usualNight: UsualNight?,
    /** What the hours of today are good for. */
    val windows: DayWindows,
    /** The long-term habits in the months before the last 30 days. */
    val longView: LongView,
    /** Stretches of the last 30 days with a fast heart at rest. */
    val moments: List<Moment>,
) {
    val regular: Regularity? get() = regularity.takeIf { it.days >= SleepRegularity.MIN_DAYS }
    val today: DayFacts get() = days.last()
    val date: LocalDate get() = today.date
    val maxHr: Int get() = goals.body.maxHr
    /** Set when it is past the bedtime and this night hasn't been recorded: how much sleep is still possible. */
    val sleepLeft: Int? get() = Coach.sleepLeft(sleepPlan, today, now, zone)
}

class InsightsBuilder {
    private val dayBuilder = DayFactsBuilder()

    fun build(data: Readings, logs: Logs, stored: Map<String, DayFacts>, goals: Goals, live: TodaySummary?, now: Long, zone: ZoneId): Insights {
        val today = now.toDay(zone)
        // Heart rate and steps are only in memory for a while. Before that, the stored results are the better ones.
        val complete = today.minusDays(ReadingRepository.WINDOW_DAYS - 2L).toString()
        val byDay = java.util.TreeMap<String, DayFacts>(stored.filterKeys { it < today.toString() })
        val routes = RouteCode.all(logs)
        val stride = Stride.of(routes, data)
        val walks = Walks.find(data, goals.body, now, routes, stride)
        dayBuilder.build(data, goals.body, goals.sleepMin, zone, now, walks, live?.takeIf { it.day == today }?.steps ?: 0, stride).forEach { if (it.day >= complete || it.day !in byDay) byDay[it.day] = it }
        val t = byDay[today.toString()] ?: DayFacts(today.toString())
        byDay[today.toString()] = if (live != null && live.day == today) t.copy(
            steps = maxOf(t.steps, live.steps ?: 0), kcal = maxOf(t.kcal, live.calories ?: 0), meters = maxOf(t.meters, ((live.distanceM ?: 0) * (stride?.factor ?: 1.0)).toInt()),
        ) else t

        val ill = RestMode.days(logs, today, zone)
        // Straight from the log every time, so a check that was deleted is gone here too.
        val checks = Checks.mornings(logs, zone)
        val plain = byDay.values.filter { it.day <= today.toString() }.map { d ->
            val i = d.date in ill
            val c = checks[d.date]
            if (i == d.ill && c?.hrv == d.hrv && c?.breaths == d.breaths) d else d.copy(ill = i, hrv = c?.hrv, breaths = c?.breaths)
        }
        val days = plain.mapIndexed { i, d ->
            val signs = if (d.day < complete && d.signs != null) d.signs else Signs.of(plain, i).level?.ordinal
            d.copy(signs = signs, readiness = if (d.sleepScore == null) d.readiness else Scores.readiness(plain, i, goals.sleepMin)?.score)
        }
        val signs = Signs.of(days, days.lastIndex)
        val restMode = RestMode.of(days, logs, today, zone)
        val rest = HeartMath.usualRest(days.mapNotNull { it.restingHr }) ?: DayFactsBuilder.DEFAULT_REST

        val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val from = midnight - 3 * DayFactsBuilder.DAY_MS
        val spans = HeartMath.spans(data.since(ReadingType.HEART_RATE, from).filter { it.time <= now }.map { it.time to it.value })
        val sleep = data.of(ReadingType.SLEEP).filter { (it.endTime ?: it.time) >= from }
        val awake = spans.filterNot { DayFactsBuilder.asleep(sleep, it.time) }
        val usualNight = UsualNight.of(days, today)
        val plan = Scores.sleepPlan(days, today, goals.sleepMin, if (goals.wakeFixed) goals.wakeMinute else usualNight?.let { (it.wake + 2) / 5 * 5 % 1440 } ?: goals.wakeMinute, usualNight)
        val energy = Energy.today(Energy.curve(spans, sleep, rest, goals.body, from, now, bedtime(plan, days.last(), now, zone), usualNight, zone), midnight)

        val hrToday = data.since(ReadingType.HEART_RATE, midnight).filter { it.time <= now }.map { it.time to it.value }
        val stepsToday = data.since(ReadingType.STEPS, midnight)
        val workouts = Walks.recordings(data).filter { (it.endTime ?: it.time) >= midnight }

        val training = Scores.training(days, today, awake.map { it.time to HeartMath.load(it, rest, goals.body) }, now)
        val ready = Scores.readiness(days, days.lastIndex, goals.sleepMin)
        val readiness = when {
            restMode.on || signs.level == SignLevel.MAJOR -> ready?.atMost(DayWord.REST)
            signs.level == SignLevel.MINOR || training.status == Scores.TOO_MUCH -> ready?.atMost(DayWord.EASY)
            else -> ready
        }
        val cuff = CuffState.of(logs, data.of(ReadingType.BLOOD_PRESSURE), zone)
        val vitals = Scores.vitals(days, today, cuff.fits == true)
        val week = WeekTarget.of(days, today)
        val effects = Journal.effects(logs, days, zone)
        val streaks = listOf(
            Progress.streak("Step goal", days, today) { it.steps >= goals.steps },
            Progress.streak("Sleep goal", days, today) { (it.sleepMin ?: 0) >= goals.sleepMin },
            Progress.streak("Watch worn", days, today) { it.hrAvg != null },
        )
        // Up to the end of the last night, like the sleep report: the day after it isn't over yet.
        val lastNight = data.of(ReadingType.SLEEP).lastOrNull { SleepAnalysis.isNight(it) && (it.endTime ?: it.time) in (now - 2 * DayFactsBuilder.DAY_MS)..now }
        val regular = lastNight?.let { SleepRegularity.compare(data.of(ReadingType.SLEEP), data.since(ReadingType.HEART_RATE, it.time - 20 * DayFactsBuilder.DAY_MS).map { r -> r.time }, it.endTime ?: it.time) } ?: Regularity(0, 0)
        val shift = SleepRegularity.shift(days, goals.freeDays)
        val cadence = Walks.usualCadence(data)
        val walking = Walking.of(walks, cadence, today, zone, now, restMode.on, readiness?.day)
        val worn = days.filter { (it.worn ?: 0) >= Wear.ENOUGH }.map { it.date }.toSet()
        val burn = Burn.of(dayBuilder.burns[today], dayBuilder.burns.filterKeys { it < today && it in worn }.values.toList(), goals.body, cadence ?: 105, Walks.stepMeters(data, goals.body, stride))
        val fitness = Scores.fitness(days, goals.body, WalkTest.latest(logs, today, zone))
        val strength = LongView.strengthDays(logs, data, zone)
        val hrv = HrvState.of(days)
        val markers = Markers.of(days, logs, goals.body, fitness, walking, regular.takeIf { it.days >= SleepRegularity.MIN_DAYS }?.index, hrv, cuff, today, zone)
        val causes = if ((signs.level ?: SignLevel.NONE) == SignLevel.NONE) emptyList() else Signs.causes(days, days.lastIndex, logs, zone, logs.of(LogKind.PERIOD).map { it.time.toDay(zone) })
        return Insights(
            now, zone, goals, days, readiness, energy,
            DayFactsBuilder.stressSeries(hrToday, stepsToday, workouts, sleep, rest, goals.body.maxHr),
            DayFactsBuilder.hourly(stepsToday, zone), training, vitals, plan,
            fitness, Scores.habits(days, goals.body, strength),
            Progress.records(days, data, zone, walks),
            streaks,
            Progress.badges(days, logs, goals.steps, goals.sleepMin, goals.waterMl, today, zone),
            Progress.challenges(days, logs, goals.steps, goals.sleepMin, goals.waterMl, today, zone),
            effects, Coach.focus(readiness, signs, restMode, week, training, days, plan, logs, goals, now, zone), rest,
            signs, causes, restMode, regular, shift, Headlines.of(days, vitals, effects, streaks, shift, walking), burn, walking, hrv, cuff, markers, stride,
            week, usualNight, DayWindows(plan.wakeMinute, plan.bedMinute), LongView.of(days, strength, goals.body, fitness, today),
            Moments.find(data, Walks.recordings(data), now),
        )
    }

    /** When tonight's sleep should begin, or [now] when that has passed or the night is already behind the user. */
    private fun bedtime(plan: SleepPlan, today: DayFacts, now: Long, zone: ZoneId): Long {
        val clock = Instant.ofEpochMilli(now).atZone(zone)
        if (Coach.sleepLeft(plan, today, now, zone) != null) return now
        return ReminderRules.next(clock, plan.bedMinute).toInstant().toEpochMilli()
    }
}

/** Turns the numbers into advice. Fixed rules on the phone: nothing is sent anywhere. */
object Coach {
    fun sleepLeft(plan: SleepPlan, today: DayFacts, now: Long, zone: ZoneId): Int? =
        if (today.sleepMin != null) null else Instant.ofEpochMilli(now).atZone(zone).let { plan.leftIfLate(it.hour * 60 + it.minute) }

    /** The reason in one sentence: what stands out most in how the body is doing. */
    private fun reason(r: Readiness, signs: BodySigns, training: Training): String {
        val pull = r.pull
        val up = pull == null || pull.points >= 75
        return when {
            (signs.level ?: SignLevel.NONE) != SignLevel.NONE -> "Your heart beat ${(signs.above ?: 0.0).roundToInt()} faster than usual, ${if (signs.run == 2) "two nights" else "${signs.run} nights"} in a row."
            r.held && training.status == Scores.TOO_MUCH -> "This week is already far above what you are used to."
            pull?.name == "Night heart rate" -> if (up) "Your heart was calm last night." else "Your heart beat faster than usual last night."
            pull?.name == "Yesterday's effort" -> if (up) "Yesterday didn't tire you." else "Yesterday was harder than you are used to."
            pull?.name == "Sleep debt" -> if (up) "You have slept enough lately." else "You are short of sleep."
            else -> if (up) "You slept well." else "Last night's sleep was not your best."
        }
    }

    fun focus(
        readiness: Readiness?, signs: BodySigns, rest: RestMode, week: WeekTarget, training: Training, days: List<DayFacts>, plan: SleepPlan,
        logs: Logs, goals: Goals, now: Long, zone: ZoneId,
    ): Focus {
        val today = days.last()
        val clock = Instant.ofEpochMilli(now).atZone(zone)
        val (title, text) = when {
            rest.on -> "Rest" to "Get well first. Drink enough, and sleep as long as you like."
            readiness == null -> "A normal day" to "Wear the watch tonight, then you see here every morning what the day is good for."
            else -> when (readiness.day) {
                DayWord.REST -> "Rest today" to "A short walk at most, and an early night."
                DayWord.EASY -> "Easy day" to "A walk, stretching and an early night do more for you today than hard training."
                DayWord.STEADY -> "Steady day" to "Good for everyday movement or a moderate workout."
                DayWord.PUSH -> "A day to push" to "Good for a hard or long workout."
            }.let { (t, advice) -> t to "${reason(readiness, signs, training)} $advice" }
        }
        val range = if (rest.on) DayWord.REST.effort else readiness?.day?.effort ?: 6.0..10.0
        val tips = mutableListOf<Tip>()
        // Only for those who do it anyway: a habit is easy to forget on one morning.
        if (clock.hour in 4..11 && today.hrv == null && (logs.latest(LogKind.HRV)?.time ?: 0L) > now - 14 * DayFactsBuilder.DAY_MS) tips += Tip("Your morning check: one minute with the phone on your chest.", "check")
        val left = goals.steps - today.steps
        if (left > 0 && clock.hour in 9..21 && !rest.on) tips += Tip("%,d steps to your goal: a walk of about %d minutes.".format(left, (left / 100.0).roundToInt().coerceAtLeast(1)), "move")
        if (week.missing > 0 && !rest.on && (readiness == null || readiness.day >= DayWord.STEADY)) tips += Tip("${week.done} active minutes in the last 7 days. Another ${week.missing} get you to ${if (week.goal < WeekTarget.ADVISED) "your goal of ${week.goal}, a little more than your usual week" else "the ${week.goal} a week that doctors advise"}.", "load")
        val late = sleepLeft(plan, today, now, zone)
        if (late != null) tips += Tip("It's past your bedtime. If you fall asleep now, you still get ${Scores.hm(late)} before ${SleepAnalysis.clockOfMinutes(plan.wakeMinute)}.", "plan")
        else if (clock.hour >= 17) tips += Tip("Be asleep by ${SleepAnalysis.clockOfMinutes(plan.bedMinute)} to get the ${Scores.hm(plan.needMin)} you need tonight.", "plan")
        val water = logs.on(LogKind.WATER, today.date, zone).sumOf { it.value }.toInt()
        if (logs.of(LogKind.WATER).isNotEmpty() && clock.hour >= 12 && water < goals.waterMl * (clock.hour - 7) / 15) tips += Tip("You are at %.1f of %.1f litres of water.".format(water / 1000.0, goals.waterMl / 1000.0), "water")

        val unknown = listOfNotNull(
            "age".takeIf { goals.body.age == 0 }, "sex".takeIf { goals.body.sex == Sex.UNSET }, "height".takeIf { goals.body.heightCm <= 0 }, "weight".takeIf { goals.body.weightKg <= 0 },
        )
        if (unknown.isNotEmpty()) tips += Tip("Heart-rate zones and fitness age still need your ${if (unknown.size == 1) unknown[0] else unknown.dropLast(1).joinToString() + " and " + unknown.last()}.", "profile")
        return Focus(title, text, range, tips.take(3))
    }

    val QUESTIONS = listOf(
        "Should I train today?", "Why is my readiness like this?", "How did I sleep?", "When should I go to bed?", "How was my week?", "What should I improve?", "Am I stressed?", "Am I getting fitter?", "Is my body fighting something?", "How is my walking?", "How many calories do I burn?",
    )

    /** The order in which the questions are shown: walking and calories first. */
    val ORDER = listOf(9, 10) + (0..8)

    fun answer(question: Int, x: Insights): String {
        val r = x.readiness
        val t = x.training
        return when (question) {
            0 -> buildString {
                append(x.focus.title).append(". ").append(x.focus.text)
                append(" Aim for an effort between ${x.focus.effort.start.toInt()} and ${x.focus.effort.endInclusive.toInt()}; so far today it is %.1f.".format(x.today.effort))
                if (t.recoveryHours > 0) append(" Your last hard effort needs about ${t.recoveryHours} more hours to wear off.")
            }
            1 -> if (r == null) "There is no readiness for today, because the watch has no full night that ended this morning." else buildString {
                append("Your readiness is ${r.score} of 100, and the word for today is ${r.word}. ")
                if (r.held) append("The number alone would allow more, but ${if (x.restMode.on) "rest mode is on" else if ((x.signs.level ?: SignLevel.NONE) != SignLevel.NONE) "there are body signs" else "this week is far above what you are used to"}. ")
                val low = r.parts.minBy { it.points }
                val high = r.parts.maxBy { it.points }
                append("What helps most: ${high.name.lowercase()}, ${high.value}. ")
                if (low !== high) append("What holds you back most: ${low.name.lowercase()}, ${low.value}. ${low.explain}")
            }
            2 -> x.days.lastOrNull { it.sleepMin != null }?.let { d ->
                val before = x.days.filter { it.date < d.date }.takeLast(7).mapNotNull { it.sleepMin }
                buildString {
                    append(if (d.date == x.date) "Last night" else "In your last recorded night (to ${d.day})").append(" you slept ${Scores.hm(d.sleepMin!!)}")
                    d.sleepScore?.let { append(", with a score of $it") }
                    append(". ")
                    if (before.size >= 3) { val diff = d.sleepMin!! - before.average().roundToInt(); append(if (abs(diff) < 15) "That is about your average of the week before. " else "That is ${Scores.hm(abs(diff))} ${if (diff > 0) "more" else "less"} than your average of the week before. ") }
                    append("The sleep report has the details.")
                }
            } ?: "No night has been recorded yet."
            3 -> with(x.sleepPlan) {
                x.sleepLeft?.let { "It's past your bedtime (${SleepAnalysis.clockOfMinutes(bedMinute)}). If you fall asleep now, you still get ${Scores.hm(it)} before ${SleepAnalysis.clockOfMinutes(wakeMinute)}." } ?: buildString {
                    append("Be asleep by ${SleepAnalysis.clockOfMinutes(bedMinute)} to get ${Scores.hm(needMin)} before ${SleepAnalysis.clockOfMinutes(wakeMinute)}. ")
                    if (debtMin > 0) append("That includes $debtMin minutes to catch up on this week. ")
                    if (effortMin > 0) append("$effortMin minutes are extra because today was hard. ")
                }
            }
            4 -> {
                val week = x.days.filter { it.date > x.date.minusDays(7) }
                val before = x.days.filter { it.date > x.date.minusDays(14) && it.date <= x.date.minusDays(7) }
                fun line(name: String, a: Double?, b: Double?, f: (Double) -> String) = a?.let { "$name: ${f(it)}" + (b?.let { o -> " (before: ${f(o)})" } ?: "") }
                fun mean(l: List<DayFacts>, p: (DayFacts) -> Int?) = l.mapNotNull(p).filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()
                listOfNotNull(
                    "The last 7 days, compared with the 7 before:",
                    line("Steps a day", mean(week) { it.steps }, mean(before) { it.steps }) { "%,d".format(it.toInt()) },
                    line("Sleep a night", mean(week) { it.sleepMin }, mean(before) { it.sleepMin }) { Scores.hm(it.toInt()) },
                    line("Resting heart rate", mean(week) { it.restingHr }, mean(before) { it.restingHr }) { "${it.roundToInt()} bpm" },
                    "Active minutes: ${t.activeMinWeek}",
                    "Training: ${t.status.lowercase()}",
                ).joinToString("\n")
            }
            5 -> x.habits.filter { it.points < 80 }.sortedBy { it.points }.take(3).let { l ->
                when {
                    x.habits.isEmpty() -> "Wear the watch for a few more days first."
                    l.isEmpty() -> "Nothing stands out. Keep going like this."
                    else -> "In this order:\n" + l.joinToString("\n") { "${it.name}: ${it.value}. ${it.explain}" }
                }
            }
            6 -> x.today.stress?.let { s ->
                "Your heart rate while sitting still says ${HeartMath.stressWord(s).lowercase()} today (%.1f of 3). ".format(s) +
                    (if (s >= 1.5) "Try two minutes of slow breathing, and see whether coffee, a heavy meal or little sleep explains it." else "Nothing unusual.") +
                    when (x.hrv.state) {
                        MarkState.LEARNING -> " The watch can't measure heart-rate variability, so take this as a hint. The morning check with your phone can."
                        MarkState.LOW -> " Your heart-rate variability of the last 7 days is lower than usual too, which fits with stress or too little rest."
                        else -> " Your heart-rate variability of the last 7 days is ${if (x.hrv.state == MarkState.HIGH) "higher than usual" else "normal for you"}, so your body copes well."
                    }
            } ?: "There are not enough heart-rate samples at rest today."
            8 -> x.signs.let { s ->
                if (s.level == null) "${s.why} (${s.nights} of ${Baseline.MIN} nights so far.)" else buildString {
                    append(s.level.word).append(". ").append(s.reasons.joinToString(". ") { it.trimEnd('.') }).append(". ")
                    if (x.causes.isNotEmpty()) append("This can do the same: ${x.causes.joinToString(", ") { it.replaceFirstChar(Char::lowercase) }}. ")
                    append("Most signs are not an illness, and without signs you can still be ill. If you feel unwell, trust that more than the watch.")
                }
            }
            9 -> with(x.walking) {
                if (walks.isEmpty()) "No walk of ${Walks.SHORTEST} minutes or more so far. Start one on the watch or on the Walking page, then the app also sees your pace and heart rate." else buildString {
                    append("In the last 7 days you walked ${Scores.hm(week.minutes)} on ${week.days} ${if (week.days == 1) "day" else "days"}, about %.1f km. ".format(week.meters / 1000.0))
                    append("${week.brisk} minutes were brisk; ${Walking.GOAL} a week is what doctors advise. ")
                    if (last?.pulse != null && usual != null) append("On your latest measured walk your heart beat ${last.pulse} times a minute at your usual pace, ${odd?.let { "${abs(it)} ${if (it > 0) "more" else "less"} than usual" } ?: "as usual"}. ")
                    trend?.let { append(if (it <= -4) "That is ${-it} fewer than one to three months ago: you got fitter. " else if (it >= 4) "That is $it more than one to three months ago. " else "Over the last months it stayed the same. ") }
                    append(advice)
                }
            }
            10 -> x.burn?.let { b ->
                buildString {
                    append("So far today about %,d kcal, or ${b.average} an hour. ".format(b.soFar))
                    append("${b.moved} of them came from walking and sport. ")
                    append("Asleep you burn about ${b.sleeping} an hour, awake without walking ${b.quiet}, and walking at your usual pace ${b.walking}. ")
                    append("If the rest of the day is like usual, it will be about %,d by midnight.".format(b.expected))
                }
            } ?: "For that the app needs your age, sex, height and weight. Fill them in under \"About you\"."
            else -> {
                val a = x.days.takeLast(14).mapNotNull { it.restingHr }
                val b = x.days.dropLast(14).takeLast(28).mapNotNull { it.restingHr }
                buildString {
                    if (a.size >= 5 && b.size >= 5) {
                        val d = (a.average() - b.average()).roundToInt()
                        append(if (d <= -2) "Yes, it looks like it: your resting heart rate is ${-d} bpm lower than in the weeks before. " else if (d >= 2) "Your resting heart rate is $d bpm higher than in the weeks before, so not at the moment. " else "Your resting heart rate is the same as in the weeks before. ")
                    } else append("That takes about three weeks of wearing the watch to tell. ")
                    x.walking.trend?.let { d -> append(if (abs(d) < 4) "At your usual walking pace it beats as fast as one to three months ago. " else "At your usual walking pace it beats ${abs(d)} times a minute ${if (d < 0) "less" else "more"} than one to three months ago. ") }
                    x.fitness?.let { append("Your VO₂max is ${if (it.measured != null) "" else "estimated at "}${it.vo2max.roundToInt()}${if (it.measured != null) " from your walk test" else ""}, which is typical for the age of ${it.fitnessAge}.") }
                }
            }
        }
    }
}

/** What the trends page can show. */
enum class Metric(val label: String, val unit: String, /** 1 more is better, -1 less is better, 0 neither */ val better: Int, private val pick: (DayFacts) -> Number?) {
    STEPS("Steps", "", 1, { it.steps.takeIf { v -> v > 0 } }),
    DISTANCE("Distance", "km", 1, { it.meters.takeIf { v -> v > 0 }?.div(1000.0) }),
    WALKING("Walking", "min", 1, { it.walkMin.takeIf { _ -> it.burn != null || it.walkMin > 0 } }),
    WALK_HR("Heart rate at walking pace", "bpm", -1, { it.walkHr }),
    WALK_DROP("Heart rate drop after a walk", "bpm", 1, { it.walkDrop }),
    PER_STEP("Heart rate per 1,000 steps", "bpm", -1, { it.perStep }),
    BURN("Calories burned", "kcal", 0, { it.burn?.takeIf { _ -> (it.worn ?: 100) >= Wear.ENOUGH } }),
    CALORIES("Active calories, from the watch", "kcal", 1, { it.kcal.takeIf { v -> v > 0 } }),
    ACTIVE("Active minutes", "min", 1, { it.activeMin.takeIf { _ -> it.hrAvg != null } }),
    STILL("Longest time without steps", "", -1, { it.stillMax }),
    EFFORT("Effort", "", 0, { it.effort.takeIf { _ -> it.hrAvg != null } }),
    READINESS("Readiness", "", 1, { it.readiness }),
    SLEEP("Sleep", "h", 1, { it.sleepMin?.div(60.0) }),
    SLEEP_SCORE("Sleep score", "", 1, { it.sleepScore }),
    REGULAR("Regular sleep", "of 100", 1, { it.sri }),
    RESTING("Resting heart rate", "bpm", -1, { it.restingHr }),
    NIGHT("Heart rate at night", "bpm", -1, { it.night ?: it.nightHr }),
    HRV("Heart-rate variability", "ms", 1, { it.hrv }),
    DIP("Heart rate drop at night", "%", 1, { it.dip }),
    HEART("Average heart rate", "bpm", 0, { it.hrAvg }),
    STRESS("Stress", "", -1, { it.stress }),
    OXYGEN("Blood oxygen", "%", 1, { it.spo2 }),
    BREATHS("Breathing rate", "a minute", 0, { it.breaths }),
    CUFF("Blood pressure, cuff (upper)", "mmHg", -1, { null }),
    PRESSURE("Blood pressure, watch (upper)", "mmHg", -1, { it.sys }),
    WORN("Watch worn", "h", 0, { it.worn?.times(0.24) }),
    WEIGHT("Weight", "kg", 0, { null }),
    WATER("Water", "l", 1, { null }),
    EATEN("Calories eaten", "kcal", 0, { null }),
    MOOD("Mood", "of 5", 1, { null });

    fun series(x: Insights, logs: Logs): List<Pair<LocalDate, Double>> {
        fun daily(kind: LogKind, f: (List<com.corewatch.companion.data.LogEntry>) -> Double) =
            logs.of(kind).groupBy { it.time.toDay(x.zone) }.toSortedMap().map { (d, l) -> d to f(l) }
        return when (this) {
            WEIGHT -> daily(LogKind.WEIGHT) { it.last().value }
            WATER -> daily(LogKind.WATER) { l -> l.sumOf { it.value } / 1000 }
            EATEN -> daily(LogKind.FOOD) { l -> l.sumOf { it.value } }
            MOOD -> daily(LogKind.MOOD) { it.last().value }
            CUFF -> daily(LogKind.CUFF) { l -> l.map { it.value }.average() }
            // Today isn't over, so its value says nothing about the whole day.
            WORN, BURN, PER_STEP -> x.days.filter { it.date < x.date }.mapNotNull { d -> pick(d)?.let { d.date to it.toDouble() } }
            else -> x.days.mapNotNull { d -> pick(d)?.let { d.date to it.toDouble() } }
        }
    }

    fun format(v: Double): String = when (this) {
        SLEEP -> Scores.hm((v * 60).roundToInt())
        STILL -> Scores.hm(v.roundToInt())
        DISTANCE, WATER -> "%.1f".format(v)
        EFFORT, STRESS, WEIGHT, MOOD, WORN, PER_STEP, BREATHS -> "%.1f".format(v)
        else -> "%,d".format(v.roundToInt())
    }

    fun withUnit(v: Double) = format(v) + if (unit.isEmpty() || this == SLEEP) "" else " $unit"
}

/** One metric over a period, next to the period before it. */
class Trend(val points: List<Pair<LocalDate, Double>>, val average: Double?, val before: Double?, val high: Pair<LocalDate, Double>?, val low: Pair<LocalDate, Double>?) {
    val change: Double? get() = if (average != null && before != null && before != 0.0) (average - before) / before * 100 else null

    companion object {
        /** The last [length] days up to [today]. The period before needs a few days of its own to be compared with. */
        fun of(series: List<Pair<LocalDate, Double>>, today: LocalDate, length: Int): Trend {
            val from = today.minusDays(length - 1L)
            val p = series.filter { it.first in from..today }
            val b = series.filter { it.first < from && it.first >= from.minusDays(length.toLong()) }
            return Trend(
                p, p.takeIf { it.isNotEmpty() }?.map { it.second }?.average(), b.takeIf { it.size >= minOf(3, length) }?.map { it.second }?.average(),
                p.maxByOrNull { it.second }, p.minByOrNull { it.second },
            )
        }
    }
}

/** Heart rate during one workout. */
class WorkoutDetail(val samples: List<Pair<Long, Double>>, val zones: List<Int>, val load: Double, val effect: Double) {
    companion object {
        /** [w] should come from [Walks.real], or hours of sitting count as part of a forgotten walk. */
        fun of(w: Reading, data: Readings, rest: Int, body: Body): WorkoutDetail {
            val end = w.endTime ?: (w.time + (w.value * 60_000).toLong())
            val inside = data.of(ReadingType.HEART_RATE).filter { it.time in w.time..end }.map { it.time to it.value }
            val spans = HeartMath.spans(inside).map { s -> HrSpan(s.time, s.bpm, s.minutes.coerceAtMost((end - s.time) / 60_000.0)) }
            // Without samples of its own the workout's average still gives a fair load.
            val load = if (inside.size >= 3) spans.sumOf { HeartMath.load(it, rest, body) }
            else w.workout?.avgHr?.takeIf { it > 0 }?.let { HeartMath.load(HrSpan(w.time, it.toDouble(), w.value), rest, body) } ?: 0.0
            // No recovery after the end: the watch goes back to one sample in 10 minutes, so there is hardly ever one to compare.
            return WorkoutDetail(inside, HeartMath.zoneMinutes(spans, rest, body.maxHr), load, HeartMath.trainingEffect(load))
        }
    }
}
