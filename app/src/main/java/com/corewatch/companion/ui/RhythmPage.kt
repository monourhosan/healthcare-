package com.corewatch.companion.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corewatch.companion.AppViewModel
import com.corewatch.companion.insights.DayWindows
import com.corewatch.companion.insights.DayWindows.Part
import com.corewatch.companion.insights.Insights
import com.corewatch.companion.insights.Scores
import com.corewatch.companion.insights.UsualNight
import com.corewatch.companion.sleep.SleepAnalysis
import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val DaylightGold = Color(0xFFF2B51D)
internal val CoffeeBrown = Color(0xFFA9733A)
private val WindDownLilac = Color(0xFFB79CF0)

private fun clock(minute: Int) = SleepAnalysis.clockOfMinutes(Math.floorMod(minute, 1440))

/** The minute of the day at [ms]. */
private fun Insights.minuteOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).run { hour * 60 + minute }

/** What the day is good for now: a few words, and the time that goes with them. */
internal fun DayWindows.word(minute: Int): Pair<String, String> = when (at(minute)) {
    Part.LIGHT -> "Daylight" to "best until ${clock(lightUntil)}"
    Part.COFFEE -> "Last coffee" to "until ${clock(coffee)}"
    Part.DAY -> "Wind down" to "from ${clock(windDown)}"
    Part.WIND_DOWN -> "Wind down now" to "asleep by ${clock(bed)}"
    Part.SLEEP -> "Sleep" to "until ${clock(wake)}"
}

/** The day in a circle, noon on top and midnight at the bottom, like the way of the sun. [walks] are minutes of the day. */
@Composable
private fun DayDial(w: DayWindows, now: Int, walks: List<IntRange>) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val hand = MaterialTheme.colorScheme.onSurface
    val back = MaterialTheme.colorScheme.surfaceContainerHigh
    val m = rememberTextMeasurer()
    val style = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    val labels = listOf(12 * 60, 18 * 60, 0, 6 * 60).map { it to clock(it).replace(":00", "") }
    val (title, sub) = w.word(now)
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(264.dp).semantics(mergeDescendants = true) {
                contentDescription = "Your day in a circle. Now ${clock(now)}: $title, $sub. Sleep ${clock(w.bed)} to ${clock(w.wake)}, daylight until ${clock(w.lightUntil)}, last coffee ${clock(w.coffee)}."
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                fun degrees(minute: Int) = (minute - 12 * 60) / 4f - 90f
                fun ring(from: Int, to: Int, color: Color, inset: Float, width: Float, whole: Boolean = false) {
                    val at = inset + width / 2
                    drawArc(color, degrees(from), if (whole) 360f else Math.floorMod(to - from, 1440) / 4f, false, Offset(at, at), Size(size.width - 2 * at, size.height - 2 * at), style = Stroke(width, cap = StrokeCap.Butt))
                }
                val wide = 24.dp.toPx()
                val thin = 7.dp.toPx()
                val inner = wide + 4.dp.toPx()
                ring(0, 0, track, 0f, wide, whole = true)
                ring(w.wake, w.lightUntil, DaylightGold, 0f, wide)
                ring(w.windDown, w.bed, WindDownLilac, 0f, wide)
                ring(w.bed, w.wake, SleepPurple, 0f, wide)
                walks.forEach { ring(it.first, it.last, ActivityOrange, 0f, wide) }
                if (w.at(w.wake) == Part.LIGHT && Math.floorMod(w.bed - w.wake, 1440) > DayWindows.COFFEE_MIN) ring(w.wake, w.coffee, CoffeeBrown, inner, thin)
                val r = size.width / 2
                fun place(minute: Int, distance: Float): Offset { val a = degrees(minute) / 180 * PI; return Offset(r + (cos(a) * distance).toFloat(), r + (sin(a) * distance).toFloat()) }
                drawLine(back, place(now, r - inner - thin - 2.dp.toPx()), place(now, r), 7.dp.toPx())
                drawLine(hand, place(now, r - inner - thin - 2.dp.toPx()), place(now, r), 3.dp.toPx(), StrokeCap.Round)
                labels.forEach { (minute, text) ->
                    val t = m.measure(text, style)
                    // The labels stand inside the rings, so that nothing is cut off at the edge.
                    val c = place(minute, r - inner - thin - 6.dp.toPx() - (if (minute % (12 * 60) == 0) t.size.height else t.size.width) / 2f)
                    drawText(t, topLeft = Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
                }
            }
            Column(Modifier.width(118.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(sub, fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A window of the day: its colour on the dial, its name, its time and why it matters. */
@Composable
private fun WindowRow(color: Color, name: String, time: String, why: String, onClick: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(color, CircleShape))
            Spacer(Modifier.width(10.dp))
            Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(time, fontWeight = FontWeight.SemiBold)
        }
        Dim(why, Modifier.padding(start = 22.dp))
    }
}

/** Your day: when daylight, coffee, quiet and sleep fit best, from the user's own nights. */
@Composable
internal fun RhythmPage(vm: AppViewModel, x: Insights, open: (String) -> Unit) {
    val n by vm.nudges.collectAsStateWithLifecycle()
    val now = rememberNow()
    val w = x.windows
    val walks = x.walking.walks.filter { it.start >= x.midnight() }
    SectionCard {
        DayDial(w, x.minuteOf(now), walks.map { x.minuteOf(it.start)..x.minuteOf(it.end) })
        val u = x.usualNight
        if (u != null) Dim("Built on your last ${u.nights} nights: you usually sleep from ${clock(u.bed)} to ${clock(u.wake)}.")
        else Learning(x.days.count { it.bedMin != null }, UsualNight.MIN_NIGHTS, "nights", "Until then the times go by getting up at ${clock(w.wake)}.")
    }
    SectionCard {
        WindowRow(DaylightGold, "Daylight", "until ${clock(w.lightUntil)}", "Go outside in the first two hours after getting up, also under clouds. Morning light keeps your body clock on time, and a walk then counts twice.")
        WindowRow(CoffeeBrown, "Last coffee", "until ${clock(w.coffee)}", "A cup after that still costs you sleep. A strong pre-workout drink needs even longer: not after ${clock(w.strong)}.")
        WindowRow(WindDownLilac, "Wind down", "from ${clock(w.windDown)}", "Dim the light, put the phone away and do something quiet.")
        WindowRow(SleepPurple, "Sleep", "${clock(w.bed)} to ${clock(w.wake)}", "The ${Scores.hm(x.sleepPlan.needMin)} you need tonight. Tap to see why.") { open("plan") }
        if (walks.isNotEmpty()) WindowRow(ActivityOrange, "Walks today", "${walks.sumOf { it.minutes }} min", walks.joinToString(", ") { "${clock(x.minuteOf(it.start))} to ${clock(x.minuteOf(it.end))}" }) { open("walking") }
    }
    SectionCard {
        SwitchRow("Remind me of the last coffee", "Half an hour before. The time follows your bedtime.", n.coffee) { vm.setNudges(n.copy(coffee = it)) }
    }
    Dim("The caffeine times are averages from 24 studies. If coffee never keeps you awake, yours may be later.")
}
