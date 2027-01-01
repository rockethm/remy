package remy.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** The first thing a new person sees: what the app needs from the phone, and why, with a button for each. */
@Composable
fun SetupPage(ui: Ui, phone: Phone, onEnd: () -> Unit) = Column(Modifier.fillMaxSize().background(look.background).pointerInput(Unit) {}) {
    val activity = LocalActivity.current
    var asked by remember { mutableStateOf(false) }
    val askNotes = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ui.visits++ }
    val allowOver = rememberAllowOver(ui)
    // Most phones allow this one from the start, so it is only listed when it was missing.
    val askFull = remember { !phone.full }
    fun open(intent: android.content.Intent?) { if (activity?.go(intent) != true) ui.say("Look for this in the phone’s settings") }
    BackHandler(onBack = onEnd)

    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = topInset() + 40.dp, bottom = 24.dp),
        Arrangement.spacedBy(24.dp),
    ) {
        Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp)) {
            Title("Let’s set up Remy")
            Txt("Android needs your OK before an app can remind you reliably.", 17f, color = look.muted)
        }
        Column(Modifier.fillMaxWidth().card()) {
            Ask("bell", "Show reminders", "Without this, nothing can appear", phone.notes) {
                // Android shows its question only so many times. After that, only the settings page works.
                if (Build.VERSION.SDK_INT >= 33 && !asked) {
                    asked = true
                    askNotes.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else open(activity?.let(::notificationSettings))
            }
            Line()
            Ask("battery", "Stay on time", "Battery limits can delay reminders", phone.battery) { open(activity?.let(::batterySettings)) }
            Line()
            if (askFull) {
                Ask("lock", "Fill the lock screen", "For reminders set as full-screen alarms", phone.full) { open(activity?.let(::fullScreenSettings)) }
                Line()
            }
            Ask("phone", "Open over other apps", "So a full-screen alarm also opens while you use the phone", phone.over, allowOver)
        }
        Txt("You can change these later in Settings.", 15f, Modifier.padding(horizontal = 4.dp), color = look.muted)
    }
    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = maxOf(20.dp, bottomInset() + 8.dp))) {
        val all = phone.ready
        Pill(if (all) "Start" else "Not now", Modifier.fillMaxWidth(), 60.dp, if (all) look.accent else look.key, if (all) look.onAccent else look.ink, size = 18f, onClick = onEnd)
    }
}

@Composable
private fun Ask(icon: String, name: String, sub: String, done: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(16.dp, 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Ico(icon, 26.dp, look.icon)
    Words(name, sub)
    if (done) Box(Modifier.padding(horizontal = 14.dp).size(36.dp).clip(RoundedCornerShape(50)).background(look.accent).semantics { contentDescription = "Allowed" }, Alignment.Center) {
        Ico("check", 20.dp, look.onAccent, 2.2f)
    } else Box(Modifier.tap("Allow: $name", onClick = onClick).clip(RoundedCornerShape(50)).background(look.button).padding(18.dp, 12.dp)) {
        Txt("Allow", 15f, weight = 600, color = look.onButton)
    }
}
