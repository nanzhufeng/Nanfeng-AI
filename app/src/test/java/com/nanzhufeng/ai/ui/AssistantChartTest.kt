package com.nanzhufeng.ai.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantChartTest {
    @Test fun `published chart syntax preserves signed original values and labels`() {
        val source = """<chart content={{"chartType":"bar","xKey":"period","series":[{"dataKey":"value","label":"变动","valueSuffix":"%"}],
            "data":[{"period":"一月","value":"−2.40"},{"period":"二月","value":0},{"period":"三月","value":"3.20"}]}} />"""
        val parsed = requireNotNull(parseAssistantChart(source))
        assertEquals(listOf("一月", "二月", "三月"), parsed.rows.map { it.label })
        assertEquals(listOf("−2.40", "0", "3.20"), parsed.rows.map { it.values.single() })
        assertEquals("%", parsed.series.single().suffix)
        assertNull(parseAssistantChart(source.substringBefore(" />")))
    }
}
