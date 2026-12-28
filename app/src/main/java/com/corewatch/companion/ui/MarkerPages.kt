package com.corewatch.companion.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.corewatch.companion.AppViewModel
import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.ReadingType
import com.corewatch.companion.data.toDay
import com.corewatch.companion.insights.Baseline
import com.corewatch.companion.insights.CheckRun
import com.corewatch.companion.insights.CheckStep
import com.corewatch.companion.insights.CheckValue
import com.corewatch.companion.insights.Checks
import com.corewatch.companion.insights.ChestPulse
import com.corewatch.companion.insights.ChestResult
import com.corewatch.companion.insights.CuffState
import com.corewatch.companion.insights.FullCheck
import com.corewatch.companion.insights.HeartMath
import com.corewatch.companion.insights.Insights
import com.corewatch.companion.insights.LabResult
import com.corewatch.companion.insights.LabTest
import com.corewatch.companion.insights.Labs
import com.corewatch.companion.insights.MarkState
import com.corewatch.companion.insights.Marker
import com.corewatch.companion.insights.Markers
import com.corewatch.companion.insights.Pressure
import com.corewatch.companion.insights.Sex
import com.corewatch.companion.insights.WalkTest
import com.corewatch.companion.phone.ChestSensor
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Everything measurable about the body on one page, and the pages on which the user measures what the watch can't.

private const val DAY = 86_400_000L

@Composable
private fun logs(vm: AppViewModel): Logs { val l by vm.logs.data.collectAsStateWithLifecycle(); return l }

private fun MarkState.tint(): Color? = when (this) { MarkState.NORMAL -> GoodGreen; MarkState.HIGH, MarkState.LOW -> FairAmber; else -> null }

/** A coloured dot with its word, and then what it is compared with. */
@Composable
private fun StateLine(state: MarkState, note: String) {
    Row {
        // Next to the first line, also when the text takes two.
        state.tint()?.let { Box(Modifier.padding(top = 7.dp).size(8.dp).background(it, CircleShape)); Spacer(Modifier.width(6.dp)) }
        Dim(if (state.tint() != null) "${state.word} · $note" else note)
    }
}

/** The last weeks as a small line, with the usual range behind it. */
@Composable
private fun Spark(points: List<Double>, band: ClosedFloatingPointRange<Double>?) {
    val color = ink(EnergyBlue)
    Canvas(Modifier.size(76.dp, 34.dp)) {
        val all = points + listOfNotNull(band?.start, band?.endInclusive)
        val lo = all.min()
        val span = (all.max() - lo).coerceAtLeast(1e-9)
        val pad = 3.dp.toPx()
        fun y(v: Double) = (size.height - pad - (v - lo) / span * (size.height - 2 * pad)).toFloat()
        band?.let { drawRect(color.copy(alpha = 0.14f), Offset(0f, y(it.endInclusive)), Size(size.width, y(it.start) - y(it.endInclusive))) }
        fun x(i: Int) = pad + (size.width - 2 * pad) * i / (points.size - 1).coerceAtLeast(1)
        val path = Path()
        points.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
        drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, 2.5.dp.toPx(), Offset(x(points.lastIndex), y(points.last())))
    }
}

@Composable
private fun MarkerRow(m: Marker, open: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { open(m.page) }.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(m.name, fontSize = 15.sp)
                Text(m.value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            if (m.points.size >= 3) Spark(m.points, m.band)
            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StateLine(m.state, m.note)
    }
}

@Composable
internal fun MarkersPage(x: Insights, open: (String) -> Unit) {
    val m = x.markers
    val out = m.outside
    SectionCard {
        if (m.compared.isEmpty()) {
            Title("Still learning")
            Text("After ${Baseline.MIN} days and nights with the watch the app knows what is normal for you.")
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${m.compared.size - out.size}", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text(" of ${m.compared.size} in range", Modifier.padding(bottom = 6.dp), fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                when (out.size) {
                    0 -> "Each value is normal for you, or within the general limits."
                    1 -> "${out[0].name} stands out. " + when {
                        out[0].group == Markers.BLOOD -> "Ask your doctor what it means for you."
                        out[0].band != null -> "One day alone is often nothing; look at it again in a few days."
                        else -> "Tap it below for more."
                    }
                    else -> "These stand out: ${out.joinToString(", ") { if (it.name[1].isLowerCase()) it.name.replaceFirstChar(Char::lowercase) else it.name }}."
                },
            )
        }
    }
    if (m.gaps.isNotEmpty()) SectionCard {
        Title("Worth measuring next")
        m.gaps.take(3).forEach { g ->
            Row(Modifier.fillMaxWidth().clickable { open(g.page) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(g.title, fontWeight = FontWeight.SemiBold); Dim(g.text) }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Markers.GROUPS.forEach { g ->
        val rows = m.all.filter { it.group == g }
        if (rows.isNotEmpty()) SectionCard {
            Title(g)
            rows.forEachIndexed { i, r -> if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant); MarkerRow(r, open) }
        }
    }
    TextButton(onClick = { open("vitals") }) { Text("Today's vitals, and how often the watch measures") }
    TextButton(onClick = { open("report") }) { Text("Report for you or your doctor") }
    Dim("Values from the watch are compared with your own last four weeks, and with general limits. For sleep, BMI, waist, blood pressure and blood tests only the general limits count. The small lines show the last weeks, shaded: usual for you.")
    NotMedical()
}

// ---------------------------------------------------------------- everything the watch knows

@Composable
private fun ValueRows(rows: List<CheckValue>, times: Times, now: Long, open: (String) -> Unit) = rows.forEachIndexed { i, v ->
    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().clickable { open(v.page) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(v.name, fontSize = 15.sp)
            Text(v.value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            v.time?.let { t ->
                Row {
                    if (v.fresh) { Box(Modifier.padding(top = 7.dp).size(8.dp).background(GoodGreen, CircleShape)); Spacer(Modifier.width(6.dp)) }
                    Dim(if (v.fresh) "New, ${times.at(t, now)}" else times.at(t, now))
                }
            }
            v.note?.let { Dim(it) }
        }
        Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The time, once a second while [fast], otherwise every ten seconds; only while the app is on the screen. */
@Composable
private fun rememberTick(fast: Boolean): Long {
    val owner = LocalLifecycleOwner.current
    val now by produceState(System.currentTimeMillis(), owner, fast) {
        val step = if (fast) 1_000L else 10_000L
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(step - value % step)
            }
        }
    }
    return now
}

private fun about(now: Long) = "Takes about ${(FullCheck.wait(now) / 60_000.0).roundToInt().coerceAtLeast(1)} min now"

/** The button on the Today tab: before the tap how long it will take, after it the time that is left. */
@Composable
internal fun FullCheckButton(vm: AppViewModel, open: () -> Unit) {
    val run by vm.hub.fullCheck.collectAsStateWithLifecycle()
    val r = run?.takeIf { it.step.busy }
    val now = rememberTick(r != null)
    Button(onClick = { vm.hub.startFullCheck(); open() }, Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.MonitorHeart, null)
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val left = r?.let { FullCheck.ready(it, now) - now }
            Text(if (r == null) "Collect all biomarkers" else "Collecting your biomarkers")
            Text(if (left == null) about(now) else if (left > 0) "${FullCheck.timer(left)} left" else "Any moment now", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The countdown on the page while a check is going on. */
@Composable
private fun CheckCountdown(r: CheckRun) {
    val now = rememberTick(true)
    val ready = FullCheck.ready(r, now)
    val left = ready - now
    if (left > 0) BigValue(FullCheck.timer(left), "minutes left", MaterialTheme.colorScheme.onSurface)
    else BigValue("Any moment now", "", MaterialTheme.colorScheme.onSurface)
    LinearProgressIndicator(progress = { ((now - r.start).toFloat() / (ready - r.start)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
    Dim("Started ${FullCheck.span(now - r.start)} ago")
    if (FullCheck.again(r)) Text("The watch left a measurement out, so it takes up to 10 minutes more.")
}

@Composable
internal fun FullCheckPage(vm: AppViewModel, x: Insights, open: (String) -> Unit) {
    val run by vm.hub.fullCheck.collectAsStateWithLifecycle()
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val worn by vm.worn.collectAsStateWithLifecycle()
    val times = rememberTimes()
    val clock = rememberNow()
    // A value can be newer than the clock, which moves on once a minute.
    val now = maxOf(clock, x.now, run?.start ?: 0L)
    val spots = remember(data, x, run?.start, now) { FullCheck.now(data, x.stressToday, run?.start, now) }
    val day = remember(data, x, now) { FullCheck.day(data, x.today, x.burn?.soFar, now) }
    val marks = remember(x) { FullCheck.fromWatch(x.markers) }
    val r = run
    SectionCard {
        val fresh = r?.let { FullCheck.fresh(data, it.start) } ?: 0
        BigValue("${(spots.map { it.name } + day.map { it.name } + marks.map { it.name }).distinct().size}", "values from the watch", MaterialTheme.colorScheme.onSurface)
        if (r?.step?.busy == true) CheckCountdown(r)
        when (r?.step) {
            null -> Text("One tap reads everything the watch has stored. Then the app waits for its next measurement of heart rate, oxygen and blood pressure.")
            CheckStep.LINKING -> Text("Looking for the watch…")
            CheckStep.READING -> Text("Reading the watch…")
            CheckStep.MEASURING -> {
                Text("Everything stored has been read. New so far: $fresh of 3. The watch measures every 10 minutes; the app looks again at ${times.clock(r.next)}.")
                if (worn == false) Text("The watch doesn't seem to be on your wrist. Put it on snugly.", color = ink(PoorRed))
                else Dim("Sit still, with the watch snug and your arm on a table. You can leave this page, the app goes on.")
            }
            CheckStep.DONE -> Text("Done${r.end?.let { " in ${FullCheck.span(it - r.start)}" }.orEmpty()}. Heart rate, oxygen and blood pressure were measured after you tapped.")
            CheckStep.PARTLY -> Text("Everything stored has been read, but only $fresh of 3 new measurements came. The watch leaves one out when the arm moves or the watch sits loosely.")
            CheckStep.NOT_WORN -> Text("Everything stored has been read. Nothing new was measured, because the watch doesn't seem to be on your wrist.")
            CheckStep.BLUETOOTH_OFF -> Text("Bluetooth is off. Switch it on and try again. Below is what the app already has.", color = ink(PoorRed))
            CheckStep.NO_WATCH -> Text("Choose your watch first: My Watch > General > Scan nearby.", color = ink(PoorRed))
            CheckStep.NO_ANSWER -> Text("The watch didn't answer. Tap it to wake it, keep it near the phone and try again. Below is what the app already has.", color = ink(PoorRed))
        }
        if (r?.step?.busy != true) {
            Button(onClick = { vm.hub.startFullCheck() }, Modifier.fillMaxWidth()) { Text(if (r == null) "Collect all biomarkers" else "Collect again") }
            Dim(about(rememberTick(false)) + ", because the watch measures every 10 minutes.")
        }
    }
    if (spots.isNotEmpty()) SectionCard { Title("Latest measurements"); ValueRows(spots, times, now, open) }
    SectionCard { Title("Last night and today"); ValueRows(day, times, now, open) }
    if (marks.isNotEmpty()) SectionCard {
        Title("Compared with what is usual")
        marks.forEachIndexed { i, m -> if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant); MarkerRow(m, open) }
    }
    if (x.markers.gaps.isNotEmpty()) SectionCard {
        Title("What the watch can't measure")
        x.markers.gaps.forEach { g ->
            Row(Modifier.fillMaxWidth().clickable { open(g.page) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(g.title, fontWeight = FontWeight.SemiBold); Dim(g.text) }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Dim("The phone can't make this watch measure at once, it has no command for that. So the newest values come from its own rhythm of 10 minutes.")
    NotMedical()
}

// ---------------------------------------------------------------- the morning check

private const val SETTLE = 6
private const val LENGTH = 62.0

@Composable
internal fun CheckPage(vm: AppViewModel, x: Insights) {
    val context = LocalContext.current
    val sensor = remember { ChestSensor(context.applicationContext) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ChestResult?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { sensor.stop() } }
    if (running) {
        Measuring(sensor, onStop = { running = false }) { r ->
            result = r
            saved = if (r.problem == null) Checks.entry(System.currentTimeMillis(), r).also { vm.logs.add(it) }.id else null
            running = false
        }
        return
    }
    val logs = logs(vm)
    val times = rememberTimes()
    val all = remember(logs) { Checks.all(logs) }
    val h = x.hrv
    val r = result
    if (r != null && r.problem != null) SectionCard {
        Title(r.problem.title)
        Text(r.problem.text)
        Button(onClick = { running = true }) { Text("Try again") }
        Dim("Nothing was saved. A doubtful number would only blur what is normal for you.")
    } else if (r != null && all.any { it.id == saved }) SectionCard {
        Text("Just now", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BigValue("${r.rmssd!!.roundToInt()}", "ms variability", MaterialTheme.colorScheme.onSurface)
        SummaryRow("Pulse", "${r.pulse!!.roundToInt()} bpm")
        SummaryRow("Breathing", r.breaths?.let { "%.0f a minute".format(it) } ?: "too uneven to count")
        SummaryRow("Beats that were clear", "${100 - r.bad} %")
        if (Instant.now().atZone(x.zone).hour !in 3..11) Dim("Only checks before noon count for what is usual, because coffee, food and moving around change the number a lot.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { running = true }) { Text("Measure again") }
            TextButton(onClick = { saved?.let { vm.logs.remove(it) }; result = null }) { Text("Delete it") }
        }
    } else SectionCard {
        Title("One minute, right after waking")
        Text("1. Go to the toilet if you need to, then lie down on your back again.")
        Text("2. Lay the phone flat on the middle of your breastbone, screen up. A thin shirt in between is fine.")
        Text("3. Breathe normally, don't talk and lie still until the phone buzzes twice.")
        if (sensor.usable) Button(onClick = { running = true }, Modifier.fillMaxWidth()) { Text("Start") }
        else Text("This phone's motion sensor is too slow for it.", color = ink(PoorRed))
    }
    if (h.week != null || h.mornings > 0) SectionCard {
        Text("Average of the last 7 days", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BigValue(h.week?.roundToInt()?.toString() ?: "--", "ms", MaterialTheme.colorScheme.onSurface)
        val u = h.usual
        if (u == null) Learning(h.mornings.coerceAtMost(Baseline.MIN), Baseline.MIN, "mornings", "Then the app knows what is usual for you, and the check counts for your readiness.")
        else if (h.week == null) Dim("It takes three mornings within seven days.")
        else {
            StateLine(h.state, "usual for you: ${u.start.roundToInt()} to ${u.endInclusive.roundToInt()} ms")
            Text(
                when (h.state) {
                    MarkState.LOW -> "Your body has more to cope with than usual. Hard training, stress, alcohol, too little sleep or an infection can do that. Take it easier until it is back."
                    MarkState.HIGH -> "Higher than usual, mostly a sign that you are well rested. After very hard weeks it can also mean that you are tired."
                    else -> "You are coping well with your days."
                },
            )
        }
        val pts = remember(logs, x.date) { Checks.mornings(logs, x.zone).filterKeys { it > x.date.minusDays(60) }.toSortedMap().values.map { it.time to it.hrv } }
        if (pts.size >= 2) TimeChart(
            pts, HeartRed, pts.first().first, pts.last().first, "One dot for each morning" + if (u != null) ", shaded: usual for you" else "", { "${times.day(it.first)}: ${it.second.roundToInt()} ms" },
            listOf(pts.first().first to times.day(pts.first().first), pts.last().first to times.day(pts.last().first)), gap = 3 * DAY, dots = true, lo = minOf(pts.minOf { it.second }, u?.start ?: 1e9) * 0.85, hi = maxOf(pts.maxOf { it.second }, u?.endInclusive ?: 0.0) * 1.1, band = u,
        )
    }
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val diff = remember(all, data) { Checks.againstWatch(all, data.of(ReadingType.HEART_RATE)) }
    if (diff.size >= 3) SectionCard {
        Title("Is it right?")
        val d = diff.map { abs(it) }.average()
        Text("In the last ${diff.size} checks the pulse was ${"%.0f".format(d)} bpm away from what the watch measured around the same time." + if (d <= 5) " They agree." else " That is a lot. Check that the phone lies in the middle of the chest and that the watch sits snugly.")
    }
    if (all.isNotEmpty()) SectionCard {
        Title("Your checks")
        all.asReversed().take(20).forEach { c -> EntryRow(times.full(c.time), listOfNotNull("${c.pulse.roundToInt()} bpm", c.breaths?.let { "%.0f breaths a minute".format(it) }).joinToString(", "), "${c.hrv.roundToInt()} ms") { vm.logs.remove(c.id) } }
    }
    SectionCard {
        Title("What it means")
        Text("The time between two heartbeats changes a little all the time. A rested body changes it more, one under strain less. Oura, WHOOP and Garmin build their recovery scores on it.")
        Dim("The number is personal: 25 can be as normal as 90, so don't compare it with others. A single morning says little, the average of a week a lot. Breathing at rest is mostly 12 to 20 a minute, and often rises with a fever.")
        Dim("How it works: every heartbeat shakes the chest a little, and the phone's motion sensor feels it. Tried on open recordings of 20 people with an ECG: usually about 1 ms off, at worst 9, and unclear recordings are refused. That was with a laboratory sensor, not with your phone, so see it as a trend. With a pacemaker or an irregular heartbeat it doesn't work.")
        Dim("Only the results are stored, not the recording.")
    }
    NotMedical()
}

@Composable
private fun Measuring(sensor: ChestSensor, onStop: () -> Unit, onDone: (ChestResult) -> Unit) {
    val view = LocalView.current
    var settle by remember { mutableStateOf(SETTLE) }
    var seconds by remember { mutableStateOf(0.0) }
    var wave by remember { mutableStateOf(FloatArray(0)) }
    var working by remember { mutableStateOf(false) }
    KeepAwake()
    // In the background Android stops the sensor, and the recording would have a hole.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (!working) { sensor.stop(); onStop() } }
    LaunchedEffect(Unit) {
        if (!sensor.start()) { onDone(sensor.result()); return@LaunchedEffect }
        while (settle > 0) { repeat(20) { wave = sensor.tail(1000); delay(50) }; settle-- }
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        // The buzz must not be part of the recording.
        delay(500)
        sensor.clear()
        val begin = System.currentTimeMillis()
        while (seconds < LENGTH && System.currentTimeMillis() - begin < (LENGTH + 5) * 1000) { delay(50); seconds = sensor.seconds(); wave = sensor.tail(1000) }
        sensor.stop()
        working = true
        val r = withContext(Dispatchers.Default) { sensor.result() }
        repeat(2) { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); delay(250) }
        onDone(r)
    }
    SectionCard {
        Text(
            when { working -> "Working it out…"; settle > 0 -> "Lie down, phone on your chest"; else -> "Lie still and breathe normally" },
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
        )
        Text(if (settle > 0) "$settle" else "${ceil((LENGTH - seconds).coerceAtLeast(0.0)).toInt()}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 56.sp, fontWeight = FontWeight.Bold)
        LinearProgressIndicator(progress = { (seconds / LENGTH).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
        val color = ink(HeartRed)
        val grid = MaterialTheme.colorScheme.outlineVariant
        Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = "Movement of your chest, live" }) {
            drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
            if (wave.size > 20) {
                // One loud knock shouldn't make the heartbeats invisible.
                val top = wave.map { abs(it) }.sorted()[wave.size * 98 / 100].coerceAtLeast(0.03f) * 1.3f
                val path = Path()
                wave.forEachIndexed { i, v -> val px = size.width * i / 999f; val py = size.height / 2 * (1 - (v / top).coerceIn(-1f, 1f)); if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
                drawPath(path, color, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
            }
        }
        Dim("Your heartbeats show as regular bursts. It buzzes twice when it is done, so you can close your eyes.")
    }
    if (working) CircularProgressIndicator() else OutlinedButton(onClick = { sensor.stop(); onStop() }, Modifier.fillMaxWidth()) { Text("Stop") }
}

// ---------------------------------------------------------------- blood pressure

private fun pressureText(p: Pressure) = when (p) {
    Pressure.HIGH -> "At home, 135/85 or more counts as high blood pressure. Show these readings to a doctor; high blood pressure rarely hurts, but it can be treated well."
    Pressure.ELEVATED -> "Between 120/70 and 135/85. Not high, but worth bringing down: walk every day, eat less salt, drink less alcohol, and lose some weight if you have too much."
    Pressure.NORMAL -> "Below 120/70. Keep going like this, and measure for a few days again in a year."
    Pressure.LOW -> "Low values are only a problem when you feel dizzy or faint. Then talk to a doctor."
}

@Composable
internal fun CuffPage(vm: AppViewModel, open: (String) -> Unit) {
    val logs = logs(vm)
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val times = rememberTimes()
    val now = rememberNow()
    val all = remember(logs) { logs.of(LogKind.CUFF) }
    val c = remember(logs, data) { CuffState.of(logs, data.of(ReadingType.BLOOD_PRESSURE), zone) }
    var adding by remember { mutableStateOf(false) }
    all.lastOrNull()?.takeIf { it.time > now - DAY / 4 && (it.value >= 180 || (it.value2 ?: 0.0) >= 120) }?.let {
        SectionCard {
            Text("That is very high", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ink(PoorRed))
            Text("Sit still for five minutes and measure again. If it stays this high, call a doctor today. With chest pain, trouble breathing, weakness, or trouble speaking or seeing, call an ambulance now.")
        }
    }
    SectionCard {
        Text(if (c.last == null) "Upper-arm cuff" else if (c.last < now - 8 * DAY) "Your average, ${times.day(c.last)}" else "Your average, last 7 days", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BigValue(if (c.sys != null) "${c.sys}/${c.dia}" else "--", "mmHg", MaterialTheme.colorScheme.onSurface)
        c.level?.let { l ->
            StateLine(when (l) { Pressure.NORMAL -> MarkState.NORMAL; Pressure.LOW -> MarkState.LOW; else -> MarkState.HIGH }, "${l.word.lowercase()}, from ${c.readings} ${if (c.readings == 1) "reading" else "readings"} on ${c.days} ${if (c.days == 1) "day" else "days"}")
            if (c.enough) Text(pressureText(l)) else BarRow("For a sure answer", "${c.readings} of ${CuffState.WANTED} readings", c.readings / CuffState.WANTED.toFloat(), LightSleep, "Two in the morning and two in the evening, on at least three days. A single reading is often too high.")
        } ?: Text("The watch only guesses your blood pressure. A cuff for the upper arm measures it, and shows how far off the watch is.")
        Button(onClick = { adding = true }) { Text("Add a reading") }
    }
    if (all.size >= 3) SectionCard {
        Title("Upper value over time")
        val pts = all.takeLast(60).map { it.time to it.value }
        val low = all.associate { it.time to it.value2 }
        TimeChart(
            pts, HeartRed, pts.first().first, pts.last().first, "Dashed: from 135 on it is high. Touch the chart to read a value.", { "${times.full(it.first)}: %.0f/%.0f".format(it.second, low[it.first] ?: 0.0) },
            listOf(pts.first().first to times.day(pts.first().first), pts.last().first to times.day(pts.last().first)), gap = Long.MAX_VALUE, dots = true, line = 135.0, lo = minOf(105.0, pts.minOf { it.second } - 5), hi = maxOf(140.0, pts.maxOf { it.second } + 5),
        )
    }
    if (all.isNotEmpty()) SectionCard {
        Title("Your watch against the cuff")
        val off = c.off
        if (off == null) Text("Wear the watch while you measure. The app compares each cuff reading with the watch's own within half an hour.")
        else {
            fun part(d: Double) = if (abs(d) < 0.5) "the same" else "${abs(d).roundToInt()} ${if (d > 0) "higher" else "lower"}"
            SummaryRow("Upper value on the watch", part(off.first))
            SummaryRow("Lower value on the watch", part(off.second))
            c.spread?.let { SummaryRow("Varies by", "± ${it.roundToInt()}") }
            when (c.fits) {
                null -> Learning(c.pairs.size, CuffState.PAIRS, "pairs", "Then the app can say whether to trust the watch.")
                true -> Text("They agree. The watch's blood pressure now counts among your vitals.")
                false -> Text("The watch is too far off. Go by the cuff, and see the watch's blood pressure as a rough guess.")
            }
        }
    }
    SectionCard {
        Title("How to measure")
        Text("Sit for five minutes, back against the chair, feet flat on the floor. Put the cuff on the bare upper arm, at the height of your heart, and don't talk. Measure twice, one minute apart.")
        Dim("Not within half an hour after coffee, smoking or a walk, and in the morning before breakfast and medicines.")
    }
    if (all.isNotEmpty()) SectionCard {
        Title("Readings")
        all.asReversed().take(40).forEach { e -> EntryRow("%.0f/%.0f".format(e.value, e.value2 ?: 0.0), times.full(e.time), e.extra?.let { "$it bpm" } ?: "") { vm.logs.remove(e.id) } }
    }
    TextButton(onClick = { open("report") }) { Text("Report with your readings") }
    Dim("Limits for measuring at home, from the European guideline of 2024. Your doctor may set other goals for you.")
    if (adding) {
        var sys by remember { mutableStateOf("") }
        var dia by remember { mutableStateOf("") }
        var pulse by remember { mutableStateOf("") }
        val s = sys.toIntOrNull()?.takeIf { it in 60..280 }
        val d = dia.toIntOrNull()?.takeIf { it in 30..180 }
        val fine = s != null && d != null && s > d
        AlertDialog(
            onDismissRequest = { adding = false }, title = { Text("Blood pressure") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(sys, { sys = it }, "Upper (SYS)", whole = true)
                    NumberField(dia, { dia = it }, "Lower (DIA)", whole = true)
                    NumberField(pulse, { pulse = it }, "Pulse, if it is shown", whole = true)
                }
            },
            confirmButton = { TextButton(enabled = fine, onClick = { vm.logs.add(LogEntry(LogKind.CUFF, System.currentTimeMillis(), s!!.toDouble(), d!!.toDouble(), extra = pulse.toIntOrNull()?.takeIf { it in 30..220 }?.toString())); adding = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- walk test

@Composable
internal fun WalkTestPage(vm: AppViewModel, x: Insights, open: (String) -> Unit) {
    val logs = logs(vm)
    val b = x.goals.body
    val times = rememberTimes()
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val tests = remember(logs) { logs.of(LogKind.TEST).filter { it.text == "mile" } }
    // The clock goes on when the phone is locked or the app is closed during the walk.
    var start by rememberSaveable { mutableLongStateOf(0L) }
    var typing by remember { mutableStateOf<Long?>(null) }
    if (b.age == 0 || b.sex == Sex.UNSET || b.weightKg <= 0) {
        SectionCard { Text("The test needs your age, sex and weight."); Button(onClick = { open("profile") }) { Text("Fill them in") } }
        return
    }
    tests.lastOrNull()?.let { t ->
        SectionCard {
            Text("VO₂max, measured ${times.day(t.time)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            BigValue("${t.value.roundToInt()}", "ml/kg/min", MaterialTheme.colorScheme.onSurface)
            SummaryRow("Typical at your age", "${HeartMath.typicalVo2(b.age, b.sex).roundToInt()}")
            SummaryRow("Fitness age", "${HeartMath.fitnessAge(t.value, b.sex)}")
            if (t.time.toDay(x.zone) <= x.date.minusDays(WalkTest.VALID_DAYS)) Dim("Older than three months, so the app estimates again until your next test.")
            if (tests.size >= 2) (t.value - tests[tests.size - 2].value).let { d -> Text(if (abs(d) < 2) "About the same as last time." else "%.0f ${if (d > 0) "more" else "less"} than last time.".format(abs(d))) }
        }
    }
    SectionCard {
        Title("One mile, as fast as you can walk")
        if (start == 0L) {
            Text("1. Find a flat way of ${WalkTest.METERS} metres: four laps of a 400 m track plus 9 m. With the phone's GPS any flat way will do: the app then tells you when the mile is over.")
            Text("2. Warm up for five minutes. Start an outdoor walk on the watch, so it measures your heart every minute.")
            Text("3. Tap Start, walk as fast as you can without running, and tap Done at the end.")
            if (x.restMode.on) Text("You are in rest mode. Do the test when you are well again.")
            else Button(onClick = { start = System.currentTimeMillis(); vm.hub.routes.tellAfter(WalkTest.METERS.toDouble(), "One mile. Well done. Look at the heart rate on your watch now.") }, Modifier.fillMaxWidth()) { Text("Start") }
            TextButton(onClick = { typing = 0L }) { Text("I have done it: type in the numbers") }
        } else {
            val now = rememberNow()
            val s = ((now - start) / 1000).coerceAtLeast(0)
            val live by vm.hub.routes.live.collectAsStateWithLifecycle()
            live?.takeIf { it.lastFix != null }?.let { r ->
                // Also right when the phone was locked in between: the time comes from the route, not from this screen.
                val line = remember(r.points.size) { com.corewatch.companion.insights.RouteLine(r.points) }
                val left = WalkTest.METERS - (line.metres - line.metresAt(start))
                LaunchedEffect(left <= 0) { if (left <= 0 && typing == null) line.timeAfter(start, WalkTest.METERS.toDouble())?.let { typing = it - start } }
                Text(if (left > 0) "%,d metres to go".format(left.roundToInt()) else "You have done the mile.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
            Text("%d:%02d".format(s / 60, s % 60), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 56.sp, fontWeight = FontWeight.Bold)
            Text("At the end, look at the heart rate on your watch right away.")
            Button(onClick = { typing = System.currentTimeMillis() - start }, Modifier.fillMaxWidth()) { Text("Done") }
            TextButton(onClick = { start = 0L }) { Text("Cancel the test") }
        }
        StartWalk(vm)
    }
    if (tests.size >= 2) SectionCard {
        Title("Over time")
        val pts = tests.map { it.time to it.value }
        TimeChart(pts, ActivityOrange, pts.first().first, pts.last().first, "VO₂max. Touch the chart to read a value.", { "${times.day(it.first)}: ${it.second.roundToInt()}" }, listOf(pts.first().first to times.day(pts.first().first), pts.last().first to times.day(pts.last().first)), gap = Long.MAX_VALUE, dots = true, lo = pts.minOf { it.second } - 3, hi = pts.maxOf { it.second } + 3)
    }
    if (tests.isNotEmpty()) SectionCard {
        Title("Your tests")
        tests.asReversed().forEach { t -> val m = t.value2 ?: 0.0; EntryRow(times.full(t.time), "%d:%02d min".format(m.toInt(), ((m % 1) * 60).toInt()) + (t.extra?.let { ", $it bpm at the end" } ?: ""), "${t.value.roundToInt()}") { vm.logs.remove(t.id) } }
    }
    Dim("VO₂max is how much oxygen your body can use, one of the best single numbers for fitness and a long life. The formula (Kline 1987) needs the time, your heart rate at the end, age, sex and weight, and is usually within about 5 ml/kg/min. It replaces the app's estimate for three months.")
    if (b.age !in WalkTest.AGES) Dim("It was made with people of ${WalkTest.AGES.first} to ${WalkTest.AGES.last} years. At your age it is less exact, but still good for comparing with yourself.")
    Dim("Don't do it with chest pain, a fever, or when a doctor told you not to exert yourself. Medicines that slow the heart, such as beta blockers, make the result too high.")
    typing?.let { ms ->
        val end = start + ms
        var min by remember { mutableStateOf(if (ms > 0) "${ms / 60_000}" else "") }
        var sec by remember { mutableStateOf(if (ms > 0) "${ms / 1000 % 60}" else "") }
        // What the watch measured in the last minutes of the walk, if it has already been sent.
        var pulse by remember { mutableStateOf(if (ms > 0) data.of(ReadingType.HEART_RATE).lastOrNull { it.time in end - 3 * 60_000L..end + 60_000L }?.value?.roundToInt()?.toString() ?: "" else "") }
        val minutes = min.toIntOrNull()?.let { m -> m + (sec.toIntOrNull() ?: 0).coerceIn(0, 59) / 60.0 }
        val vo2 = minutes?.let { m -> pulse.toIntOrNull()?.let { WalkTest.vo2max(b, m, it) } }
        AlertDialog(
            onDismissRequest = { typing = null }, title = { Text("Your walk") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(min, { min = it }, "Minutes", Modifier.weight(1f), whole = true); NumberField(sec, { sec = it }, "Seconds", Modifier.weight(1f), whole = true) }
                    NumberField(pulse, { pulse = it }, "Heart rate at the end", whole = true)
                    Text(if (vo2 != null) "VO₂max ${vo2.roundToInt()} ml/kg/min" else "For one mile, 8 to 30 minutes and a heart rate of 70 or more make sense.")
                }
            },
            confirmButton = {
                TextButton(enabled = vo2 != null, onClick = {
                    vm.logs.add(LogEntry(LogKind.TEST, if (ms > 0) end else System.currentTimeMillis(), Math.round(vo2!! * 10) / 10.0, minutes, "mile", pulse)); typing = null; start = 0L
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { typing = null }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- blood tests

private val fullDay: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

@Composable
internal fun LabsPage(vm: AppViewModel) {
    val logs = logs(vm)
    val goals by vm.goals.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val results = remember(logs) { Labs.results(logs) }
    var adding by remember { mutableStateOf<LabTest?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var shown by rememberSaveable { mutableStateOf("") }
    SectionCard {
        if (results.isEmpty()) {
            Title("Your blood tests, next to everything else")
            Text("Type in the results of your last check-up. The app shows what is outside the range, and how each value changes from test to test.")
        } else {
            val out = results.values.count { it.last().state.let { s -> s == MarkState.HIGH || s == MarkState.LOW } }
            Title(if (out == 0) "All in range" else "$out outside the range")
            Text("The newest result of ${results.size} ${if (results.size == 1) "test" else "tests"}.")
        }
        Button(onClick = { choosing = true }) { Text("Add a result") }
    }
    Labs.GROUPS.forEach { g ->
        val tests = Labs.ALL.filter { it.group == g && it in results }
        if (tests.isNotEmpty()) SectionCard {
            Title(g)
            tests.forEachIndexed { i, t ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LabRow(results.getValue(t), zone, shown == t.id, { shown = if (shown == t.id) "" else t.id }, { adding = t }) { vm.logs.remove(it) }
            }
        }
    }
    Dim("Laboratories measure differently, so use the range that is printed next to your result. The app only suggests general ranges for adults. Children, pregnancy, illnesses and medicines have their own limits: your doctor knows what counts for you.")
    Dim("Blood sugar from a finger prick has its own page. The app sends nothing from this page anywhere, unless you share the report. Only Android's own phone backup, if you use it, includes the app's data.")
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false }, title = { Text("Which test?") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Labs.GROUPS.forEach { g ->
                    Text(g, Modifier.padding(top = 10.dp, bottom = 2.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Labs.ALL.filter { it.group == g }.forEach { t -> Text(t.name, Modifier.fillMaxWidth().clickable { choosing = false; adding = t }.padding(vertical = 10.dp), fontSize = 16.sp) }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = { choosing = false }) { Text("Cancel") } },
    )
    adding?.let { t -> LabDialog(t, results[t]?.last(), goals.body.sex, { adding = null }) { vm.logs.add(it); shown = t.id; adding = null } }
}

@Composable
private fun LabRow(l: List<LabResult>, zone: ZoneId, open: Boolean, onTap: () -> Unit, onAdd: () -> Unit, onDelete: (String) -> Unit) {
    val r = l.last()
    fun day(x: LabResult) = x.entry.time.toDay(zone).format(fullDay)
    Row(Modifier.fillMaxWidth().clickable(onClick = onTap).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.test.name)
            StateLine(r.state, listOfNotNull(r.range.text(r.unit)?.let { "range $it" }, day(r)).joinToString(", "))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(r.text, fontWeight = FontWeight.SemiBold)
            if (l.size >= 2) (r.entry.value - l[l.size - 2].entry.value).let { d -> Dim(if (r.unit.show(r.entry.value) == r.unit.show(l[l.size - 2].entry.value)) "unchanged" else "%+.${r.unit.digits}f".format(d * r.unit.factor)) }
        }
    }
    if (open) Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Dim(r.test.about)
        if (l.size >= 2) {
            val times = rememberTimes()
            val pts = l.map { it.entry.time to it.entry.value * r.unit.factor + r.unit.plus }
            TimeChart(pts, HeartRed, pts.first().first, pts.last().first, "Touch the chart to read a value.", { "${times.day(it.first)}: %.${r.unit.digits}f ${r.unit.name}".format(it.second) }, listOf(pts.first().first to times.day(pts.first().first), pts.last().first to times.day(pts.last().first)), y = { "%.${r.unit.digits}f".format(it) }, gap = Long.MAX_VALUE, dots = true, height = 130.dp, line = (r.range.hi ?: r.range.lo)?.let { it * r.unit.factor + r.unit.plus })
        }
        l.asReversed().forEach { e -> EntryRow(day(e), "", e.text) { onDelete(e.entry.id) } }
        TextButton(onClick = onAdd) { Text("Add another result") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabDialog(t: LabTest, before: LabResult?, sex: Sex, onDismiss: () -> Unit, onSave: (LogEntry) -> Unit) {
    var unit by remember { mutableStateOf(before?.unit ?: t.units[0]) }
    val general = before?.range ?: t.range(sex)
    var text by remember { mutableStateOf("") }
    var lo by remember { mutableStateOf(general.lo?.let(unit::show) ?: "") }
    var hi by remember { mutableStateOf(general.hi?.let(unit::show) ?: "") }
    val today = remember { java.time.LocalDate.now() }
    var day by remember { mutableStateOf(today) }
    var picking by remember { mutableStateOf(false) }
    val v = text.number()
    // Ten times off is a missing decimal point or the wrong unit.
    val middle = (t.range(sex).hi ?: t.range(sex).lo)!!
    val odd = v != null && unit.base(v).let { it > middle * 10 || it < middle / 20 }
    if (picking) {
        val state = rememberDatePickerState(
            day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }; picking = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(t.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.units.size > 1) Choices(t.units, unit, { it.name }) { u ->
                    // The range moves along with the unit; what was typed as the result stays.
                    lo = lo.number()?.let { u.show(unit.base(it)) } ?: ""; hi = hi.number()?.let { u.show(unit.base(it)) } ?: ""; unit = u
                }
                NumberField(text, { text = it }, "Result in ${unit.name}")
                if (odd) Text("That is far from usual. Check the unit and the decimal point.", fontSize = 13.sp, color = ink(FairAmber))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(lo, { lo = it }, "Range from", Modifier.weight(1f)); NumberField(hi, { hi = it }, "to", Modifier.weight(1f)) }
                Dim("Use the range on your report. One side can stay empty.")
                OutlinedButton(onClick = { picking = true }) { Text("Date: ${day.format(fullDay)}") }
            }
        },
        confirmButton = {
            TextButton(enabled = v != null && v > 0, onClick = {
                val time = if (day == today) System.currentTimeMillis() else day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                onSave(Labs.entry(t, unit, v!!, lo.number(), hi.number(), time))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}