package com.nanzhufeng.ai.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldableContainerSizingContractsTest {
    private val source = File("src/main/java/com/nanzhufeng/ai/ui/ConversationWorkspace.kt").readText()

    @Test fun `drawer covers the window and anchored menus still use the current compose container`() {
        assertTrue(source.contains("LocalWindowInfo.current.containerSize"))
        assertTrue(source.contains(".fillMaxSize()\n                        .conversationDrawerMotion"))
        assertTrue(source.contains("Box(Modifier.widthIn(max = 680.dp).fillMaxSize())"))
        assertFalse(source.contains(".requiredWidth(drawerWidth)"))
        assertFalse(source.contains("TranscriptPositionRail"))
        assertFalse(source.contains("screenWidthDp"))
        assertFalse(source.contains("screenHeightDp"))
    }
}
