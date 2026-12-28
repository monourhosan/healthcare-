package com.corewatch.companion.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import com.corewatch.companion.insights.LongView
import com.corewatch.companion.insights.Moment
import com.corewatch.companion.insights.Moments
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corewatch.companion.AppViewModel
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.insights.Baseline
import com.corewatch.companion.insights.DayFacts
import com.corewatch.companion.insights.DayFactsBuilder
import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.insights.Energy
import com.corewatch.companion.insights.EnergyCheck
import com.corewatch.companion.insights.WeekTarget
import com.corewatch.companion.insights.HeartMath
import com.corewatch.companion.insights.Insights
import com.corewatch.companion.insights.Part
import com.corewatch.companion.insights.Scores
import com.corewatch.companion.insights.Sex
import com.corewatch.companion.insights.SignLevel
import com.corewatch.companion.insights.Wear
import com.corewatch.companion.sleep.Profile
import com.corewatch.companion.sleep.SleepAnalysis
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

// What the body is up to: readiness, energy, stress, vitals, movement, load, fitness and the plan for tonight.

internal val shortDay: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
internal fun LocalDate.letter(): String = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

internal fun Insights.midnight(): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

@Composable
internal fun NotMedical() = Dim("An estimate from a wrist watch, for your own interest. It can't find or rule out an illness.")

/** Bars for the last 7 days of one value. */
@Composable
internal fun WeekBars(x: Insights, title: String, color: androidx.compose.ui.graphics.Color, goal: Double? = null, format: (Double) -> String, pick: (DayFacts) -> Double?) {
    val dates = (6 downTo 0).map { x.date.minusDays(it.toLong()) }
    val by = remember(x) { x.days.associateBy { it.date } }
    val values = remember(x) { dates.map { d -> by[d]?.let(pick) } }
    if (values.all { it == null || it == 0.0 }) return
    SectionCard {
        Title(title)
        BarChart(values, color, "Last 7 days. Touch a bar to see its value.", { i -> "${dates[i].format(shortDay)}: ${values[i]?.let(format) ?: "no data"}" }, { dates[it].letter() }, y = { "%,.0f".format(it) }, goal = goal)
    }
}

// ---------------------------------------------------------------- readiness

@Composable
internal fun ReadinessPage(x: Insights, open: (String) -> Unit) {
    val r = x.readiness
    SectionCard {
        if (r == null) {
            Title("No readiness for today")
            Text("It is worked out from the night that ended this morning. Wear the watch while you sleep, and let it sync in the morning.")
        } else {
            Text("Today", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(r.word, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text("${r.score} of 100", fontWeight = FontWeight.SemiBold)
            Text(x.focus.text)
            r.pull?.let { SummaryRow(if (it.points >= 75) "Lifts it most" else "Lowers it most", it.name) }
            if (r.held) Dim("The number alone would allow more, but ${if (x.restMode.on) "you are in rest mode" else if ((x.signs.level ?: SignLevel.NONE) != SignLevel.NONE) "this morning's body signs come first" else "this week was already much harder than usual"}.")
            Dim(if (r.nights >= Baseline.TRUSTED) "Based on last night and your ${r.nights} nights before it." else "Based on last night and only ${r.nights} earlier ${if (r.nights == 1) "night" else "nights"}. From ${Baseline.TRUSTED} nights on it is surer.")
        }
    }
    if ((x.signs.level ?: SignLevel.NONE) != SignLevel.NONE) OutlinedButton(onClick = { open("signs") }) { Text("See your body signs") }
    if (r != null) SectionCard {
        Title("What it is made of")
        r.parts.forEachIndexed { i, p -> if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant); BarRow(p.name, p.value, p.points / 100f, scoreTint(p.points), p.explain) }
    }
    WeekBars(x, "Readiness by day", EnergyBlue, format = { "%.0f".format(it) }) { it.readiness?.toDouble() }
    OutlinedButton(onClick = { open("plan") }) { Text("Plan tonight's sleep") }
    Dim("Google and Garmin call this readiness, WHOOP recovery and Samsung energy score. They also use heart-rate variability. This watch can't measure it, but the morning check with your phone can: after ${Baseline.MIN} mornings it counts here too.")
    if (r == null || r.parts.none { it.name == "Heart-rate variability" }) TextButton(onClick = { open("check") }) { Text("Morning check") }
    NotMedical()
}

// ---------------------------------------------------------------- load, zones, training status

@Composable
internal fun LoadPage(x: Insights) {
    val t = x.training
    SectionCard {
        Text("Effort today", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BigValue("%.1f".format(x.today.effort), "of 21 · ${HeartMath.effortWord(x.today.effort)}", MaterialTheme.colorScheme.onSurface)
        Text("A good range for today is ${x.focus.effort.start.toInt()} to ${x.focus.effort.endInclusive.toInt()}.")
        Dim("Effort adds up every minute in which your heart works clearly harder than at rest. Every further point is harder to get.")
    }
    SectionCard {
        Text("Training status", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(t.status, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(t.explain)
        SummaryRow("Load, last 7 days", "%.0f".format(t.week))
        t.usual?.let { SummaryRow("Your usual week", "%.0f".format(it)) }
        t.target?.let { SummaryRow("Good range for a week", "%.0f to %.0f".format(it.start, it.endInclusive)) }
        SummaryRow("Recovery time left", if (t.recoveryHours == 0) "none" else "${t.recoveryHours} h")
    }
    SectionCard {
        val w = x.week
        BarRow("Active minutes, last 7 days", "${w.done} of ${w.goal}", w.done / w.goal.toFloat(), ActivityOrange)
        Text(
            when {
                x.restMode.on -> "Your goal waits until rest mode is over."
                w.done >= WeekTarget.TOP -> "That is more than the 150 to 300 minutes a week that the WHO advises. Keep it up as long as it feels good."
                w.done >= WeekTarget.ADVISED -> "You are in the range that the WHO advises, 150 to 300 a week."
                w.missing == 0 -> "Goal reached. It grows with you until 150, the amount that the WHO advises."
                w.goal < WeekTarget.ADVISED -> "${w.missing} more to go. Your goal is a little more than your usual week of ${w.usual}, and grows with you until 150."
                else -> "${w.missing} more to go. The WHO advises 150 to 300 a week."
            },
        )
        Dim("A minute counts when your heart works clearly harder than at rest. A vigorous one counts double.")
    }
    SectionCard {
        Title("Heart-rate zones today")
        val starts = HeartMath.zoneStarts(x.rest, x.maxHr)
        val most = x.today.zones.max().coerceAtLeast(1)
        x.today.zones.indices.reversed().forEach { i ->
            val range = if (i == 3) "from ${starts[i]} bpm" else "${starts[i]} to ${starts[i + 1] - 1} bpm"
            BarRow(HeartMath.ZONE_NAMES[i], "${x.today.zones[i]} min", x.today.zones[i] / most.toFloat(), ZoneTints[i], range)
        }
        Dim("From your resting rate of ${x.rest} and highest rate of ${x.maxHr} bpm. Outside workouts the watch measures only every 10 minutes, so short efforts can be missed.")
    }
    WeekBars(x, "Effort by day", ActivityOrange, format = { "%.1f of 21".format(it) }) { it.effort }
}

// ---------------------------------------------------------------- movement

@Composable
internal fun MovePage(x: Insights, stepGoal: Int, onGoal: (Int) -> Unit) {
    val times = rememberTimes()
    fun hour(h: Int) = times.clock(x.midnight() + h * 3_600_000L).replace(":00", "")
    SectionCard {
        Text("Steps today", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BigValue("%,d".format(x.today.steps), "of %,d".format(stepGoal), MaterialTheme.colorScheme.onSurface)
        SummaryRow("Distance", "%.2f km".format(x.today.meters / 1000.0))
        x.burn?.let { SummaryRow("Calories burned so far", "%,d kcal".format(it.soFar)) }
        SummaryRow("Active hours", "${x.today.activeHours} of 12")
        x.today.stillMax?.let { SummaryRow("Longest time without steps", Scores.hm(it)) }
        if ((x.today.stillMax ?: 0) >= 120) Dim("Two minutes on your feet every hour are enough to break up long sitting.")
    }
    if (x.hourlySteps.any { it > 0 }) SectionCard {
        Title("Hour by hour")
        BarChart(
            x.hourlySteps.map { it.toDouble() }, ActivityOrange, "Steps in each hour. 250 make it an active hour.", { h -> "${hour(h)} to ${hour(h + 1)}: %,d steps".format(x.hourlySteps[h]) },
            { h -> if (h % 6 == 0) hour(h) else null }, goal = DayFacts.HOUR_STEPS.toDouble(),
        )
    }
    GoalCard("Daily step goal", "%,d".format(stepGoal), "steps", { onGoal(stepGoal - 1000) }, { onGoal(stepGoal + 1000) }, null)
    val usual = x.days.dropLast(1).takeLast(14).map { it.steps }.filter { it > 0 }
    if (usual.size >= 7) {
        // Garmin's auto goal: a little above what is normal for this person.
        val auto = ((usual.average() * 1.1) / 500).roundToInt() * 500
        if (auto != stepGoal && auto >= 2000) TextButton(onClick = { onGoal(auto) }) { Text("Set a goal that fits you: %,d".format(auto)) }
        Dim("Your average of the last ${usual.size} days is %,d. A goal about 10%% above that is within reach and still makes a difference.".format(usual.average().toInt()))
    }
    WeekBars(x, "Steps by day", ActivityOrange, stepGoal.toDouble(), { "%,.0f steps".format(it) }) { it.steps.toDouble() }
}

// ---------------------------------------------------------------- energy and stress

/** Today's energy, dotted from now until bedtime. */
@Composable
internal fun EnergyChart(x: Insights, title: String, height: androidx.compose.ui.unit.Dp = 170.dp) {
    val times = rememberTimes()
    val start = x.midnight()
    val e = x.energy
    TimeChart(
        e.past.map { it.time to it.level }, EnergyBlue, start, maxOf(start + DayFactsBuilder.DAY_MS, e.ahead.lastOrNull()?.time ?: 0L), title,
        { "${times.clock(it.first)}: ${it.second.roundToInt()}" + if (it.first > x.now) " expected" else "" }, dayAxis(start), lo = 0.0, hi = 100.0, shade = asleep(x), height = height, ahead = e.ahead.map { it.time to it.level },
    )
}

/** "Highest around 3:30 PM, low from about 10:30 PM", or null while the day hasn't begun. */
internal fun energyWords(x: Insights, times: Times): String? {
    val high = x.energy.high ?: return null
    // To the half hour: the model isn't more exact than that.
    fun about(t: Long) = times.clock((t + 15 * 60_000L) / (30 * 60_000L) * (30 * 60_000L))
    val low = x.energy.lowFrom?.let { ", low from about ${about(it)}" } ?: ""
    return (if (high.time > x.now) "Highest around ${about(high.time)}" else "Its high was around ${about(high.time)}") + low + "."
}

@Composable
internal fun EnergyPage(vm: AppViewModel, x: Insights, open: (String) -> Unit) {
    val times = rememberTimes()
    val now = x.energy.now
    SectionCard {
        Text("Energy now", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BigValue(now?.level?.roundToInt()?.toString() ?: "--", "of 100 · ${now?.let { Energy.word(it.level) } ?: ""}", MaterialTheme.colorScheme.onSurface)
        energyWords(x, times)?.let { Text(it) }
        if (x.energy.guessed) Dim("Last night wasn't recorded, so the app counts on your usual sleep.")
    }
    if (x.energy.past.size > 1) SectionCard {
        Title("Today")
        EnergyChart(x, "Shaded: asleep. Dotted: expected until bedtime.")
    }
    FeelingCard(vm, x)
    SectionCard {
        Title("How it works")
        Text("The need for sleep grows from the moment you get up, and your body clock lifts you in the afternoon and lets go in the evening. Sleep makes up for it: a short night leaves you lower all day. Long or hard walks cost some energy too.")
        Dim("The numbers come from a study that compared 8,040 ratings of pilots and cabin crew with such a model (Ingre 2014). The clock is set by the middle of your own sleep. Coffee, stress and illness aren't in it.")
        TextButton(onClick = { open("rhythm") }) { Text("Your day: light, coffee and sleep") }
    }
}

/** Asks now and then how the user feels, and says after enough answers whether the forecast fits. */
@Composable
private fun FeelingCard(vm: AppViewModel, x: Insights) {
    val logs by vm.logs.data.collectAsStateWithLifecycle()
    val check = remember(logs) { EnergyCheck.of(logs) }
    val now = rememberNow()
    val last = logs.latest(LogKind.FEELING)?.takeIf { now - it.time < 60 * 60_000L }
    SectionCard {
        Title("How do you feel now?")
        Choices((1..5).toList(), last?.value?.toInt(), { EnergyCheck.WORDS[it - 1] }) { v ->
            // A second tap within the hour is a correction.
            vm.logs.add(LogEntry(LogKind.FEELING, last?.time ?: System.currentTimeMillis(), v.toDouble(), extra = last?.extra ?: x.energy.now?.level?.roundToInt()?.toString(), id = last?.id ?: java.util.UUID.randomUUID().toString()))
        }
        if (check.fits == null) Learning(check.answers, EnergyCheck.NEEDED, "answers", "Then you see here whether the forecast fits you. Answer at different times of the day.")
        else Text(
            if (check.fits == true) "The forecast fits you: when it was high you mostly felt awake, when it was low you felt tired."
            else "The forecast doesn't fit you well: how you felt had little to do with it. Trust yourself more than this curve.",
        )
    }
}

/** Stretches of sleep in today's energy curve. */
internal fun asleep(x: Insights): List<LongRange> {
    val out = mutableListOf<LongRange>()
    var from: Long? = null
    x.energy.past.forEach { p -> if (p.asleep && from == null) from = p.time; if (!p.asleep) from?.let { out += it..p.time; from = null } }
    from?.let { out += it..x.energy.past.last().time }
    return out
}

@Composable
internal fun StressPage(vm: AppViewModel, x: Insights, open: (String) -> Unit) {
    val times = rememberTimes()
    val logs by vm.logs.data.collectAsStateWithLifecycle()
    val s = x.today.stress ?: x.stressToday.takeIf { it.isNotEmpty() }?.map { it.second }?.average()
    val start = x.midnight()
    SectionCard {
        Text("Today on average", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BigValue(s?.let { "%.1f".format(it) } ?: "--", s?.let { "of 3 · ${HeartMath.stressWord(it)}" } ?: "", MaterialTheme.colorScheme.onSurface)
        if (s == null) Text("There are no samples yet from today while you were awake and sitting still.")
    }
    if (x.stressToday.size >= 2) SectionCard {
        Title("Through the day")
        TimeChart(
            x.stressToday, BodyPurple, start, start + DayFactsBuilder.DAY_MS, "Only moments at rest. Touch the chart to read a value.",
            { "${times.clock(it.first)}: %.1f, ${HeartMath.stressWord(it.second).lowercase()}".format(it.second) }, dayAxis(start), y = { "%.0f".format(it) }, lo = 0.0, hi = 3.0, dots = true,
        )
        val n = x.stressToday.size.toFloat()
        val groups = x.stressToday.groupingBy { HeartMath.stressWord(it.second) }.eachCount()
        listOf("High", "Medium", "Low", "Calm").forEach { w -> val c = groups[w] ?: 0; BarRow(w, "${(c / n * 100).roundToInt()}%", c / n, BodyPurple) }
    }
    val answered = logs.of(LogKind.MOMENT)
    x.moments.lastOrNull { m -> answered.none { it.time == m.from } && x.now - m.to < 3 * DayFactsBuilder.DAY_MS }?.let { MomentCard(vm, it) }
    if (answered.isNotEmpty()) SectionCard {
        Title("What was behind it")
        val mostly = remember(logs) { Moments.mostly(logs) }
        val known = remember(logs) { Moments.known(logs).size }
        if (mostly != null) Text("Your fast moments are mostly this: ${mostly.first.lowercase()} (${mostly.second} of ${mostly.third}).")
        else if (known < Moments.ANSWERS) Learning(known, Moments.ANSWERS, "answers", "Then the app can say what is behind most of them.")
        else Text("There is no single thing behind most of them.")
        answered.takeLast(5).asReversed().forEach { e -> EntryRow(e.text, times.at(e.time, x.now), "+${e.value.roundToInt()} bpm") { vm.logs.remove(e.id) } }
    }
    SectionCard {
        Title("Calm down in two minutes")
        Text("Slow breathing brings the heart rate down for most people.")
        Button(onClick = { open("breathe") }) { Text("Breathing exercises") }
    }
    Dim("Worked out from how far your heart rate is above rest while you hardly move. Coffee, a meal, heat or a cold raise it too. The big apps also use heart-rate variability, which this watch can't measure.")
    NotMedical()
}

/** Asks what was behind a stretch with a fast heart. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MomentCard(vm: AppViewModel, m: Moment) {
    val times = rememberTimes()
    SectionCard {
        CardTitle(Icons.Filled.Favorite, HeartRed, "What was it?")
        Text("${times.at(m.from, rememberNow())} to ${times.clock(m.to)}: ${m.above} beats a minute above usual, while you were sitting or standing still.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (Moments.CAUSES + Moments.UNKNOWN).forEach { c -> OutlinedButton(onClick = { vm.logs.add(Moments.answer(m, c)) }) { Text(c) } }
        }
        Dim("After a while the app can say what is behind most of these moments.")
    }
}

// ---------------------------------------------------------------- vitals and fitness

@Composable
internal fun VitalsPage(vm: AppViewModel, x: Insights) {
    val out = x.vitals.count { it.stands }
    val data by vm.repo.data.collectAsStateWithLifecycle()
    SectionCard {
        Title(if (x.vitals.isEmpty()) "No recent readings" else if (x.vitals.none { it.inRange != null }) "Still learning" else if (out == 0) "All in your usual range" else "$out outside your usual range")
        Text(
            when {
                x.vitals.isEmpty() -> "Wear the watch for a day and a night."
                out >= 2 -> "Several at once can mean that you are getting ill, that you trained hard, or that you slept badly. Take it easy and see how you feel."
                out == 1 -> "One value alone is often nothing. Look at it again tomorrow."
                else -> "Your newest values, next to what is normal for you over the last four weeks."
            },
        )
    }
    if (x.vitals.isNotEmpty()) SectionCard {
        x.vitals.forEachIndexed { i, v ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            fun f(d: Double) = if (v.unit == "h") Scores.hm((d * 60).roundToInt()) else "%.0f %s".format(d, v.unit)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(v.name)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (v.inRange.takeIf { v.calibrated }) { null -> {} ; else -> { Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(if (v.inRange == true) GoodGreen else FairAmber)); Spacer(Modifier.width(6.dp)) } }
                        Dim(v.status + (v.usual?.let { " (${if (v.unit == "h") f(it.start) else "%.0f".format(it.start)} to ${f(it.endInclusive)}), from ${v.days} days" } ?: ""))
                    }
                    if (!v.calibrated) Dim("Not calibrated: only a hint")
                }
                Text(f(v.value), Modifier.padding(start = 12.dp), fontWeight = FontWeight.SemiBold)
            }
        }
    }
    val pace = remember(data) {
        // In a workout the watch measures the heart rate every minute.
        val sport = data.of(ReadingType.EXERCISE).map { it.time..(it.endTime ?: it.time) }
        listOf("Heart rate, outside workouts" to ReadingType.HEART_RATE, "Blood oxygen" to ReadingType.SPO2, "Blood pressure" to ReadingType.BLOOD_PRESSURE)
            .mapNotNull { (n, type) -> Wear.pace(data.of(type).takeLast(600).map { it.time }.filter { t -> sport.none { t in it } })?.let { n to it } }
    }
    if (pace.isNotEmpty()) SectionCard {
        Title("How often the watch measures")
        pace.forEach { (n, min) -> SummaryRow(n, if (min < 60) "every $min min" else "every ${Scores.hm(min)}") }
    }
    Dim("The app needs ${Baseline.MIN} earlier days before it knows your usual range. Days with the watch mostly off, and days in rest mode, are left out. Without a cuff to compare with, blood pressure from a wrist can be far off, so it never counts here. The breathing rate comes from the morning check with your phone. Skin temperature is missing, because neither the watch nor the phone has a sensor for it.")
    NotMedical()
}

@Composable
internal fun FitnessPage(x: Insights, open: (String) -> Unit) {
    val f = x.fitness
    val b = x.goals.body
    SectionCard {
        if (f != null) {
            Text("Fitness age", color = MaterialTheme.colorScheme.onSurfaceVariant)
            BigValue("${f.fitnessAge}", if (b.age > 0) "you are ${b.age}" else "", MaterialTheme.colorScheme.onSurface)
            SummaryRow(if (f.measured != null) "VO₂max, from your walk test" else "VO₂max, estimated", "${f.vo2max.roundToInt()} ml/kg/min")
            f.rest?.let { SummaryRow("Resting heart rate", "$it bpm") }
            Dim("The age at which your VO₂max is typical for ${if (b.sex == Sex.FEMALE) "women" else "men"}. " + if (f.measured != null) "Measured on ${f.measured.format(shortDay)}. The test counts for three months." else "Estimated without an exercise test from age, BMI, resting heart rate and activity, so it can be off by 10 to 15%.")
            TextButton(onClick = { open("walktest") }) { Text(if (f.measured != null) "Your walk tests" else "Measure it with a walk test") }
        } else if (b.age == 0 || b.sex == Sex.UNSET || b.bmi == null) {
            Title("Your details are missing")
            Text("Fitness age and VO₂max need your age, sex, height and weight. The app doesn't send them anywhere.")
            Button(onClick = { open("profile") }) { Text("Add details") }
        } else {
            Title("Not enough data yet")
            Text("Wear the watch for three days, also at rest.")
        }
    }
    if (x.habits.isNotEmpty()) SectionCard {
        Title("Habits for a long healthy life")
        Dim("Averages of the last 30 days" + if (x.longView.days >= LongView.ENOUGH) ", and of the months before." else ".")
        x.habits.forEach { HabitBar(it, x.longView) }
        if (x.longView.days < LongView.ENOUGH) Learning(x.longView.days, LongView.ENOUGH, "days", "It needs ${LongView.ENOUGH} days that are older than a month. Then you see here whether each habit got better or worse.")
        else x.longView.vo2max?.let { then -> f?.let { SummaryRow("VO₂max in the months before", "${then.roundToInt()}, now ${it.vo2max.roundToInt()}") } }
        if (x.habits.any { it.name == "Strength training" && it.points < 60 }) TextButton(onClick = { open("guided") }) { Text("Guided strength workouts, no equipment") }
    }
    WeekBars(x, "Resting heart rate by day", HeartRed, format = { "%.0f bpm".format(it) }) { it.restingHr?.toDouble() }
    NotMedical()
}

@Composable
private fun HabitBar(p: Part, long: LongView) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    BarRow(p.name, p.value, p.points / 100f, scoreTint(p.points), p.explain)
    long.before(p)?.let { b ->
        val (icon, word, tint) = when (long.way(p, b)) {
            LongView.Way.BETTER -> Triple(Icons.AutoMirrored.Filled.TrendingUp, "Better", FoodGreen)
            LongView.Way.WORSE -> Triple(Icons.AutoMirrored.Filled.TrendingDown, "Less good", FairAmber)
            LongView.Way.SAME -> Triple(Icons.AutoMirrored.Filled.TrendingFlat, "About the same", Color.Gray)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, Modifier.size(18.dp), tint = ink(tint))
            Text("$word. In the months before: ${b.value}", fontSize = 13.sp)
        }
    }
}

// ---------------------------------------------------------------- tonight

@Composable
internal fun PlanPage(vm: AppViewModel, x: Insights, open: (String) -> Unit) {
    val p = x.sleepPlan
    val s by vm.reminders.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    SectionCard {
        Text("Be asleep by", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(SleepAnalysis.clockOfMinutes(p.bedMinute), fontSize = 44.sp, fontWeight = FontWeight.Bold)
        val left = x.sleepLeft
        Text(
            if (left != null) "That time has passed. If you fall asleep now, you still get ${Scores.hm(left)} before you get up at ${SleepAnalysis.clockOfMinutes(p.wakeMinute)}."
            else "That gives you ${Scores.hm(p.needMin)} before you get up at ${SleepAnalysis.clockOfMinutes(p.wakeMinute)}.",
        )
        val early = p.earlier ?: 0
        if (early >= 45) Text("That is ${Scores.hm(early)} earlier than you usually fall asleep. Go there in small steps, 15 to 30 minutes earlier each night: sleep rarely comes at once.")
        val usual = x.usualNight
        if (!s.wakeFixed && usual != null) Dim("You usually get up around ${SleepAnalysis.clockOfMinutes(usual.wake)}, so the app counts on that.")
        OutlinedButton(onClick = { picking = true }) { Text("Change the time I get up") }
        if (s.wakeFixed && usual != null) TextButton(onClick = { vm.setReminders(s.copy(wakeFixed = false)) }) { Text("Go by my usual time, ${SleepAnalysis.clockOfMinutes(usual.wake)}") }
        TextButton(onClick = { open("rhythm") }) { Text("Your day: light, coffee and sleep") }
    }
    SectionCard {
        Title("What you need tonight")
        SummaryRow("Your sleep goal", Scores.hm(p.goalMin))
        if (p.debtMin > 0) SummaryRow("To catch up on this week", "+${p.debtMin} min")
        if (p.effortMin > 0) SummaryRow("After a hard day", "+${p.effortMin} min")
        if (p.napMin > 0) SummaryRow("You had a nap", "−${p.napMin} min")
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SummaryRow("Together", Scores.hm(p.needMin))
        Dim(if (p.weekDebtMin < 30) "You have hardly missed any sleep in the last 7 days." else "Over the last 7 days you slept ${Scores.hm(p.weekDebtMin)} less than your goal. It is best made up in small steps, not in one long night.")
    }
    SectionCard {
        SwitchRow("Remind me to wind down", "An hour before you should be asleep.", s.bedtime) { vm.setReminders(s.copy(bedtime = it)) }
    }
    WeekBars(x, "Sleep by night", SleepPurple, x.goals.sleepMin / 60.0, { Scores.hm((it * 60).roundToInt()) }) { it.sleepMin?.div(60.0) }
    if (picking) TimeDialog("I get up at", p.wakeMinute, { picking = false }) { vm.setReminders(s.copy(wakeMinute = it, wakeFixed = true)); picking = false }
}

// ---------------------------------------------------------------- about you

@Composable
internal fun AboutYouPage(vm: AppViewModel) {
    val g by vm.goals.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    val b = g.body
    SectionCard {
        SummaryRow("Age", if (b.age > 0) "${b.age}" else "--")
        SummaryRow("Sex", when (b.sex) { Sex.MALE -> "Male"; Sex.FEMALE -> "Female"; else -> "--" })
        SummaryRow("Height", if (b.heightCm > 0) "%.0f cm".format(b.heightCm) else "--")
        SummaryRow("Weight", if (b.weightKg > 0) "%.1f kg".format(b.weightKg) else "--")
        b.bmi?.let { SummaryRow("BMI", "%.1f".format(it)) }
        b.restKcal?.let { SummaryRow("Calories a day at rest", "%,d kcal".format(it)) }
        SummaryRow("Highest heart rate", "${b.maxHr} bpm" + if (b.ownMaxHr == 0) " (from your age)" else "")
        Button(onClick = { editing = true }) { Text("Edit") }
    }
    Dim("The formulas for zones, calories, VO₂max and fitness age were made for men and women separately, that's why the app asks. It doesn't send them anywhere.")
    if (editing) AboutYouDialog(vm) { editing = false }
}

@Composable
internal fun AboutYouDialog(vm: AppViewModel, onDone: () -> Unit) {
    val b = vm.goals.value.body
    var age by remember { mutableStateOf(if (b.age > 0) "${b.age}" else "") }
    var sex by remember { mutableStateOf(b.sex) }
    var height by remember { mutableStateOf(if (b.heightCm > 0) "%.0f".format(b.heightCm) else "") }
    var weight by remember { mutableStateOf(if (b.weightKg > 0) "%.1f".format(b.weightKg) else "") }
    var max by remember { mutableStateOf(if (b.ownMaxHr > 0) "${b.ownMaxHr}" else "") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("About you") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choices(listOf(Sex.FEMALE, Sex.MALE), sex, { if (it == Sex.MALE) "Male" else "Female" }) { sex = if (sex == it) Sex.UNSET else it }
                NumberField(age, { age = it }, "Age (years)", whole = true)
                NumberField(height, { height = it }, "Height (cm)")
                NumberField(weight, { weight = it }, "Weight (kg)")
                NumberField(max, { max = it }, "Highest heart rate, if you know it", whole = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.setProfile(
                    Profile(age.toIntOrNull()?.takeIf { it in 5..120 } ?: 0, (height.number() ?: 0.0).takeIf { it in 80.0..250.0 }?.toFloat() ?: 0f, (weight.number() ?: 0.0).takeIf { it in 20.0..400.0 }?.toFloat() ?: 0f),
                    sex, max.toIntOrNull()?.takeIf { it in 120..230 } ?: 0,
                )
                onDone()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** All of one day, for the calendar. */
@Composable
internal fun DayPage(x: Insights, day: LocalDate, vm: AppViewModel) {
    val d = x.days.firstOrNull { it.date == day }
    val logs by vm.logs.data.collectAsStateWithLifecycle()
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val times = rememberTimes()
    if (d == null || !d.hasData) SectionCard { Text("The watch recorded nothing on this day.") }
    else {
        SectionCard {
            Title("Movement")
            SummaryRow("Steps", "%,d".format(d.steps) + if (d.steps >= x.goals.steps) "  ✓" else "")
            SummaryRow("Distance", "%.2f km".format(d.meters / 1000.0))
            if (d.walkMin > 0) SummaryRow("Walking", Scores.hm(d.walkMin) + if (d.briskMin > 0) ", ${d.briskMin} min brisk" else "")
            d.burn?.let { SummaryRow(if (day == x.date) "Calories burned so far" else "Calories burned", "%,d kcal".format(it)) }
            SummaryRow("Active calories, from the watch", "${d.kcal} kcal")
            SummaryRow("Active minutes", "${d.activeMin}")
            SummaryRow("Effort", "%.1f of 21".format(d.effort))
        }
        SectionCard {
            Title("Night before")
            if (d.sleepMin == null) Text("No sleep recorded.") else {
                SummaryRow("Sleep", Scores.hm(d.sleepMin) + if (d.sleepMin >= x.goals.sleepMin) "  ✓" else "")
                d.sleepScore?.let { SummaryRow("Sleep score", "$it") }
                d.readiness?.let { SummaryRow("Readiness", "$it") }
            }
            d.sri?.let { SummaryRow("Regular sleep, two weeks", "$it of 100") }
            if (d.napMin > 0) SummaryRow("Naps", Scores.hm(d.napMin))
        }
        SectionCard {
            Title("Heart and body")
            if (d.ill) SummaryRow("Rest mode", "on")
            d.signs?.let { SummaryRow("Body signs", SignLevel.entries[it.coerceIn(0, 2)].word.removeSuffix(" signs").lowercase()) }
            d.night?.let { SummaryRow("Heart rate at night", "%.0f bpm".format(it)) }
            d.restingHr?.let { SummaryRow("Resting heart rate", "$it bpm") }
            if (d.hrMin != null && d.hrMax != null) SummaryRow("Heart rate, range", "${d.hrMin} to ${d.hrMax} bpm")
            d.walkHr?.let { SummaryRow("Heart rate at walking pace", "$it bpm") }
            d.stress?.let { SummaryRow("Stress", "%.1f of 3, ${HeartMath.stressWord(it).lowercase()}".format(it)) }
            d.spo2?.let { SummaryRow("Blood oxygen", "$it%") }
            if (d.sys != null && d.dia != null) SummaryRow("Blood pressure", "${d.sys}/${d.dia}")
            d.worn?.let { w ->
                // Today isn't over yet, so its share is of the hours that have passed.
                SummaryRow("Watch worn", if (day == x.date) "$w% of the day so far" else "${(w * 0.24).roundToInt()} h")
                if (w < Wear.ENOUGH && day != x.date) Dim("Too little to count for what is usual for you.")
            }
        }
        val hr = remember(data, day) {
            val from = day.atStartOfDay(x.zone).toInstant().toEpochMilli()
            data.of(ReadingType.HEART_RATE).filter { it.time in from until from + DayFactsBuilder.DAY_MS }.map { it.time to it.value }
        }
        if (hr.size >= 3) SectionCard {
            val from = day.atStartOfDay(x.zone).toInstant().toEpochMilli()
            Title("Heart rate")
            TimeChart(hr, HeartRed, from, from + DayFactsBuilder.DAY_MS, "Touch the chart to read a value.", { "${times.clock(it.first)}: ${it.second.toInt()} bpm" }, dayAxis(from))
        }
    }
    val lines = remember(logs, day) { dayLog(logs, day, x.zone) }
    if (lines.isNotEmpty()) SectionCard {
        Title("Your notes")
        lines.forEach { (a, b) -> SummaryRow(a, b) }
    }
}
