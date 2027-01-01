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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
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

/**
 * How far each calendar number moves right, in dp, to look centered. Every digit of the font is equally wide, so a
 * thin 1 leaves a gap that pushes the number aside. Most are measured from the font; 1, 10 to 19 and 31 are set by eye.
 */
private val NUDGE = floatArrayOf(
    0.2f, 0.02f, 0.09f, 0f, 0.02f, 0.18f, 0.01f, 0f, 0f, -0.75f, 0.2f, -0.75f, -1.1f, -0.9f, -0.85f, -0.65f, -0.65f, -0.9f, -0.75f, 0.03f,
    0.99f, 0.02f, -0.07f, -0.21f, -0.06f, 0.02f, -0.07f, -0.09f, -0.07f, 0.18f, 0.75f,
)
private const val CAP = 0.697f

private val Level.words get() = when (this) {
    Level.ALL -> "all done"; Level.SOME -> "some done"; Level.NONE -> "none done"; Level.NOTHING -> "nothing scheduled"
}

/** Lets a sideways row run to the edges of the screen, past the page's own margin. */
fun Modifier.bleed() = layout { m, c ->
    val edge = 16.dp.roundToPx()
    val p = m.measure(c.offset(horizontal = 2 * edge))
    layout(p.width - 2 * edge, p.height) { p.place(-edge, 0) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryPage(ui: Ui, view: View, scroll: ScrollState) = Page(scroll) {
    val l = look
    val h = view.history
    var picked by remember { mutableStateOf<Long?>(null) }
    val filter = picked?.takeIf { id -> view.reminders.any { it.id == id } }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val date = day ?: view.today
    val month = LocalDate(date.year, date.month, 1)

    Title("History", Modifier.padding(horizontal = 4.dp))
    val chips = rememberScrollState()
    Row(Modifier.bleed().horizontalScroll(chips, enabled = chips.maxValue > 0).padding(16.dp, 2.dp), Arrangement.spacedBy(8.dp)) {
        (listOf(null) + view.reminders).forEach { r ->
            key(r?.id) {
                Chip(filter == r?.id, Modifier.height(44.dp), 22.dp, onClick = { picked = r?.id }) { Txt(r?.name ?: "Everything", 15f, Modifier.padding(horizontal = 18.dp), weight = 500, color = it, maxLines = 1) }
            }
        }
    }
    val streak = h.streak(filter)
    Row(Modifier.fillMaxWidth().card(32.dp, l.hero, l.heroEdge).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Txt("$streak", 48f, weight = 700, line = 1f, spacing = -0.03f, color = l.accent)
            Txt((if (streak == 1) "day" else "days") + " in a row", 15f, Modifier.padding(top = 6.dp), color = Soft)
        }
        Column(Modifier.weight(1f)) {
            Txt(h.percent(date.year, date.month.ordinal + 1, filter)?.let { "$it%" } ?: "–", 48f, weight = 700, line = 1f, spacing = -0.03f)
            Txt("done in ${date.monthName()}", 15f, Modifier.padding(top = 6.dp), color = Soft)
        }
    }
    Column(Modifier.fillMaxWidth().card().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 16.dp)) {
        val hasPrev = month > h.first
        val hasNext = month.plus(DatePeriod(months = 1)) <= view.today
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Box(Modifier.tap("Previous month", enabled = hasPrev) { day = month - DatePeriod(days = 1) }.size(48.dp), Alignment.Center) { Ico("left", 22.dp, if (hasPrev) Ink else Off, 2f) }
            Txt("${date.monthName()} ${date.year}", 17f, weight = 600)
            Box(Modifier.tap("Next month", enabled = hasNext) {
                val end = month + DatePeriod(months = 2) - DatePeriod(days = 1)
                day = if (end >= view.today) null else end
            }.size(48.dp), Alignment.Center) { Ico("right", 22.dp, if (hasNext) Ink else Off, 2f) }
        }
        Row(Modifier.padding(top = 4.dp, bottom = 6.dp).clearAndSetSemantics {}) { "MTWTFSS".forEach { Txt("$it", 13f, Modifier.weight(1f), color = Muted, align = TextAlign.Center) } }
        val measurer = rememberTextMeasurer(64)
        val lead = month.dayOfWeek.ordinal
        val length = (month + DatePeriod(months = 1) - DatePeriod(days = 1)).day
        for (week in 0..(lead + length - 1) / 7) Row {
            for (k in 0..6) {
                val n = week * 7 + k - lead + 1
                if (n !in 1..length) Spacer(Modifier.weight(1f))
                else {
                    val d = LocalDate(month.year, month.month, n)
                    val off = d < h.first || d > view.today
                    val level = if (off) Level.NOTHING else h.level(d, filter)
                    Box(
                        Modifier.weight(1f).tap("${d.longName()}, ${level.words}", enabled = !off) { day = if (d == view.today) null else d }
                            .semantics { selected = d == date }.height(48.dp), Alignment.Center,
                    ) {
                        DayCell(measurer, n, d == date, when (level) {
                            Level.ALL -> l.accent; Level.SOME -> l.some; Level.NONE -> Color(0xFF2E2E2B); Level.NOTHING -> Color.Transparent
                        }, if (level == Level.ALL) OnAccent else if (off) Ghost else if (level == Level.NOTHING) Muted else Ink)
                    }
                }
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp)) {
            Legend("All done", l.accent)
            Legend("Some done", l.some)
        }
    }
    val rows = h.on(date, filter)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Heading(date.longName())
            if (rows.isNotEmpty()) Txt("${rows.count { it.status == Status.DONE }} of ${rows.count { it.status != Status.SKIPPED }}", 16f, Modifier.padding(horizontal = 4.dp), weight = 500)
        }
        // A new key per day keeps the ticks still when another day is picked. They only pour when tapped.
        key(date, filter) {
            if (rows.isEmpty()) Column(Modifier.fillMaxWidth().card()) { Txt("Nothing was scheduled this day.", 16f, Modifier.padding(18.dp), color = Muted) }
            else Rows(rows, { it.id }) { d ->
                val r = view.book.reminder(d.reminderId) ?: return@Rows
                val done = d.status == Status.DONE
                val skipped = d.status == Status.SKIPPED
                val late = h.isLate(d)
                Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Ico(r.icon, 26.dp, if (done) l.accent else Muted)
                    Column(Modifier.weight(1f)) {
                        Txt(r.name, 17f, weight = 500)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (late || skipped) Badge(if (skipped) "Skipped" else if (date == view.today) "Late" else "Missed", skipped)
                            Txt(clock(d.dueMinute(view.zone)) + if (done || late || skipped) "" else ", still to come", 15f, color = Muted)
                        }
                    }
                    TickButton(r.name, done, late) { ui.toggle(d, r, tell = date == view.today) }
                }
            }
        }
    }
    val habits = view.reminders.filter { filter == null || it.id == filter }
    if (habits.isNotEmpty()) Section("Last 7 days") {
        Rows(habits, { it.id }) { r ->
            Row(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val n = h.streak(r.id)
                Words(r.name, if (n == 0) "No streak yet" else "$n ${if (n == 1) "day" else "days"} in a row")
                val week = (6 downTo 0).map { h.level(view.today - DatePeriod(days = it), r.id) }
                Row(Modifier.clearAndSetSemantics { contentDescription = "Last 7 days: " + week.joinToString { it.words } }, Arrangement.spacedBy(5.dp)) {
                    week.forEach {
                        val fill = if (it == Level.ALL) l.accent else if (it == Level.SOME) l.some else Color.Transparent
                        val edge = if (it == Level.ALL) l.accent else if (it == Level.NOTHING) Divider else Color(0xFF6B6A62)
                        Spacer(Modifier.size(14.dp, 28.dp).clip(RoundedCornerShape(7.dp)).background(fill).border(1.5.dp, edge, RoundedCornerShape(7.dp)))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(measurer: TextMeasurer, n: Int, on: Boolean, fill: Color, ink: Color) {
    val style = type(15f, 600, ink)
    Spacer(Modifier.size(42.dp).drawBehind {
        if (on) drawCircle(Ink, size.width / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        drawCircle(fill, 16.dp.toPx())
        val t = measurer.measure("$n", style)
        val cap = CAP * style.fontSize.toPx()
        drawText(t, topLeft = Offset((size.width - t.size.width) / 2 + NUDGE[n - 1].dp.toPx(), size.height / 2 + cap / 2 + 0.25.dp.toPx() - t.firstBaseline))
    })
}

@Composable
private fun Legend(text: String, color: Color) = Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
    Spacer(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(color))
    Txt(text, 14f, color = Muted)
}
