package remy.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import remy.app.Alarms
import remy.core.Alert
import remy.core.Reminder

/** Something in the phone's settings that can delay or silence reminders, and the screen that fixes it. */
class Problem(val icon: String, val title: String, val sub: String, val button: String, val fix: Intent?)

class Phone(val problem: Problem?)

fun needsNotificationRequest(context: Context) =
    Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

@SuppressLint("BatteryLife")
fun checkPhone(context: Context, reminders: List<Reminder>): Phone {
    val app = Uri.parse("package:${context.packageName}")
    val notes = context.getSystemService(NotificationManager::class.java)
    val alarms = reminders.any { it.active && it.alert == Alert.FULL_SCREEN }
    val problem = when {
        !notes.areNotificationsEnabled() -> Problem(
            "bell", "Reminders can’t show", "Notifications are turned off for this app", "Allow notifications",
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
        !Alarms.exactAllowed(context) -> Problem(
            "clock", "Reminders may be late", "Exact alarms are turned off for this app", "Allow exact alarms",
            if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app) else null,
        )
        !context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) -> Problem(
            "battery", "Reminders may be late", "Battery limits can delay this app", "Turn off battery limits",
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app),
        )
        Build.VERSION.SDK_INT >= 34 && !notes.canUseFullScreenIntent() -> Problem(
            "phone", "Alarms can’t fill the screen", "They would show as a notification instead", "Allow full-screen alarms",
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app),
        )
        alarms && context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0 -> Problem(
            "sound", "Alarms will be silent", "The phone’s alarm volume is at zero", "Open sound settings", Intent(Settings.ACTION_SOUND_SETTINGS),
        )
        else -> null
    }
    return Phone(problem)
}

/** Not every phone has every settings page. */
fun Activity.go(intent: Intent?): Boolean = intent != null && runCatching { startActivity(intent) }.isSuccess
