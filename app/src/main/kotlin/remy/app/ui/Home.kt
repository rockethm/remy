package remy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import remy.app.Update
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sign

val GAP = 24.dp

/**
 * The pages sit side by side on one strip and the view pans along it, like a scrolling window manager.
 * Settings and the form open right beside the page you are on, and the alarm preview sits above.
 */
@Composable
fun Home(ui: Ui, view: View, phone: Phone) = Box(Modifier.fillMaxSize().background(look.background), Alignment.TopCenter) {
    remember(phone) { ui.check(phone) }
    val focus = LocalFocusManager.current
    val backdrop = rememberGraphicsLayer().let { remember(it) { Backdrop(it) } }
    var touches by remember { mutableIntStateOf(0) }
    // After a touch, things under the glass may move for a moment, so keep it fresh until they rest.
    LaunchedEffect(touches, view) {
        val start = withFrameNanos { it }
        while (withFrameNanos { it } - start < 700_000_000) backdrop.frame++
    }
    BoxWithConstraints(
        Modifier.widthIn(max = 460.dp).fillMaxSize().clipToBounds().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(false, PointerEventPass.Initial)
                touches++
                waitForUpOrCancellation(PointerEventPass.Final)
                touches++
            }
        },
    ) {
        val tab = ui.tab
        val slot = if (ui.side != null) tab.ordinal + 1 else tab.ordinal
        val strip = remember { Animatable(slot.toFloat()) }
        val desk = remember { Animatable(0f) }
        // The tab a swipe started on, until the page has settled. Meanwhile the dock's drop follows the page.
        var swiped by remember { mutableStateOf<Int?>(null) }
        LaunchedEffect(slot) {
            strip.animateTo(slot.toFloat(), tween(380, easing = Pan))
            swiped = null
        }
        LaunchedEffect(ui.preview != null) { desk.animateTo(if (ui.preview != null) 1f else 0f, tween(380, easing = Pan)) }
        LaunchedEffect(ui.side) {
            focus.clearFocus()
            if (ui.side == null) {
                delay(400)
                ui.lastSide = null
            }
        }
        // The other tabs are built a moment after the first one shows, so that moving to them never stutters.
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(250)
            ready = true
        }
        val setup = ui.setup
        val update by ui.updates.state.collectAsState()
        val scope = rememberCoroutineScope()
        val swipe = rememberSwipe(
            strip, constraints.maxWidth + with(LocalDensity.current) { GAP.toPx() }, Tab.entries.lastIndex,
            onStart = { tab.ordinal.also { swiped = it } },
            onEnd = { to ->
                // A new tab moves the strip by itself. Otherwise it goes back to where it was.
                if (to != tab.ordinal) ui.tab = Tab.entries[to]
                else scope.launch {
                    strip.animateTo(to.toFloat(), tween(380, easing = Pan))
                    swiped = null
                }
            },
        )
        val scrolls = remember { Tab.entries.map { ScrollState(0) } }

        Box(Modifier.fillMaxSize().then(if (ui.side == null && ui.preview == null && !setup) swipe else Modifier).behindGlass(backdrop).then(if (setup) Modifier.clearAndSetSemantics {} else Modifier)) {
            Box(Modifier.fillMaxSize().background(look.background).graphicsLayer { translationY = desk.value * (size.height + GAP.toPx()) }) {
                Tab.entries.forEach { t ->
                    val here = t == tab && ui.side == null && ui.preview == null
                    if (ready || t == tab) Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            translationX = (t.ordinal - strip.value) * (size.width + GAP.toPx())
                            alpha = if (translationX > size.width || translationX < -size.width) 0f else 1f
                        }.then(if (here) Modifier else Modifier.clearAndSetSemantics {}),
                    ) {
                        when (t) {
                            Tab.TODAY -> TodayPage(ui, view, scrolls[0], phone.problem != null, update is Update.Found || update is Update.Ready)
                            Tab.REMINDERS -> RemindersPage(ui, view, scrolls[1])
                            Tab.HISTORY -> HistoryPage(ui, view, scrolls[2])
                        }
                    }
                }
                val column = ui.side ?: ui.lastSide
                if (column != null) Box(
                    Modifier.fillMaxSize().graphicsLayer { translationX = (tab.ordinal + 1 - strip.value) * (size.width + GAP.toPx()) }
                        .background(look.background).then(if (ui.preview == null) Modifier else Modifier.clearAndSetSemantics {}),
                ) {
                    if (column == Side.SETTINGS) SettingsPage(ui, view, phone) else FormPage(ui, view, phone)
                }
            }
            var lines by remember { mutableStateOf<List<AlarmLine>?>(null) }
            LaunchedEffect(ui.preview) {
                if (ui.preview == null) delay(400)
                lines = ui.preview
            }
            (ui.preview ?: lines)?.let { l ->
                Box(Modifier.fillMaxSize().graphicsLayer { translationY = (desk.value - 1) * (size.height + GAP.toPx()) }.background(look.background)) {
                    val end = {
                        ui.preview = null
                        ui.say("That was a preview")
                    }
                    AlarmScreen(l, ui.draft.snooze, onHush = {}, onTake = { end() }, onSkip = { end() }, onSnooze = { _, _ -> end() })
                }
            }
        }
        val away = ui.side != null || ui.preview != null
        if (!setup) Dock(ui, view, backdrop, away, swiped, { strip.value }, { swiped = null }) {
            scrolls.forEach { it.value }
            strip.value
            desk.value
        }
        TimeSheet(ui, backdrop)
        DateSheet(ui, view, backdrop)
        SnoozeSheet(ui, view, backdrop)
        AskSheet(ui, backdrop)
        AnimatedVisibility(setup, enter = EnterTransition.None, exit = fadeOut(tween(220))) { SetupPage(ui, phone) { ui.endSetup(phone) } }
        Toast(ui, if (ui.side == null) 100 else if (ui.side == Side.SETTINGS) 24 else 100)

        BackHandler(tab != Tab.TODAY && !away) { ui.tab = Tab.TODAY }
        BackHandler(ui.side != null) { ui.close() }
        BackHandler(ui.preview != null) { ui.preview = null }
        BackHandler(ui.picking != null) { ui.picking = null }
        BackHandler(ui.dating != null) { ui.dating = null }
        BackHandler(ui.snoozing != null) { ui.snoozing = null }
        BackHandler(ui.ask != null) { ui.ask = null }
    }
}

/**
 * Moves a strip of pages with the finger, one at a time. Past the first and [last] page it gives way only a little.
 * Rows that scroll sideways keep their own swipes, because they get the touch first.
 */
@Composable
fun rememberSwipe(strip: Animatable<Float, *>, page: Float, last: Int, onStart: () -> Int, onEnd: (Int) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val finger = remember { floatArrayOf(0f, 0f) }
    val flick = with(LocalDensity.current) { 300.dp.toPx() }
    return Modifier.draggable(
        rememberDraggableState { delta ->
            val (start, at) = finger
            finger[1] = (at - delta / page).coerceIn(start - 1, start + 1)
            val inside = finger[1].coerceIn(0f, last.toFloat())
            val shown = inside + (finger[1] - inside) * 0.2f
            scope.launch { strip.snapTo(shown) }
        },
        Orientation.Horizontal,
        onDragStarted = {
            finger[0] = onStart().toFloat()
            finger[1] = strip.value
        },
        onDragStopped = { speed ->
            val (start, at) = finger
            val to = if (speed < -flick) floor(at) + 1 else if (speed > flick) ceil(at) - 1 else round(at)
            onEnd(to.coerceIn(start - 1, start + 1).toInt().coerceIn(0, last))
        },
    )
}

@Composable
fun bottomInset() = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
private fun BoxScope.Dock(ui: Ui, view: View, backdrop: Backdrop, away: Boolean, swiped: Int?, strip: () -> Float, onTap: () -> Unit, watch: () -> Unit) {
    val l = look
    val bottom = maxOf(20.dp, bottomInset() + 8.dp)
    val down by animateFloatAsState(if (away) 1f else 0f, tween(260, easing = CubicBezierEasing(0.3f, 0.7f, 0.2f, 1f)), label = "dock")
    if (down == 1f && away) return
    val shift = 90.dp + bottom
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { translationY = down * shift.toPx() }.padding(start = 12.dp, end = 12.dp, bottom = bottom),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        var from by remember { mutableIntStateOf(ui.tab.ordinal) }
        val to = ui.tab.ordinal
        val ms = remember { Animatable(380f) }
        LaunchedEffect(to) {
            if (from == to) return@LaunchedEffect
            if (swiped != null) {
                from = to
                return@LaunchedEffect
            }
            ms.snapTo(0f)
            ms.animateTo(380f, tween(380, easing = LinearEasing))
            from = to
        }
        val path = remember { Path() }
        Box(
            Modifier.weight(1f).height(68.dp).glass(backdrop, l.glass, RoundedCornerShape(34.dp)) {
                watch()
                down
            }.padding(4.dp),
        ) {
            Row(Modifier.fillMaxSize().drawBehind {
                val w = size.width / 3
                val edge = Stroke(1.dp.toPx())
                val t = ms.value
                val moved = if (swiped == null) 0f else strip().coerceIn(0f, 2f) - swiped
                if (swiped != null && moved != 0f) {
                    dropPath(path, abs(moved).coerceAtMost(1f), w, size.height, swiped, swiped + moved.sign.toInt())
                    drawPath(path, l.drop)
                    drawPath(path, l.dropEdge, style = edge)
                } else if (swiped != null || from == to || t >= 380f) {
                    val o = Offset((swiped ?: to) * w, 0f)
                    drawRoundRect(l.drop, o, Size(w, size.height), CornerRadius(30.dp.toPx()))
                    val h = 0.5.dp.toPx()
                    drawRoundRect(l.dropEdge, o + Offset(h, h), Size(w - 2 * h, size.height - 2 * h), CornerRadius(30.dp.toPx() - h), edge)
                } else {
                    // It reaches its tab in 185 ms, at about the same time as the page.
                    dropPath(path, (t / 185f).coerceAtMost(1f), w, size.height, from, to)
                    translate((to - from).sign * drift(t).dp.toPx()) {
                        drawPath(path, l.drop)
                        drawPath(path, l.dropEdge, style = edge)
                    }
                }
            }) {
                Tab.entries.forEach { t ->
                    val on = t == ui.tab
                    Column(
                        Modifier.weight(1f).fillMaxHeight().tap(if (view.settings.labels) null else t.label, role = Role.Tab) {
                            if (!on) {
                                onTap()
                                from = ui.tab.ordinal
                                ui.tab = t
                            }
                        }.semantics { selected = on },
                        Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                    ) {
                        Ico(t.icon, 24.dp, if (on) l.tab else l.tabOff, filled = on)
                        if (view.settings.labels) Txt(t.label, 13f, weight = 500, color = if (on) l.tabLabel else l.tabOffLabel, line = 1.15f, spacing = -0.01f, maxLines = 1)
                    }
                }
            }
        }
        Box(
            Modifier.tap("New reminder") { ui.new(view.settings) }.size(68.dp).glass(backdrop, l.addGlass, RoundedCornerShape(50)) {
                watch()
                down
            },
            Alignment.Center,
        ) { Ico("add", 28.dp, look.onAccent, 2f) }
    }
}

@Composable
private fun BoxScope.Toast(ui: Ui, above: Int) {
    val m = ui.message ?: return
    LaunchedEffect(m) {
        delay(if (m.text.length > 50) 9000 else 4500)
        if (ui.message === m) ui.message = null
    }
    Row(
        Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = above.dp + bottomInset()).fillMaxWidth().heightIn(min = 52.dp)
            .then(if (look.light) Modifier.shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = look.veil, spotColor = look.veil).border(1.dp, look.headerEdge, RoundedCornerShape(26.dp)) else Modifier)
            .clip(RoundedCornerShape(26.dp)).background(look.toast).padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Txt(m.text, 15f, Modifier.weight(1f).padding(vertical = 8.dp), weight = 500, color = look.onToast)
        m.undo?.let { undo ->
            Box(Modifier.tap {
                ui.message = null
                undo()
            }.height(44.dp).padding(horizontal = 14.dp), Alignment.Center) { Txt("Undo", 16f, weight = 700, color = look.onToast) }
        }
    }
}
