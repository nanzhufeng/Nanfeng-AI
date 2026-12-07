package com.nanzhufeng.ai.domain

import java.math.BigDecimal

/** An inert, bounded subset of the metric card and flow markup present in saved replies. */
data class AssistantStructureNode(
    val kind: Kind,
    val children: List<AssistantStructureNode> = emptyList(),
    val text: String = "",
    val large: Boolean = false,
    val tone: String = "",
    val proportions: List<Proportion> = emptyList(),
) {
    enum class Kind { CARD, ROW, COLUMN, TITLE, TEXT, CAPTION, BADGE, ARROW, DIVIDER, PROPORTIONS }
    data class Proportion(val percent: BigDecimal, val tint: Int)

    fun visibleText(path: String): List<Pair<String, String>> =
        if (kind == Kind.PROPORTIONS) emptyList()
        else if (text.isNotEmpty()) listOf(path to text)
        else children.flatMapIndexed { index, child -> child.visibleText("$path.$index") }

    fun plainText(): String = if (text.isNotEmpty()) text else children.joinToString("\n") { it.plainText() }
}

internal object AssistantStructureReader {
    private val root = Regex("^\\s*<(box|row|col|grid|grid-item)(?=[\\s/>])", RegexOption.IGNORE_CASE)
    private val tag = Regex("<(/?)([A-Za-z][A-Za-z0-9-]*)(?:\\s+[A-Za-z][A-Za-z0-9-]*(?:\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[A-Za-z0-9_.#-]+))?){0,32}\\s*(/?)>")
    private val attribute = Regex("""(?:^|\s)([\w-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([A-Za-z0-9_.#-]+))""")
    private val kinds = mapOf(
        "box" to AssistantStructureNode.Kind.CARD,
        "row" to AssistantStructureNode.Kind.ROW,
        "col" to AssistantStructureNode.Kind.COLUMN,
        "grid" to AssistantStructureNode.Kind.COLUMN,
        "grid-item" to AssistantStructureNode.Kind.CARD,
        "title" to AssistantStructureNode.Kind.TITLE,
        "text" to AssistantStructureNode.Kind.TEXT,
        "caption" to AssistantStructureNode.Kind.CAPTION,
        "badge" to AssistantStructureNode.Kind.BADGE,
        "icon" to AssistantStructureNode.Kind.ARROW,
        "divider" to AssistantStructureNode.Kind.DIVIDER,
    )
    private val whitespace = Regex("\\s+")
    fun starts(line: String): Boolean = root.containsMatchIn(line)

    private data class Open(
        val name: String,
        val attributes: Map<String, String>,
        val children: MutableList<AssistantStructureNode> = mutableListOf(),
        val elements: MutableList<Open> = mutableListOf(),
        var directText: Boolean = false,
    )

    private val percent = Regex("""(\d{1,3}(?:\.\d{1,4})?)%""")
    private val height = Regex("""(\d+(?:\.\d+)?)(?:px)?""")
    private val hex = Regex("""#[0-9a-fA-F]{3}(?:[0-9a-fA-F](?:[0-9a-fA-F]{2}(?:[0-9a-fA-F]{2})?)?)?""")
    private val rgb = Regex("""rgba?\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})(?:\s*,\s*(0(?:\.\d+)?|\.\d+|1(?:\.0+)?))?\s*\)""")
    private val hundred = BigDecimal(100)

    fun read(lines: List<String>, start: Int): Pair<AssistantStructureNode, Int>? {
        if (!starts(lines[start])) return null
        val input = buildString {
            for (index in start until lines.size) {
                if (length + lines[index].length > 65_536) break
                if (index > start) append('\n')
                append(lines[index])
            }
        }
        val stack = ArrayDeque<Open>()
        var cursor = input.indexOfFirst { !it.isWhitespace() }
        var count = 0
        while (cursor >= 0 && cursor < input.length && count++ < 512) {
            val end = input.indexOf('<', cursor)
            if (end < 0) return null
            if (end > cursor) {
                val parent = stack.lastOrNull() ?: return null
                val text = input.substring(cursor, end).trim().replace(whitespace, " ")
                if (text.isNotBlank()) {
                    parent.directText = true
                    parent.children += AssistantStructureNode(AssistantStructureNode.Kind.TEXT, text = text)
                }
            }
            val match = tag.matchAt(input, end) ?: return null
            val name = match.groupValues[2].lowercase()
            if (name !in kinds) return null
            cursor = match.range.last + 1
            val node = if (match.groupValues[1].isNotEmpty()) {
                val last = stack.removeLastOrNull() ?: return null
                if (last.name != name) return null
                last
            } else {
                val attributes = attribute.findAll(match.value).associate { entry ->
                    entry.groupValues[1].lowercase() to entry.groupValues.drop(2).firstOrNull(String::isNotEmpty).orEmpty()
                }
                val opened = Open(name, attributes)
                if (match.groupValues[3].isEmpty()) {
                    if (stack.size >= 16) return null
                    stack.addLast(opened)
                    continue
                }
                opened
            }
            val projected = project(node)
            val parent = stack.lastOrNull()
            if (parent != null) {
                parent.elements += node
                if (projected != null) parent.children += projected
                continue
            }
            val lineEnd = input.indexOf('\n', cursor).let { if (it < 0) input.length else it }
            if (input.substring(cursor, lineEnd).isNotBlank()) return null
            return (projected ?: return null) to (start + 1 + input.take(cursor).count { it == '\n' })
        }
        return null
    }

    private fun project(node: Open): AssistantStructureNode? {
        val kind = kinds.getValue(node.name)
        if (kind == AssistantStructureNode.Kind.ARROW) {
            val glyph = when (node.attributes["name"]) {
                "arrow-down" -> "↓"
                "arrow-right" -> "→"
                else -> return null
            }
            return AssistantStructureNode(kind, text = glyph)
        }
        if (kind == AssistantStructureNode.Kind.DIVIDER) return AssistantStructureNode(kind)
        if (kind == AssistantStructureNode.Kind.CARD) projectProportions(node)?.let { return it }
        if (node.children.isEmpty()) return null
        val inline = kind in setOf(AssistantStructureNode.Kind.TITLE, AssistantStructureNode.Kind.TEXT,
            AssistantStructureNode.Kind.CAPTION, AssistantStructureNode.Kind.BADGE)
        val tone = node.attributes["color"].orEmpty()
        val large = node.attributes["size"] in setOf("lg", "xl", "2xl", "3xl")
        if (inline && node.children.all { it.kind == AssistantStructureNode.Kind.TEXT && it.text.isNotEmpty() }) {
            return AssistantStructureNode(kind, text = node.children.joinToString(" ") { it.text }, large = large, tone = tone)
        }
        return AssistantStructureNode(kind, children = node.children, large = large, tone = tone)
    }

    private fun projectProportions(node: Open): AssistantStructureNode? {
        if (node.name != "box" || node.directText || node.attributes["background"].isNullOrBlank()) return null
        val child = node.elements.singleOrNull() ?: return null
        val barHeight = height.matchEntire(node.attributes["height"] ?: child.attributes["height"].orEmpty())
            ?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        if (barHeight <= 0 || barHeight > 24) return null
        val segmented = child.name == "row"
        val bars = if (segmented) {
            if (child.directText || child.attributes["gap"] != "0" || child.attributes["height"] != "100%" ||
                child.elements.size !in 2..4
            ) return null
            child.elements
        } else listOf(child)
        var assigned = BigDecimal.ZERO
        var remainders = 0
        val shares = bars.map { bar ->
            if (bar.name != "box" || bar.directText || bar.elements.isNotEmpty()) return null
            val color = parseTint(bar.attributes["background"].orEmpty()) ?: return null
            val width = bar.attributes["width"]
            val flex = bar.attributes["flex"]
            val value = when {
                width == null && flex == "1" && segmented -> {
                    remainders += 1
                    null
                }
                flex == null -> percent.matchEntire(width.orEmpty())?.groupValues?.get(1)?.toBigDecimalOrNull()
                    ?: return null
                else -> return null
            }
            if (value != null) assigned += value
            value to color
        }
        if (remainders > 1 || assigned > hundred || (segmented && remainders == 0 && assigned.compareTo(hundred) != 0)) return null
        val amounts = shares.map { (value, tint) -> AssistantStructureNode.Proportion(value ?: hundred - assigned, tint) }
        val values = amounts.joinToString("、") { "${it.percent.stripTrailingZeros().toPlainString()}%" }
        return AssistantStructureNode(AssistantStructureNode.Kind.PROPORTIONS, text = "比例分布 $values", proportions = amounts)
    }

    private fun parseTint(value: String): Int? {
        if (hex.matches(value)) {
            val raw = value.drop(1)
            val rgba = if (raw.length < 5) raw.map { "$it$it" }.joinToString("") else raw
            val argb = if (rgba.length == 8) rgba.takeLast(2) + rgba.take(6) else "ff$rgba"
            return argb.toLong(16).toInt()
        }
        val fields = rgb.matchEntire(value)?.groupValues ?: return null
        val channels = fields.subList(1, 4).map(String::toInt)
        if (channels.any { it > 255 }) return null
        val opacity = fields[4].toDoubleOrNull() ?: 1.0
        return ((opacity * 255).toInt() shl 24) or (channels[0] shl 16) or (channels[1] shl 8) or channels[2]
    }
}
