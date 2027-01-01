package remy.app.ui

import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import remy.app.R
import remy.core.clock
import kotlin.math.sqrt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/** One reminder on the alarm. [minute] is the time it was due. */
data class AlarmLine(val key: Long, val name: String, val detail: String, val med: Boolean, val minute: Int)

/**
 * The ringing alarm. Everything due together rings as one, all ticked, and Take, Snooze and Skip act on the ticked ones.
 * Sizes follow the screen's height, so the three buttons always fit.
 */
@Composable
fun AlarmScreen(
    lines: List<AlarmLine>, snooze: Int, onHush: () -> Unit,
    onTake: (List<Long>) -> Unit, onSkip: (List<Long>) -> Unit, onSnooze: (List<Long>, Int) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(look.background)) {
    val l = look
    val top = topInset()
    val bottom = bottomInset()
    val vh = (maxHeight - top - bottom) / 100
    val vw = maxWidth / 100
    fun fit(low: Int, part: Float, high: Int): Dp = (vh * part).coerceIn(low.dp, high.dp)

    var off by remember { mutableStateOf(emptySet<Long>()) }
    var open by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf(false) }
    var mins by remember { mutableStateOf(snooze.coerceIn(5, 60) / 5 * 5) }
    var from by remember { mutableStateOf(Offset.Zero) }
    var pouring by remember { mutableStateOf(false) }
    val flood = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val many = lines.size > 1
    val ticked = lines.filter { it.key !in off }.ifEmpty { lines }
    val whole = ticked.size == lines.size
    val med = ticked.all { it.med }
    val count = if (!whole) "${ticked.size} of ${lines.size}" else if (lines.size == 2) "both" else "all ${lines.size}"
    val keys = ticked.map { it.key }
    val now by produceState(Clock.System.now()) {
        while (true) {
            value = Clock.System.now()
            delay(1000)
        }
    }
    val again = (now + mins.minutes).toLocalDateTime(TimeZoneContext.System.currentTimeZone()).let { clock(it.hour * 60 + it.minute) }

    Column(
        Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = top + fit(12, 4f, 40), bottom = bottom + fit(10, 2.5f, 24)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val room = maxHeight
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = room), Arrangement.Center, Alignment.CenterHorizontally) {
                val size = if (!many) minOf(vw * 34, vh * 21, 148.dp) else if (open) minOf(vw * 20, vh * 11, 84.dp) else minOf(vw * 30, vh * 16, 128.dp)
                BigTime(clock(lines.first().minute), size)
                if (!many) {
                    Txt(lines[0].name, fit(26, 4.5f, 38).value, Modifier.padding(top = fit(6, 2f, 20)).semantics { heading() }, weight = 600, color = l.accentLine, line = 1.12f, spacing = -0.02f, align = TextAlign.Center)
                    if (lines[0].detail.isNotEmpty()) Txt(lines[0].detail, 18f, Modifier.padding(top = 4.dp), color = look.soft, align = TextAlign.Center)
                } else if (!open) {
                    Txt("${lines.size} reminders", fit(24, 4f, 34).value, Modifier.padding(top = fit(6, 2f, 20)).semantics { heading() }, weight = 600, color = l.accentLine, line = 1.12f, spacing = -0.02f)
                    Column(Modifier.padding(top = fit(4, 1.2f, 12)).fillMaxWidth().tap { open = true; last = false }.padding(12.dp, 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        lines.forEach { r ->
                            val on = r.key !in off
                            BasicText(buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight(600))) { append(r.name) }
                                if (r.detail.isNotEmpty()) append(" · ${r.detail}")
                            }, Modifier.padding(vertical = 2.dp), type(18f, color = if (on) look.ink else look.faint, align = TextAlign.Center).copy(textDecoration = if (on) null else TextDecoration.LineThrough))
                        }
                        Row(Modifier.padding(top = 8.dp, bottom = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                            Txt("Choose which", 16f, weight = 500, color = look.muted)
                            Ico("down", 18.dp, look.muted, 2f)
                        }
                    }
                } else {
                    Box(Modifier.padding(top = fit(8, 2f, 20))) {
                        Rows(lines, { it.key }) { r ->
                            val on = r.key !in off
                            Row(
                                Modifier.fillMaxWidth().tap(wide = true, role = Role.Checkbox) {
                                    // An alarm always needs an answer, so the last tick stays.
                                    val next = if (on) off + r.key else off - r.key
                                    last = next.size == lines.size
                                    if (!last) off = next
                                }.semantics { toggleableState = ToggleableState(on) }.heightIn(min = 60.dp).padding(16.dp, 8.dp),
                                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Txt(r.name, 18f, weight = 600, color = if (on) look.ink else look.faint, line = 1.25f)
                                    if (r.detail.isNotEmpty()) Txt(r.detail, 15f, color = look.muted)
                                }
                                Tick(on)
                            }
                        }
                    }
                    Txt(if (last) "Keep at least one ticked" else "Unticked ones stay open on Today", 15f, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = if (last) look.ink else look.muted)
                    Row(Modifier.tap { open = false; last = false }.height(44.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Txt("Hide list", 16f, weight = 500, color = look.muted)
                        Ico("up", 18.dp, look.muted, 2f)
                    }
                }
            }
        }
        Wave(Modifier.padding(top = fit(8, 2f, 20), bottom = fit(14, 3.5f, 34)))
        Column(verticalArrangement = Arrangement.spacedBy(fit(6, 1.4f, 12))) {
            val verb = when {
                !many -> if (med) "Take" else "Done"
                med -> "Take $count"
                !whole -> "$count done"
                lines.size == 2 -> "Both done"
                else -> "All ${lines.size} done"
            }
            var take by remember { mutableStateOf<LayoutCoordinates?>(null) }
            Pill(verb, Modifier.fillMaxWidth().onPlaced { take = it }, fit(56, 9f, 76), l.accent, look.onAccent, size = 22f, weight = 700) {
                if (pouring) return@Pill
                pouring = true
                onHush()
                from = take?.takeIf { it.isAttached }?.boundsInRoot()?.center ?: Offset.Zero
                scope.launch {
                    launch { flood.animateTo(1f, tween(360, easing = CubicBezierEasing(0.45f, 0.05f, 0.3f, 1f))) }
                    launch { check.animateTo(1f, tween(200, 170, EaseOut)) }
                    delay(420)
                    onTake(keys)
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(38.dp)).background(look.tray).border(1.dp, look.edge, RoundedCornerShape(38.dp)).padding(fit(3, 0.9f, 7)),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                val key = fit(52, 7.5f, 60)
                RoundKey("minus", "Snooze for less", key, l.step, glyph = 26.dp) { mins = (mins - 5).coerceAtLeast(5) }
                Column(
                    Modifier.weight(1f).tap("Snooze $mins min, rings again at $again") { if (!pouring) { onHush(); onSnooze(keys, mins) } }.height(52.dp),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt("Snooze", 19f, weight = 600, line = 23 / 19f, maxLines = 1)
                        Roll(mins / 5, type(19f, 600, line = 23 / 19f), 23f) { i -> if (i in 1..12) "${i * 5}" else null }
                        Txt("min", 19f, weight = 600, line = 23 / 19f, maxLines = 1)
                    }
                    Txt("Rings again at $again", 14f, color = look.muted, maxLines = 1)
                }
                RoundKey("plus", "Snooze for longer", key, l.step, glyph = 26.dp) { mins = (mins + 5).coerceAtMost(60) }
            }
            Pill(if (many) "Skip $count" else "Skip this one", Modifier.fillMaxWidth(), fit(46, 6.5f, 56), ink = look.soft, size = 17f) { if (!pouring) { onHush(); onSkip(keys) } }
        }
    }
    // The accent color floods the screen from the button, and a big check is drawn on it.
    if (pouring) {
        var origin by remember { mutableStateOf(Offset.Zero) }
        val part = remember { Path() }
        val line = remember { PathMeasure().apply { setPath(iconPath(ICONS.getValue("check")), false) } }
        Spacer(Modifier.fillMaxSize().onPlaced { origin = it.positionInRoot() }.clipToBounds().drawBehind {
            val end = 1.45f * sqrt((size.width * size.width + size.height * size.height) / 2)
            val start = 30.dp.toPx()
            drawCircle(l.accent, start + (end - start) * flood.value, from - origin)
            if (check.value > 0f) {
                val s = 132.dp.toPx() / 24
                translate(size.width / 2 - 12 * s, size.height / 2 - 12 * s) {
                    scale(s, Offset.Zero) {
                        part.rewind()
                        line.getSegment(0f, line.length * check.value, part)
                        drawPath(part, l.onAccent, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
        })
    }
}

/** Centered on the ink of the digits, not on their equal-width slots, so a leading 1 doesn't push it aside. */
@Composable
private fun BigTime(text: String, size: Dp) {
    val context = LocalContext.current
    val ink = look.ink
    val paint = remember(ink) {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, R.font.hanken_grotesk)
            fontVariationSettings = "'wght' 600"
            letterSpacing = -0.05f
            color = ink.toArgb()
        }
    }
    val box = remember { Rect() }
    Spacer(Modifier.fillMaxWidth().height(size).semantics { contentDescription = text }.drawBehind {
        paint.textSize = this.size.height
        paint.getTextBounds(text, 0, text.length, box)
        drawIntoCanvas { it.nativeCanvas.drawText(text, this.size.width / 2 - box.exactCenterX(), this.size.height / 2 + 0.697f * paint.textSize / 2, paint) }
    })
}

/** A wave runs across the whole screen for as long as it rings. */
@Composable
private fun Wave(modifier: Modifier) {
    val accent = look.accentLine
    val move by rememberInfiniteTransition(label = "wave").animateFloat(0f, 48f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "wave")
    val wide = LocalWindowInfo.current.containerSize.width
    val path = remember(wide) {
        Path().apply {
            moveTo(0f, 10f)
            var x = 0f
            while (x < wide + 96) {
                quadraticTo(x + 12, -4f, x + 24, 10f)
                quadraticTo(x + 36, 24f, x + 48, 10f)
                x += 48
            }
        }
    }
    Box(modifier.fillMaxWidth().height(20.dp).drawBehind {
        translate(-20.dp.toPx()) { scale(density, Offset.Zero) { translate(-move) { drawPath(path, accent, style = Stroke(4f)) } } }
    })
}
