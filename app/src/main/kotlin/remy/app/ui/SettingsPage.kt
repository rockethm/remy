package remy.app.ui

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import remy.app.store
import remy.core.Alert

private val ACCENTS = listOf("Lime" to 0xFFCDF24B, "Blue" to 0xFF4FA8FF, "Violet" to 0xFFA78BFF, "Coral" to 0xFFFF7A66)
private val SNOOZES = listOf(5, 10, 15, 30)
private val LIMITS = listOf(1, 5, 10)

private fun <T> List<T>.after(x: T) = this[(indexOf(x) + 1) % size]

@Composable
fun SettingsPage(ui: Ui, view: View, phone: Phone) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = topInset() + 12.dp, bottom = 32.dp + bottomInset()),
    Arrangement.spacedBy(24.dp),
) {
    val s = view.settings
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && activity != null) scope.launch {
            val ok = runCatching {
                withContext(Dispatchers.IO) { activity.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(activity.store.backup().toByteArray()) } }
            }.isSuccess
            ui.say(if (ok) "Backup saved" else "The backup could not be saved")
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && activity != null) scope.launch {
            val ok = runCatching {
                val text = withContext(Dispatchers.IO) { activity.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
                activity.store.restore(text)
            }.isSuccess
            ui.say(if (ok) "Backup restored" else "That file isn’t a backup of this app")
        }
    }
    Header("back", "Back to Today", "Settings") { ui.close() }

    val p = phone.problem
    Column(Modifier.fillMaxWidth().card(32.dp, edge = Color(0xFF343431)).padding(18.dp), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(50)).background(if (p == null) look.accent else Track), Alignment.Center) {
                Ico(p?.icon ?: "check", 28.dp, if (p == null) OnAccent else Ink, 2f)
            }
            Column(Modifier.weight(1f)) {
                Txt(p?.title ?: "Reminders will be on time", 20f, weight = 600, line = 1.2f, spacing = -0.01f)
                Txt(p?.sub ?: "Alarms, notifications and battery are all set", 15f, color = Muted)
            }
        }
        if (p != null) Pill(p.button, Modifier.fillMaxWidth(), 48.dp, Ink, Raised) {
            if (activity?.go(p.fix) != true) ui.say("Look for this in the phone’s settings")
        }
    }
    Group("All reminders") {
        ValueRow("bell", "New reminders use", "You can change it for each one", listOf("Notification", "Alarm"), s.defaultAlert.ordinal) {
            ui.setting { it.copy(defaultAlert = Alert.entries.after(it.defaultAlert)) }
        }
        Line()
        ValueRow("clock", "Snooze length", "Starting value for new reminders", SNOOZES.map { "$it min" }, SNOOZES.indexOf(s.snooze)) {
            ui.setting { it.copy(snooze = SNOOZES.after(it.snooze)) }
        }
        Line()
        SwitchRow("lock", "Hide names on lock screen", "Shows only “Reminder” when your phone hides private content", s.hideNames) { ui.setting { it.copy(hideNames = !it.hideNames) } }
    }
    val allowOver = rememberAllowOver(ui)
    Group("Full-screen alarms") {
        SwitchRow("phone", "Open while I use the phone", "Needs “Appear on top” in the phone’s settings", phone.over, allowOver)
        Line()
        SwitchRow("sound", "Ring in silent mode", "Even when the phone is muted", s.ringInSilent) { ui.setting { it.copy(ringInSilent = !it.ringInSilent) } }
        Line()
        SwitchRow("bars", "Get louder slowly", "Starts quiet, then builds up", s.louder) { ui.setting { it.copy(louder = !it.louder) } }
        Line()
        ValueRow("stop", "Stop ringing after", "Then it stays as a notification", LIMITS.map { "$it min" }, LIMITS.indexOf(s.ringFor)) {
            ui.setting { it.copy(ringFor = LIMITS.after(it.ringFor)) }
        }
    }
    Group("Appearance") {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico("palette", 26.dp, IconInk)
            Txt("Color", 17f, Modifier.weight(1f).padding(start = 14.dp), weight = 500)
            ACCENTS.forEach { (name, hex) ->
                val on = s.accent == hex
                Box(Modifier.tap(name) { ui.setting { it.copy(accent = hex) } }.semantics { selected = on }.size(44.dp, 48.dp), Alignment.Center) {
                    Spacer(Modifier.size(36.dp).border(2.dp, if (on) Ink else Color.Transparent, RoundedCornerShape(50)).padding(5.dp).clip(RoundedCornerShape(50)).background(Color(hex)))
                }
            }
        }
        Line()
        SwitchRow("moon", "Pure black background", "Saves a little battery on OLED", s.black) { ui.setting { it.copy(black = !it.black) } }
        Line()
        SwitchRow("label", "Navigation labels", "Text under the bottom icons", s.labels) { ui.setting { it.copy(labels = !it.labels) } }
    }
    Group("Your data") {
        LinkRow("save", "Back up to a file", "You choose where it’s saved") {
            if (runCatching { save.launch("remy-${view.today}.json") }.isFailure) ui.say("This phone has no file picker")
        }
        Line()
        LinkRow("open", if (confirm) "Tap again to choose the file" else "Restore from a file", "Replaces what’s on this phone") {
            if (!confirm && view.book.reminders.isNotEmpty()) confirm = true
            else {
                confirm = false
                if (runCatching { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }.isFailure) ui.say("This phone has no file picker")
            }
        }
    }
    Group("About") {
        LinkRow("offline", "No internet permission", "Your data can’t leave through this app") { ui.say("Android blocks this app from going online") }
        Line()
        LinkRow("code", "Open source", "GPL-3.0 license") { ui.say("Free to use, study, share and change") }
    }
}

@Composable
fun Header(icon: String, label: String, title: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    RoundKey(icon, label, 48.dp, Color(0xFF242422), Color(0xFF343431), stroke = 1.8f, onClick = onClick)
    Txt(title, 22f, Modifier.semantics { heading() }, weight = 600, spacing = -0.01f)
}

@Composable
private fun Group(title: String, rows: @Composable () -> Unit) = Section(title) { Column(Modifier.fillMaxWidth().card()) { rows() } }

@Composable
private fun LinkRow(icon: String, name: String, sub: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(wide = true, onClick = onClick).padding(16.dp, 15.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Ico(icon, 26.dp, IconInk)
    Words(name, sub)
}

@Composable
private fun ValueRow(icon: String, name: String, sub: String, all: List<String>, at: Int, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(wide = true, onClick = onClick).padding(16.dp, 15.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Ico(icon, 26.dp, IconInk)
    Words(name, sub)
    Box(Modifier.semantics { contentDescription = all.getOrElse(at) { "" } }) {
        Roll(at, type(16f, 600, look.accent, line = 22 / 16f), 22f, time = 200, end = true) { all.getOrNull(it) }
    }
}
