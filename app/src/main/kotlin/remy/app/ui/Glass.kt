package remy.app.ui

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

/** The look of one pane: its [tint], a nearly [solid] version for phones that can't blur, and its [edge]. */
@Immutable
class Glass(val tint: Color, val solid: Color, val edge: Color, val blur: Float = 22f, val saturation: Float = 1.5f, val brightness: Float = 1f)

/** What lies behind the frosted parts. [frame] goes up whenever the picture behind may have changed. */
class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
    var frame by mutableIntStateOf(0)
}

fun Modifier.behindGlass(b: Backdrop) = onPlaced { b.origin = it.positionInRoot() }.drawWithContent {
    b.layer.record { this@drawWithContent.drawContent() }
    drawLayer(b.layer)
}

/**
 * Frosted glass over [b]. Android can blur live from version 12; older phones get a nearly solid panel.
 * [watch] reads the scrolling and sliding that should redraw the glass, and [shift] is how far the panel itself has slid down.
 */
fun Modifier.glass(b: Backdrop, look: Glass, shape: Shape, shade: Color = Color.Transparent, dim: () -> Float = { 0f }, shift: () -> Float = { 0f }, watch: () -> Unit) = composed {
    val blurred = rememberGraphicsLayer()
    var place by remember { mutableStateOf(Offset.Zero) }
    this
        .onPlaced { place = it.positionInRoot() - Offset(0f, shift()) }
        .clip(shape)
        .drawBehind {
            if (Build.VERSION.SDK_INT >= 31) {
                b.frame
                watch()
                // CSS blur(22px) is a deviation of 22 px. Android's radius is about 1.73 times that.
                val r = look.blur.dp.toPx() * 1.732f
                blurred.renderEffect = RenderEffect.createColorFilterEffect(
                    ColorMatrixColorFilter(ColorMatrix().apply {
                        setSaturation(look.saturation)
                        postConcat(ColorMatrix().apply { setScale(look.brightness, look.brightness, look.brightness, 1f) })
                    }), RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP),
                ).asComposeRenderEffect()
                val from = b.origin - place - Offset(0f, shift())
                blurred.record { translate(from.x, from.y) { drawLayer(b.layer) } }
                drawLayer(blurred)
                drawRect(shade, alpha = dim())
                drawRect(look.tint)
            } else drawRect(look.solid)
        }
        .border(1.dp, look.edge, shape)
}
