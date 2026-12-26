package com.nanzhufeng.ai.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nanzhufeng.ai.domain.RetrievalBatchReceipt
import com.nanzhufeng.ai.domain.RetrievalReceipt
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetrievalDisclosureTest {
    @get:Rule val compose = createComposeRule()
    private val item = "A6 合成主题\n已检索：**已检索**：公开摘要。\n来源：https://example.org/a"
    private val receipt = RetrievalReceipt("待确认范围 A7", listOf(item), "¥1 + 未知",
        listOf(RetrievalBatchReceipt("复用 · 原费用 · A6 · ¥1", listOf(item))), "检索 6/7 项 · 预算不足")

    @Test fun twoControlsOpenSeparateScrollableDetailsAndKeepAnswerPosition() {
        val clean = retrievalItemText(item)
        assertEquals("A6 合成主题\n已检索：公开摘要。", clean)
        compose.setContent { MaterialTheme {
            Column {
                AssistantProcessRow("receipt", List(70) { "思考段落 $it" }, receipt)
                Text("原回答")
            }
        } }
        val answerTop = compose.onNodeWithText("原回答").getUnclippedBoundsInRoot().top
        val reasoning = compose.onNodeWithContentDescription("查看思考过程")
        val retrieval = compose.onNodeWithContentDescription("查看检索 6/7 项")
        assertEquals(reasoning.getUnclippedBoundsInRoot().top, retrieval.getUnclippedBoundsInRoot().top)
        compose.onNodeWithText(clean).assertDoesNotExist()
        compose.onNodeWithText("思考段落 0").assertDoesNotExist()
        reasoning.performClick()
        compose.onNodeWithText("思考段落 0").assertIsDisplayed()
        compose.onNodeWithText(clean).assertDoesNotExist()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(69)
        compose.onNodeWithText("思考段落 69").assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭思考过程").performClick()
        retrieval.performClick()
        compose.onNodeWithText("检索 6/7 项 · 预算不足").assertIsDisplayed()
        compose.onNodeWithText("待确认范围 A7").assertIsDisplayed()
        compose.onNodeWithText("本次费用 ¥1 + 未知").assertIsDisplayed()
        compose.onNodeWithText("复用 · 原费用 · A6 · ¥1").assertIsDisplayed()
        compose.onNodeWithText(clean).assertIsDisplayed()
        compose.onNodeWithText("https://example.org", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("打开 1 个来源网站").performClick()
        compose.onNodeWithText("来源网站").assertIsDisplayed()
        compose.onNodeWithText("https://example.org/a").assertIsDisplayed()
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithText(clean).assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭检索详情").performClick()
        compose.onNodeWithText(clean).assertDoesNotExist()
        assertEquals(answerTop, compose.onNodeWithText("原回答").getUnclippedBoundsInRoot().top)
    }

    @Test fun liveReceiptRefreshesInPlaceAndCannotMoveToAnotherMessage() {
        val current = mutableStateOf(RetrievalReceipt("提交 1", emptyList(), "金额未知"))
        val id = mutableStateOf("a")
        compose.setContent { MaterialTheme { AssistantProcessRow(id.value, emptyList(), current.value) } }
        compose.onNodeWithContentDescription("查看检索记录").performClick()
        compose.onNodeWithText("提交 1").assertIsDisplayed()
        compose.runOnIdle { current.value = receipt }
        compose.onNodeWithText("提交 1").assertDoesNotExist()
        compose.onNodeWithText("待确认范围 A7").assertIsDisplayed()
        compose.runOnIdle { id.value = "b" }
        compose.onNodeWithText("待确认范围 A7").assertDoesNotExist()
        compose.onNodeWithContentDescription("查看检索 6/7 项").assertIsDisplayed()
    }

    @Test fun narrowLargeTextAndMissingDataKeepOnlyAvailableActions() {
        val showReasoning = mutableStateOf(false)
        val current = mutableStateOf<RetrievalReceipt?>(null)
        compose.setContent { MaterialTheme {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Column(Modifier.width(232.dp)) {
                    AssistantProcessRow("one", if (showReasoning.value) listOf("一段") else emptyList(), current.value)
                    Text("正文")
                }
            }
        } }
        val first = compose.onNodeWithContentDescription("查看思考过程")
        val second = compose.onNodeWithContentDescription("查看检索 6/7 项")
        first.assertDoesNotExist()
        second.assertDoesNotExist()
        val top = compose.onNodeWithText("正文").getUnclippedBoundsInRoot().top
        compose.runOnIdle { current.value = receipt }
        second.assertIsDisplayed()
        first.assertDoesNotExist()
        compose.runOnIdle { showReasoning.value = true }
        first.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        second.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        assertEquals(first.getUnclippedBoundsInRoot().top, second.getUnclippedBoundsInRoot().top)
        compose.runOnIdle { current.value = null }
        second.assertDoesNotExist()
        first.assertIsDisplayed()
        compose.runOnIdle { showReasoning.value = false }
        assertEquals(top, compose.onNodeWithText("正文").getUnclippedBoundsInRoot().top)
    }
}
