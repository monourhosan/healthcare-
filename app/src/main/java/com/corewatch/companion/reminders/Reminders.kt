package com.corewatch.companion.reminders

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.corewatch.companion.CoreWatchApp
import com.corewatch.companion.MainActivity
import com.corewatch.companion.R
import com.corewatch.companion.data.AppPrefs
import com.corewatch.companion.data.Reading
import com.corewatch.companion.insights.BodySigns
import com.corewatch.companion.island.IslandKind
import com.corewatch.companion.island.IslandMessage
import com.corewatch.companion.sleep.SleepAnalysis
import com.corewatch.companion.sleep.SleepReport
import java.time.ZonedDateTime

/**
 * Three small helpers that work without opening the app: last night's result in the morning, a warning before the
 * watch runs empty, and a nudge when it is time to wind down for bed. Each has its own switch (My Watch > Reminders).
 */
class Reminders(private val context: Context, private val prefs: AppPrefs) {

    /** The watch reported its battery level. */
    fun onBattery(percent: Int, charging: Boolean) {
        prefs.lastBattery = percent
        prefs.batteryMark = ReminderRules.mark(prefs.batteryMark, percent, charging, System.currentTimeMillis())
        val (warn, warned) = ReminderRules.battery(percent, charging, prefs.batteryWarned)
        if (warned != prefs.batteryWarned) prefs.batteryWarned = warned
        if (warn && prefs.remindBattery) showBattery(percent)
        if (!warned) { manager.cancel(ID_BATTERY); island.dismiss(ID_BATTERY) }
    }

    /**
     * New readings are in. [report] works out the sleep report, and is only called when there is a night to show. The day's
     * only health notice is part of this one: with [signs] worth telling, they take the place of the sleep summary. A night
     * that went on after it was shown is put right without a sound. [steps] gives the steps since a time.
     */
    fun onSynced(nights: List<Reading>, steps: (Long) -> Int, signs: BodySigns?, resting: Boolean, report: (Reading) -> SleepReport?) {
        val tell = ReminderRules.tellSigns(signs?.level, resting, prefs.remindSigns, prefs.remindMinor)
        if (!prefs.remindMorning && !tell) return
        val now = System.currentTimeMillis()
        val fresh = ReminderRules.nightToShow(nights, prefs.lastNightShown, now, steps)
        val night = fresh ?: ReminderRules.nightThatGrew(nights, prefs.lastNightShown, prefs.lastNightMin, now, steps) ?: return
        val r = report(night) ?: return
        prefs.lastNightShown = night.id
        prefs.lastNightMin = (night.value * 60).toInt()
        if (tell) showSigns(signs!!, r, quiet = fresh == null) else showMorning(r, quiet = fresh == null)
    }

    fun showSigns(s: BodySigns, r: SleepReport?, quiet: Boolean = false) = show(
        ID_MORNING, IslandKind.HEART, "${s.level?.word ?: "Body signs"} this morning",
        s.reasons.joinToString(". ") { it.trimEnd('.') } + ". Take it easy and see how you feel. Often it is a late meal, alcohol, stress or a hard workout, and not an illness." +
            (r?.let { " You slept ${SleepAnalysis.hm(it.asleepMin)}, sleep score ${it.score}." } ?: ""),
        page = PAGE_SIGNS, short = "Signs", lockedTitle = "Good morning", quiet = quiet,
    )

    private class Tonight(val bed: Int, val wake: Int) { val sleepMin get() = Math.floorMod(wake - bed, 1440) }
    private val tonight get() = prefs.tonight.let { Tonight(it.first, it.second) }

    /** The sleep plan was worked out again. The reminders go by the same times that the app shows. */
    fun onPlan(bed: Int, wake: Int) {
        if (prefs.tonight == bed to wake) return
        prefs.tonight = bed to wake
        scheduleBedtime()
    }

    /** Sets, moves or removes the alarm for the bedtime reminder. Safe to call at any time. */
    fun scheduleBedtime() {
        val alarms = context.getSystemService(AlarmManager::class.java)
        fun alarm(id: Int) = PendingIntent.getBroadcast(
            context, id, Intent(context, Bedtime::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val onTime = alarm(0)
        val whileAsleep = alarm(1)
        alarms.cancel(onTime)
        alarms.cancel(whileAsleep)
        if (!prefs.remindBedtime) return
        val at = ReminderRules.next(ZonedDateTime.now(), ReminderRules.remindAt(tonight.wake, tonight.sleepMin)).toInstant().toEpochMilli()
        // Being exact would need a special permission. The first alarm comes within 10 minutes, but not while the phone
        // is in deep sleep; the second one also comes then, but Android may take up to an hour. The one that fires
        // first sets both again for the next day.
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, onTime)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, whileAsleep)
    }

    fun showBattery(percent: Int) = show(
        ID_BATTERY, IslandKind.BATTERY, "Watch battery $percent%",
        "Charge the watch soon, so your steps and tonight's sleep are recorded without a gap.", page = null, short = "$percent%",
    )

    fun showMorning(r: SleepReport, quiet: Boolean = false) = show(
        ID_MORNING, IslandKind.SLEEP, "You slept ${SleepAnalysis.hm(r.asleepMin)}",
        "Sleep score ${r.score}. ${r.title}, from ${SleepAnalysis.clock(r.start)} to ${SleepAnalysis.clock(r.end)}. " +
            "Tip: ${r.improve.first()}",
        page = PAGE_SLEEP_REPORT, short = SleepAnalysis.hm(r.asleepMin), quiet = quiet,
    )

    /** It is evening, and the watch would run empty before the morning. */
    fun chargeNow(now: ZonedDateTime = ZonedDateTime.now()): Boolean = prefs.lastBattery >= 0 && ReminderRules.chargeNow(
        prefs.lastBattery, ReminderRules.drain(prefs.batteryMark, prefs.lastBattery, now.toInstant().toEpochMilli()), now, tonight.wake, tonight.sleepMin,
    )

    fun showBedtime() {
        val t = tonight
        val low = chargeNow()
        show(
            ID_BEDTIME, IslandKind.BEDTIME, "Time to wind down",
            "Be asleep by ${SleepAnalysis.clockOfMinutes(t.bed)} to get ${SleepAnalysis.hm(t.sleepMin)} before you get up at ${SleepAnalysis.clockOfMinutes(t.wake)}." +
                if (low) " The watch is at ${prefs.lastBattery}% and won't last the night: charge it for about 30 minutes first." else "",
            page = null,
        )
    }

    private val manager get() = context.getSystemService(NotificationManager::class.java)

    private val island get() = (context.applicationContext as CoreWatchApp).hub.island

    private fun show(id: Int, kind: IslandKind, title: String, text: String, page: String?, short: String = kind.short, lockedTitle: String = title, quiet: Boolean = false) {
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val screen = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, page)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(context, id, screen, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun base() = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentIntent(open).setAutoCancel(true)
        // On a locked screen that hides private content only the app's name shows, not the health data.
        val public = base().setContentTitle("Core Health").setContentText("New reminder").build()
        manager.notify(
            id,
            base().setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public)
                // In a group that only its (missing) summary may sound for, a notification comes without a sound.
                .apply { if (quiet) setGroup("quiet").setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY) }.build(),
        )
        if (quiet) return
        island.show(IslandMessage(id, kind, title, text, short = short, lockedTitle = lockedTitle) { manager.cancel(id); context.applicationContext.startActivity(Intent(screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
    }

    /** The bedtime alarm went off: show the reminder and set the next one. */
    class Bedtime : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val r = Reminders(context.applicationContext, AppPrefs(context.applicationContext))
            if (AppPrefs(context).remindBedtime) r.showBedtime()
            r.scheduleBedtime()
        }
    }

    companion object {
        const val PAGE_SLEEP_REPORT = "sleepreport"
        const val PAGE_SIGNS = "signs"
        private const val CHANNEL = "reminders"
        private const val ID_BATTERY = 11
        private const val ID_MORNING = 12
        private const val ID_BEDTIME = 13
    }
}
