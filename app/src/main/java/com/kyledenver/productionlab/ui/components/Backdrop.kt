package com.kyledenver.productionlab.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import com.kyledenver.productionlab.ui.theme.Colors
import kotlin.math.sin

private val LocalBackdrop = staticCompositionLocalOf<GraphicsLayer?> { null }

/**
 * The khaki background with drifting donuts. It moves for a few seconds whenever [screen] changes and
 * then rests, so the app does not drain the battery through a whole shift.
 */
@Composable
fun Backdrop(screen: Any?, content: @Composable BoxScope.() -> Unit) {
    val layer = rememberGraphicsLayer()
    val drift = remember { Animatable(0f) }
    LaunchedEffect(screen) { drift.animateTo(drift.value + 1f, tween(4_000, easing = LinearOutSlowInEasing)) }

    Box(
        Modifier.fillMaxSize().drawWithContent {
            layer.recordIn(this) { drawBackdrop(drift.value) }
            drawLayer(layer)
            drawContent()
        },
    ) {
        CompositionLocalProvider(LocalBackdrop provides layer) { content() }
    }
}

/**
 * Records with a plain [Density]. DrawScope.record hands over the scope itself, and when Android drops
 * the recording and Compose replays it, that scope ends up asking itself for its density forever.
 */
private fun GraphicsLayer.recordIn(scope: DrawScope, block: DrawScope.() -> Unit) =
    record(Density(scope.density, scope.fontScale), scope.layoutDirection, scope.size.toIntSize(), block)

private fun DrawScope.drawBackdrop(drift: Float) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF1E2BF), Color.White)))
    val step = 330.dp.toPx()
    var y = 70.dp.toPx()
    var index = 0
    while (y - step < size.height) {
        val right = index % 2 == 0
        val glow = Offset(if (right) size.width + 20.dp.toPx() else 20.dp.toPx(), y + if (right) 330.dp.toPx() else 0f)
        drawCircle(
            Brush.radialGradient(listOf(Colors.KhakiPale.copy(alpha = .7f), Colors.KhakiPale.copy(alpha = 0f)), glow, 220.dp.toPx()),
            220.dp.toPx(), glow,
        )
        val sway = sin(drift * 1.7f + index) * 16.dp.toPx()
        val rise = sin(drift * 1.1f + index * 2) * 22.dp.toPx()
        val outer = (if (right) 95 else 75).dp.toPx()
        val ring = outer * .42f
        drawCircle(
            Color(0xFFCDB47E).copy(alpha = .42f), outer - ring / 2,
            Offset((if (right) size.width - 47.dp.toPx() else 15.dp.toPx()) + sway, y + 95.dp.toPx() + rise),
            style = Stroke(ring),
        )
        y += step / (if (right) 1.65f else 2.54f) * 1f
        index++
    }
}

/**
 * Frosted glass: the backdrop is drawn again behind the card, blurred, under a white sheen.
 * Android 11 and older cannot blur, so there the sheen lies over the sharp backdrop instead.
 */
fun Modifier.glass(shape: Shape): Modifier = composed {
    val backdrop = LocalBackdrop.current
    val blurred = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    this
        .shadow(10.dp, shape, ambientColor = Colors.Wood.copy(alpha = .35f), spotColor = Colors.Wood.copy(alpha = .35f))
        .clip(shape)
        .onGloballyPositioned { position = it.positionInRoot() }
        .drawBehind {
            if (backdrop != null) {
                blurred.renderEffect = BlurEffect(22.dp.toPx(), 22.dp.toPx(), TileMode.Clamp)
                blurred.recordIn(this) { translate(-position.x, -position.y) { drawLayer(backdrop) } }
                drawLayer(blurred)
            }
            drawRect(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = .84f), Color.White.copy(alpha = .5f)),
                    Offset.Zero, Offset(size.width, size.height),
                ),
            )
        }
        .border(1.dp, Color.White, shape)
}
