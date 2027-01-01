package remy.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import remy.app.dueMinute
import remy.core.Level
import remy.core.Status
import remy.core.clock

private val Level.words get() = when (this) {
    Level.ALL -> "all done"; Level.SOME -> "some done"; Level.NONE -> "none done"; Level.NOTHING -> "nothing scheduled"
}

/** Lets a sideways row run to the edges of the screen, past the page's own margin. */
fun Modifier.bleed() = layout { m, c ->
    val edge = 16.dp.roundToPx()
    val p = m.measure(c.offset(horizontal = 2 * edge))
    layout(p.width - 2 * edge, p.height) { p.place(-edge, 0) }
}

@Composable
fun HistoryPage(ui: Ui, view: View, scroll: ScrollState) = Page(scroll) {
    val l = look
    val h = view.history
    var picked by remember { mutableStateOf<Long?>(null) }
    val filter = picked?.takeIf { id -> view.reminders.any { it.id == id && !it.once } }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val date = day ?: view.today

    // Streaks and filters are for what repeats.
    val habits = view.reminders.filter { !it.once }
    Title("History", Modifier.padding(horizontal = 4.dp))
    val chips = rememberScrollState()
    Row(Modifier.bleed().horizontalScroll(chips, enabled = chips.maxValue > 0).padding(16.dp, 2.dp), Arrangement.spacedBy(8.dp)) {
        (listOf(null) + habits).forEach { r ->
            key(r?.id) {
                Chip(filter == r?.id, Modifier.height(44.dp), 22.dp, onClick = { picked = r?.id }) { Txt(r?.name ?: "Everything", 15f, Modifier.padding(horizontal = 18.dp), weight = 500, color = it, maxLines = 1) }
            }
        }
    }
    val streak = h.streak(filter)
    Row(Modifier.fillMaxWidth().card(32.dp).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Txt("$streak", 48f, weight = 700, line = 1f, spacing = -0.03f, color = l.streak)
            Txt((if (streak == 1) "day" else "days") + " in a row", 15f, Modifier.padding(top = 6.dp), color = look.soft)
        }
        Column(Modifier.weight(1f)) {
            Txt(h.percent(date.year, date.month.ordinal + 1, filter)?.let { "$it%" } ?: "–", 48f, weight = 700, line = 1f, spacing = -0.03f)
            Txt("done in ${date.monthName()}", 15f, Modifier.padding(top = 6.dp), color = look.soft)
        }
    }
    Calendar(view, date, filter) { day = it }
    val rows = h.on(date, filter)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Heading(date.longName())
            if (rows.isNotEmpty()) Txt("${rows.count { it.status == Status.DONE }} of ${rows.count { it.status != Status.SKIPPED }}", 16f, Modifier.padding(horizontal = 4.dp), weight = 500)
        }
        // A new key per day keeps the ticks still when another day is picked. They only pour when tapped.
        key(date, filter) {
            if (rows.isEmpty()) Column(Modifier.fillMaxWidth().card()) { Txt("Nothing was scheduled this day.", 16f, Modifier.padding(18.dp), color = look.muted) }
            else Rows(rows, { it.id }) { d ->
                val r = view.book.reminder(d.reminderId) ?: return@Rows
                val done = d.status == Status.DONE
                val skipped = d.status == Status.SKIPPED
                val late = h.isLate(d)
                Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Ico(r.icon, 26.dp, if (done) l.accentLine else l.muted)
                    Column(Modifier.weight(1f)) {
                        Txt(r.name, 17f, weight = 500)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (late || skipped) Badge(if (skipped) "Skipped" else if (date == view.today) "Late" else "Missed", skipped)
                            Txt(clock(d.dueMinute(view.zone)) + if (h.isOver(d)) ", after midnight" else if (done || late || skipped) "" else ", still to come", 15f, color = look.muted)
                        }
                    }
                    TickButton(r.name, done, late) { ui.toggle(d, r, tell = date == view.today) }
                }
            }
        }
    }
    val shown = habits.filter { filter == null || it.id == filter }
    if (shown.isNotEmpty()) Section("Last 7 days") {
        Rows(shown, { it.id }) { r ->
            Row(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val n = h.streak(r.id)
                Words(r.name, if (n == 0) "No streak yet" else "$n ${if (n == 1) "day" else "days"} in a row")
                val week = (6 downTo 0).map { h.level(view.today - DatePeriod(days = it), r.id) }
                Row(Modifier.clearAndSetSemantics { contentDescription = "Last 7 days: " + week.joinToString { it.words } }, Arrangement.spacedBy(5.dp)) {
                    week.forEach {
                        val fill = if (it == Level.ALL) l.accent else if (it == Level.SOME) l.some else Color.Transparent
                        val edge = when (it) { Level.ALL -> l.accent; Level.SOME -> l.someEdge; Level.NONE -> l.dot; Level.NOTHING -> l.divider }
                        Spacer(Modifier.size(14.dp, 28.dp).clip(RoundedCornerShape(7.dp)).background(fill).border(1.5.dp, edge, RoundedCornerShape(7.dp)))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Calendar(view: View, date: LocalDate, filter: Long?, onPick: (LocalDate?) -> Unit) {
    val l = look
    val first = minOf(view.history.first, view.today).start()
    /** Opens a month on its last day, or on today. */
    fun turn(to: Int) {
        val end = first + DatePeriod(months = to + 1) - DatePeriod(days = 1)
        onPick(if (end >= view.today) null else end)
    }
    Months(first, view.today.months() - first.months(), date.months() - first.months(), ::turn, Modifier.card(), {
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp)) {
            Legend("All done", l.accent)
            Legend("Some done", l.some)
        }
    }) { Month(view, it, date, filter, onPick) }
}

@Composable
private fun Month(view: View, month: LocalDate, date: LocalDate, filter: Long?, onPick: (LocalDate?) -> Unit) {
    val l = look
    val h = view.history
    val measurer = rememberTextMeasurer(64)
    Days(month) { n ->
        val d = LocalDate(month.year, month.month, n)
        val off = d < h.first || d > view.today
        val level = if (off) Level.NOTHING else h.level(d, filter)
        Box(
            Modifier.weight(1f).tap("${d.longName()}, ${level.words}", enabled = !off) { onPick(if (d == view.today) null else d) }
                .semantics { selected = d == date }.height(48.dp), Alignment.Center,
        ) {
            DayCell(measurer, n, d == date, when (level) {
                Level.ALL -> l.accent; Level.SOME -> l.some; Level.NONE -> l.none; Level.NOTHING -> Color.Transparent
            }, if (level == Level.ALL) l.onAccent else if (off) l.ghost else if (level == Level.NOTHING) l.muted else l.ink)
        }
    }
}

@Composable
private fun Legend(text: String, color: Color) = Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
    Spacer(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(color))
    Txt(text, 14f, color = look.muted)
}
