package com.nanzhufeng.ai.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationDrawerEdgeFadeContractsTest {
    private val workspaceSource = File("src/main/java/com/nanzhufeng/ai/ui/ConversationWorkspace.kt").readText()
    private val edgeFadeSource = File("src/main/java/com/nanzhufeng/ai/ui/ConversationEdgeGrayFade.kt").readText()
    private val glassSource = File("src/main/java/com/nanzhufeng/ai/ui/ConversationDrawerGlass.kt").readText()
    private val appSource = File("src/main/java/com/nanzhufeng/ai/ui/NanfengAiApp.kt").readText()

    @Test
    fun `drawer has no independent full screen gray fade cover`() {
        assertTrue(edgeFadeSource.contains("topBand: Dp = 128.dp"))
        assertTrue(edgeFadeSource.contains("bottomBand: Dp = 112.dp"))
        assertTrue(edgeFadeSource.contains("TopEdgeFadeOpaqueAlpha = 1f"))
        assertTrue(edgeFadeSource.contains("0.25f to edgeColor.copy(alpha = 0.96f)"))
        assertTrue(edgeFadeSource.contains("0.5f to edgeColor.copy(alpha = 0.76f)"))
        assertTrue(edgeFadeSource.contains("0.75f to edgeColor.copy(alpha = 0.36f)"))
        assertTrue(edgeFadeSource.contains("BottomEdgeFadeOpaqueAlpha = 0.98f"))
        assertTrue(workspaceSource.contains("Modifier.conversationEdgeGrayFade(edgeColor = ConversationWorkspaceCanvas)"))
        assertFalse(workspaceSource.contains("DrawerContentEdgeGrayFade"))
        assertFalse(workspaceSource.contains("DrawerBottomActionFade"))
        val drawer = workspaceSource.substring(
            workspaceSource.indexOf("private fun ConversationNavigationDrawer"),
            workspaceSource.indexOf("private fun ConversationBatchEditControls"),
        )
        assertTrue(drawer.contains(".conversationDrawerScrollFade(drawerListState,"))
        assertFalse(drawer.contains("conversationEdgeGrayFade(edgeColor = ConversationDrawerCanvas)"))
        assertFalse(drawer.contains("DrawerContentEdgeGrayFade"))
        val viewport = drawer.substring(drawer.indexOf("LazyColumn("), drawer.indexOf(") {", drawer.indexOf("LazyColumn(")) + 3)
        assertTrue(viewport.contains(".conversationDrawerScrollFade(drawerListState,"))
        assertTrue(viewport.contains("contentPadding = PaddingValues(top = drawerContentTopInset)"))
        assertFalse(viewport.contains("verticalScroll(rememberScrollState())"))
        assertTrue(drawer.contains("items(\n                        items = pinned,"))
        assertTrue(drawer.contains("items(\n                    items = content,"))
    }

    @Test
    fun `glass fills the drawer and list edges fade by masking content`() {
        assertTrue(appSource.contains("ConversationDrawerBaseSurface by mutableStateOf(Color.White)"))
        assertTrue(appSource.contains("ConversationDrawerCanvas by mutableStateOf(Color(0xFFF2F2F2))"))
        assertTrue(workspaceSource.contains(".fillMaxSize()\n                        .conversationDrawerMotion"))
        assertTrue(glassSource.contains("BlendMode.DstIn"))
        assertTrue(glassSource.contains("state.canScrollBackward"))
        assertTrue(glassSource.contains("state.canScrollForward"))
        assertFalse(workspaceSource.contains(".background(ConversationDrawerBaseSurface)"))
    }

    @Test
    fun `drawer quick actions keep readable icons and text`() {
        val drawer = workspaceSource.substring(
            workspaceSource.indexOf("private fun ConversationNavigationDrawer"),
            workspaceSource.indexOf("private fun WorkProjectNavigationDrawer"),
        )
        val conversationRow = workspaceSource.substring(
            workspaceSource.indexOf("private fun ConversationNavigationRow"),
            workspaceSource.indexOf("private fun ConversationRowSwipeActions"),
        )
        assertTrue(drawer.contains("color = Color.Transparent"))
        assertTrue(drawer.countOccurrences("shape = P5AInteractiveShape") >= 2)
        assertTrue(drawer.contains(".height(48.dp)"))
        assertTrue(drawer.contains("horizontalArrangement = Arrangement.Start,"))
        assertTrue(drawer.contains("Icons.Rounded.Search, contentDescription = \"搜索\", tint = BodyText"))
        assertTrue(drawer.contains("Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(scaledAppIconSize(24.dp)), tint = BodyText"))
        assertTrue(drawer.contains("\"定时任务\","))
        assertFalse(drawer.contains("\"已计划\","))
        assertTrue(drawer.countOccurrences("fontSize = scaledConversationTextUnit(ConversationBodyFontSize)") >= 2)
        val title = conversationRow.substringAfter("InlineConversationTitle(").substringBefore("enabled = !batchEditing")
        assertTrue(title.contains("title = conversation.title"))
        assertTrue(title.contains("modifier = Modifier.weight(1f)"))
        val palette = File("src/main/java/com/nanzhufeng/ai/ui/NanfengAiApp.kt").readText()
        assertTrue(palette.contains("DrawerConversationTitleText = Color(0xFF151816)"))
        assertTrue(palette.contains("DrawerConversationTitleText = BodyText"))
        assertTrue(conversationRow.contains("color = DrawerConversationTitleText"))
        assertTrue(title.contains("style = titleTextStyle"))
        assertTrue(conversationRow.contains("selected -> if (glass && translatedPx == 0f) AccentOrangeSoft"))
    }

    private fun String.countOccurrences(token: String): Int = split(token).size - 1
}
