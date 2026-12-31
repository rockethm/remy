@file:OptIn(ExperimentalTextApi::class)

package remy.app.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import remy.app.R

val Ink = Color(0xFFF2F0E9)
val Soft = Color(0xFFC6C5BA)
val Muted = Color(0xFFAEADA3)
val Faint = Color(0xFF8F8E84)
val Ghost = Color(0xFF77766D)
val Off = Color(0xFF5A5A54)
val IconInk = Color(0xFFD6D4CA)
val OnAccent = Color(0xFF11130F)
val Raised = Color(0xFF131312)
val Card = Color(0xFF1A1A18)
val CardEdge = Color(0xFF272725)
val Divider = Color(0xFF2C2C29)
val Key = Color(0xFF2A2A27)
val Edge = Color(0xFF41413D)
val Track = Color(0xFF3A3A36)
val Tag = Color(0xFF33332F)

/** Mixes in plain sRGB, the way the mockup's color-mix does. */
fun mix(a: Color, part: Float, b: Color) = Color(
    a.red * part + b.red * (1 - part), a.green * part + b.green * (1 - part), a.blue * part + b.blue * (1 - part),
)

@Immutable
class Look(val accent: Color, val background: Color) {
    val hero = mix(accent, 0.15f, Raised)
    val heroEdge = mix(accent, 0.26f, Raised)
    val heroLine = mix(accent, 0.45f, Raised)
    val ringTrack = mix(accent, 0.30f, Raised)
    val chip = mix(accent, 0.20f, Raised)
    val screen = mix(accent, 0.25f, Raised)
    val some = mix(accent, 0.30f, Card)
}

val LocalLook = staticCompositionLocalOf { Look(Color(0xFFCDF24B), Color(0xFF0B0B0A)) }
val look: Look @Composable @ReadOnlyComposable get() = LocalLook.current

val Hanken = FontFamily(
    listOf(400, 500, 600, 700).map {
        Font(R.font.hanken_grotesk, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

fun type(size: Float, weight: Int = 400, color: Color = Ink, line: Float = 1.35f, spacing: Float = 0f, align: TextAlign = TextAlign.Unspecified) = TextStyle(
    color = color, fontSize = size.sp, fontWeight = FontWeight(weight), fontFamily = Hanken, letterSpacing = spacing.em, lineHeight = line.em, textAlign = align,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** The height of the font's own line. Android won't draw a line closer than this. */
private const val NATURAL = 1.303f

@Composable
fun Txt(
    text: String, size: Float, modifier: Modifier = Modifier, weight: Int = 400, color: Color = Ink, line: Float = 1.35f,
    spacing: Float = 0f, align: TextAlign = TextAlign.Unspecified, maxLines: Int = Int.MAX_VALUE,
) = BasicText(
    text, if (line < NATURAL) modifier.trim((NATURAL - line) * size) else modifier, type(size, weight, color, maxOf(line, NATURAL), spacing, align),
    maxLines = maxLines, overflow = if (maxLines == 1) TextOverflow.Ellipsis else TextOverflow.Clip,
)

/** Takes the extra space of a tight line off the outside, half above and half below. */
private fun Modifier.trim(by: Float) = layout { text, limits ->
    val p = text.measure(limits)
    val cut = by.sp.roundToPx().coerceAtMost(p.height)
    layout(p.width, p.height - cut) { p.place(0, -cut / 2) }
}
