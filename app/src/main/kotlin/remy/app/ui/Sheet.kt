package remy.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * A glass sheet about [value], open for as long as there is one. It comes up from below the screen, a touch past its
 * place, and drops back out quicker. The last value stays drawn on the way out.
 */
@Composable
fun <T : Any> BoxScope.Sheet(value: T?, backdrop: Backdrop, close: String, onClose: () -> Unit, top: Dp = 24.dp, gap: Dp = 20.dp, content: @Composable ColumnScope.(T) -> Unit) {
    var last by remember { mutableStateOf<T?>(null) }
    val slide = remember { Animatable(1f) }
    val shade = remember { Animatable(0f) }
    LaunchedEffect(value != null) {
        if (value != null) {
            launch { shade.animateTo(1f, tween(160, easing = EaseOut)) }
            slide.animateTo(0f, tween(220, easing = CubicBezierEasing(0.2f, 1.2f, 0.4f, 1f)))
        } else {
            launch { shade.animateTo(0f, tween(150, easing = { it })) }
            slide.animateTo(1f, tween(150, easing = CubicBezierEasing(0.35f, 0.1f, 0.8f, 0.7f)))
            last = null
        }
    }
    LaunchedEffect(value) { value?.let { last = it } }
    val shown = value ?: last ?: return
    val l = look
    var height by remember { mutableIntStateOf(0) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shade.value }.background(l.shade)
            .then(if (value != null) Modifier.tap(close, still = true, onClick = onClose) else Modifier),
    )
    Column(
        // The sheet reaches a little below the screen, so that its overshoot never shows a gap.
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().offset(y = 24.dp).graphicsLayer {
            height = size.height.toInt()
            translationY = slide.value * size.height
        }.pointerInput(Unit) {}
            .glass(backdrop, l.glass, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp), l.shade, dim = { shade.value }, shift = { slide.value * height }) { slide.value }
            .padding(start = 16.dp, end = 16.dp, top = top, bottom = 44.dp + bottomInset()),
        Arrangement.spacedBy(gap),
    ) { content(shown) }
}
