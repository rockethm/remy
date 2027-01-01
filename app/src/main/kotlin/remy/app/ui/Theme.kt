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

/** Mixes in plain sRGB, the way the mockup's color-mix does. */
fun mix(a: Color, part: Float, b: Color) = Color(
    a.red * part + b.red * (1 - part), a.green * part + b.green * (1 - part), a.blue * part + b.blue * (1 - part),
)

/** An accent on a light page: dark enough for small text, for lines and big text, and for the track of a switch. */
private class Deep(val text: Color, val line: Color, val track: Color)

private val DEEP = mapOf(
    0xFFCDF24B to Deep(Color(0xFF607700), Color(0xFF7A9700), Color(0xFFA5CB1E)),
    0xFF4FA8FF to Deep(Color(0xFF1269C2), Color(0xFF2F8CF0), Color(0xFF3C97F2)),
    0xFFA78BFF to Deep(Color(0xFF7050D6), Color(0xFF8A68F5), Color(0xFF9575F5)),
    0xFFFF7A00 to Deep(Color(0xFFA94700), Color(0xFFE56400), Color(0xFFF57200)),
)

/** Every color of the app, for one accent in dark or light. */
@Immutable
class Look(hex: Long, val light: Boolean = false, black: Boolean = false) {
    private fun pick(dark: Long, bright: Long) = Color(if (light) bright else dark)

    val accent = Color(hex)
    private val deep = if (!light) Deep(accent, accent, accent) else
        DEEP[hex] ?: Deep(mix(accent, 0.5f, Color.Black), mix(accent, 0.75f, Color.Black), mix(accent, 0.9f, Color.Black))
    /** The accent as small text, and as lines, icons and big text. */
    val accentText = deep.text
    val accentLine = deep.line
    val onAccent = if (light) mix(deep.text, 0.55f, Color.Black) else Color(0xFF11130F)

    val background = if (light) Color(0xFFF7F5EF) else if (black) Color.Black else Color(0xFF0B0B0A)
    val ink = pick(0xFFF2F0E9, 0xFF35342F)
    val soft = pick(0xFFC6C5BA, 0xFF66655C)
    val muted = pick(0xFFAEADA3, 0xFF6E6D64)
    val faint = pick(0xFF8F8E84, 0xFF8C8B81)
    val ghost = pick(0xFF77766D, 0xFFAEABA0)
    val off = pick(0xFF5A5A54, 0xFFC4C1B6)
    val icon = pick(0xFFD6D4CA, 0xFF5F5E56)
    val card = pick(0xFF1A1A18, 0xFFFDFCF8)
    val cardEdge = pick(0xFF272725, 0xFFEAE7DE)
    /** The round buttons in headers, and the edge of the cards on top of Settings. */
    val header = pick(0xFF242422, 0xFFEFECE3)
    val headerEdge = pick(0xFF343431, 0xFFE4E1D7)
    val divider = pick(0xFF2C2C29, 0xFFEFECE3)
    val key = pick(0xFF2A2A27, 0xFFF1EEE5)
    val edge = pick(0xFF41413D, 0xFFDBD8CD)
    val rail = pick(0xFF3A3A36, 0xFFDAD7CC)

    // The next reminder, and the numbers on History.
    val heroLine = pick(0xFF4A4A45, 0xFFD3D0C4)
    val groove = pick(0xFF33332F, 0xFFE6E3D8)
    val streak = if (light) accentText else accent

    // Small parts.
    val track = deep.track
    val knobOn = pick(0xFF11130F, 0xFFFFFFFF)
    val knobOff = pick(0xFFC6C5BA, 0xFFFFFFFF)
    val tag = pick(0xFF33332F, 0xFFEFECE3)
    val late = pick(0xFFF2F0E9, 0xFFE3DFD2)
    val onLate = pick(0xFF131312, 0xFF55544C)
    val lateRim = pick(0xFFF2F0E9, 0xFF8C8B81)
    val news = if (light) accentLine else ink
    val pad = pick(0xFF3A3A36, 0xFFF1EEE5)
    val button = pick(0xFFF2F0E9, 0xFFEEEADF)
    val onButton = pick(0xFF131312, 0xFF35342F)
    val toast = pick(0xFFF2F0E9, 0xFFFFFEFB)
    val onToast = pick(0xFF131312, 0xFF35342F)
    private val base = if (light) card else Color(0xFF131312)
    val chip = mix(accent, if (light) 0.34f else 0.20f, base)
    val chipEdge = if (light) accentLine.copy(alpha = 0.5f) else accent
    val screen = mix(accent, if (light) 0.40f else 0.25f, base)
    val tray = pick(0xFF1F1F1D, 0xFFF0EDE4)
    val step = pick(0xFF33332F, 0xFFE0DCCF)

    // The calendar and the streaks.
    val some = if (light) mix(accent, 0.36f, Color(0xFFF1EEE4)) else mix(accent, 0.30f, card)
    val none = pick(0xFF2E2E2B, 0xFFEAE7DD)
    val selected = if (light) accentLine else ink
    val dot = pick(0xFF6B6A62, 0xFFB8B5AA)
    val someEdge = if (light) Color.Transparent else dot

    // Glass, and what lies on it.
    val veil = if (light) Color(110, 104, 80) else Color.White
    val shade = if (light) Color(70, 66, 50).copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.45f)
    val glass = if (light) Glass(Color(250, 248, 241).copy(alpha = 0.62f), Color(250, 248, 241).copy(alpha = 0.97f), veil.copy(alpha = 0.17f))
    else Glass(Color(30, 30, 28).copy(alpha = 0.6f), Color(27, 27, 25).copy(alpha = 0.97f), veil.copy(alpha = 0.17f))
    val addGlass = Glass(
        accent.copy(alpha = if (light) 0.68f else 0.78f), accent.copy(alpha = 0.97f),
        (if (light) mix(accent, 0.8f, accentText) else mix(accent, 0.7f, Color.White)).copy(alpha = 0.6f), blur = 14f, saturation = 1.6f, brightness = 1.15f,
    )
    val tab = if (light) accentLine else ink
    val tabLabel = if (light) accentText else ink
    val tabOff = pick(0xFFC6C5BA, 0xFF96958B)
    val tabOffLabel = pick(0xFFC6C5BA, 0xFF73726A)
    val drop = if (light) accentLine.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.13f)
    val dropEdge = if (light) accentLine.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.36f)
}

val LocalLook = staticCompositionLocalOf { Look(0xFFCDF24B) }
val look: Look @Composable @ReadOnlyComposable get() = LocalLook.current

val Hanken = FontFamily(
    listOf(400, 500, 600, 700).map {
        Font(R.font.hanken_grotesk, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

@Composable
@ReadOnlyComposable
fun type(size: Float, weight: Int = 400, color: Color = look.ink, line: Float = 1.35f, spacing: Float = 0f, align: TextAlign = TextAlign.Unspecified) = TextStyle(
    color = color, fontSize = size.sp, fontWeight = FontWeight(weight), fontFamily = Hanken, letterSpacing = spacing.em, lineHeight = line.em, textAlign = align,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** The height of the font's own line. Android won't draw a line closer than this. */
private const val NATURAL = 1.303f

@Composable
fun Txt(
    text: String, size: Float, modifier: Modifier = Modifier, weight: Int = 400, color: Color = look.ink, line: Float = 1.35f,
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
