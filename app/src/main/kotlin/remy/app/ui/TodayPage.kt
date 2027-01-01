package remy.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.BasicText
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import remy.app.dueMinute
import remy.app.verb
import remy.core.DAY_NAMES
import remy.core.Dose
import remy.core.Reminder
import remy.core.Status
import remy.core.clock
import remy.core.near
import kotlinx.datetime.toLocalDateTime
import kotlin.math.PI

@Composable
fun topInset() = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

@Composable
fun Page(scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = topInset() + 16.dp, bottom = 120.dp + bottomInset()),
    Arrangement.spacedBy(24.dp), content = content,
)

fun LocalDate.monthName() = month.name.lowercase().replaceFirstChar { it.uppercase() }
fun LocalDate.dayName() = DAY_NAMES[dayOfWeek.ordinal]
fun LocalDate.longName() = "${dayName()}, ${monthName()} $day"

@Composable
fun TodayPage(ui: Ui, view: View, scroll: ScrollState, trouble: Boolean, update: Boolean) = Page(scroll) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Title("Today")
            Txt(view.today.longName(), 16f, color = look.muted)
        }
        Box(Modifier.offset(y = (-4).dp).tap(if (update) "Settings, update available" else if (trouble) "Settings, needs attention" else "Settings") { ui.open(Side.SETTINGS) }.size(48.dp), Alignment.Center) {
            Ico("gear", 25.dp, look.muted)
            if (trouble || update) Spacer(Modifier.align(Alignment.TopEnd).offset((-9).dp, 9.dp).size(12.dp).clip(RoundedCornerShape(50)).background(look.background).padding(2.dp).clip(RoundedCornerShape(50)).background(look.news))
        }
    }
    val doses = view.history.on(view.today)
    val carried = view.history.carried
    Hero(ui, view, doses, carried)
    val parts = doses.groupBy { d ->
        val m = if (d.dueAt(view.zone).toLocalDateTime(view.zone).date > d.date) 1439 else d.dueMinute(view.zone)
        if (m < 720) "Morning" else if (m < 1080) "Afternoon" else "Evening"
    }
    val old = carried.groupBy { if (it.date == view.today - DatePeriod(days = 1)) "From yesterday" else if (it.date > view.today - DatePeriod(days = 7)) "From ${it.date.dayName()}" else "From ${it.date.near(view.today)}" }
    (old.toList() + parts.toList()).forEach { (name, list) ->
        Section(name) { Rows(list, { it.id }) { d -> DoseRow(ui, view, d, view.book.reminder(d.reminderId) ?: return@Rows) } }
    }
}

@Composable
private fun Hero(ui: Ui, view: View, doses: List<Dose>, carried: List<Dose>) {
    val l = look
    val counted = doses.filter { it.status != Status.SKIPPED }
    val done = counted.count { it.status == Status.DONE }
    val open = (carried + doses).filter { it.status == Status.OPEN }.sortedBy { it.dueAt(view.zone) }
    val next = open.firstOrNull { !view.history.isLate(it) } ?: open.firstOrNull()
    val r = next?.let { view.book.reminder(it.reminderId) }
    val top: String
    val title: String
    val sub: String
    if (next != null && r != null) {
        val time = clock(next.dueMinute(view.zone))
        val wait = (((next.dueAt(view.zone) - view.now).inWholeSeconds + 59) / 60).toInt()
        top = if (view.history.isLate(next)) "Late, was $time" else if (wait <= 0) "Now" else "$time, in " +
            if (wait < 60) "$wait min" else "${wait / 60} h" + if (wait % 60 > 0) " ${wait % 60} min" else ""
        title = r.name
        sub = if (view.history.isOver(next)) "Counts for ${next.date.dayName()}" else r.detail
    } else if (view.reminders.isEmpty() && doses.isEmpty()) {
        top = "Welcome"; title = "No reminders yet"; sub = "Tap + to add your first one"
    } else {
        top = "Nothing left today"; title = if (doses.isEmpty()) "A free day" else "All done"; sub = "See you tomorrow"
    }
    Column(Modifier.fillMaxWidth().card(32.dp).padding(20.dp), Arrangement.spacedBy(20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(112.dp).clearAndSetSemantics { contentDescription = "$done of ${counted.size} done today" }, Alignment.Center) {
                DayRing(if (counted.isEmpty()) 0f else done / counted.size.toFloat())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Roll(done, type(28f, 700, line = 1f, spacing = -0.02f), 28f) { if (it >= 0) "$it" else null }
                    Txt("of ${counted.size}", 14f, color = look.soft)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(top, 15f, weight = 500, color = l.accentText)
                Txt(title, 24f, weight = 600, line = 1.15f, spacing = -0.015f)
                if (sub.isNotEmpty()) Txt(sub, 15f, color = look.soft)
            }
        }
        if (next != null && r != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(r.verb, Modifier.weight(1f), fill = l.accent, ink = look.onAccent) { ui.toggle(next, r) }
            Pill("Snooze ${r.snooze} min", Modifier.weight(1f), edge = l.heroLine) { ui.snooze(next, r.snooze) }
        }
    }
}

private val FlowRing = Easing { t -> 1 + 1.7f * (t - 1) * (t - 1) * (t - 1) + 0.7f * (t - 1) * (t - 1) }

@Composable
private fun DayRing(part: Float) {
    val l = look
    val f = remember { Animatable(part) }
    LaunchedEffect(part) { f.animateTo(part, tween(460, easing = FlowRing)) }
    val done = remember { Path() }
    val rest = remember { Path() }
    Spacer(Modifier.size(112.dp).drawBehind {
        val v = f.value.coerceIn(0f, 1f)
        val turn = 2 * PI.toFloat()
        val gap = if (v > 0 && v < 1) 0.13f else 0f
        arcPath(done, 0f, turn * v - gap, 2.4f)
        if (v < 1) arcPath(rest, turn * v + gap, turn - gap, 0f) else rest.rewind()
        val line = Stroke(7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(density, Offset.Zero) {
            drawPath(rest, l.groove, style = line)
            drawPath(done, l.accentLine, style = line)
        }
    })
}

@Composable
fun Badge(text: String, soft: Boolean) = Box(
    Modifier.padding(end = 8.dp).clip(RoundedCornerShape(10.dp)).background(if (soft) look.tag else look.late).padding(horizontal = 9.dp),
) { Txt(text, 13f, weight = 600, color = if (soft) look.icon else look.onLate, line = 20 / 13f) }

@Composable
private fun DoseRow(ui: Ui, view: View, d: Dose, r: Reminder) = Row(
    Modifier.fillMaxWidth().padding(end = 10.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
) {
    val done = d.status == Status.DONE
    val skipped = d.status == Status.SKIPPED
    val late = view.history.isLate(d)
    val tint by animateColorAsState(if (done) look.faint else look.accentLine, tween(300, easing = Ease), label = "tint")
    val ink by animateColorAsState(if (done) look.muted else look.ink, tween(300, easing = Ease), label = "ink")
    val free = d.status == Status.OPEN
    Row(
        Modifier.weight(1f).then(if (free) Modifier.tap(wide = true) { ui.startSnooze(d, r) }.semantics { onClick("Snooze", null) } else Modifier)
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Ico(r.icon, 26.dp, tint)
        Column(Modifier.weight(1f)) {
            Txt(r.name, 17f, weight = 500, color = ink)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (late || skipped) Badge(if (skipped) "Skipped" else "Late", skipped)
                val at = d.answeredAt?.toLocalDateTime(view.zone)?.let { clock(it.hour * 60 + it.minute) }
                BasicText(buildAnnotatedString {
                    withStyle(SpanStyle(if (done) look.muted else look.ink)) { append(if (done && at != null) "Done at $at" else clock(d.dueMinute(view.zone))) }
                    val more = when {
                        view.history.isOver(d) && !skipped -> "counts for ${d.date.dayName()}"
                        free && d.snoozedTo != null -> "was ${clock(d.minute)}"
                        else -> r.detail
                    }
                    if (more.isNotEmpty()) append(" · $more")
                }, style = type(15f, color = look.muted))
            }
        }
    }
    TickButton(r.name, done, late) { ui.toggle(d, r) }
}
