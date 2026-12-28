package com.corewatch.companion.walk

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.corewatch.companion.CoreWatchApp
import com.corewatch.companion.MainActivity
import com.corewatch.companion.R
import com.corewatch.companion.WatchHub
import com.corewatch.companion.data.LogEntry
import com.corewatch.companion.data.LogKind
import com.corewatch.companion.train.Paced
import com.corewatch.companion.train.PacedPart
import com.corewatch.companion.train.Routine
import com.corewatch.companion.train.Step
import com.corewatch.companion.train.Timer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The guided walk or run that is going on. */
class LivePart(val routine: Routine, val index: Int, /** Seconds left in this part. */ val left: Int, val paused: Boolean) {
    val step: Step get() = routine.steps[index]
    val next: Step? get() = routine.steps.getOrNull(index + 1)
}

/**
 * Leads through the fast and easy parts of a walk or run with voice and vibration, so the phone can stay in the pocket. It
 * runs next to the recording: when the parts are over, the walk is still being recorded.
 */
class WalkCoach(private val app: Application, private val hub: WatchHub) {
    val live = MutableStateFlow<LivePart?>(null)

    private var routine: Routine? = null
    private var plan: Pair<String, Int>? = null
    private var index = -1
    private var ticker: Job? = null

    /** Milliseconds done before the last pause, and since when it goes on; 0 = paused. By the phone's running clock. */
    private var before = 0L
    private var since = 0L
    private val elapsed get() = before + if (since == 0L) 0 else SystemClock.elapsedRealtime() - since

    private val parts = ArrayList<PacedPart>()
    private var partSince = 0L
    private var reminded = false

    /** The watch records the same walk, so its end is the end here too. */
    private var withWatch = false
    private val manager get() = app.getSystemService(NotificationManager::class.java)

    /** Starts to lead. The app has to be on screen. [planId] and [session] when it belongs to a training plan. */
    fun begin(r: Routine, planId: String? = null, session: Int = 0) {
        if (live.value != null) return
        routine = r
        plan = planId?.let { it to session }
        index = -1
        before = 0; since = SystemClock.elapsedRealtime()
        parts.clear()
        withWatch = (hub.sportState.value ?: 0) != 0
        tick()
        ticker = hub.scope.launch { while (true) { delay(1000 - elapsed % 1000); tick() } }
        runCatching { app.startService(Intent(app, CoachService::class.java)) }.onFailure { Log.w(RouteRecorder.TAG, "The guided walk runs without its notification", it) }
    }

    private fun tick() {
        val r = routine ?: return
        if (since == 0L) return
        val p = Timer.at(r.steps, (elapsed / 1000).toInt())
        if (p.done) { end(whole = true); return }
        val new = p.index != index
        val step = r.steps[p.index]
        if (new) {
            closePart()
            index = p.index
            partSince = System.currentTimeMillis()
            reminded = false
            hub.voice.say(Timer.cue(r.steps, index))
            buzz(!step.rest)
        } else if (!reminded && !step.rest && step.seconds >= 150 && p.left <= 60) { reminded = true; hub.voice.say("One more minute.") }
        live.value = LivePart(r, p.index, p.left, false)
        if (new) showAgain()
    }

    private fun closePart() {
        val r = routine ?: return
        val now = System.currentTimeMillis()
        if (partSince > 0 && index >= 0 && now - partSince >= 1000) parts += PacedPart(partSince, now, r.steps[index].rest)
        partSince = 0
    }

    private fun pause() {
        val l = live.value ?: return
        if (since == 0L) return
        before = elapsed; since = 0
        closePart()
        live.value = LivePart(l.routine, l.index, l.left, true)
        showAgain()
    }

    private fun goOn() {
        if (live.value == null || since != 0L) return
        since = SystemClock.elapsedRealtime()
        partSince = System.currentTimeMillis()
        tick()
        showAgain()
    }

    /** On to the next part before this one is over. */
    fun skip() {
        val r = routine ?: return
        before = Timer.startOf(r.steps, index + 1) * 1000L
        since = SystemClock.elapsedRealtime()
        tick()
    }

    /** Ends the parts and writes them down. The walk itself goes on being recorded. */
    fun end(whole: Boolean = false) {
        val r = routine ?: return
        closePart()
        ticker?.cancel()
        live.value = null
        routine = null
        if (whole) hub.voice.say(if (r.group == "Walk") "That was all. Well done. Walk on for as long as you like." else "Finished. Well done.")
        val seconds = parts.sumOf { it.to - it.from } / 1000
        // Less than a minute was only a look.
        if (seconds >= 60) {
            val now = System.currentTimeMillis()
            val entries = mutableListOf(LogEntry(LogKind.GUIDED, now, seconds / 60.0, if (withWatch) 1.0 else null, r.name, Paced.code(r.id, parts), "guided-${parts.first().from}"))
            plan?.takeIf { whole }?.let { (id, n) -> entries += LogEntry(LogKind.PLAN, now, n.toDouble(), text = r.name, extra = id, id = "plan-$id-$n") }
            hub.logs.add(*entries.toTypedArray())
        }
        CoachService.stop()
        manager.cancel(ID)
        hub.voice.finish()
    }

    /** The watch says that its recording began, was paused or ended. */
    fun onSport(state: Int) {
        if (live.value == null) return
        when (state) {
            0 -> if (withWatch) end()
            2 -> { withWatch = true; pause() }
            else -> { withWatch = true; goOn() }
        }
    }

    /** One long buzz for fast, two short ones for easy. */
    private fun buzz(fast: Boolean) {
        runCatching {
            val v = if (Build.VERSION.SDK_INT >= 31) app.getSystemService(VibratorManager::class.java).defaultVibrator else app.getSystemService(Vibrator::class.java)
            val e = VibrationEffect.createWaveform(if (fast) longArrayOf(0, 800) else longArrayOf(0, 200, 200, 200), -1)
            // As an alarm, because Android drops other vibrations of an app that isn't on screen.
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") v.vibrate(e, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun showAgain() { if (CoachService.on) manager.notify(ID, notification()) }

    fun notification(): Notification {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Guided walks", NotificationManager.IMPORTANCE_LOW))
        val l = live.value
        val stop = PendingIntent.getService(app, ID, Intent(app, CoachService::class.java).setAction(CoachService.ACTION_END), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(
            app, ID, Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.PAGE_TODAY).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(l?.step?.name ?: "Guided walk")
            .setContentText(l?.let { (if (it.paused) "Paused" else "Part ${it.index + 1} of ${it.routine.steps.size}") + (it.next?.let { n -> " · next: ${n.name}" } ?: "") })
            .setShowWhen(l?.paused == false).setUsesChronometer(l?.paused == false).setChronometerCountDown(true).setWhen(System.currentTimeMillis() + (l?.left ?: 0) * 1000L)
            .setOngoing(true).setOnlyAlertOnce(true).setCategory("workout").setContentIntent(open).addAction(Notification.Action.Builder(null, "End the parts", stop).build())
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }.build()
    }

    companion object {
        internal const val ID = 53
        private const val CHANNEL = "coach"
    }
}

/** Keeps the voice going with the screen off, and shows in a notification which part it is. */
class CoachService : Service() {
    private val coach get() = (application as CoreWatchApp).hub.coach
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END) coach.end()
        val l = coach.live.value
        if (l == null) { stopSelf(); return START_NOT_STICKY }
        if (running === this) return START_NOT_STICKY
        running = this
        runCatching {
            startForeground(WalkCoach.ID, coach.notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
            // Longer than the parts, for the pauses.
            wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CoreWatch:coach").apply { setReferenceCounted(false); acquire(l.routine.minutes * 60_000L + 3_600_000L) }
        }.onFailure { Log.w(RouteRecorder.TAG, "The guided walk can't keep the phone awake", it); stop() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (running === this) running = null
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        const val ACTION_END = "com.corewatch.companion.COACH_END"
        private var running: CoachService? = null
        val on: Boolean get() = running != null
        fun stop() { running?.stopSelf(); running = null }
    }
}
