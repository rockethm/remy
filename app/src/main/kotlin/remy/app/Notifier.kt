package remy.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import remy.core.Dose
import remy.core.Reminder
import remy.core.clock

private const val REMINDERS = "reminders"
private const val ALARMS = "alarms"
private const val ON_SCREEN = "on-screen"

fun Dose.dueMinute(zone: TimeZone) = dueAt(zone).toLocalDateTime(zone).let { it.hour * 60 + it.minute }
val Reminder.verb get() = if (isMed) "Take" else "Done"

fun alarmScreen(context: Context): Intent =
    Intent(context, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun createChannels() {
        manager.createNotificationChannels(listOf(
            NotificationChannel(REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) },
            // The app plays this one's sound itself, so that it can keep ringing and get louder.
            NotificationChannel(ALARMS, "Full-screen alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            },
            // Doesn't pop up, so it can't cover the alarm screen.
            NotificationChannel(ON_SCREEN, "Alarms already on the screen", NotificationManager.IMPORTANCE_LOW),
        ))
    }

    private fun send(action: String, ids: List<Long>, minutes: Int = 0): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(IDS, ids.toLongArray()).putExtra(MINUTES, minutes)
        return PendingIntent.getBroadcast(context, ids.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(name: String, intent: PendingIntent) = Notification.Action.Builder(null, name, intent).build()

    private fun base(channel: String, title: String, text: String, hide: Boolean) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title).setContentText(text)
        .setColor(0xFF4C5E12.toInt())
        .setVisibility(if (hide) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PUBLIC)
        .setPublicVersion(Notification.Builder(context, channel).setSmallIcon(R.drawable.ic_notification).setContentTitle("Reminder").build())

    fun show(r: Reminder, d: Dose, zone: TimeZone, hide: Boolean, silent: Boolean = false) {
        val ids = listOf(d.id)
        val text = clock(d.dueMinute(zone)) + if (r.detail.isEmpty()) "" else " · ${r.detail}"
        val n = base(if (silent) ALARMS else REMINDERS, r.name, text, hide)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setWhen(d.dueAt(zone).toEpochMilliseconds()).setShowWhen(true)
            .setContentIntent(openApp(context))
            .addAction(action(r.verb, send(TAKE, ids)))
            .addAction(action("Snooze ${r.snooze} min", send(SNOOZE, ids, r.snooze)))
            .build()
        post(tag(d.id), 0, n)
    }

    fun alarm(rows: List<Pair<Reminder, Dose>>, zone: TimeZone, hide: Boolean, quiet: Boolean = false): Notification {
        val ids = rows.map { it.second.id }
        val (r, d) = rows.first()
        val title = if (rows.size == 1) r.name else "${rows.size} reminders"
        val text = clock(d.dueMinute(zone)) + (if (rows.size > 1) " · " + rows.joinToString { it.first.name } else if (r.detail.isEmpty()) "" else " · ${r.detail}")
        val screen = PendingIntent.getActivity(context, 1, alarmScreen(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return base(if (quiet) ON_SCREEN else ALARMS, title, text, hide)
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true).setContentIntent(screen).setFullScreenIntent(screen, true)
            .setDeleteIntent(send(RESHOW, ids))
            .addAction(action(if (rows.all { it.first.isMed }) "Take" else "Done", send(TAKE, ids)))
            .addAction(action("Snooze ${r.snooze} min", send(SNOOZE, ids, r.snooze)))
            .addAction(action("Skip", send(SKIP, ids)))
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
            .build()
    }

    fun idle(): Notification = Notification.Builder(context, ALARMS).setSmallIcon(R.drawable.ic_notification).build()

    fun post(tag: String?, id: Int, n: Notification) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        manager.notify(tag, id, n)
    }

    fun cancel(dose: Long) = manager.cancel(tag(dose), 0)

    private fun tag(dose: Long) = "dose-$dose"
}
