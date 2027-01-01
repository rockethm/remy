package remy.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor

/** Pages, sheets and numbers all run a hair past their place and settle, 1 or 2 dp on a full page. */
val Pan = CubicBezierEasing(0.28f, 1.12f, 0.45f, 1f)
val Pour = CubicBezierEasing(0.3f, 0.6f, 0.3f, 1f)
val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)
val Ease = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
const val FADE = 50

private val paths = HashMap<String, Path>()
fun iconPath(d: String): Path = paths.getOrPut(d) { PathParser().parsePathString(d).toPath() }

@Composable
fun Ico(name: String, size: Dp, tint: Color, stroke: Float = 1.6f, modifier: Modifier = Modifier, filled: Boolean = false) {
    val path = remember(name) { iconPath(ICONS.getValue(name)) }
    Spacer(modifier.size(size).drawBehind {
        scale(this.size.width / 24f, Offset.Zero) {
            if (filled) {
                path.fillType = PathFillType.EvenOdd
                drawPath(path, tint)
            }
            drawPath(path, tint, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    })
}

/** A button that gives a little when pressed. Wide rows light up instead, because a shrinking row looks clumsy. */
fun Modifier.tap(label: String? = null, wide: Boolean = false, still: Boolean = false, role: Role = Role.Button, enabled: Boolean = true, onClick: () -> Unit) = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val veil = look.veil
    val p by animateFloatAsState(if (pressed) 1f else 0f, tween(if (wide) (if (pressed) 0 else 100) else if (pressed) 40 else 80, easing = EaseOut), label = "press")
    this
        .then(if (wide || still) Modifier else Modifier.graphicsLayer { scaleX = 1f - 0.02f * p; scaleY = scaleX })
        .then(if (wide) Modifier.drawBehind { if (p > 0f) drawRect(veil, alpha = 0.07f * p) } else Modifier)
        .clickable(source, null, enabled, role = role, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier) = Txt(text, 32f, modifier.semantics { heading() }, weight = 600, line = 1.15f, spacing = -0.02f)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = Txt(text, 16f, modifier.padding(horizontal = 4.dp).semantics { heading() }, weight = 500, color = look.muted)

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Heading(title)
    content()
}

@Composable
fun Modifier.card(radius: Dp = 28.dp, fill: Color = look.card, edge: Color = look.cardEdge): Modifier =
    clip(RoundedCornerShape(radius)).background(fill).border(1.dp, edge, RoundedCornerShape(radius))

/** A card of rows with a thin line between them. */
@Composable
fun <T> Rows(items: List<T>, id: (T) -> Any, row: @Composable (T) -> Unit) = Column(Modifier.fillMaxWidth().card()) {
    items.forEachIndexed { i, item ->
        key(id(item)) {
            if (i > 0) Line()
            row(item)
        }
    }
}

@Composable
fun Line() = Spacer(Modifier.fillMaxWidth().height(1.dp).background(look.divider))

@Composable
fun RoundKey(icon: String, label: String, size: Dp = 52.dp, fill: Color = look.key, edge: Color? = null, glyph: Dp = 22.dp, stroke: Float = 2f, onClick: () -> Unit) = Box(
    Modifier.tap(label, onClick = onClick).size(size).clip(RoundedCornerShape(50)).background(fill)
        .then(if (edge != null) Modifier.border(1.dp, edge, RoundedCornerShape(50)) else Modifier),
    Alignment.Center,
) { Ico(icon, glyph, look.ink, stroke) }

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, height: Dp = 52.dp, fill: Color = Color.Transparent, ink: Color = look.ink, edge: Color? = null, size: Float = 16f, weight: Int = 600, label: String? = null, onClick: () -> Unit) = Box(
    modifier.tap(label, onClick = onClick).height(height).clip(RoundedCornerShape(50)).background(fill)
        .then(if (edge != null) Modifier.border(1.dp, edge, RoundedCornerShape(50)) else Modifier),
    Alignment.Center,
) { Txt(text, size, weight = weight, color = ink, maxLines = 1) }

/** One option of a set. The change is close to instant, and nothing slides. */
@Composable
fun Chip(on: Boolean, modifier: Modifier = Modifier, radius: Dp = 26.dp, label: String? = null, edge: Color = look.edge, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    val l = look
    val spec = tween<Color>(FADE, easing = { it })
    val fill by animateColorAsState(if (on) l.chip else l.chip.copy(alpha = 0f), spec, label = "fill")
    val line by animateColorAsState(if (on) l.chipEdge else edge, spec, label = "line")
    val ink by animateColorAsState(if (on) look.ink else look.soft, spec, label = "ink")
    Box(
        modifier.tap(label, onClick = onClick).semantics { selected = on }.clip(RoundedCornerShape(radius)).background(fill).border(1.dp, line, RoundedCornerShape(radius)),
        Alignment.Center,
    ) { content(ink) }
}

/** The front edge of the knob leaves first and the back edge follows, so it stretches across. */
@Composable
fun Switch(on: Boolean) {
    val l = look
    val fast = tween<Dp>(100, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))
    val slow = tween<Dp>(160, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))
    val left by animateDpAsState(if (on) 24.dp else 4.dp, if (on) slow else fast, label = "left")
    val right by animateDpAsState(if (on) 4.dp else 24.dp, if (on) fast else slow, label = "right")
    val track by animateColorAsState(if (on) l.track else l.rail, tween(120), label = "track")
    val knob by animateColorAsState(if (on) l.knobOn else l.knobOff, tween(120), label = "knob")
    Spacer(Modifier.size(50.dp, 30.dp).drawBehind {
        drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
        drawRoundRect(knob, Offset(left.toPx(), 4.dp.toPx()), Size(size.width - left.toPx() - right.toPx(), 22.dp.toPx()), CornerRadius(11.dp.toPx()))
    })
}

private val wave = iconPath("M0 5q6 -5 12 0t12 0t12 0t12 0t12 0t12 0V44H0z")
private val checkMeasure by lazy { PathMeasure().apply { setPath(iconPath(ICONS.getValue("check")), false) } }

/** Fills from the bottom like a glass, with a small wave on top, and then the check is drawn. */
@Composable
fun Tick(on: Boolean, late: Boolean = false) {
    val l = look
    val fill by animateFloatAsState(if (on) 1f else 0f, tween(380, easing = Pour), label = "fill")
    val draw by animateFloatAsState(if (on) 1f else 0f, tween(200, 160, EaseOut), label = "check")
    val rim by animateColorAsState(if (on) l.accent else if (late) l.lateRim else l.ghost, tween(200), label = "rim")
    val part = remember { Path() }
    Spacer(Modifier.size(30.dp).clip(RoundedCornerShape(50)).drawBehind {
        if (fill > 0f) translate(-24.dp.toPx() * fill, (34 - 42 * fill).dp.toPx()) { scale(density, Offset.Zero) { drawPath(wave, l.accent) } }
        val w = 1.6.dp.toPx()
        drawCircle(rim, size.width / 2 - w / 2, style = Stroke(w))
        if (draw > 0f) translate(6.dp.toPx(), 6.dp.toPx()) {
            scale(18 * density / 24, Offset.Zero) {
                part.rewind()
                checkMeasure.getSegment(0f, checkMeasure.length * draw, part)
                drawPath(part, l.onAccent, style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    })
}

@Composable
fun TickButton(name: String, on: Boolean, late: Boolean, onClick: () -> Unit) = Box(
    Modifier.tap("$name done", role = Role.Checkbox, onClick = onClick).semantics { toggleableState = ToggleableState(on) }.size(48.dp), Alignment.Center,
) { Tick(on, late) }

/**
 * A number on a rolling strip. [at] is its place on the strip and [text] gives what is written at each place,
 * so a strip can be endless and roll from 23 on to 00.
 */
@Composable
fun Roll(at: Int, style: TextStyle, height: Float, modifier: Modifier = Modifier, width: Dp? = null, time: Int = 280, end: Boolean = false, text: (Int) -> String?) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val pos = remember { Animatable(at.toFloat()) }
    LaunchedEffect(at) { pos.animateTo(at.toFloat(), tween(time, easing = Pan)) }
    val h = with(density) { height.sp.toDp() }
    val wide = width ?: with(density) { (measurer.measure(text(at).orEmpty(), style, maxLines = 1).size.width + style.fontSize.toPx() * 0.04f).toDp() }
    val w by animateDpAsState(wide, tween(200, easing = Ease), label = "width")
    val first by remember { derivedStateOf { floor(pos.value).toInt() } }
    Box(modifier.width(w).height(h).clipToBounds().clearAndSetSemantics {}) {
        for (i in first - 1..first + 2) {
            val t = text(i) ?: continue
            key(i) {
                Box(Modifier.align(if (end) Alignment.CenterEnd else Alignment.Center).graphicsLayer { translationY = (i - pos.value) * h.toPx() }) {
                    BasicText(t, Modifier.unbounded(), style, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Lets a number be wider than its slot while the slot is still growing. */
private fun Modifier.unbounded() = layout { measurable, limits ->
    val p = measurable.measure(Constraints())
    val w = p.width.coerceAtMost(limits.maxWidth)
    val h = p.height.coerceAtMost(limits.maxHeight)
    layout(w, h) { p.place((w - p.width) / 2, (h - p.height) / 2) }
}

/** − value + */
@Composable
fun Stepper(less: String, more: String, spoken: String, onLess: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, value: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    RoundKey("minus", less, onClick = onLess)
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically, value)
    RoundKey("plus", more, onClick = onMore)
}

@Composable
fun RowScope.Words(name: String, sub: String?) = Column(Modifier.weight(1f)) {
    Txt(name, 17f, weight = 500)
    if (sub != null) Txt(sub, 15f, color = look.muted)
}

@Composable
fun SwitchRow(icon: String, name: String, sub: String, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(wide = true, role = Role.Switch, onClick = onClick).semantics { toggleableState = ToggleableState(on) }.padding(16.dp, 15.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Ico(icon, 26.dp, look.icon)
    Words(name, sub)
    Switch(on)
}
