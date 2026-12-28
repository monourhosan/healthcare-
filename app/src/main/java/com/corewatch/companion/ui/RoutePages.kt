package com.corewatch.companion.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corewatch.companion.AppViewModel
import com.corewatch.companion.insights.Insights
import com.corewatch.companion.insights.Route
import com.corewatch.companion.insights.RouteCode
import com.corewatch.companion.insights.RouteLine
import com.corewatch.companion.insights.RoutePoint
import com.corewatch.companion.insights.Scores
import com.corewatch.companion.insights.Stats
import com.corewatch.companion.insights.Stride
import com.corewatch.companion.insights.paceText
import com.corewatch.companion.report.shareFile
import com.corewatch.companion.walk.LiveRoute
import com.corewatch.companion.walk.RouteRecorder
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

// Where a walk went: the map, the live view while walking, and the list.

private fun km(metres: Double) = "%.2f km".format(metres / 1000)

/** Longitude and latitude on the drawing, as wide as they really are at that place. */
private class Plan(points: List<RoutePoint>, size: Size, pad: Float) {
    private val lon0 = points.first().lon
    private fun east(lon: Double) = (lon - lon0 + 540) % 360 - 180
    private val lats = points.minOf { it.lat } to points.maxOf { it.lat }
    private val lons = points.minOf { east(it.lon) } to points.maxOf { east(it.lon) }
    private val narrow = cos(Math.toRadians((lats.first + lats.second) / 2)).coerceAtLeast(0.01)

    /** Pixels for a degree of latitude. A very short way isn't blown up to the whole card. */
    private val scale = minOf((size.width - 2 * pad) / maxOf((lons.second - lons.first) * narrow, LEAST), (size.height - 2 * pad) / maxOf(lats.second - lats.first, LEAST))
    private val mid = Offset(size.width / 2, size.height / 2)
    val metre: Double = scale / 111_195.0

    fun at(lat: Double, lon: Double) = Offset(
        mid.x + ((east(lon) - (lons.first + lons.second) / 2) * narrow * scale).toFloat(), mid.y - ((lat - (lats.first + lats.second) / 2) * scale).toFloat(),
    )

    fun at(p: RoutePoint) = at(p.lat, p.lon)

    private companion object { const val LEAST = 200 / 111_195.0 }
}

/** The way as a drawing, north is up. There are no streets on it, because the app has no access to the internet. */
@Composable
internal fun RouteMap(line: RouteLine, height: Dp = 280.dp, live: Boolean = false) {
    val points = line.points
    if (points.size < 2) return
    val speeds = remember(line) { line.speeds() }
    val usual = remember(line) { Stats.median(speeds.filter { it > 0.3 }) ?: 1.0 }
    val marks = remember(line) { (if (line.metres > 16_000) 5 else 1).let { every -> generateSequence(every) { it + every }.takeWhile { it * 1000.0 <= line.metres }.map { it to line.place(it * 1000.0) }.toList() } }
    val m = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val ground = MaterialTheme.colorScheme.surfaceVariant
    val surface = MaterialTheme.colorScheme.surface
    Canvas(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(14.dp)).background(ground).semantics { contentDescription = "Drawing of the route, ${km(line.metres)} long" }) {
        // The strip at the bottom is for the scale.
        val plan = Plan(points, Size(size.width, size.height - 22.dp.toPx()), 26.dp.toPx())
        val way = points.map(plan::at)
        for (i in 1 until way.size) if (!points[i].starts) drawLine(surface, way[i - 1], way[i], 8.dp.toPx(), StrokeCap.Round)
        for (i in 1 until way.size) {
            // The way between two pieces isn't known.
            if (points[i].starts) drawLine(dim, way[i - 1], way[i], 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
            else drawLine(paceColor(speeds[i] / usual), way[i - 1], way[i], 4.5.dp.toPx(), StrokeCap.Round)
        }
        marks.forEach { (n, p) ->
            val o = plan.at(p.first, p.second)
            val t = m.measure("$n", TextStyle(color = ink, fontSize = 10.sp, fontWeight = FontWeight.Bold))
            drawCircle(surface, 8.5.dp.toPx(), o)
            drawText(t, topLeft = Offset(o.x - t.size.width / 2f, o.y - t.size.height / 2f))
        }
        drawCircle(surface, 7.dp.toPx(), way.first()); drawCircle(GoodGreen, 5.dp.toPx(), way.first())
        drawCircle(surface, 9.dp.toPx(), way.last()); drawCircle(if (live) EnergyBlue else ink, 6.dp.toPx(), way.last())
        // How long 100 metres or a kilometre are on this drawing.
        val bar = SCALES.lastOrNull { it * plan.metre <= size.width * 0.3 } ?: SCALES.first()
        val y = size.height - 14.dp.toPx()
        val x = 14.dp.toPx()
        drawLine(ink, Offset(x, y), Offset(x + (bar * plan.metre).toFloat(), y), 2.dp.toPx(), StrokeCap.Square)
        drawText(m, if (bar >= 1000) "${bar / 1000} km" else "$bar m", Offset(x, y - 17.dp.toPx()), TextStyle(color = ink, fontSize = 11.sp))
        drawText(m, "N ↑", Offset(size.width - 34.dp.toPx(), 10.dp.toPx()), TextStyle(color = dim, fontSize = 12.sp))
    }
}

private val SCALES = listOf(20, 50, 100, 200, 500, 1000, 2000, 5000, 10_000)
private fun paceColor(share: Double) = lerp(OxygenBlue, ActivityOrange, ((share - 0.8) / 0.4).toFloat().coerceIn(0f, 1f))

/** The shape of the way, as small as an icon. */
@Composable
private fun RouteShape(line: RouteLine) {
    val ground = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(ground)) {
        if (line.points.size < 2) return@Canvas
        val plan = Plan(line.points, size, 7.dp.toPx())
        val way = line.points.map(plan::at)
        for (i in 1 until way.size) if (!line.points[i].starts) drawLine(ActivityOrange, way[i - 1], way[i], 2.dp.toPx(), StrokeCap.Round)
    }
}

// ---------------------------------------------------------------- while walking

/** The walk that is going on, at the top of the page. Nothing when none is recorded. */
@Composable
internal fun LiveRouteCard(vm: AppViewModel, open: (String) -> Unit) {
    val r by vm.hub.routes.live.collectAsStateWithLifecycle()
    LiveCoachCard(vm)
    r?.let { LiveRouteCard(vm, it, open) }
}

@Composable
private fun LiveRouteCard(vm: AppViewModel, r: LiveRoute, open: (String) -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(r.start) { while (true) { now = System.currentTimeMillis(); delay(1_000) } }
    val s = ((now - r.start) / 1000).coerceAtLeast(0)
    SectionCard {
        CardTitle(Icons.Filled.Map, ActivityOrange, "Your walk")
        BigValue("%.2f".format(r.metres / 1000), "km", MaterialTheme.colorScheme.onSurface)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("time", if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60))
            Stat("a km, right now", r.pace?.let(::paceText) ?: "--")
            Stat("a km, on average", r.average?.let(::paceText) ?: "--")
        }
        when {
            r.lastFix == null -> Text("Looking for GPS. That works outdoors, under open sky, and takes up to a minute. You can walk already.")
            now - r.lastFix > 60_000 -> Text("No GPS signal right now. The way goes on in a straight line when it is back.")
        }
        val voice by vm.walkVoice.collectAsStateWithLifecycle()
        val coach by vm.hub.coach.live.collectAsStateWithLifecycle()
        if (voice && coach == null) SoundOff(vm)
        val line = remember(r.points.size) { RouteLine(r.points) }
        RouteMap(line, 220.dp, live = true)
        Button(onClick = { vm.stopWalk()?.let { open("route:$it") } }, Modifier.fillMaxWidth()) { Text("Stop and save") }
        Dim("You can lock the phone; it goes on recording.")
    }
}

// ---------------------------------------------------------------- switching it on

/** Whether routes can be recorded, looked at again whenever the user comes back to the app: null = yes. */
@Composable
internal fun rememberRouteProblem(vm: AppViewModel): String? {
    var problem by remember { mutableStateOf(vm.hub.routes.problem()) }
    LifecycleResumeEffect(Unit) { problem = vm.hub.routes.problem(); onPauseOrDispose { } }
    return problem
}

@Composable
internal fun RouteSwitches(vm: AppViewModel, /** The walk is one with spoken parts. */ parts: Boolean = false) {
    val on by vm.walkRoute.collectAsStateWithLifecycle()
    val voice by vm.walkVoice.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val problem = rememberRouteProblem(vm)
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.setWalkRoute(true); refused = !RouteRecorder.allowed(context) }
    val permissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    SwitchRow("Route with the phone's GPS", "Take the phone along. GPS runs only while a walk is recorded.", on) { if (it && !RouteRecorder.allowed(context)) ask.launch(permissions) else vm.setWalkRoute(it) }
    if (on && problem != null) {
        Text(problem + if (!RouteRecorder.allowed(context)) " Allow it \"while using the app\", with \"Precise\" switched on." else "", color = ink(PoorRed))
        val allowed = RouteRecorder.allowed(context)
        OutlinedButton(onClick = {
            if (allowed) runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            // After two times no, Android doesn't show its question any more.
            else if (refused) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            else ask.launch(permissions)
        }) { Text(if (allowed) "Switch it on" else if (refused) "Open the app's settings" else "Allow") }
    }
    if (on) SwitchRow("Say every kilometre", "A voice tells you the time, also with the phone in your pocket.", voice, vm::setWalkVoice)
    val how by vm.walkHow.collectAsStateWithLifecycle()
    if (parts || how.isNotEmpty() || on && voice) SoundOff(vm)
}

/** The length of the user's own steps, and what it changes. */
@Composable
internal fun StrideCard(s: Stride?) = SectionCard {
    Title("Your step length")
    if (s == null) {
        Text("The watch has no GPS. It counts your steps and guesses their length from your height.")
        Dim("Record one walk of a kilometre or more with the watch and the phone together. Then the app knows how long your steps really are, and corrects the distance of all your walks, also of the old ones.")
    } else {
        BigValue("${s.cm}", "cm a step", MaterialTheme.colorScheme.onSurface)
        val watch = (s.watch * 100).roundToInt()
        Text(
            if (abs(s.off) <= 2) "That is about what the watch counts with ($watch cm), so its distances are right."
            else "The watch counts with $watch cm. That makes its distances ${abs(s.off)} % too ${if (s.off > 0) "long" else "short"}. The app corrects them everywhere, also for walks without a route.",
        )
        Dim("Measured on ${if (s.walks == 1) "one walk" else "your last ${s.walks} walks"} with GPS. Health Connect still gets the watch's own distance.")
    }
}

// ---------------------------------------------------------------- pages

@Composable
internal fun RoutesPage(vm: AppViewModel, x: Insights, open: (String) -> Unit) {
    val logs by vm.logs.data.collectAsStateWithLifecycle()
    val times = rememberTimes()
    val routes = remember(logs) { RouteCode.all(logs).asReversed() }
    val live by vm.hub.routes.live.collectAsStateWithLifecycle()
    LiveRouteCard(vm, open)
    if (live == null) SectionCard {
        Title("Where you walked")
        Text("The app draws your way, measures how far it really was, and shows how fast you were on every kilometre.")
        StartWalk(vm, open, choose = true)
        RouteSwitches(vm)
        Dim("Your routes stay on this phone and in the backups you make. The app has no access to the internet, so it can't send them anywhere, and there are no streets on the drawings.")
    }
    StrideCard(x.stride)
    if (routes.isNotEmpty()) SectionCard {
        Title(if (routes.size == 1) "One route" else "${routes.size} routes")
        routes.take(100).forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().clickable { open("route:${r.id}") }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RouteShape(r.line)
                Column(Modifier.weight(1f)) {
                    Text(times.full(r.start))
                    Dim("${km(r.metres)} · ${Scores.hm((r.moving / 60_000.0).roundToInt())} · ${paceText(r.pace)} a km")
                }
                Icon(Icons.Filled.ChevronRight, "Open", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun RoutePage(vm: AppViewModel, x: Insights, id: String, open: (String) -> Unit, back: () -> Unit) {
    val logs by vm.logs.data.collectAsStateWithLifecycle()
    val r = remember(logs, id) { logs.all.firstOrNull { it.id == id }?.let(RouteCode::of) }
    if (r == null) { Text("This route is no longer stored."); return }
    val times = rememberTimes()
    Text(times.full(r.start), color = MaterialTheme.colorScheme.onSurfaceVariant)
    RouteCards(vm, r, back)
    val data by vm.repo.data.collectAsStateWithLifecycle()
    rememberPaceReport(logs, data, r.start, r.end)?.let { PacedCard(it) }
    x.walking.walks.firstOrNull { it.route == id && it.id != null }?.let { w -> TextButton(onClick = { open("workout:${w.id}") }) { Text("Heart rate and steps of this walk") } }
}

/** The map, the kilometres, and what can be done with a route. */
@Composable
internal fun RouteCards(vm: AppViewModel, r: Route, afterDelete: () -> Unit) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    val splits = remember(r) { r.line.splits() }
    SectionCard {
        BigValue("%.2f".format(r.metres / 1000), "km", MaterialTheme.colorScheme.onSurface)
        RouteMap(r.line)
        Dim("Blue is slower than usual on this walk, orange is faster.")
        SummaryRow("Average pace", "${paceText(r.pace)} a kilometre")
        SummaryRow("Walking, without the stops", Scores.hm((r.moving / 60_000.0).roundToInt()))
        SummaryRow("From start to end", Scores.hm(((r.end - r.start) / 60_000.0).roundToInt()))
        remember(r) { r.line.climb() }?.let { SummaryRow("Uphill, all in all", "about $it m") }
        if (!r.whole) Dim("Where the line is dashed, GPS was gone or you were faster than on foot. That part isn't counted.")
    }
    if (splits.isNotEmpty()) SectionCard {
        Title("Every kilometre")
        val best = splits.minOf { it.pace }
        splits.forEach { s ->
            val whole = s.metres >= 999
            BarRow(if (whole) "Kilometre ${s.number}" else "The last ${"%.2f".format(s.metres / 1000)} km", paceText(s.pace) + if (whole) "" else " a km", (best / s.pace).toFloat(), if (whole && s.pace == best && splits.size > 1) FoodGreen else ActivityOrange)
        }
        Dim("Minutes and seconds for a kilometre, without the stops. The longer the bar, the faster.")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            runCatching {
                val file = File(File(context.cacheDir, "reports").apply { mkdirs() }, "walk.gpx")
                file.writeText(RouteCode.gpx(r))
                context.startActivity(shareFile(context, file, "application/gpx+xml", "Share the route"))
            }.onFailure { vm.hub.say("No app can take the route") }
        }) { Text("Open in a map app") }
        TextButton(onClick = { ask = true }) { Text("Delete the route") }
    }
    Dim("The map app gets a file with the places and times of this walk. Whoever sees it can see where you started.")
    if (ask) AlertDialog(
        onDismissRequest = { ask = false }, title = { Text("Delete this route?") }, text = { Text("Your walk stays, with its steps and heart rate. The route can't be brought back.") },
        confirmButton = { TextButton(onClick = { ask = false; vm.logs.remove(r.id); afterDelete() }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { ask = false }) { Text("Keep") } },
    )
}
