package com.corewatch.companion.walk

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.corewatch.companion.CoreWatchApp
import com.corewatch.companion.MainActivity
import com.corewatch.companion.R
import com.corewatch.companion.WatchHub
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.data.Sports
import com.corewatch.companion.insights.Fix
import com.corewatch.companion.insights.RouteCode
import com.corewatch.companion.insights.RouteLine
import com.corewatch.companion.insights.RoutePoint
import com.corewatch.companion.insights.RouteTracker
import com.corewatch.companion.insights.kilometreText
import com.corewatch.companion.insights.paceText
import com.corewatch.companion.train.Routines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileWriter
import java.util.Locale

/** The route that is being recorded right now. */
class LiveRoute(
    val start: Long, val points: List<RoutePoint>, val metres: Double, /** In motion, ms. */ val moving: Long,
    /** Metres a second over the last minute, 0 when standing. */ val speed: Double,
    /** Time of the last position that counted, null while the phone still looks for satellites. */ val lastFix: Long?,
) {
    /** Seconds for a kilometre: over the last minute, and since the start. */
    val pace: Double? get() = speed.takeIf { it > 0.3 }?.let { 1000 / it }
    val average: Double? get() = if (metres >= 100) moving / metres else null
}

/**
 * Records where a walk goes, with the phone's GPS; the watch has none. The route stays on this phone: the app has no access
 * to the internet.
 *
 * Every position is also written to a file at once. When Android ends the app in the middle of a walk, the way up to there
 * is kept at the next start.
 */
class RouteRecorder(private val app: Application, private val hub: WatchHub) {
    val live = MutableStateFlow<LiveRoute?>(null)

    private var tracker = RouteTracker()
    private var start = 0L
    private var out: FileWriter? = null
    private var ticker: Job? = null

    /** Kilometres already spoken. */
    private var said = 0

    /** The watch records the same walk, so its end is the end of the route too. */
    private var withWatch = false
    private var sport: Int? = null
    private var target: Pair<Double, String>? = null
    private val manager get() = app.getSystemService(NotificationManager::class.java)
    private fun fileOf(start: Long) = File(app.filesDir, "$FILE$start.txt")

    /** What is in the way of recording, in words for the user, or null. */
    fun problem(): String? = when {
        !allowed(app) -> "The app may not see your precise location yet."
        !gpsOn(app) -> "Location is switched off on this phone."
        else -> null
    }

    /** Starts to record. The app has to be on screen: Android gives no location to one that starts it in the background. */
    fun begin() {
        if (live.value != null) return
        problem()?.let { hub.say(it); return }
        go(System.currentTimeMillis())
        // Not startForegroundService: that would crash the app when Android then refuses the location after all.
        runCatching { app.startService(Intent(app, RouteService::class.java)) }.onFailure { failed(it) }
    }

    private fun go(at: Long) {
        manager.cancel(ID_ASK)
        start = at
        tracker = RouteTracker()
        said = 0
        withWatch = (hub.sportState.value ?: 0) != 0
        out = runCatching { FileWriter(fileOf(at)) }.getOrNull()
        show()
        ticker = hub.scope.launch { while (true) { delay(10_000); tick() } }
    }

    internal fun failed(e: Throwable) {
        Log.w(TAG, "Couldn't record the route", e)
        hub.say("The phone didn't let the app use GPS: ${e.message}")
        end()
        fileOf(start).delete()
    }

    fun onFix(f: Fix) {
        if (live.value == null) return
        if (f.accuracy <= RouteTracker.POOR) out?.let { w -> runCatching { w.write("${f.time},${f.lat},${f.lon},${f.accuracy},${f.altitude ?: ""}\n"); w.flush() } }
        if (!tracker.add(f)) return
        announce()
        show()
    }

    private fun show() { live.value = LiveRoute(start, tracker.points.toList(), tracker.metres, tracker.moving, tracker.speed(System.currentTimeMillis()), tracker.last?.time) }

    private fun tick() {
        val moved = tracker.points.lastOrNull()?.time ?: start
        // Nobody stopped it: the walk ended when the last way was made.
        if (System.currentTimeMillis() - moved > IDLE) { finish(moved); return }
        show()
        manager.notify(ID_LIVE, notification())
    }

    private fun announce() {
        target?.let { (m, text) -> if (tracker.metres >= m) { target = null; hub.voice.say(text) } }
        val km = (tracker.metres / 1000).toInt()
        if (km <= said) return
        said = km
        val last = RouteLine(tracker.points).splits().getOrNull(km - 1) ?: return
        if (hub.prefs.walkVoice) hub.voice.say(kilometreText(km, tracker.moving, last.pace))
    }

    /** Says [text] when the walk is [metres] longer than now. */
    fun tellAfter(metres: Double, text: String) { target = (tracker.metres + metres) to text }

    /** Ends the recording and keeps the route. Returns its id, or null when there is none worth keeping. */
    fun finish(at: Long = System.currentTimeMillis()): String? {
        if (live.value == null) return null
        tracker.close()
        val t = tracker
        val from = start
        end()
        if (t.metres < SHORTEST) {
            hub.say(if (t.points.isEmpty()) "GPS found no signal, so there is no route" else "The route was too short to keep")
            fileOf(from).delete()
            return null
        }
        hub.say("Route saved: %.2f km".format(t.metres / 1000))
        hub.scope.launch { keep(t, from, maxOf(at, t.points.last().time)) }
        return "route-$from"
    }

    private suspend fun keep(t: RouteTracker, from: Long, at: Long) {
        hub.logs.put(listOf(RouteCode.entry(t, from, at)))
        // Only now it is safe.
        fileOf(from).delete()
    }

    private fun end() {
        live.value = null
        target = null
        ticker?.cancel()
        runCatching { out?.close() }
        out = null
        hub.voice.finish()
        RouteService.stop()
        manager.cancel(ID_LIVE)
    }

    /** Keeps the routes that were being recorded when Android ended the app. */
    suspend fun recover() {
        val files = withContext(Dispatchers.IO) { app.filesDir.listFiles { f -> f.name.startsWith(FILE) }.orEmpty().toList() }
        if (files.isEmpty()) return
        val known = hub.logs.data.first { it.loaded }.of(LogKind.ROUTE).map { it.id }.toSet()
        for (f in files) {
            val from = f.name.removePrefix(FILE).removeSuffix(".txt").toLongOrNull()
            if (from != null && from == start && live.value != null) continue
            val t = RouteTracker()
            withContext(Dispatchers.IO) { runCatching { f.readLines() }.getOrDefault(emptyList()) }.forEach { line -> read(line)?.let(t::add) }
            t.close()
            if (from != null && "route-$from" !in known && t.metres >= SHORTEST) { keep(t, from, t.points.last().time); Log.i(TAG, "Kept a route that was interrupted") } else f.delete()
        }
    }

    private fun read(line: String): Fix? = line.split(',').takeIf { it.size == 5 }?.let { l ->
        Fix(l[0].toLongOrNull() ?: return null, l[1].toDoubleOrNull() ?: return null, l[2].toDoubleOrNull() ?: return null, l[3].toFloatOrNull() ?: return null, l[4].toDoubleOrNull())
    }

    /** The watch says that a workout began, was paused or ended. */
    fun onSport(state: Int) {
        val before = sport
        sport = state
        if (live.value != null) {
            if (state != 0) withWatch = true else if (withWatch) finish()
            return
        }
        if (state != 1 || (before ?: 0) != 0 || !Sports.isWalk(hub.activeSport.value) || hub.coach.live.value != null) return
        val route = hub.prefs.walkRoute && problem() == null
        val parts = Routines.walk(hub.prefs.walkHow) != null
        if (route || parts) { if (hub.visible) hub.joinWalk() else ask(route, parts) }
    }

    /** A walk was started on the watch. Only a tap may switch on GPS or the voice when the app isn't open. */
    private fun ask(route: Boolean, parts: Boolean) {
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ASK, "Record the route?", NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(
            ID_ASK, Notification.Builder(app, CHANNEL_ASK).setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(if (!parts) "Record the route too?" else if (route) "Record the route and lead you?" else "Shall the phone lead you?")
                .setContentText("Your walk has begun. Tap " + if (!parts) "to switch on the phone's GPS." else if (route) "to start GPS and the spoken parts." else "to start the spoken parts.")
                .setContentIntent(open(ID_ASK) { putExtra(MainActivity.EXTRA_ROUTE, true) }).setAutoCancel(true).setTimeoutAfter(15 * 60_000L).build(),
        )
    }

    private fun open(code: Int, extra: Intent.() -> Unit = {}) = PendingIntent.getActivity(
        app, code, Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.PAGE_TODAY).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply(extra),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun notification(): Notification {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Route of a walk", NotificationManager.IMPORTANCE_LOW))
        val r = live.value
        val stop = PendingIntent.getService(app, ID_LIVE, Intent(app, RouteService::class.java).setAction(RouteService.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle("Recording your route")
            .setContentText(if (r?.lastFix == null) "Looking for GPS. It works outdoors." else listOfNotNull("%.2f km".format(r.metres / 1000), r.average?.let { "${paceText(it)} a kilometre" }).joinToString(" · "))
            .setWhen(start).setShowWhen(true).setUsesChronometer(true).setOngoing(true).setOnlyAlertOnce(true).setCategory("workout")
            .setContentIntent(open(ID_LIVE)).addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }.build()
    }

    /** Debug builds only: a recording without GPS that began at [at]; the positions come through [onFix]. */
    internal fun pretend(at: Long) { if (live.value == null) go(at) }

    companion object {
        internal const val TAG = "CoreWatch"
        internal const val ID_LIVE = 51
        private const val ID_ASK = 52
        private const val CHANNEL = "route"
        private const val CHANNEL_ASK = "route_ask"
        private const val FILE = "route-"

        /** Less than this many metres isn't kept. */
        private const val SHORTEST = 200.0

        /** Without getting any further for this long, the walk is over. */
        private const val IDLE = 30 * 60_000L

        fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        fun gpsOn(context: Context) = runCatching { context.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
    }
}

/** Keeps GPS running with the screen off, and shows in a notification that it does. */
class RouteService : Service() {
    private val recorder get() = (application as CoreWatchApp).hub.routes
    private var wakeLock: PowerManager.WakeLock? = null

    private val listener = object : LocationListener {
        // By the phone's own clock, as everything from the watch, and not by the time of the satellites.
        override fun onLocationChanged(l: Location) = recorder.onFix(
            Fix(System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000, l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else 99f, if (l.hasAltitude()) l.altitude else null),
        )

        // Written out, because on Android 10 these have no body of their own and would crash.
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission") // Asked for before the service starts; without it the call throws, and that is caught.
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) recorder.finish()
        if (recorder.live.value == null) { stopSelf(); return START_NOT_STICKY }
        if (running === this) return START_NOT_STICKY
        running = this
        runCatching {
            startForeground(RouteRecorder.ID_LIVE, recorder.notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            getSystemService(LocationManager::class.java).requestLocationUpdates(LocationManager.GPS_PROVIDER, EVERY, 0f, listener, Looper.getMainLooper())
            wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CoreWatch:route").apply { setReferenceCounted(false); acquire(LONGEST) }
        }.onFailure { recorder.failed(it) }
        // When Android ends the app, it may not go on with GPS in the background. What there is gets kept, see recover().
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (running === this) running = null
        runCatching { getSystemService(LocationManager::class.java).removeUpdates(listener) }
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.corewatch.companion.ROUTE_STOP"
        private const val EVERY = 2_000L
        private const val LONGEST = 12 * 3_600_000L
        private var running: RouteService? = null

        fun stop() { running?.stopSelf(); running = null }
    }
}
