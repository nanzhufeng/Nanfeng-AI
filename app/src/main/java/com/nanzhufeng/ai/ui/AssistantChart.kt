package com.nanzhufeng.ai.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nanzhufeng.ai.domain.StrictJsonDocument
import com.nanzhufeng.ai.domain.StrictJsonValue

internal data class AssistantChartSeries(val label: String, val prefix: String, val suffix: String)
internal data class AssistantChartRow(val label: String, val values: List<String>)
internal data class AssistantChartData(
    val title: String,
    val description: String,
    val footer: String,
    val type: String,
    val minimum: Double?,
    val maximum: Double?,
    val series: List<AssistantChartSeries>,
    val rows: List<AssistantChartRow>,
)

private val chartBlock = Regex("""^\s*<chart\s+content\s*=\s*\{([\s\S]+)\}\s*/>\s*$""", RegexOption.IGNORE_CASE)

internal fun parseAssistantChart(source: String): AssistantChartData? {
    if (source.length > 65_536) return null
    val body = chartBlock.matchEntire(source)?.groupValues?.get(1) ?: return null
    return runCatching {
        val objectValue = StrictJsonDocument.parseUtf8(body.toByteArray(), maxDepth = 16, maxStringCodePoints = 4096) as? StrictJsonValue.Obj ?: return null
        val xKey = objectValue.chartString("xKey").takeIf(String::isNotEmpty) ?: return null
        val rawSeries = (objectValue.fields["series"] as? StrictJsonValue.Arr)?.values ?: return null
        val data = (objectValue.fields["data"] as? StrictJsonValue.Arr)?.values ?: return null
        if (rawSeries.size !in 1..32 || data.size !in 1..1_000) return null
        val series = rawSeries.map { it as? StrictJsonValue.Obj ?: return null }
        val keys = series.map { item -> item.chartString("dataKey").takeIf(String::isNotEmpty) ?: return null }
        val meta = objectValue.fields["meta"] as? StrictJsonValue.Obj
        AssistantChartData(
            title = meta?.chartString("title").orEmpty().ifEmpty { "图表数据" },
            description = meta?.chartString("description").orEmpty(),
            footer = meta?.chartString("footer").orEmpty(),
            type = objectValue.chartString("chartType"),
            minimum = objectValue.chartString("yAxisMin").chartNumber(),
            maximum = objectValue.chartString("yAxisMax").chartNumber(),
            series = series.mapIndexed { index, item ->
                AssistantChartSeries(
                    item.chartString("label").ifEmpty { keys[index] },
                    item.chartString("valuePrefix").ifEmpty { objectValue.chartString("valuePrefix") },
                    item.chartString("valueSuffix").ifEmpty { objectValue.chartString("valueSuffix") },
                )
            },
            rows = data.map { item ->
                val row = item as? StrictJsonValue.Obj ?: return null
                AssistantChartRow(row.chartString(xKey), keys.map(row::chartString))
            },
        )
    }.getOrNull()
}

private fun StrictJsonValue.Obj.chartString(key: String): String = when (val value = fields[key]) {
    is StrictJsonValue.Str -> value.value
    is StrictJsonValue.Num -> value.lexical
    else -> ""
}

private fun String.chartNumber(): Double? = trim().replace('−', '-').toDoubleOrNull()?.takeIf(Double::isFinite)

@Composable
internal fun AssistantChart(data: AssistantChartData) {
    val numeric = remember(data) { data.rows.map { row -> row.values.map(String::chartNumber) } }
    val units = data.series.map { it.prefix to it.suffix }
    val comparable = units.distinct().size == 1
    val flattened = numeric.flatten()
    val signed = flattened.filterNotNull().any { it < 0 } || (data.minimum ?: 0.0) < 0 || (data.maximum ?: 0.0) < 0
    val graph = comparable && data.series.size <= 4 && data.rows.size <= 12 && data.rows.all { it.label.isNotBlank() } &&
        flattened.none { it == null } && (data.type == "bar" || data.type == "line" && data.rows.size > 1)
    val palette = if (MaterialTheme.colorScheme.surface.luminance() < 0.25f) {
        listOf(Color(0xFFF2A29A), Color(0xFF79CCB2), Color(0xFF8BB2F4), Color(0xFFECC18A))
    } else {
        listOf(Color(0xFFA3352C), Color(0xFF076B52), Color(0xFF406BB0), Color(0xFF865B24))
    }
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    fun color(value: Double, column: Int, signedSeries: Boolean): Color = when {
        signedSeries && value > 0.0 -> palette[0]
        signedSeries && value < 0.0 -> palette[1]
        signedSeries -> neutral
        else -> palette[(column + 2) % palette.size]
    }
    var page by remember(data) { mutableIntStateOf(if (graph) -1 else 0) }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .5f), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(data.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (data.description.isNotBlank()) Text(data.description, style = MaterialTheme.typography.bodySmall)
            if (graph) {
                val values = flattened.filterNotNull()
                val includeZero = data.type == "bar" || signed
                val low = minOf(values.min(), data.minimum ?: values.min(), if (includeZero) 0.0 else values.min())
                val high = maxOf(values.max(), data.maximum ?: values.max(), if (includeZero) 0.0 else values.max())
                val span = high - low
                if (span.isFinite()) Canvas(Modifier.fillMaxWidth().height(136.dp)) {
                    fun y(value: Double): Float = if (span > 0.0) size.height * (1 - ((value - low) / span).toFloat()) else size.height / 2
                    val zeroY = y(0.0).coerceIn(0f, size.height)
                    val groupWidth = size.width / data.rows.size
                    val barWidth = groupWidth * .72f / data.series.size
                    drawLine(neutral.copy(alpha = .4f), Offset(0f, zeroY), Offset(size.width, zeroY), 1.dp.toPx())
                    data.series.indices.forEach { column ->
                        fun point(index: Int, value: Double) = Offset(groupWidth * (index + .5f), y(value))
                        numeric.forEachIndexed { row, rowValues ->
                            val value = requireNotNull(rowValues[column])
                            val current = point(row, value)
                            val shade = color(value, column, signed)
                            if (data.type == "bar") {
                                val x = current.x - groupWidth * .36f + column * barWidth
                                drawRect(shade, Offset(x, minOf(current.y, zeroY)), Size(barWidth * .88f, kotlin.math.abs(current.y - zeroY).coerceAtLeast(1.dp.toPx())))
                            } else {
                                if (row > 0) {
                                    val prior = requireNotNull(numeric[row - 1][column])
                                    val previous = point(row - 1, prior)
                                    val stroke = 2.dp.toPx()
                                    if (signed && prior * value < 0) {
                                        val fraction = (kotlin.math.abs(prior) / (kotlin.math.abs(prior) + kotlin.math.abs(value))).toFloat()
                                        val crossing = Offset(previous.x + (current.x - previous.x) * fraction, zeroY)
                                        drawLine(color(prior, column, true), previous, crossing, stroke)
                                        drawLine(shade, crossing, current, stroke)
                                    } else drawLine(color(if (value == 0.0) prior else value, column, signed), previous, current, stroke)
                                }
                                drawCircle(shade, 2.5.dp.toPx(), current)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    data.rows.forEach { row ->
                        Text(row.label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                TextButton(onClick = { page = if (page < 0) 0 else -1 }) { Text(if (page < 0) "查看数据" else "收起数据") }
            }
            if (page >= 0) {
                val pageSize = 12
                val first = page * pageSize
                data.rows.drop(first).take(pageSize).forEachIndexed { index, row ->
                    Text(row.label.ifBlank { "第 ${first + index + 1} 项" }, style = MaterialTheme.typography.labelLarge)
                    row.values.forEachIndexed { column, value ->
                        val series = data.series[column]
                        val signedSeries = signed && comparable || numeric.any { (it[column] ?: 0.0) < 0.0 }
                        Text("${series.label}  ${if (value.isEmpty()) "—" else series.prefix + value + series.suffix}", style = MaterialTheme.typography.bodySmall,
                            color = value.chartNumber()?.let { if (signedSeries) color(it, column, true) else neutral } ?: neutral)
                    }
                }
                if (data.rows.size > pageSize) Row {
                    TextButton(onClick = { page-- }, enabled = page > 0) { Text("上一页") }
                    TextButton(onClick = { page++ }, enabled = first + pageSize < data.rows.size) { Text("下一页") }
                }
            }
            if (data.footer.isNotBlank()) Text(data.footer, style = MaterialTheme.typography.bodySmall)
        }
    }
}
