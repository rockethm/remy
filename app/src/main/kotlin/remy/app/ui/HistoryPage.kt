package remy.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import remy.app.dueMinute
import remy.core.Level
import remy.core.Status
import remy.core.clock
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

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

@Composable
fun HistoryPage(ui: Ui, view: View, scroll: ScrollState) = Page(scroll) {
    val l = look
    val h = view.history
    var picked by remember { mutableStateOf<Long?>(null) }
    val filter = picked?.takeIf { id -> view.reminders.any { it.id == id } }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val date = day ?: view.today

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
                        val edge = when (it) { Level.ALL -> l.accent; Level.SOME -> l.someEdge; Level.NONE -> l.dot; Level.NOTHING -> l.divider }
                        Spacer(Modifier.size(14.dp, 28.dp).clip(RoundedCornerShape(7.dp)).background(fill).border(1.5.dp, edge, RoundedCornerShape(7.dp)))
                    }
                }
            }
        }
    }
}

private fun LocalDate.start() = LocalDate(year, month, 1)
private fun LocalDate.months() = year * 12 + month.ordinal
private fun LocalDate.length() = (this + DatePeriod(months = 1) - DatePeriod(days = 1)).day
private fun LocalDate.weeks() = (dayOfWeek.ordinal + length() + 6) / 7

@OptIn(ExperimentalLayoutApi::class)
/** The months side by side on a strip. Swiping on the card turns the month, and anywhere else on the page it changes tabs. */
@Composable
private fun Calendar(view: View, date: LocalDate, filter: Long?, onPick: (LocalDate?) -> Unit) {
    val l = look
    val first = minOf(view.history.first, view.today).start()
    val last = view.today.months() - first.months()
    val at = date.months() - first.months()
    fun month(i: Int) = first + DatePeriod(months = i)
    /** Opens a month on its last day, or on today. */
    fun turn(to: Int) {
        val end = month(to + 1) - DatePeriod(days = 1)
        onPick(if (end >= view.today) null else end)
    }
    val strip = remember(first) { Animatable(at.toFloat()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(at, strip) { strip.animateTo(at.toFloat(), tween(380, easing = Pan)) }
    var wide by remember { mutableIntStateOf(1) }
    val swipe = rememberSwipe(strip, wide + with(LocalDensity.current) { GAP.toPx() }, last, onStart = { at }, onEnd = { to ->
        if (to != at) turn(to) else scope.launch { strip.animateTo(to.toFloat(), tween(380, easing = Pan)) }
    })
    Column(Modifier.fillMaxWidth().card().then(swipe).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 16.dp)) {
        val hasPrev = at > 0
        val hasNext = at < last
        fun name(i: Int) = month(i).let { "${it.monthName()} ${it.year}" }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Box(Modifier.tap("Previous month", enabled = hasPrev) { turn(at - 1) }.size(48.dp), Alignment.Center) { Ico("left", 22.dp, if (hasPrev) l.ink else l.off, 2f) }
            Box(Modifier.weight(1f).semantics { contentDescription = name(at); heading() }, Alignment.Center) {
                Roll(at, type(17f, 600, line = 24 / 17f), 24f, width = 200.dp) { if (it in 0..last) name(it) else null }
            }
            Box(Modifier.tap("Next month", enabled = hasNext) { turn(at + 1) }.size(48.dp), Alignment.Center) { Ico("right", 22.dp, if (hasNext) l.ink else l.off, 2f) }
        }
        Row(Modifier.padding(top = 4.dp, bottom = 6.dp).clearAndSetSemantics {}) { "MTWTFSS".forEach { Txt("$it", 13f, Modifier.weight(1f), color = l.muted, align = TextAlign.Center) } }
        // The card grows and shrinks with the number of weeks while the month moves.
        Box(
            Modifier.fillMaxWidth().onSizeChanged { wide = it.width }.layout { m, c ->
                val from = floor(strip.value).toInt().coerceIn(0, last)
                val to = (from + 1).coerceAtMost(last)
                val a = month(from).weeks()
                val part = (strip.value - from).coerceIn(0f, 1f)
                val h = ((a + (month(to).weeks() - a) * part * part * (3 - 2 * part)) * 48.dp.toPx()).roundToInt()
                val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                layout(p.width, h) { p.place(0, 0) }
            },
        ) {
            val near by remember(strip) { derivedStateOf { strip.value.roundToInt() } }
            for (i in minOf(near, at) - 1..maxOf(near, at) + 1) if (i in 0..last) key(i) {
                Column(
                    Modifier.fillMaxWidth().graphicsLayer {
                        translationX = (i - strip.value) * (size.width + GAP.toPx())
                        alpha = if (abs(translationX) > size.width + GAP.toPx() - 1) 0f else 1f
                    }.then(if (i == at) Modifier else Modifier.clearAndSetSemantics {}),
                ) { Month(view, month(i), date, filter, onPick) }
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp)) {
            Legend("All done", l.accent)
            Legend("Some done", l.some)
        }
    }
}

@Composable
private fun Month(view: View, month: LocalDate, date: LocalDate, filter: Long?, onPick: (LocalDate?) -> Unit) {
    val l = look
    val h = view.history
    val measurer = rememberTextMeasurer(64)
    val lead = month.dayOfWeek.ordinal
    val length = month.length()
    for (week in 0 until month.weeks()) Row {
        for (k in 0..6) {
            val n = week * 7 + k - lead + 1
            if (n !in 1..length) Spacer(Modifier.weight(1f))
            else {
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
    }
}

@Composable
private fun DayCell(measurer: TextMeasurer, n: Int, on: Boolean, fill: Color, ink: Color) {
    val style = type(15f, 600, ink)
    val ring = look.selected
    Spacer(Modifier.size(42.dp).drawBehind {
        if (on) drawCircle(ring, size.width / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        drawCircle(fill, 16.dp.toPx())
        val t = measurer.measure("$n", style)
        val cap = CAP * style.fontSize.toPx()
        drawText(t, topLeft = Offset((size.width - t.size.width) / 2 + NUDGE[n - 1].dp.toPx(), size.height / 2 + cap / 2 + 0.25.dp.toPx() - t.firstBaseline))
    })
}

@Composable
private fun Legend(text: String, color: Color) = Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
    Spacer(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(color))
    Txt(text, 14f, color = look.muted)
}
