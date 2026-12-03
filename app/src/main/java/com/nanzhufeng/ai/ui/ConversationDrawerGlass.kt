package com.nanzhufeng.ai.ui

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

internal suspend fun DrawerState.completeConversationDrawerSwipe(destination: DrawerValue) {
    // Allow Material to process the same pointer-up and choose its settle target.
    withFrameNanos { }
    if (targetValue == destination) return
    if (destination == DrawerValue.Open) open() else close()
}

private val supportsBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
// This veil preserves enough of the blurred chat to show large shapes under the drawer.
private const val drawerFrostTintOpacity = 0.64f

internal fun conversationDrawerFraction(offset: Float, width: Float, isOpen: Boolean): Float {
    if (!offset.isFinite() || !width.isFinite() || width <= 0f) return if (isOpen) 1f else 0f
    return (1f + offset / width).coerceIn(0f, 1f)
}

private fun DrawerState.openFraction(width: Float): Float =
    conversationDrawerFraction(currentOffset, width, isOpen)

internal fun drawerForegroundBlur(fraction: Float): Float {
    val unfocused = (1f - fraction / 0.48f).coerceIn(0f, 1f)
    return unfocused * unfocused * unfocused
}

internal fun drawerBackdropBlur(fraction: Float, position: Float): Float {
    val lead = 4.2f * fraction * (1f - fraction)
    val phase = (fraction + lead * (0.68f - position)).coerceIn(0f, 1f)
    return phase * phase * (3f - 2f * phase)
}

@Composable
internal fun Modifier.conversationDrawerBackdrop(state: DrawerState, neutral: Color): Modifier {
    val source = rememberGraphicsLayer()
    val soft = rememberGraphicsLayer()
    val strong = rememberGraphicsLayer()
    val frost = rememberGraphicsLayer()
    val reversed = LocalLayoutDirection.current == LayoutDirection.Rtl
    return drawWithCache {
        val maskPaint = Paint()
        val blurScale = 0.4f
        val blurSize = IntSize(
            ceil(size.width * blurScale).toInt(),
            ceil(size.height * blurScale).toInt(),
        )
        val softRadius = 9.dp.toPx() * blurScale
        val strongRadius = 34.dp.toPx() * blurScale
        val softBlur = if (supportsBackdropBlur) BlurEffect(softRadius, softRadius, TileMode.Clamp) else null
        val strongBlur = if (supportsBackdropBlur) BlurEffect(strongRadius, strongRadius, TileMode.Clamp) else null
        val stops = FloatArray(17) { it / 16f }
        onDrawWithContent {
            val fraction = state.openFraction(size.width)
            if (fraction == 0f || blurSize.width == 0 || blurSize.height == 0) {
                drawContent()
                return@onDrawWithContent
            }

            val strengths = stops.map { drawerBackdropBlur(fraction, if (reversed) 1f - it else it) }
            if (softBlur == null || strongBlur == null) {
                drawContent()
                drawRect(Brush.horizontalGradient(strengths.map { neutral.copy(alpha = it) }))
                return@onDrawWithContent
            }

            // Keep the sharp input at full resolution. Only the blurred branch and its
            // masks are composed on the smaller surface, then blended across the window.
            val content = this
            source.record { content.drawContent() }
            strong.renderEffect = strongBlur
            strong.record(blurSize) { scale(blurScale, Offset.Zero) { drawLayer(source) } }
            if (fraction == 1f) {
                scale(1f / blurScale, Offset.Zero) { drawLayer(strong) }
                drawRect(neutral.copy(alpha = drawerFrostTintOpacity))
            } else {
                soft.renderEffect = softBlur
                soft.record(blurSize) { scale(blurScale, Offset.Zero) { drawLayer(source) } }
                frost.record(blurSize) {
                    // The resulting sharp, soft and strong weights are
                    // (1-s)^2, 2s(1-s) and s^2. No radius switches at any position.
                    drawMaskedBlur(soft, maskPaint, strengths.map { 2f * it / (1f + it) })
                    drawMaskedBlur(strong, maskPaint, strengths.map { it * it })
                    drawRect(Brush.horizontalGradient(strengths.map { neutral.copy(alpha = it * drawerFrostTintOpacity) }))
                }
                drawLayer(source)
                scale(1f / blurScale, Offset.Zero) { drawLayer(frost) }
            }
        }
    }
}

private fun DrawScope.drawMaskedBlur(layer: GraphicsLayer, paint: Paint, mask: List<Float>) {
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(Offset.Zero, size), paint)
        drawLayer(layer)
        drawRect(
            brush = Brush.horizontalGradient(mask.map { Color.Black.copy(alpha = it) }),
            blendMode = BlendMode.DstIn,
        )
        canvas.restore()
    }
}

@Composable
internal fun Modifier.conversationDrawerMotion(state: DrawerState): Modifier {
    if (!supportsBackdropBlur || !ValueAnimator.areAnimatorsEnabled()) return this
    val maxRadius = with(LocalDensity.current) { 14.dp.toPx() }
    return graphicsLayer {
        val fraction = state.openFraction(size.width)
        val radius = maxRadius * drawerForegroundBlur(fraction)
        renderEffect = if (fraction > 0f && radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
    }
}

internal fun Modifier.conversationDrawerScrollFade(state: LazyListState, headerBottom: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val topEnd = (headerBottom + 18.dp).toPx().coerceAtMost(size.height / 2f)
            val bottomStart = size.height - 94.dp.toPx().coerceAtMost(size.height / 2f)
            val top = Brush.verticalGradient(
                0f to Color.Transparent,
                0.80f to Color.Transparent,
                1f to Color.Black,
                endY = topEnd,
            )
            val bottom = Brush.verticalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startY = bottomStart,
                endY = size.height,
            )
            onDrawWithContent {
                drawContent()
                if (state.canScrollBackward && topEnd > 0f) {
                    drawRect(top, size = Size(size.width, topEnd), blendMode = BlendMode.DstIn)
                }
                if (state.canScrollForward && size.height > bottomStart) {
                    drawRect(
                        bottom,
                        topLeft = Offset(0f, bottomStart),
                        size = Size(size.width, size.height - bottomStart),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
        }
