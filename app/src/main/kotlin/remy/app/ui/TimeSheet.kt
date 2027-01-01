package remy.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import remy.core.DAY
import remy.core.Repeat
import remy.core.clock

private val PRESETS = listOf(480, 720, 1080, 1320)

@Composable
fun BoxScope.TimeSheet(ui: Ui, backdrop: Backdrop) {
    Sheet(ui.picking, backdrop, "Close time picker", { ui.picking = null }) { p ->
        val d = ui.draft
        val removable = p.place < d.times.size && d.times.size > 1 && d.repeat != Repeat.HOURS
        val glassEdge = look.veil.copy(alpha = 0.2f)
        fun put(minute: Int) { ui.picking = p.copy(minute = minute) }
        val h = p.minute / 60
        val m = p.minute % 60
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
            Dial(h, 24, "Hour", { it }, { put((p.minute + 60) % DAY) }, { put((p.minute + DAY - 60) % DAY) })
            Dial(m / 5, 12, "Minutes", { it * 5 }, { put(h * 60 + (m + 5) % 60) }, { put(h * 60 + (m + 55) % 60) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRESETS.forEach { t -> Pill(clock(t), Modifier.weight(1f), 48.dp, edge = glassEdge, weight = 500) { put(t) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (removable) Pill("Remove", Modifier.weight(1f), 56.dp, edge = glassEdge) {
                ui.draft = d.copy(times = d.times.filterIndexed { k, _ -> k != p.place })
                ui.picking = null
            }
            Pill("Set time", Modifier.weight(1f), 56.dp, look.accent, look.onAccent) {
                val times = d.times.toMutableList().apply { if (p.place < size) set(p.place, p.minute) else add(p.minute) }
                ui.draft = d.copy(times = if (d.repeat == Repeat.HOURS) times else times.distinct().sorted())
                ui.picking = null
            }
        }
    }
}

/** An endless strip of [n] values, so 23 rolls on to 00, and a jump takes the short way round. */
@Composable
private fun Dial(value: Int, n: Int, name: String, shown: (Int) -> Int, onUp: () -> Unit, onDown: () -> Unit) {
    var at by remember { mutableIntStateOf(value) }
    val target = at + (value - at).mod(n).let { if (it > n / 2) it - n else it }
    LaunchedEffect(target) { at = target }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DialKey("up", "$name up", onUp)
        val text = { i: Int -> shown(i.mod(n)).toString().padStart(2, '0') }
        Box(Modifier.semantics {
            contentDescription = "$name ${text(value)}"
            liveRegion = LiveRegionMode.Polite
        }) { Roll(target, type(72f, 600, line = 79 / 72f, spacing = -0.03f), 79f, width = 96.dp) { text(it) } }
        DialKey("down", "$name down", onDown)
    }
}

@Composable
private fun DialKey(icon: String, label: String, onClick: () -> Unit) = Box(
    Modifier.tap(label, onClick = onClick).width(112.dp).height(52.dp).clip(RoundedCornerShape(26.dp)).background(look.veil.copy(alpha = 0.1f)), Alignment.Center,
) { Ico(icon, 24.dp, look.ink, 2f) }
