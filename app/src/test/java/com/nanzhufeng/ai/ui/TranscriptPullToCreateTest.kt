package com.nanzhufeng.ai.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.nanzhufeng.ai.domain.ConversationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TranscriptPullToCreateTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pullRequiresAReleaseAndCanBeRetractedOrCancelled() {
        val pull = TranscriptEndPull(150f)
        assertEquals(0f, pull.pull(165f), 0f)
        pull.start()
        pull.pull(165f)
        assertEquals(1f, pull.progress, 0f)
        assertEquals(4f, pull.retreat(4f), 0f)
        assertTrue(pull.readyToCreate)
        assertEquals(1f, pull.progress, 0f)
        assertEquals(11f, pull.retreat(11f), 0f)
        assertTrue(pull.release())
        assertFalse(pull.release())

        pull.start()
        pull.pull(165f)
        pull.retreat(16f)
        assertFalse(pull.readyToCreate)
        assertFalse(pull.release())

        pull.start()
        pull.pull(165f)
        pull.cancel()
        assertFalse(pull.release())
    }

    @Test fun transcriptEndPullKeepsItsLabelAndCreatesOnlyAfterAFullPullAndRelease() {
        var creations = 0
        val composerClearance = 36.dp
        val transcriptBottomPadding = composerClearance + ConversationTranscriptEndSpacing
        compose.setContent {
            MaterialTheme {
                val state = rememberLazyListState(initialFirstVisibleItemIndex = 19)
                TranscriptPullToCreate(
                    conversationId = ConversationId("gesture-test"),
                    enabled = true,
                    canScrollForward = { state.canScrollForward },
                    indicatorBottomInset = composerClearance,
                    transcriptBottomPadding = transcriptBottomPadding,
                    onCreate = { creations++ },
                ) { reveal ->
                    LazyColumn(
                        state = state,
                        modifier = Modifier.fillMaxSize().testTag("transcript").then(reveal),
                        contentPadding = PaddingValues(bottom = transcriptBottomPadding),
                    ) {
                        items(20) { index -> Box(Modifier.height(64.dp)) { Text("回复 $index") } }
                    }
                }
            }
        }
        val transcript = compose.onNodeWithTag("transcript")
        val progressRing = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        val readyIndicator = compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "松手即可新建对话"),
        )
        compose.onNodeWithText("新对话").assertDoesNotExist()
        transcript.performTouchInput {
            down(Offset(center.x, height * 0.85f))
            moveBy(Offset(0f, -35.dp.toPx()))
        }
        compose.onNodeWithText("新对话").assertDoesNotExist()
        progressRing.assertDoesNotExist()

        transcript.performTouchInput { moveBy(Offset(0f, -51.dp.toPx())) }
        compose.onNodeWithText("新对话").assertIsDisplayed()
        progressRing.assertIsDisplayed()
        readyIndicator.assertDoesNotExist()
        transcript.performTouchInput { up() }
        compose.runOnIdle { assertEquals(0, creations) }

        transcript.performTouchInput {
            down(Offset(center.x, height * 0.85f))
            moveBy(Offset(0f, -148.dp.toPx()))
        }
        progressRing.assertIsDisplayed()
        readyIndicator.assertDoesNotExist()
        // The finger moves farther than the net end pull because the list consumes
        // touch slop before forwarding the remaining drag to the indicator.
        transcript.performTouchInput { moveBy(Offset(0f, -42.dp.toPx())) }
        compose.onNodeWithText("新对话").assertIsDisplayed()
        readyIndicator.assertIsDisplayed()
        progressRing.assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, creations) }
        transcript.performTouchInput { moveBy(Offset(0f, 8.dp.toPx())) }
        readyIndicator.assertIsDisplayed()
        progressRing.assertDoesNotExist()
        transcript.performTouchInput { moveBy(Offset(0f, 35.dp.toPx())) }
        readyIndicator.assertDoesNotExist()
        progressRing.assertIsDisplayed()
        transcript.performTouchInput { cancel() }
        compose.runOnIdle { assertEquals(0, creations) }
        transcript.performTouchInput {
            down(Offset(center.x, height * 0.85f))
            moveBy(Offset(0f, -190.dp.toPx()))
            moveBy(Offset(0f, 8.dp.toPx()))
            up()
        }
        compose.runOnIdle { assertEquals(1, creations) }
    }
}
