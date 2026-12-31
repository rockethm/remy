package remy.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private fun ease(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

/**
 * The dock's highlight on its way from tab [a] to tab [b], as one drop: its front runs ahead, the body narrows
 * to a soft waist while stretched, and the back flows after it. [t] runs from 0 to 1, [w] and [h] are one tab's size.
 */
fun dropPath(path: Path, t: Float, w: Float, h: Float, a: Int, b: Int, slim: Float = 0.28f, waist: Float = 0.15f) {
    val r = h / 2
    val l0 = a * w; val r0 = l0 + w; val l1 = b * w; val r1 = l1 + w
    val on = l1 >= l0
    val f0 = if (on) r0 else -l0; val f1 = if (on) r1 else -l1
    val b0 = if (on) l0 else -r0; val b1 = if (on) l1 else -r1
    val wide = (f0 - b0) * (1 - t) + (f1 - b1) * t
    val front = f0 + (f1 - f0) * (1 - (1 - min(1f, t / 0.8f)).pow(2.2f))
    val back = b0 + (b1 - b0) * ease((t - 0.15f) / 0.85f)
    val s = ease((front - back - wide) / (0.75f * wide))
    val rb = r * (1 - slim * s * t); val rf = r * (1 - slim * s * (1 - t))
    val left = back + rb; val right = front - rf; val mid = 0.62f - 0.24f * t
    fun half(x: Float): Float {
        if (x < left) return sqrt(max(0f, rb * rb - (left - x) * (left - x)))
        if (x > right) return sqrt(max(0f, rf * rf - (x - right) * (x - right)))
        val u = (x - left) / (right - left)
        val v = if (u < mid) u / mid else (1 - u) / (1 - mid)
        return (rb + (rf - rb) * ease(u)) * (1 - waist * s * ease(v))
    }
    val n = 80
    fun x(i: Int) = back + (front - back) * (1 - cos(PI.toFloat() * i / n)) / 2
    path.rewind()
    for (i in 0..n) x(i).let { x ->
        val px = if (on) x else -x
        if (i == 0) path.moveTo(px, r - half(x)) else path.lineTo(px, r - half(x))
    }
    for (i in n downTo 0) x(i).let { x -> path.lineTo(if (on) x else -x, r + half(x)) }
    path.close()
}

/** The highlight drifts 2.5 dp past its tab and settles together with the page. */
fun drift(ms: Float) = 2.5f * if (ms < 200) ease((ms - 85) / 115) else 1 - ease((ms - 200) / 180)

/** Part of the day's ring, from angle [a] to [b], wavy when [amp] is above 0. */
fun arcPath(path: Path, a: Float, b: Float, amp: Float) {
    path.rewind()
    if (b - a < 0.02f) return
    val n = max(8, Math.round((b - a) * 40))
    for (k in 0..n) {
        val t = a + (b - a) * k / n
        val r = 48 + amp * sin(t * 14)
        val p = Offset(56 + r * sin(t), 56 - r * cos(t))
        if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
}
