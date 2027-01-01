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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import remy.app.Alarms
import remy.core.Alert
import remy.core.Reminder

/** Something in the phone's settings that can delay or silence reminders, and the screen that fixes it. */
class Problem(val icon: String, val title: String, val sub: String, val button: String, val fix: Intent?)

/** [full]: alarms may fill a locked screen. [over]: they may also open while the phone is in use. */
class Phone(val problem: Problem?, val full: Boolean = true, val over: Boolean = true, val notes: Boolean = true, val battery: Boolean = true) {
    val missing = buildSet {
        if (!notes) add("notes")
        if (!battery) add("battery")
        if (!full) add("full")
        if (!over) add("over")
    }
    val ready get() = missing.isEmpty()
}

fun notificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

@SuppressLint("BatteryLife")
fun batterySettings(context: Context) = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))

fun fullScreenSettings(context: Context) =
    if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")) else null

fun needsNotificationRequest(context: Context) =
    Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

fun checkPhone(context: Context, reminders: List<Reminder>): Phone {
    val app = Uri.parse("package:${context.packageName}")
    val notes = context.getSystemService(NotificationManager::class.java)
    val alarms = reminders.any { it.active && it.alert == Alert.FULL_SCREEN }
    val full = Build.VERSION.SDK_INT < 34 || notes.canUseFullScreenIntent()
    val allowed = notes.areNotificationsEnabled()
    val battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    val problem = when {
        !allowed -> Problem(
            "bell", "Reminders can’t show", "Notifications are turned off for this app", "Allow notifications",
            notificationSettings(context),
        )
        !Alarms.exactAllowed(context) -> Problem(
            "clock", "Reminders may be late", "Exact alarms are turned off for this app", "Allow exact alarms",
            if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app) else null,
        )
        alarms && !full -> Problem(
            "phone", "Alarms can’t fill the screen", "They would show as a notification instead", "Allow full-screen alarms",
            fullScreenSettings(context),
        )
        !battery -> Problem(
            "battery", "Reminders may be late", "Battery limits can delay this app", "Turn off battery limits",
            batterySettings(context),
        )
        alarms && context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0 -> Problem(
            "sound", "Alarms will be silent", "The phone’s alarm volume is at zero", "Open sound settings", Intent(Settings.ACTION_SOUND_SETTINGS),
        )
        else -> null
    }
    return Phone(problem, full, Settings.canDrawOverlays(context), allowed, battery)
}

/** Opens the settings page for alarms while the phone is in use, and explains what to do if Android blocks the switch there. */
@Composable
fun rememberAllowOver(ui: Ui): () -> Unit {
    val context = LocalContext.current
    val page = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!Settings.canDrawOverlays(context)) ui.say("Switch blocked? Open Remy’s app info, tap ⋮, then Allow restricted settings")
    }
    return {
        if (runCatching { page.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }.isFailure)
            ui.say("Look for “Appear on top” in the phone’s settings")
    }
}

/** Not every phone has every settings page. */
fun Activity.go(intent: Intent?): Boolean = intent != null && runCatching { startActivity(intent) }.isSuccess
