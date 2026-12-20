package com.nanzhufeng.ai.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal val conversationDrawerSettleSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
    visibilityThreshold = 0.5f,
)

internal class ConversationDrawerState {
    internal val drag = AnchoredDraggableState(DrawerValue.Closed)

    val currentValue get() = drag.settledValue
    val currentOffset get() = drag.offset
    val isOpen get() = currentValue == DrawerValue.Open
    val isClosed get() = currentValue == DrawerValue.Closed

    suspend fun open() = drag.animateTo(DrawerValue.Open, conversationDrawerSettleSpec)
    suspend fun close() = drag.animateTo(DrawerValue.Closed, conversationDrawerSettleSpec)
}

@Composable
internal fun rememberConversationDrawerState(): ConversationDrawerState = remember { ConversationDrawerState() }

@Composable
internal fun ConversationDrawerLayout(
    drawerState: ConversationDrawerState,
    gesturesEnabled: Boolean,
    drawerContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Touch slop precedes this distance, so a short, deliberate slow swipe still commits.
    val travel = with(LocalDensity.current) { 28.dp.toPx() }
    val fling = AnchoredDraggableDefaults.flingBehavior(
        state = drawerState.drag,
        positionalThreshold = remember(travel) { { distance -> minOf(travel, distance / 2f) } },
        animationSpec = conversationDrawerSettleSpec,
    )
    Box(
        Modifier.fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size ->
                if (size.width > 0) {
                    drawerState.drag.updateAnchors(DraggableAnchors {
                        DrawerValue.Closed at -size.width.toFloat()
                        DrawerValue.Open at 0f
                    })
                }
            }
            .anchoredDraggable(
                state = drawerState.drag,
                orientation = Orientation.Horizontal,
                enabled = gesturesEnabled,
                flingBehavior = fling,
            ),
    ) {
        content()
        Box(
            Modifier.fillMaxSize()
                .layout { measurable, constraints ->
                    val drawer = measurable.measure(constraints)
                    layout(drawer.width, drawer.height) {
                        val offset = drawerState.currentOffset
                        drawer.placeRelativeWithLayer(if (offset.isFinite()) offset.roundToInt() else -drawer.width, 0)
                    }
                }
                .then(if (drawerState.isOpen) Modifier.semantics {
                    paneTitle = "对话导航"
                    dismiss {
                        scope.launch { drawerState.close() }
                        true
                    }
                } else Modifier),
        ) {
            drawerContent()
        }
    }
}
