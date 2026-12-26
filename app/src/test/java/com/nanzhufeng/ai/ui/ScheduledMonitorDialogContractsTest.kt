package com.nanzhufeng.ai.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledMonitorDialogContractsTest {
    @Test fun `planned page extends the same themed surface beneath both system bars`() {
        val dialog = File("src/main/java/com/nanzhufeng/ai/ui/ScheduledMonitorDialog.kt").readText()
        val surface = dialog.substringAfter("Surface(").substringBefore("Column(")
        val column = dialog.substringAfter("Column(").substringBefore("verticalArrangement")

        assertTrue(dialog.contains("val pageBackground = PageBackground"))
        assertTrue(surface.contains("color = pageBackground"))
        assertFalse(surface.contains("statusBarsPadding()"))
        assertFalse(surface.contains("navigationBarsPadding()"))
        assertTrue(column.contains("statusBarsPadding()"))
        assertTrue(column.contains("navigationBarsPadding()"))
        assertTrue(dialog.contains("window.statusBarColor = android.graphics.Color.TRANSPARENT"))
        assertTrue(dialog.contains("window.navigationBarColor = android.graphics.Color.TRANSPARENT"))
        assertTrue(dialog.contains("window.isNavigationBarContrastEnforced = false"))
        assertTrue(dialog.contains("darkIcons = pageBackground.luminance() > 0.5f"))
        assertTrue(dialog.contains("isAppearanceLightStatusBars = darkIcons"))
        assertTrue(dialog.contains("isAppearanceLightNavigationBars = darkIcons"))
    }

    @Test fun `planned pages share the centered transcription header and return one level`() {
        val dialog = File("src/main/java/com/nanzhufeng/ai/ui/ScheduledMonitorDialog.kt").readText()
        val header = dialog.substringAfter("CenteredBackPageHeader(").substringBefore("Column(")
        val shared = File("src/main/java/com/nanzhufeng/ai/ui/P5AAdaptiveUi.kt").readText()
            .substringAfter("internal fun CenteredBackPageHeader(").substringBefore("internal enum class P5ARoute")

        assertTrue(header.contains("title = if (state.creating) \"新建计划\" else \"已计划\""))
        assertTrue(header.contains("onBack = onBack"))
        assertTrue(dialog.contains("val onBack = if (state.creating) onCancelCreate else onDismiss"))
        assertTrue(dialog.contains("onDismissRequest = onBack"))
        assertFalse(dialog.contains("Icons.Rounded.Close"))
        assertTrue(shared.contains("contentAlignment = Alignment.Center"))
        assertTrue(shared.contains("Modifier.align(Alignment.CenterStart).size(48.dp)"))
        assertTrue(shared.contains("Icons.Rounded.ChevronLeft"))
        assertTrue(shared.contains("semantics { heading() }"))
    }

    @Test fun `planned page omits the redundant summary sentence`() {
        val dialog = File("src/main/java/com/nanzhufeng/ai/ui/ScheduledMonitorDialog.kt").readText()

        assertFalse(dialog.contains("按所选周期联网生成简报，可随时暂停或删除。"))
    }

    @Test fun `closing planned tasks returns to the conversation drawer`() {
        val app = File("src/main/java/com/nanzhufeng/ai/ui/NanfengAiApp.kt").readText()
        val monitorOwner = app
            .substringAfter("if (scheduledMonitorViewModel.state.visible) ScheduledMonitorDialog(")
            .substringBefore("onStartCreate =")

        assertTrue(monitorOwner.contains("scheduledMonitorViewModel.dismiss()"))
        assertTrue(monitorOwner.contains("onExitSettingsToConversationDrawer()"))
    }
}
