package com.corewatch.companion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.corewatch.companion.AppViewModel
import com.corewatch.companion.data.Logs
import com.corewatch.companion.data.Readings
import com.corewatch.companion.insights.RouteCode
import com.corewatch.companion.insights.paceText
import com.corewatch.companion.train.PaceReport
import com.corewatch.companion.train.Paced
import com.corewatch.companion.train.Routine
import com.corewatch.companion.train.Routines
import kotlinx.coroutines.delay

// Walks with fast and easy parts: choosing one, the part that is going on, and how the parts went.

/** The part of a guided walk that is going on, at the top of the page. Nothing when the phone isn't leading. */
@Composable
internal fun LiveCoachCard(vm: AppViewModel) {
    val live by vm.hub.coach.live.collectAsStateWithLifecycle()
    val p = live ?: return
    val color = if (p.step.rest) OxygenBlue else ActivityOrange
    SectionCard {
        CardTitle(Icons.Filled.RecordVoiceOver, color, p.routine.name, "part ${p.index + 1} of ${p.routine.steps.size}")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(p.step.name, Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("%d:%02d".format(p.left / 60, p.left % 60), fontSize = 40.sp, fontWeight = FontWeight.Bold)
        }
        BarRow(if (p.paused) "Paused on the watch" else p.step.hint, p.next?.let { "Next: ${it.name}" } ?: "The last part", 1 - p.left / p.step.seconds.toFloat(), color)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm.hub.coach::skip, enabled = !p.paused) { Text("Next part") }
            TextButton(onClick = { vm.hub.coach.end() }) { Text("End the parts") }
        }
        SoundOff(vm)
        Dim("The phone speaks at every change. In the pocket you also feel it: one long buzz for fast, two short ones for easy.")
    }
}

/** The voice is no use while the phone's sound is turned all the way down. Nothing while it can be heard. */
@Composable
internal fun SoundOff(vm: AppViewModel) {
    val owner = LocalLifecycleOwner.current
    // The volume keys work while the page is open.
    val silent by produceState(vm.hub.voice.silent, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { value = vm.hub.voice.silent; delay(1_000) } }
    }
    if (!silent) return
    Text("The phone's media sound is off, so you won't hear the voice.", color = ink(FairAmber))
    OutlinedButton(onClick = vm.hub.voice::louder) { Text("Turn the sound on") }
}

/** At one's own pace, or with parts that the phone calls out. */
@Composable
internal fun HowToWalk(vm: AppViewModel) {
    val how by vm.walkHow.collectAsStateWithLifecycle()
    Choices(listOf("") + Routines.all.filter { it.group == "Walk" }.map { it.id }, how, { id -> Routines.walk(id)?.name ?: "At my own pace" }, vm::setWalkHow)
    Routines.walk(how)?.let { r -> Dim("${words(r)} The phone calls out every change, also from your pocket.") }
}

private fun words(r: Routine): String {
    val fast = r.steps.filter { !it.rest }
    val f = fast.first().seconds / 60
    return if (fast.size == 1) "$f minutes brisk, with ${r.steps.first().seconds / 60} easy ones before and after." else "${fast.size} times $f minutes fast with $f easy ones in between, ${r.minutes} minutes in all. Then walk on for as long as you like."
}

private fun line(s: PaceReport.Side) = listOfNotNull(s.pace?.let { "${paceText(it)} a km" }, s.cadence?.let { "$it steps/min" }, s.pulse?.let { "$it bpm" }).joinToString(" · ")

/** How the parts of one guided walk went. */
@Composable
internal fun PacedCard(r: PaceReport) = SectionCard {
    Title("Fast and easy parts")
    val f = r.faster
    if (f != null && f > 0) BigValue("$f %", "faster in the fast parts", MaterialTheme.colorScheme.onSurface)
    Text("Fast: ${line(r.fast)}")
    Text("Easy: ${line(r.easy)}")
    if (r.tooAlike) Text("Both were nearly the same. Walk the fast parts so fast that only short sentences are possible, and take your time in the easy ones.")
    Dim("In a study (Nemoto 2007), people who walked like this four times a week for five months got fitter than others who walked evenly.")
}

/** The report for the guided walk between [from] and [to], if there was one. */
@Composable
internal fun rememberPaceReport(logs: Logs, data: Readings, from: Long, to: Long): PaceReport? = remember(logs, data, from, to) {
    Paced.all(logs).lastOrNull { it.start < to && it.end > from }?.let { PaceReport.of(it, data, RouteCode.all(logs)) }
}

/** The latest guided walks next to each other. Nothing before the first one. */
@Composable
internal fun PacedWalksCard(vm: AppViewModel) {
    val logs by vm.logs.data.collectAsStateWithLifecycle()
    val data by vm.repo.data.collectAsStateWithLifecycle()
    val times = rememberTimes()
    val reports = remember(logs, data) { RouteCode.all(logs).let { routes -> Paced.all(logs).takeLast(30).mapNotNull { PaceReport.of(it, data, routes) } } }
    if (reports.isEmpty()) return
    SectionCard {
        Title("Your fast and easy walks")
        val paces = reports.mapNotNull { it.fast.pace }
        if (paces.size >= 3 && paces.last() == paces.min()) Text("Your latest fast parts were the fastest so far.")
        reports.takeLast(6).asReversed().forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(times.full(r.paced.start) + (r.faster?.takeIf { it > 0 }?.let { ": $it % faster in the fast parts" } ?: ""))
            Dim("Fast: ${line(r.fast)}")
        }
    }
}
