package com.nanzhufeng.ai.ui

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.clipRect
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

private val supportsBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
// This veil preserves enough of the blurred chat to show large shapes under the drawer.
private const val drawerFrostTintOpacity = 0.64f
private val DrawerBottomFadeHeight = 94.dp

private fun drawerLeftBlurBoost(width: Float): Brush {
    val stops = Array(17) { index ->
        val fraction = index / 16f
        val weight = 1f - fraction * fraction * (3f - 2f * fraction)
        (fraction / 2f) to Color.Black.copy(alpha = weight)
    }
    return Brush.horizontalGradient(*stops, endX = width)
}

internal fun conversationDrawerFraction(offset: Float, width: Float, isOpen: Boolean): Float {
    if (!offset.isFinite() || !width.isFinite() || width <= 0f) return if (isOpen) 1f else 0f
    return (1f + offset / width).coerceIn(0f, 1f)
}

private fun ConversationDrawerState.openFraction(width: Float): Float =
    conversationDrawerFraction(currentOffset, width, isOpen)

internal fun drawerForegroundBlur(fraction: Float): Float {
    val unfocused = (1f - fraction / 0.48f).coerceIn(0f, 1f)
    return unfocused * unfocused * unfocused
}

internal fun drawerForegroundOpacity(fraction: Float): Float {
    val reveal = (fraction / 0.78f).coerceIn(0f, 1f)
    return reveal * reveal * (3f - 2f * reveal)
}

internal fun drawerBackdropBlur(fraction: Float, position: Float): Float {
    val lead = 4.2f * fraction * (1f - fraction)
    val phase = (fraction + lead * (0.68f - position)).coerceIn(0f, 1f)
    return phase * phase * (3f - 2f * phase)
}

@Composable
internal fun Modifier.conversationDrawerBackdrop(state: ConversationDrawerState, neutral: Color): Modifier {
    val source = rememberGraphicsLayer()
    val baseBlur = rememberGraphicsLayer()
    val strongerBlur = rememberGraphicsLayer()
    val leftBoostBlur = rememberGraphicsLayer()
    val frost = rememberGraphicsLayer()
    val reversed = LocalLayoutDirection.current == LayoutDirection.Rtl
    return drawWithCache {
        val maskPaint = Paint()
        val blurScale = 0.4f
        val blurSize = IntSize(
            ceil(size.width * blurScale).toInt(),
            ceil(size.height * blurScale).toInt(),
        )
        val blurBounds = Rect(0f, 0f, blurSize.width.toFloat(), blurSize.height.toFloat())
        val strongerBlend = Brush.horizontalGradient(
            colors = listOf(Color.Black, Color.Transparent),
            endX = blurBounds.width,
        )
        val leftBoostBlend = drawerLeftBlurBoost(blurBounds.width)
        val stops = FloatArray(17) { it / 16f }
        val blurLayers = listOf(baseBlur to 34.dp, strongerBlur to 68.dp, leftBoostBlur to 200.dp)
        for ((layer, radius) in blurLayers) {
            val radiusPx = radius.toPx() * blurScale
            layer.renderEffect = if (supportsBackdropBlur) BlurEffect(radiusPx, radiusPx, TileMode.Clamp) else null
        }

        fun DrawScope.drawBlurLayer(layer: GraphicsLayer, blend: Brush) {
            drawIntoCanvas { canvas ->
                canvas.saveLayer(blurBounds, maskPaint)
                drawLayer(layer)
                drawRect(blend, size = blurBounds.size, blendMode = BlendMode.DstIn)
                canvas.restore()
            }
        }
        fun DrawScope.drawBackdropBlur() {
            drawLayer(baseBlur)
            drawBlurLayer(strongerBlur, strongerBlend)
            // Limit the new pass to the left half so the previously shipped right half stays identical.
            clipRect(right = blurBounds.width / 2f) {
                drawBlurLayer(leftBoostBlur, leftBoostBlend)
            }
        }
        onDrawWithContent {
            val fraction = state.openFraction(size.width)
            if (fraction == 0f || blurSize.width == 0 || blurSize.height == 0) {
                drawContent()
                return@onDrawWithContent
            }

            if (!supportsBackdropBlur) {
                drawContent()
                drawRect(Brush.horizontalGradient(stops.map { neutral.copy(alpha = drawerBackdropBlur(fraction, if (reversed) 1f - it else it)) }))
                return@onDrawWithContent
            }

            // Keep the sharp input at full resolution. Only the blurred branch and its
            // masks are composed on the smaller surface, then blended across the window.
            val content = this
            source.record { content.drawContent() }
            for ((layer) in blurLayers) {
                layer.record(blurSize) { scale(blurScale, Offset.Zero) { drawLayer(source) } }
            }
            if (fraction == 1f) {
                scale(1f / blurScale, Offset.Zero) { drawBackdropBlur() }
                drawRect(neutral.copy(alpha = drawerFrostTintOpacity))
            } else {
                val mask = Brush.horizontalGradient(stops.map {
                    Color.Black.copy(alpha = drawerBackdropBlur(fraction, if (reversed) 1f - it else it))
                })
                frost.record(blurSize) {
                    // Clip both the blur and the tint with one feathered mask.
                    drawIntoCanvas { canvas ->
                        canvas.saveLayer(Rect(Offset.Zero, size), maskPaint)
                        drawBackdropBlur()
                        drawRect(neutral.copy(alpha = drawerFrostTintOpacity))
                        drawRect(mask, blendMode = BlendMode.DstIn)
                        canvas.restore()
                    }
                }
                drawLayer(source)
                scale(1f / blurScale, Offset.Zero) { drawLayer(frost) }
            }
        }
    }
}

@Composable
internal fun Modifier.conversationDrawerMotion(state: ConversationDrawerState): Modifier {
    if (!ValueAnimator.areAnimatorsEnabled()) return this
    val maxRadius = with(LocalDensity.current) { 10.dp.toPx() }
    return graphicsLayer {
        val fraction = state.openFraction(size.width)
        alpha = drawerForegroundOpacity(fraction)
        val radius = maxRadius * drawerForegroundBlur(fraction)
        renderEffect = if (supportsBackdropBlur && fraction > 0f && radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
    }
}

internal fun Modifier.conversationDrawerScrollFade(state: LazyListState, headerBottom: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val topEnd = (headerBottom + 18.dp).toPx().coerceAtMost(size.height / 2f)
            val bottomStart = size.height - DrawerBottomFadeHeight.toPx().coerceAtMost(size.height / 2f)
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
