package remy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.toLocalDateTime
import remy.app.dueMinute
import remy.core.Book
import remy.core.Engine
import remy.core.clock
import remy.core.span

/** The lengths on offer, up to 6 hours. */
val LATER = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120, 150, 180, 240, 300, 360)
private val QUICK = listOf(15, 30, 60, 120)

/** Snoozes a dose from Today, also before it rings. */
@Composable
fun BoxScope.SnoozeSheet(ui: Ui, view: View, backdrop: Backdrop) = Sheet(ui.snoozing, backdrop, "Close snooze", { ui.snoozing = null }) { s ->
    val l = look
    val d = s.dose
    val zone = view.zone
    val at = LATER.indexOf(s.minutes)
    fun to(k: Int) { ui.snoozing = s.copy(minutes = LATER[k.coerceIn(LATER.indices)]) }
    val after = Engine(view.now, zone).snooze(Book(doses = listOf(d)), listOf(d.id), s.minutes).doses.single()
    val own = clock(d.minute)
    val moved = d.snoozedTo != null
    val tonight = d.dueAt(zone).toLocalDateTime(zone).date > view.today

    Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Ico(s.reminder.icon, 28.dp, l.accentLine)
        Column {
            Txt(s.reminder.name, 20f, weight = 600, line = 1.2f, spacing = -0.01f)
            val day = if (view.history.isLate(d)) "Late, was" else if (tonight) "Tonight at" else "Today at"
            Txt("$day ${clock(d.dueMinute(zone))}" + if (moved) ", first $own" else "", 15f, color = l.soft)
        }
    }
    val key = l.veil.copy(alpha = 0.1f)
    val edge = l.veil.copy(alpha = 0.2f)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        RoundKey("minus", "Snooze for less", 60.dp, key, glyph = 26.dp) { to(at - 1) }
        Box(Modifier.weight(1f).semantics { contentDescription = span(s.minutes); liveRegion = LiveRegionMode.Polite }, Alignment.Center) {
            Roll(at, type(40f, 600, line = 1.2f, spacing = -0.02f), 48f) { LATER.getOrNull(it)?.let(::span) }
        }
        RoundKey("plus", "Snooze for longer", 60.dp, key, glyph = 26.dp) { to(at + 1) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QUICK.forEach { n ->
            Chip(n == s.minutes, Modifier.weight(1f).height(48.dp), 24.dp, edge = edge, onClick = { to(LATER.indexOf(n)) }) { Txt(span(n), 16f, weight = 500, maxLines = 1) }
        }
    }
    Txt(
        if (view.history.isOver(after)) "After midnight, but it still counts for ${d.date.dayName()}" else "Instead of $own",
        15f, Modifier.fillMaxWidth(), color = l.soft, align = TextAlign.Center,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (moved && d.scheduledAt(zone) > view.now) Pill("Back to $own", Modifier.weight(1f), 56.dp, edge = edge) { ui.unsnooze(d) }
        Pill("Snooze to ${clock(after.dueMinute(zone))}", Modifier.weight(1f), 56.dp, l.accent, l.onAccent) { ui.snooze(d, s.minutes) }
    }
}
