package remy.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import remy.core.Alert
import remy.core.Category
import remy.core.DAY_NAMES
import remy.core.DoseUnit
import remy.core.Reminder
import remy.core.Repeat
import remy.core.clock
import remy.core.near
import kotlin.math.ceil

private val EVERY = listOf(2, 3, 4, 6, 8, 12)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormPage(ui: Ui, view: View, phone: Phone) = Column(Modifier.fillMaxSize().imePadding()) {
    val d = ui.draft
    val focus = LocalFocusManager.current
    fun set(f: Reminder.() -> Reminder) { ui.draft = ui.draft.f() }

    Header("close", "Close", if (d.id == 0L) "New reminder" else "Edit reminder", Modifier.padding(start = 16.dp, end = 16.dp, top = topInset() + 12.dp, bottom = 12.dp)) { ui.close() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), Arrangement.spacedBy(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Heading("What should I remind you about?")
            BasicTextField(
                d.name, { t -> set { copy(name = t.take(80)) } }, Modifier.fillMaxWidth().semantics { contentDescription = "Name" }, singleLine = true,
                textStyle = type(20f, 500), cursorBrush = SolidColor(look.accentLine),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() },
            ) { field ->
                Box(Modifier.height(60.dp).card(30.dp, edge = look.edge).padding(horizontal = 22.dp), Alignment.CenterStart) {
                    if (d.name.isEmpty()) Txt("Name", 20f, weight = 500, color = look.faint)
                    field()
                }
            }
            Row(Modifier.bleed().horizontalScroll(rememberScrollState()).padding(16.dp, 2.dp), Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { c ->
                    val on = d.category == c
                    // Opening the form brings the chosen category into view.
                    val seen = remember { BringIntoViewRequester() }
                    if (on) LaunchedEffect(d.id) { seen.bringIntoView() }
                    Chip(on, Modifier.bringIntoViewRequester(seen).height(52.dp), onClick = { set { copy(category = c) } }) { ink ->
                        Row(Modifier.padding(start = 16.dp, end = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            Ico(c.icon ?: d.ownIcon, 22.dp, ink, 1.7f)
                            Txt(c.label, 16f, weight = 500, color = ink, maxLines = 1)
                        }
                    }
                }
            }
            if (d.category == Category.OTHER) Column(Modifier.fillMaxWidth().card().padding(12.dp), Arrangement.spacedBy(6.dp)) {
                OWN_ICONS.chunked(6).forEach { row ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        row.forEach { (id, name) ->
                            Chip(d.ownIcon == id, Modifier.size(48.dp), 24.dp, name, Color.Transparent, { set { copy(ownIcon = id) } }) { Ico(id, 24.dp, it, 1.7f) }
                        }
                    }
                }
            }
        }
        if (d.isMed) Section("Dose") {
            Column(Modifier.fillMaxWidth().card().padding(12.dp), Arrangement.spacedBy(12.dp)) {
                val step = if (d.unit == DoseUnit.ML) 1.0 else 0.5
                Stepper("Less", "More", d.amountText, { set { copy(amount = (amount - step).coerceAtLeast(step)) } }, { set { copy(amount = (amount + step).coerceAtMost(50.0)) } }) {
                    Roll((d.amount * 2).toInt(), type(24f, 600, line = 32 / 24f), 32f) { i -> if (i < 1) null else if (i % 2 == 0) "${i / 2}" else "${i / 2}.5" }
                    Txt(d.unitText, 24f, weight = 600, line = 32 / 24f)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(DoseUnit.TABLET to "Tablet", DoseUnit.CAPSULE to "Capsule", DoseUnit.DROP to "Drops", DoseUnit.ML to "ml").forEach { (u, name) ->
                        Chip(d.unit == u, Modifier.weight(1f).height(44.dp), 22.dp, onClick = { set { copy(unit = u, amount = ceil(amount)) } }) { Txt(name, 15f, weight = 500, color = it, maxLines = 1) }
                    }
                }
            }
        }
        Section("Repeat") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Repeat.ONCE to "Once", Repeat.DAILY to "Every day", Repeat.DAYS to "Some days", Repeat.HOURS to "Interval").forEach { (r, name) ->
                    Chip(d.repeat == r, Modifier.weight(1f).height(48.dp), 24.dp, onClick = { set { if (r == Repeat.ONCE) onceFrom(view) else copy(repeat = r) } }) { Txt(name, 15f, weight = 500, color = it, maxLines = 1) }
                }
            }
            if (d.repeat == Repeat.DAYS) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DAY_NAMES.forEachIndexed { k, name ->
                    val on = k in d.days
                    Chip(on, Modifier.weight(1f).height(48.dp), 24.dp, name, onClick = {
                        val days = if (on) d.days - k else d.days + k
                        if (days.isNotEmpty()) set { copy(days = days) }
                    }) { Txt(name.take(1), 16f, weight = 600, color = it) }
                }
            }
            if (d.repeat == Repeat.HOURS) Box(Modifier.fillMaxWidth().card().padding(12.dp)) {
                val at = EVERY.indexOf(d.everyHours).coerceAtLeast(0)
                Stepper("Fewer hours", "More hours", "Every ${d.everyHours} hours", { set { copy(everyHours = EVERY[(at - 1).coerceAtLeast(0)]) } }, { set { copy(everyHours = EVERY[(at + 1).coerceAtMost(EVERY.lastIndex)]) } }) {
                    Txt("Every", 20f, weight = 600)
                    Roll(at, type(20f, 600, line = 1.4f), 28f) { i -> EVERY.getOrNull(i)?.toString() }
                    Txt("hours", 20f, weight = 600)
                }
            }
        }
        Section(if (d.repeat == Repeat.HOURS) "Starting at" else if (d.once) "When" else "Time") {
            val dashes = look.off
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (d.once) PickerButton("Change the date", (d.date ?: view.today).near(view.today), 20f, "date") { focus.clearFocus(); ui.dating = maxOf(d.date ?: view.today, view.today) }
                (if (d.single) d.times.take(1) else d.times).forEachIndexed { k, t ->
                    PickerButton("Change ${clock(t)}", clock(t), 24f) { focus.clearFocus(); ui.picking = Picking(k, t) }
                }
                if (!d.single && d.times.size < 6) Box(
                    Modifier.tap { focus.clearFocus(); ui.picking = Picking(d.times.size, 1200) }.height(60.dp).drawBehind {
                        val w = 1.dp.toPx()
                        val dash = PathEffect.dashPathEffect(floatArrayOf(4 * w, 3 * w))
                        drawRoundRect(dashes, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.height / 2), Stroke(w, pathEffect = dash))
                    }.padding(horizontal = 22.dp), Alignment.Center,
                ) { Txt("Add time", 16f, weight = 500, color = look.icon) }
            }
            if (d.repeat == Repeat.HOURS) Txt(d.inOrder().joinToString { clock(it) }, 15f, Modifier.padding(horizontal = 4.dp), color = look.muted)
        }
        HowToRemind(ui, view, phone, d, ::set)
        if (d.id != 0L) Pill("Delete reminder", Modifier.fillMaxWidth(), 56.dp, edge = look.edge, size = 17f) { ui.delete() }
    }
    val named = d.name.isNotBlank()
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(look.cardEdge))
    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = maxOf(20.dp, bottomInset() + 8.dp))) {
        Pill(if (d.id == 0L) "Save reminder" else "Save changes", Modifier.fillMaxWidth(), 60.dp, if (named) look.accent else look.key, if (named) look.onAccent else look.muted, size = 18f) {
            focus.clearFocus()
            ui.save()
        }
    }
}

/** Interval times in the order they come after the first one. */
private fun Reminder.inOrder() = List(24 / everyHours) { (times.first() + it * everyHours * 60) % (24 * 60) }

@Composable
private fun ColumnScope.HowToRemind(ui: Ui, view: View, phone: Phone, d: Reminder, set: (Reminder.() -> Reminder) -> Unit) = Section("How to remind you") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Alert.entries.forEach { a ->
            val on = d.alert == a
            Chip(on, Modifier.weight(1f), 28.dp, onClick = { set { copy(alert = a) } }) { ink ->
                Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 18.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    MiniPhone(a, on, ink)
                    Txt(if (a == Alert.NOTIFICATION) "Notification" else "Full-screen alarm", 16f, weight = 600, color = ink, line = 1.2f)
                }
            }
        }
    }
    val note = d.alert == Alert.NOTIFICATION
    val activity = LocalActivity.current
    val allowOver = rememberAllowOver(ui)
    if (!note && !(phone.full && phone.over)) Row(
        Modifier.fillMaxWidth().card(edge = look.edge).tap(wide = true) {
            if (phone.full) allowOver()
            else if (activity?.go(fullScreenSettings(activity)) != true) ui.say("Look for full-screen notifications in the phone’s settings")
        }.padding(16.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Ico("phone", 26.dp, look.accentLine)
        if (phone.full) Words("Also open while I use the phone", "Without this, it only fills a locked screen. Tap to allow")
        else Words("Alarms can’t fill the screen", "Your phone is blocking it. Tap to allow")
    }
    Column(Modifier.fillMaxWidth().card()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
            Column {
                Txt(if (note) "Snooze for" else "Snooze starts at", 17f, weight = 500)
                Txt(if (note) "What the notification’s Snooze button does" else "Change it with − and + while it rings", 15f, color = look.muted)
            }
            Stepper("Shorter snooze", "Longer snooze", "${d.snooze} min", { set { copy(snooze = (snooze - 5).coerceAtLeast(5)) } }, { set { copy(snooze = (snooze + 5).coerceAtMost(60)) } }) {
                Roll(d.snooze / 5, type(24f, 600, line = 32 / 24f), 32f) { i -> if (i in 1..12) "${i * 5}" else null }
                Txt("min", 24f, weight = 600, line = 32 / 24f)
            }
        }
        Line()
        if (note) SwitchRow("refresh", "Keep reminding me", "Every ${d.snooze} min until I answer", d.nag) { set { copy(nag = !nag) } }
        else Row(Modifier.fillMaxWidth().tap(wide = true) { ui.message = null; ui.preview = previewOf(d, view) }.padding(16.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Ico("play", 26.dp, look.icon)
            Txt("Preview the alarm", 17f, weight = 500)
        }
    }
}

/** A value that opens a sheet to change it. The arrow says so. */
@Composable
private fun PickerButton(label: String, value: String, size: Float, icon: String? = null, onClick: () -> Unit) = Row(
    Modifier.tap(label, onClick = onClick).height(60.dp).card(30.dp, edge = look.edge).padding(start = if (icon == null) 20.dp else 18.dp, end = if (icon == null) 14.dp else 16.dp),
    Arrangement.spacedBy(if (icon == null) 6.dp else 10.dp), Alignment.CenterVertically,
) {
    if (icon != null) Ico(icon, 23.dp, look.accentLine, 1.7f)
    Txt(value, size, weight = 600, spacing = -0.01f, maxLines = 1)
    Ico("pick", 20.dp, look.muted, 2f)
}

/** Comes once: on the day it had, or else the next time the clock shows its time. */
private fun Reminder.onceFrom(view: View): Reminder {
    val r = copy(repeat = Repeat.ONCE, date = date ?: view.today)
    return if (r.isPast(view.now, view.zone)) r.copy(date = view.today).let { if (it.isPast(view.now, view.zone)) it.copy(date = view.today + DatePeriod(days = 1)) else it } else r
}

/** The draft, together with the saved reminders that would ring with it. */
private fun previewOf(d: Reminder, view: View): List<AlarmLine> {
    val t = d.times.first()
    fun days(r: Reminder) = if (r.repeat == Repeat.DAYS) r.days else if (r.once) setOfNotNull(r.date?.dayOfWeek?.ordinal) else (0..6).toSet()
    fun meets(r: Reminder) = if (r.once && d.once) r.date == d.date else days(r).any { it in days(d) }
    val others = view.reminders.filter { r -> r.on && r.id != d.id && t in r.allTimes && meets(r) }
    return (listOf(d.copy(id = -1, name = d.name.trim().ifEmpty { "Reminder" })) + others).map { AlarmLine(it.id, it.name, it.detail, it.isMed, t) }
}

private val noteSolid = iconPath("M12 11h28a4 4 0 0 1 4 4v8a4 4 0 0 1-4 4H12a4 4 0 0 1-4-4v-8a4 4 0 0 1 4-4z")
private val noteLines = iconPath("M15 38h22M15 47h14")
private val fullSolid = iconPath("M14 14h24a4 4 0 0 1 4 4v6a4 4 0 0 1-4 4H14a4 4 0 0 1-4-4v-6a4 4 0 0 1 4-4zM14 56h24a4 4 0 0 1 0 8H14a4 4 0 0 1 0-8z")
private val fullLines = iconPath("M19 36h14M10 47q4-5 8 0t8 0t8 0t8 0M21 72h10")

@Composable
private fun MiniPhone(a: Alert, on: Boolean, ink: Color) {
    val l = look
    val spec = tween<Color>(FADE, easing = { it })
    val full = a == Alert.FULL_SCREEN
    val screen by animateColorAsState(if (on && full) l.screen else l.screen.copy(alpha = 0f), spec, label = "screen")
    val mark by animateColorAsState(if (on) l.accentLine else l.faint, spec, label = "mark")
    Spacer(Modifier.size(52.dp, 84.dp).drawBehind {
        scale(density, Offset.Zero) {
            val o = Offset(1.5f, 1.5f)
            drawRoundRect(screen, o, Size(49f, 81f), CornerRadius(11f))
            drawRoundRect(ink, o, Size(49f, 81f), CornerRadius(11f), Stroke(2f))
            drawPath(if (full) fullSolid else noteSolid, mark)
            drawPath(if (full) fullLines else noteLines, mark, style = Stroke(3f, cap = StrokeCap.Round))
        }
    })
}
