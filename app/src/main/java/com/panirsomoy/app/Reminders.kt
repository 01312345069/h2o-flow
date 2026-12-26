package com.panirsomoy.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

val TONES = listOf(R.raw.drop_1, R.raw.drop_2, R.raw.drop_3)

object Alarms {
    private const val NEXT = 1
    private const val TEST = 2

    private fun pending(c: Context, code: Int, tone: Int = 0) = PendingIntent.getBroadcast(
        c, code,
        Intent(c, ReminderReceiver::class.java).putExtra("test", code == TEST).putExtra("tone", tone),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /**
     * Plays the tone we were waiting for if its time has come, then waits for the next one.
     * Safe to call at any time: each tone plays once, and one that is too late is dropped.
     */
    fun update(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val cfg = Store.load(c)
        val now = System.currentTimeMillis()
        val due = Store.due(c)
        am.cancel(pending(c, NEXT))
        Store.setDue(c, 0)
        if (!cfg.ready || !cfg.on) return
        if (Routine.isDue(due, now) && minuteOf(due) in cfg.times) Notifier.show(c, cfg)
        val next = Routine.nextAfter(cfg.times, LocalDateTime.now()) ?: return
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        Store.setDue(c, at)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, Routine.checkAt(now, at), pending(c, NEXT))
    }

    private fun minuteOf(time: Long) = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
        .let { it.hour * 60 + it.minute }

    fun test(c: Context, tone: Int) {
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 2 * 60_000L, pending(c, TEST, tone))
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.getBooleanExtra("test", false))
            Notifier.show(c, Store.load(c).copy(tone = i.getIntExtra("tone", 0)), test = true)
        else Alarms.update(c)
    }
}

class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Alarms.update(c)
}

object Notifier {
    private const val OFFICE = "office"
    private val SOUNDS = listOf("drop_1", "drop_2", "drop_3")

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val audio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        SOUNDS.forEachIndexed { n, name ->
            nm.createNotificationChannel(
                NotificationChannel("tone_$n", "পানির টোন ${n + 1}", NotificationManager.IMPORTANCE_HIGH).apply {
                    // By name, not by number: a channel keeps its sound address forever,
                    // and resource numbers can change in an app update.
                    setSound(Uri.parse("android.resource://${c.packageName}/raw/$name"), audio)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                })
        }
        nm.createNotificationChannel(
            NotificationChannel(OFFICE, "অফিসের সময় (ভাইব্রেশন)", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 200, 300)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
    }

    /** False when notifications, or the chosen tone, are turned off in the phone's settings. */
    fun allowed(c: Context, cfg: Config): Boolean {
        val nm = c.getSystemService(NotificationManager::class.java)
        return nm.areNotificationsEnabled() &&
            nm.getNotificationChannel("tone_${cfg.tone}")?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun show(c: Context, cfg: Config, test: Boolean = false) {
        channels(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        val now = LocalTime.now()
        val office = !test && cfg.isOffice(now.hour * 60 + now.minute)
        val text = if (test) cfg.t("এটি পরীক্ষা, পানি খেতে হবে না।", "This is a test. No need to drink.")
        else listOf(cfg.t("পানি খাওয়ার সময়", "Time to drink water"), cfg.amount())
            .filter { it.isNotEmpty() }.joinToString(", ")
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.cancel(1)
        nm.notify(1, Notification.Builder(c, if (office) OFFICE else "tone_${cfg.tone}")
            .setSmallIcon(R.drawable.ic_drop)
            .setColor(0xFF0E7490.toInt())
            .setContentTitle(cfg.t("পানির সময়", "Water time"))
            .setContentText(text)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }
}
