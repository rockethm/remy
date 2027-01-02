package remy.app.ui

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import remy.app.REPO
import remy.app.Update
import remy.app.store
import remy.core.Alert

private val ACCENTS = listOf("Lime" to 0xFFCDF24B, "Blue" to 0xFF4FA8FF, "Violet" to 0xFFA78BFF, "Orange" to 0xFFFF7A00)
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
    val tone by ui.tones.picked.collectAsState()
    val pickTone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        // Nothing comes back when the picker was closed.
        val uri = result.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
        if (uri != null) scope.launch { if (!ui.tones.pick(uri)) ui.say("That sound can’t be used. Pick another one") }
    }
    Header("back", "Back to Today", "Settings") { ui.close() }

    UpdateCard(ui, s.online)
    val p = phone.problem
    Column(Modifier.fillMaxWidth().card(32.dp, edge = look.headerEdge).padding(18.dp), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(50)).background(if (p == null) look.accent else look.pad), Alignment.Center) {
                Ico(p?.icon ?: "check", 28.dp, if (p == null) look.onAccent else look.ink, 2f)
            }
            Column(Modifier.weight(1f)) {
                Txt(p?.title ?: "Reminders will be on time", 20f, weight = 600, line = 1.2f, spacing = -0.01f)
                Txt(p?.sub ?: "Alarms, notifications and battery are all set", 15f, color = look.muted)
            }
        }
        if (p != null) Pill(p.button, Modifier.fillMaxWidth(), 48.dp, look.button, look.onButton) {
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
        LinkRow("music", "Alarm sound", tone?.name ?: "The phone’s own alarm sound", picks = true) {
            if (runCatching { pickTone.launch(tonePicker(tone?.uri)) }.isFailure) ui.say("This phone has no sound picker")
        }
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
            Ico("palette", 26.dp, look.icon)
            Txt("Color", 17f, Modifier.weight(1f).padding(start = 14.dp), weight = 500)
            ACCENTS.forEach { (name, hex) ->
                val on = s.accent == hex
                Box(Modifier.tap(name) { ui.setting { it.copy(accent = hex) } }.semantics { selected = on }.size(44.dp, 48.dp), Alignment.Center) {
                    Spacer(Modifier.size(36.dp).border(2.dp, if (on) look.selected else Color.Transparent, RoundedCornerShape(50)).padding(5.dp).clip(RoundedCornerShape(50)).background(Color(hex)))
                }
            }
        }
        Line()
        SwitchRow("sun", "Light mode", "Dark text on a light page", s.light) { ui.setting { it.copy(light = !it.light) } }
        Line()
        if (!s.light) {
            SwitchRow("moon", "Pure black background", "Saves a little battery on OLED", s.black) { ui.setting { it.copy(black = !it.black) } }
            Line()
        }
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
    Group("Updates") {
        SwitchRow("globe", "Go online for updates", if (s.online) "Only contacts GitHub" else "Remy is fully offline", s.online) { if (s.online) ui.goOffline() else ui.ask = Ask.ONLINE }
        Line()
        SwitchRow("refresh", "Check every week", "Shows a dot on the settings icon", s.weekly) {
            if (s.weekly || s.online) ui.setting { it.copy(weekly = !it.weekly) } else ui.ask = Ask.ONLINE_WEEKLY
        }
    }
    Group("About") {
        LinkRow("lock", "Private", "Your reminders never leave this phone") { ui.say("Remy only goes online to look for updates") }
        Line()
        LinkRow("code", "Open source", "GPL-3.0, on GitHub") {
            if (activity?.go(Intent(Intent.ACTION_VIEW, Uri.parse(REPO))) != true) ui.say("github.com/rockethm/remy")
        }
    }
}

/** Looks for a new version, downloads it and installs it, one tap at a time. */
@Composable
private fun UpdateCard(ui: Ui, online: Boolean) {
    val l = look
    val context = LocalContext.current
    val state by ui.updates.state.collectAsState()
    val s = state
    val mine = ui.updates.installed
    val hot = s is Update.Found || s is Update.Ready
    val (title, sub) = when (s) {
        Update.Idle -> "Updates" to "You have Remy $mine"
        Update.Checking -> "Checking" to "Asking GitHub for the newest version"
        Update.Latest -> "Remy is up to date" to "You have $mine"
        is Update.Found -> "Remy ${s.release.version} is out" to "You have $mine"
        is Update.Loading -> "Downloading ${s.release.version}" to "${s.percent}%"
        is Update.Ready -> "Ready to install" to "Your reminders stay as they are"
        is Update.Failed -> s.title to s.why
    }
    val fill by animateColorAsState(if (hot) l.accent else l.pad, tween(200), label = "fill")
    Column(Modifier.fillMaxWidth().card(32.dp, edge = l.headerEdge).padding(18.dp), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(50)).background(fill), Alignment.Center) {
                val turn = if (s is Update.Checking) rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "spin") else null
                Ico(
                    if (s is Update.Checking) "refresh" else if (s is Update.Latest) "check" else "save", 28.dp, if (hot) l.onAccent else l.ink, 1.8f,
                    if (turn != null) Modifier.graphicsLayer { rotationZ = turn.value } else Modifier,
                )
            }
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                Txt(title, 20f, weight = 600, line = 1.2f, spacing = -0.01f)
                Txt(sub, 15f, color = l.muted)
            }
            if (s is Update.Idle || s is Update.Latest || (s is Update.Failed && s.release == null))
                Pill("Check", Modifier.width(88.dp), 48.dp, l.button, l.onButton, label = "Check for updates") { ui.check(online) }
        }
        if (s is Update.Found && s.release.note.isNotEmpty()) Txt(s.release.note, 15f, Modifier.padding(horizontal = 4.dp), color = l.soft)
        if (s is Update.Loading) Spacer(Modifier.fillMaxWidth().padding(4.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(l.rail).drawBehind {
            drawRoundRect(l.track, size = Size(size.width * s.percent / 100f, size.height), cornerRadius = CornerRadius(size.height / 2))
        })
        if (s is Update.Ready) Pill("Install", Modifier.fillMaxWidth(), fill = l.accent, ink = l.onAccent) { ui.updates.install() }
        else if (s is Update.Found || (s is Update.Failed && s.release != null)) Pill(if (s is Update.Found) "Download update" else "Download again", Modifier.fillMaxWidth(), fill = l.accent, ink = l.onAccent) {
            ui.download(context.packageManager.canRequestPackageInstalls())
        }
    }
}

@Composable
fun Header(icon: String, label: String, title: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    RoundKey(icon, label, 48.dp, look.header, look.headerEdge, stroke = 1.8f, onClick = onClick)
    Txt(title, 22f, Modifier.semantics { heading() }, weight = 600, spacing = -0.01f)
}

@Composable
private fun Group(title: String, rows: @Composable () -> Unit) = Section(title) { Column(Modifier.fillMaxWidth().card()) { rows() } }

@Composable
private fun LinkRow(icon: String, name: String, sub: String, picks: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(wide = true, onClick = onClick).padding(16.dp, 15.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Ico(icon, 26.dp, look.icon)
    Words(name, sub)
    if (picks) Ico("pick", 20.dp, look.muted, 2f)
}

/** The phone's own list of alarm sounds, which also plays them. */
private fun tonePicker(now: String?): Intent {
    val usual = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    return Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound")
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, usual)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, now?.let(Uri::parse) ?: usual)
}

@Composable
private fun ValueRow(icon: String, name: String, sub: String, all: List<String>, at: Int, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(wide = true, onClick = onClick).padding(16.dp, 15.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Ico(icon, 26.dp, look.icon)
    Words(name, sub)
    Box(Modifier.semantics { contentDescription = all.getOrElse(at) { "" } }) {
        Roll(at, type(16f, 600, look.accentText, line = 22 / 16f), 22f, time = 200, end = true) { all.getOrNull(it) }
    }
}
