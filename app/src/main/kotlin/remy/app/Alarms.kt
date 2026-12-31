package remy.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import kotlinx.coroutines.launch
import kotlin.time.Instant

const val FIRE = "remy.FIRE"
const val TAKE = "remy.TAKE"
const val SKIP = "remy.SKIP"
const val SNOOZE = "remy.SNOOZE"
const val RESHOW = "remy.RESHOW"
const val IDS = "ids"
const val MINUTES = "minutes"

object Alarms {
    fun exactAllowed(context: Context) =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** One system alarm at a time, for whatever comes next. setAlarmClock is the kind Android neither delays nor batches. */
    fun set(context: Context, at: Instant?) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val fire = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlarmReceiver::class.java).setAction(FIRE).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) return manager.cancel(fire)
        val ms = at.toEpochMilliseconds()
        try {
            if (exactAllowed(context)) manager.setAlarmClock(AlarmManager.AlarmClockInfo(ms, openApp(context)), fire)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, fire)
        } catch (e: SecurityException) {
            Log.e("remy", "Exact alarm refused", e)
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, fire)
        }
    }
}

fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
)

/**
 * The next alarm, the buttons on notifications, and the moments when Android forgets or shifts alarms:
 * a restart, an app update, a new time or time zone, or a changed alarm permission.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = context.store
        val pending = goAsync()
        store.scope.launch {
            try {
                handle(store, context, intent)
            } catch (e: Exception) {
                store.log("Could not handle ${intent.action}", e)
            } finally {
                pending.finish()
            }
        }
    }
}

internal suspend fun handle(store: Store, context: Context, intent: Intent) {
    val ids = intent.getLongArrayExtra(IDS)?.toList().orEmpty()
    when (intent.action) {
        TAKE -> store.change { done(it, ids) }
        SKIP -> store.change { skip(it, ids) }
        SNOOZE -> store.change { snooze(it, ids, intent.getIntExtra(MINUTES, 10)) }
        RESHOW -> Ring.reshow(context)
        else -> store.wake()
    }
}
