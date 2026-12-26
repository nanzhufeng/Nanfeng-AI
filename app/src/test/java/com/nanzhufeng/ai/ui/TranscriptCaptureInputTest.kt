package com.nanzhufeng.ai.ui

import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.nanzhufeng.ai.domain.ConversationId
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TranscriptCaptureInputTest {
    @get:Rule val compose = createComposeRule()

    @Test fun sameDistanceAndImmediateReleaseDependOnlyOnInputAndCapture() {
        val input = TranscriptCaptureInput()
        val pull = TranscriptEndPull(135f)
        fun attempt(device:Int, physical:Boolean, capture:Boolean):Boolean {
            input.observe(MotionEvent.ACTION_DOWN, device, physical, capture)
            pull.start()
            input.observe(MotionEvent.ACTION_MOVE, device, physical, capture)
            if (input.allowsEndPull(capture)) pull.pull(170f)
            input.observe(MotionEvent.ACTION_UP, device, physical, capture)
            return pull.release() && input.allowsEndPull(capture)
        }
        assertTrue(attempt(5,true,false))
        assertFalse(attempt(5,true,true))
        assertFalse(attempt(0,true,false))
        assertFalse(attempt(-1,false,false))
        assertFalse(attempt(9,false,false))
        assertTrue(attempt(5,true,false))
        input.observe(MotionEvent.ACTION_MOVE,0,false,false)
        assertFalse(input.allowsEndPull(false))
        input.observe(MotionEvent.ACTION_DOWN,5,true,false)
        input.interrupt()
        input.observe(MotionEvent.ACTION_MOVE,5,true,false)
        assertFalse(input.allowsEndPull(false))
        assertTrue(attempt(5,true,false))
    }

    @Test fun simulatedSwipesStillScrollThroughTheLastRowButCannotRevealOrCreate() {
        val input = TranscriptCaptureInput()
        var created = 0
        var scrolled = false
        compose.setContent {
            MaterialTheme {
                val state = rememberLazyListState()
                TranscriptPullToCreate(
                    conversationId = ConversationId("capture"),
                    enabled = true,
                    canScrollForward = { state.canScrollForward || !input.allowsEndPull(false) },
                    indicatorBottomInset = 0.dp,
                    transcriptBottomPadding = 36.dp,
                    onCreate = { created++ },
                ) { reveal ->
                    LazyColumn(state=state,modifier=Modifier.fillMaxSize().testTag("scroll")
                        .observeTranscriptCaptureInput(input,false).then(reveal)) {
                        items(24) { i -> Box(Modifier.height(80.dp)) { Text("合成内容 $i") } }
                    }
                }
                if (state.firstVisibleItemIndex > 0) androidx.compose.runtime.SideEffect { scrolled = true }
            }
        }
        val list=compose.onNodeWithTag("scroll")
        repeat(8) {
            list.performTouchInput {
                down(Offset(center.x,height*0.85f))
                moveBy(Offset(0f,-300.dp.toPx()),delayMillis=150)
            }
            compose.onNodeWithText("新对话").assertDoesNotExist()
            list.performTouchInput { up() }
        }
        compose.onNodeWithText("合成内容 23").assertExists()
        compose.runOnIdle { assertTrue(scrolled); assertEquals(0,created) }
    }
}
