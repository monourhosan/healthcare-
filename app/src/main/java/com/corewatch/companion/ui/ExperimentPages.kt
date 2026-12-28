package com.corewatch.companion.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corewatch.companion.AppViewModel
import com.corewatch.companion.insights.Experiment
import com.corewatch.companion.insights.Insights
import com.corewatch.companion.insights.Outcome
import com.corewatch.companion.insights.Trial
import com.corewatch.companion.insights.TrialResult
import com.corewatch.companion.insights.reminder
import java.time.LocalDate
import java.time.ZonedDateTime

// Fair tests on oneself: choosing one, the one that is running, and what came out.

/** The day it is for an experiment, which begins at five in the morning. */
@Composable
private fun trialDay(): LocalDate = rememberNow().let { now -> remember(now / 60_000) { Experiment.dayOf(ZonedDateTime.now()) } }

/** The running experiment on the Today page: the question about last night, and what today asks for. */
@Composable
internal fun TrialCard(vm: AppViewModel, open: (String) -> Unit) {
    val logs by vm.logs.data.collectAsStateWithLifecycle()
    val day = trialDay()
    val e = remember(logs) { Experiment.all(logs).lastOrNull() } ?: return
    val fresh = e.finished(day) && day <= e.start.plusDays(e.draw.size + 3L)
    if (!e.running(day) && !fresh) return
    SectionCard {
        CardTitle(Icons.Filled.Balance, BodyPurple, "Experiment", e.night(day)?.let { "night ${it + 1} of ${e.draw.size}" })
        e.asked(day)?.let { TrialQuestion(vm, e, it) }
        e.night(day)?.let { Text("Today: ${if (e.draw[it]) e.trial.on else e.trial.off}", Modifier.fillMaxWidth().clickable { open("experiment") }) }
        if (fresh) Row(verticalAlignment = Alignment.CenterVertically) { Text("\"${e.trial.title}\" is over.", Modifier.weight(1f)); TextButton(onClick = { open("experiment") }) { Text("See what came out") } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrialQuestion(vm: AppViewModel, e: Experiment, night: Int) {
    var rested by remember(e.id, night) { mutableStateOf<Int?>(null) }
    val rate = e.outcome == Outcome.RESTED
    Text("Last night: ${e.trial.question}", fontWeight = FontWeight.SemiBold)
    if (rate) { Dim("First: how rested do you feel?"); Choices(listOf(1, 2, 3, 4, 5), rested, { listOf("Not at all", "A little", "So-so", "Rested", "Very rested")[it - 1] }) { rested = it } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(true to "Yes", false to "No", null to "Doesn't count").forEach { (did, word) ->
            OutlinedButton(onClick = { vm.logs.add(Experiment.answer(e, night, did, rested, System.currentTimeMillis())) }, enabled = did == null || !rate || rested != null) { Text(word) }
        }
    }
    Dim("\"Doesn't count\" is for nights that were different anyway: ill, travelling, a party.")
}

@Composable
internal fun ExperimentPage(vm: AppViewModel, x: Insights, wanted: String, open: (String) -> Unit) {
    val logs by vm.logs.data.collectAsStateWithLifecycle()
    val day = trialDay()
    val all = remember(logs) { Experiment.all(logs) }
    val e = all.lastOrNull { it.running(day) }
    if (e != null) Running(vm, e, day, open) else NewTrial(vm, x, Trial.entries.firstOrNull { it.id == wanted })
    all.filter { it.finished(day) }.asReversed().forEach { Came(it, x) }
    all.filter { it.stopped != null }.takeIf { it.isNotEmpty() }?.let { l -> SectionCard { Title("Ended early"); l.asReversed().forEach { Dim("${it.trial.title}, ${it.start.format(shortDay)} to ${it.stopped!!.format(shortDay)}") } } }
    SectionCard {
        Title("Why by lot?")
        Text("Days on which you do something are different from other days anyway: more coffee after a bad night, walks when you feel well. When the lot decides, that evens out, and what is left comes from the thing itself.")
        Dim("You still know which night is which. What you expect can play a part, most of all in how rested you feel.")
    }
    NotMedical()
}

@Composable
private fun Running(vm: AppViewModel, e: Experiment, day: LocalDate, open: (String) -> Unit) {
    var ending by remember { mutableStateOf(false) }
    val n = e.night(day)
    SectionCard {
        Title(e.trial.title)
        if (n == null) Text(if (day < e.start) "It begins on ${e.start.format(shortDay)}." else "The last night is over.")
        else {
            Dim("Today, ${if (e.draw[n]) "with" else "without"}")
            Text(if (e.draw[n]) e.trial.on else e.trial.off, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (e.trial == Trial.BREATHE && e.draw[n]) TextButton(onClick = { open("breathe") }) { Text("Open the breathing page") }
        }
        val done = (n ?: if (day < e.start) 0 else e.draw.size)
        BarRow("Nights", "$done of ${e.draw.size}", done / e.draw.size.toFloat(), BodyPurple)
        e.asked(day)?.let { TrialQuestion(vm, e, it) }
        val open_ = done - e.answers.size - (if (e.asked(day) != null) 1 else 0)
        if (open_ > 0) Dim("$open_ ${if (open_ == 1) "night has" else "nights have"} no answer and won't count.")
        Dim("What is measured: ${e.outcome.label.lowercase()}. Nothing is shown before the end, because whoever looks early finds things that aren't there.")
        TextButton(onClick = { ending = true }) { Text("End the experiment") }
    }
    if (ending) AlertDialog(
        onDismissRequest = { ending = false }, title = { Text("End it now?") }, text = { Text("There will be no result, and it can't go on later.") },
        confirmButton = { TextButton(onClick = { ending = false; vm.logs.add(Experiment.entry(e.id, e.trial, e.outcome, e.start, e.draw, vm.logs.data.value.all.firstOrNull { it.id == e.id }?.time ?: System.currentTimeMillis(), day)) }) { Text("End it") } },
        dismissButton = { TextButton(onClick = { ending = false }) { Text("Go on") } },
    )
}

@Composable
private fun NewTrial(vm: AppViewModel, x: Insights, wanted: Trial?) {
    var trial by rememberSaveable { mutableStateOf(wanted ?: Trial.entries.first()) }
    var outcome by rememberSaveable { mutableStateOf(Outcome.HEART) }
    val bed = x.sleepPlan.bedMinute
    val wake = x.sleepPlan.wakeMinute
    SectionCard {
        Title("What do you want to find out?")
        Trial.entries.forEach { t ->
            Row(Modifier.fillMaxWidth().selectable(t == trial, role = Role.RadioButton) { trial = t }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(t == trial, null, Modifier.padding(8.dp))
                Column { Text(t.title); if (t == trial) Dim(t.why) }
            }
        }
    }
    SectionCard {
        Title("What should it change?")
        Choices(Outcome.entries, outcome, { it.label }) { outcome = it }
        val size = remember(x, outcome) { Experiment.findable(x.days, outcome) }
        if (outcome == Outcome.RESTED) Text("Every morning the app asks how rested you feel. Four weeks find a difference of about one point of five.")
        else if (size == null) Text("The app needs a week of nights with the watch first.")
        else Text("From how much your nights go up and down, four weeks will find a difference of about ${outcome.amount(size)} or more. A smaller one gets lost, and then the answer is \"No clear difference\".")
        Dim("Choose one now. Whoever looks at everything afterwards always finds something.")
    }
    SectionCard {
        Title("How it goes")
        Text("28 days. For every two of them the lot decides which one is with and which one is without:")
        Text("With: ${trial.on}")
        Text("Without: ${trial.off}")
        Dim("You get a reminder at about ${trial.reminder(bed, wake)}, and in the morning the app asks whether it worked out. Keep the watch on at night. Nights that didn't go as drawn are left out, so an honest no is worth more than a nice yes.")
        Button(onClick = {
            val now = ZonedDateTime.now()
            vm.logs.add(Experiment.entry("trial-${now.toInstant().toEpochMilli()}", trial, outcome, Experiment.firstDay(trial, now, bed, wake), Experiment.lots(), now.toInstant().toEpochMilli()))
        }, Modifier.fillMaxWidth(), enabled = outcome == Outcome.RESTED || Experiment.findable(x.days, outcome) != null) { Text("Draw the lots and start") }
    }
}

@Composable
private fun Came(e: Experiment, x: Insights) {
    val r = remember(e, x) { e.result(x.days) }
    SectionCard {
        Dim("${e.start.format(shortDay)} to ${e.start.plusDays(e.draw.size.toLong()).format(shortDay)}")
        Title(e.trial.title)
        Text(r.title(e.outcome), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(r.text(e.trial, e.outcome))
        if (r.verdict == TrialResult.Verdict.CLEAR) Dim("One in twenty such results comes out by chance. If it matters to you, do it once more.")
    }
}
