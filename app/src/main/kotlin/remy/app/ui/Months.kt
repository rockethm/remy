package remy.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import remy.core.near

/**
 * How far each calendar number moves right, in dp, to look centered. Every digit of the font is equally wide, so a
 * thin 1 leaves a gap that pushes the number aside. Most are measured from the font; 1, 10 to 19 and 31 are set by eye.
 */
private val NUDGE = floatArrayOf(
    0.2f, 0.02f, 0.09f, 0f, 0.02f, 0.18f, 0.01f, 0f, 0f, -0.75f, 0.2f, -0.75f, -1.1f, -0.9f, -0.85f, -0.65f, -0.65f, -0.9f, -0.75f, 0.03f,
    0.99f, 0.02f, -0.07f, -0.21f, -0.06f, 0.02f, -0.07f, -0.09f, -0.07f, 0.18f, 0.75f,
)
private const val CAP = 0.697f

fun LocalDate.start() = LocalDate(year, month, 1)
fun LocalDate.months() = year * 12 + month.ordinal
fun LocalDate.length() = (this + DatePeriod(months = 1) - DatePeriod(days = 1)).day
fun LocalDate.weeks() = (dayOfWeek.ordinal + length() + 6) / 7

/**
 * The months side by side on a strip, from [first] to [last] months later. Swiping anywhere on it turns the month, and
 * so do the arrows. The height follows the number of weeks while the month moves.
 */
@Composable
fun Months(first: LocalDate, last: Int, at: Int, turn: (Int) -> Unit, modifier: Modifier = Modifier, foot: @Composable () -> Unit = {}, month: @Composable (LocalDate) -> Unit) {
    val l = look
    fun month(i: Int) = first + DatePeriod(months = i)
    val strip = remember(first) { Animatable(at.toFloat()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(at, strip) { strip.animateTo(at.toFloat(), tween(380, easing = Pan)) }
    var wide by remember { mutableIntStateOf(1) }
    val swipe = rememberSwipe(strip, wide + with(LocalDensity.current) { GAP.toPx() }, last, onStart = { at }, onEnd = { to ->
        if (to != at) turn(to) else scope.launch { strip.animateTo(to.toFloat(), tween(380, easing = Pan)) }
    })
    Column(Modifier.fillMaxWidth().then(modifier).then(swipe).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 16.dp)) {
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
                ) { month(month(i)) }
            }
        }
        foot()
    }
}

/** The weeks of a month, with [day] drawing each of its days. */
@Composable
fun Days(month: LocalDate, day: @Composable RowScope.(Int) -> Unit) {
    val lead = month.dayOfWeek.ordinal
    val length = month.length()
    for (week in 0 until month.weeks()) Row {
        for (k in 0..6) {
            val n = week * 7 + k - lead + 1
            if (n !in 1..length) Spacer(Modifier.weight(1f)) else day(n)
        }
    }
}

@Composable
fun DayCell(measurer: TextMeasurer, n: Int, on: Boolean, fill: Color, ink: Color) {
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

/** How far ahead a reminder that comes once can be planned, in months. */
private const val AHEAD = 24

/** Picks the day of a reminder that comes once. */
@Composable
fun BoxScope.DateSheet(ui: Ui, view: View, backdrop: Backdrop) = Sheet(ui.dating, backdrop, "Close date picker", { ui.dating = null }) { date ->
    val l = look
    val today = view.today
    val first = today.start()
    fun place(d: LocalDate) = (d.months() - first.months()).coerceIn(0, AHEAD)
    var at by remember { mutableIntStateOf(place(date)) }
    val measurer = rememberTextMeasurer(64)
    Months(first, AHEAD, at, { at = it }) { month ->
        Days(month) { n ->
            val d = LocalDate(month.year, month.month, n)
            val on = d == date
            val off = d < today
            Box(Modifier.weight(1f).tap(d.longName(), enabled = !off) { ui.dating = d }.semantics { selected = on }.height(48.dp), Alignment.Center) {
                DayCell(measurer, n, d == today && !on, if (on) l.accent else Color.Transparent, if (on) l.onAccent else if (off) l.ghost else l.ink)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Today" to 0, "Tomorrow" to 1, "In a week" to 7).forEach { (name, n) ->
            val d = today + DatePeriod(days = n)
            Chip(d == date, Modifier.weight(1f).height(48.dp), 24.dp, edge = l.veil.copy(alpha = 0.2f), onClick = { ui.dating = d; at = place(d) }) { Txt(name, 16f, weight = 500, maxLines = 1) }
        }
    }
    Pill("Set to ${date.near(today).let { if (',' in it) it else it.lowercase() }}", Modifier.fillMaxWidth(), 56.dp, l.accent, l.onAccent) {
        ui.draft = ui.draft.copy(date = date)
        ui.dating = null
    }
}
