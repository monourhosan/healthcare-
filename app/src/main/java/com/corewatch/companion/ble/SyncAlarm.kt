package com.corewatch.companion.ble

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.corewatch.companion.CoreWatchApp
import java.time.LocalTime

/** When a sleeping phone wakes up for the next sync. No Android code, so it can be tested on its own. */
object SyncPace {
    /** The watch notes down a new value this often. */
    const val DAY_MS = 10 * 60_000L
    /** At night nobody waits for new numbers. */
    const val NIGHT_MS = 30 * 60_000L
    /** Android may put an alarm off by three quarters of its time. Anything longer than this isn't normal any more. */
    const val TOO_LONG_MS = 75 * 60_000L
    /** So many far too late syncs, and the app keeps the phone awake again. */
    const val LATE_LIMIT = 3

    /** Late syncs only add up when they come close together: one now and then has a reason of its own. */
    private const val LATE_WITHIN_MS = 7 * 86_400_000L

    fun wait(hour: Int): Long = if (hour < 6) NIGHT_MS else DAY_MS

    /** The number of late syncs, now that there is another one; the last was at [last]. */
    fun late(count: Int, last: Long, now: Long): Int = if (now - last > LATE_WITHIN_MS) 1 else count + 1
}

/**
 * Wakes the phone for the regular sync, so that it may sleep in between. The app used to keep the phone awake day and night
 * while the watch was linked. The watch itself keeps its readings for a week, so an alarm that comes late loses nothing.
 * It also brings the link back when Android ended the app, or when the pause between two tries stands still with the phone.
 */
class SyncAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as CoreWatchApp).hub.onSyncAlarm()
    }

    companion object {
        private const val CODE = 25

        private fun intent(context: Context) =
            PendingIntent.getBroadcast(context, CODE, Intent(context, SyncAlarm::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /** The next sync from now on. An alarm that was set before is replaced. */
        fun set(context: Context) = context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + SyncPace.wait(LocalTime.now().hour), intent(context))

        fun cancel(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(intent(context))
    }
}
