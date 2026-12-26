package com.nanzhufeng.ai.ui

import android.view.MotionEvent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nanzhufeng.ai.R
import com.nanzhufeng.ai.domain.ConversationId

private val CreateConversationPullThreshold = 150.dp
private val CreateConversationRevealHeight = 72.dp

internal class TranscriptEndPull(private val threshold: Float) {
    private var touching = false
    var distance by mutableFloatStateOf(0f)
        private set

    val progress: Float get() = (distance / threshold).coerceIn(0f, 1f)
    val readyToCreate: Boolean get() = distance >= threshold

    fun start() {
        distance = 0f
        touching = true
    }

    fun pull(upward: Float): Float {
        if (!touching || upward <= 0f) return 0f
        distance += upward
        return upward
    }

    fun retreat(downward: Float): Float {
        if (!touching || downward <= 0f) return 0f
        val consumed = downward.coerceAtMost(distance)
        distance -= consumed
        return consumed
    }

    fun release(): Boolean {
        val create = touching && readyToCreate
        cancel()
        return create
    }

    fun cancel() {
        touching = false
        distance = 0f
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TranscriptPullToCreate(
    conversationId: ConversationId?,
    enabled: Boolean,
    canScrollForward: () -> Boolean,
    indicatorBottomInset: Dp,
    transcriptBottomPadding: Dp,
    onCreate: () -> Unit,
    content: @Composable BoxScope.(Modifier) -> Unit,
) {
    val indicatorSize = 28.dp
    val labelSpacing = 5.dp
    val bottomGap = 8.dp
    val labelStyle = MaterialTheme.typography.labelSmall
    val threshold = with(LocalDensity.current) { CreateConversationPullThreshold.toPx() }
    val remainingClearance = with(LocalDensity.current) {
        val indicatorHeight = (indicatorSize + labelSpacing + bottomGap).toPx() + labelStyle.lineHeight.toPx()
        val existingClearance = (transcriptBottomPadding - indicatorBottomInset).toPx()
        (indicatorHeight - existingClearance).coerceAtLeast(0f)
    }
    val fadeDistance = with(LocalDensity.current) { 12.dp.toPx() }
    val revealHeight = with(LocalDensity.current) {
        maxOf(CreateConversationRevealHeight.toPx(), remainingClearance + fadeDistance)
    }
    val pull = remember(conversationId, threshold) { TranscriptEndPull(threshold) }
    val gestureEnabled by rememberUpdatedState(enabled)
    val canScroll by rememberUpdatedState(canScrollForward)
    val create by rememberUpdatedState(onCreate)
    val connection = remember(pull) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!gestureEnabled || source != NestedScrollSource.UserInput) return Offset.Zero
                return Offset(0f, pull.retreat(available.y))
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!gestureEnabled || source != NestedScrollSource.UserInput || canScroll()) return Offset.Zero
                return Offset(0f, -pull.pull(-available.y))
            }
        }
    }
    LaunchedEffect(pull, enabled) {
        if (!enabled) pull.cancel()
    }
    val progress by animateFloatAsState(
        targetValue = pull.progress,
        animationSpec = if (pull.progress > 0f) snap() else tween(160),
        label = "New conversation pull",
    )
    val readyToCreate = pull.readyToCreate
    // Keep the scale state alive before the icon appears, including a pull that crosses the threshold in one frame.
    val readyIconScale by animateFloatAsState(
        targetValue = if (readyToCreate) 1.22f else 1f,
        animationSpec = if (readyToCreate) {
            spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "New conversation icon bounce",
    )
    val revealedHeight = revealHeight * progress
    val indicatorAlpha = ((revealedHeight - remainingClearance) / fadeDistance).coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxSize().nestedScroll(connection).motionEventSpy { event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> if (gestureEnabled) pull.start()
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> pull.cancel()
                // Only a real finger lift commits. A fling or a cancelled drag can never create.
                MotionEvent.ACTION_UP -> if (pull.release() && gestureEnabled && !canScroll()) create()
            }
        },
    ) {
        content(
            Modifier.drawWithContent {
                if (revealedHeight == 0f) {
                    drawContent()
                } else {
                    // Move pixels without moving the list's touch frame during the drag.
                    clipRect { translate(top = -revealedHeight) { this@drawWithContent.drawContent() } }
                }
            },
        )
        if (indicatorAlpha > 0f) {
            Column(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = indicatorBottomInset + bottomGap)
                    .alpha(indicatorAlpha)
                    .semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                        if (readyToCreate) stateDescription = "松手即可新建对话"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(labelSpacing),
            ) {
                if (readyToCreate) {
                    Box(
                        modifier = Modifier.size(indicatorSize)
                            .graphicsLayer {
                                scaleX = readyIconScale
                                scaleY = readyIconScale
                            }
                            .background(AccentOrange, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_lucide_file_pen),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(indicatorSize),
                        color = AccentOrange,
                        trackColor = AccentOrange.copy(alpha = 0.18f),
                        strokeWidth = 2.5.dp,
                        strokeCap = StrokeCap.Round,
                    )
                }
                Text(
                    "新对话",
                    color = SecondaryText,
                    style = labelStyle,
                    maxLines = 1,
                )
            }
        }
    }
}
