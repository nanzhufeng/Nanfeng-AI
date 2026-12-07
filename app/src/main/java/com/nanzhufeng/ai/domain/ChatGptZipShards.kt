package com.nanzhufeng.ai.domain

import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * A numbered ChatGPT ZIP can split one parent tree across entries. Index only node identities
 * between entries. Materialize a connected tree again only when explicit external edges prove
 * that its fragments belong together. Candidate parsing and attachment recovery use this owner.
 */
internal class ChatGptZipShards(
    private val zip: ZipFile,
    private val entryNames: List<String>,
) {
    private data class Fragment(
        val entry: String,
        val ordinal: Int,
        val parents: Map<String, String?>,
    )

    fun forEachConversation(consume: (StrictJsonValue?) -> Unit) {
        val fragments = mutableListOf<Fragment>()
        var nodeCount = 0
        var loadedEntry: String? = null
        var loaded: List<StrictJsonValue> = emptyList()
        for (entry in entryNames) {
            loaded = read(entry)
            loadedEntry = entry
            loaded.forEachIndexed { ordinal, value ->
                val nodes = (value as? StrictJsonValue.Obj)?.obj("mapping")?.fields.orEmpty()
                nodeCount += nodes.size
                require(fragments.size < P6K_CHATGPT_ZIP_MAX_CONVERSATIONS && nodeCount <= 100_000)
                fragments += Fragment(entry, ordinal, nodes.mapValues { (_, node) -> (node as? StrictJsonValue.Obj)?.string("parent") })
            }
        }
        val nodeOwners = mutableMapOf<String, MutableList<Int>>()
        fragments.forEachIndexed { index, fragment ->
            fragment.parents.keys.forEach { nodeOwners.getOrPut(it, ::mutableListOf).add(index) }
        }
        val edges = fragments.mapIndexed { index, fragment ->
            fragment.parents.values.filterNotNull().filter { it !in fragment.parents }.distinct().map { parent ->
                nodeOwners[parent]?.singleOrNull()?.takeIf { it != index }
            }
        }
        val eligible = BooleanArray(fragments.size) { edges[it].none { target -> target == null } }
        do {
            var changed = false
            for (index in fragments.indices) {
                if (eligible[index] && edges[index].any { !eligible[requireNotNull(it)] }) {
                    eligible[index] = false
                    changed = true
                }
            }
        } while (changed)

        val groups = IntArray(fragments.size) { it }
        fun root(index: Int): Int {
            var current = index
            while (groups[current] != current) {
                groups[current] = groups[groups[current]]
                current = groups[current]
            }
            return current
        }
        for (index in fragments.indices) {
            if (eligible[index]) edges[index].forEach { groups[root(requireNotNull(it))] = root(index) }
        }
        val components = fragments.indices.filter { eligible[it] }.groupBy(::root).values.associateBy { it.first() }

        fun load(fragment: Fragment): StrictJsonValue {
            if (fragment.entry != loadedEntry) {
                loaded = read(fragment.entry)
                loadedEntry = fragment.entry
            }
            return loaded[fragment.ordinal]
        }
        for (index in fragments.indices) {
            if (!eligible[index]) {
                consume(null)
                continue
            }
            val group = components[index] ?: continue
            if (group.size == 1) consume(load(fragments[index]))
            else consume(merge(group.asSequence().map { load(fragments[it]) }))
        }
    }

    private fun read(name: String): List<StrictJsonValue> {
        val bytes = zip.readP6kConversationEntry(name)
        val result = StrictJsonDocument.parseUtf8(bytes, ZIP_JSON_MAX_DEPTH, CHATGPT_EXPORT_MAX_TEXT_CODE_POINTS)
        return (result as StrictJsonValue.Arr).values.also { require(it.isNotEmpty() && it.size <= CHATGPT_EXPORT_MAX_CONVERSATIONS) }
    }

    private fun merge(values: Sequence<StrictJsonValue>): StrictJsonValue.Obj? {
        val fragments = mutableListOf<StrictJsonValue.Obj>()
        val nodes = linkedMapOf<String, StrictJsonValue.Obj>()
        for (value in values) {
            val fragment = value as? StrictJsonValue.Obj ?: return null
            val mapping = fragment.obj("mapping")?.fields ?: return null
            for ((id, raw) in mapping) {
                val node = raw as? StrictJsonValue.Obj ?: return null
                if (nodes.putIfAbsent(id, node) != null || nodes.size > CHATGPT_EXPORT_MAX_MAPPING_NODES) return null
            }
            fragments += StrictJsonValue.Obj(LinkedHashMap(fragment.fields).apply { remove("mapping") })
        }
        val byParent = nodes.entries.groupBy({ it.value.string("parent") }, { it.key })
        val root = byParent[null]?.singleOrNull() ?: return null
        val remaining = ArrayDeque(listOf(root))
        val seen = mutableSetOf<String>()
        while (remaining.isNotEmpty()) {
            val id = remaining.removeLast()
            if (!seen.add(id)) return null
            val parentTime = nodes.getValue(id).obj("message")?.number("create_time")
            for (childId in byParent[id].orEmpty()) {
                val childTime = nodes.getValue(childId).obj("message")?.number("create_time")
                if (parentTime != null && childTime != null && childTime < parentTime) return null
                remaining.addLast(childId)
            }
        }
        if (seen.size != nodes.size) return null
        val children = nodes.mapValuesTo(linkedMapOf<String, StrictJsonValue>()) { (id, node) ->
            val actual = byParent[id].orEmpty()
            val raw = node.fields["children"]
            val declared = if (raw == null) emptyList() else (raw as? StrictJsonValue.Arr)?.values
                ?.map { (it as? StrictJsonValue.Str)?.value ?: return null } ?: return null
            if (declared.size != declared.toSet().size || declared.any { it !in actual }) return null
            val links = declared + actual.filterNot(declared::contains).sortedWith(compareBy({ nodes.getValue(it).obj("message")?.number("create_time") }, { it }))
            StrictJsonValue.Obj(LinkedHashMap(node.fields).apply {
                put("children", StrictJsonValue.Arr(links.map { StrictJsonValue.Str(it) }))
            })
        }
        val ids = fragments.map { it.string("id")?.takeIf(SOURCE_ID::matches) ?: return null }.sorted()
        val base = fragments.minBy { it.string("id").orEmpty() }
        val first = fragments.map { it to (it.number("create_time") ?: return null) }.minBy { it.second }.first
        val latest = fragments.map { it to (it.number("update_time") ?: return null) }.sortedByDescending { it.second }.map { it.first }
        val current = latest.firstNotNullOfOrNull { fragment ->
            fragment.string("current_node")?.takeIf { it in nodes && byParent[it].isNullOrEmpty() }
        }
        val sources = ids.joinToString(",", prefix = """{"sources":[""", postfix = "]}") { "\"$it\"" }
        val hash = MessageDigest.getInstance("SHA-256").digest(sources.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        return StrictJsonValue.Obj(LinkedHashMap(base.fields).apply {
            put("id", StrictJsonValue.Str("p6k-chatgpt-graph-$hash"))
            put("create_time", first.fields.getValue("create_time"))
            put("update_time", latest.first().fields.getValue("update_time"))
            if (current != null) put("current_node", StrictJsonValue.Str(current)) else remove("current_node")
            put("mapping", StrictJsonValue.Obj(children))
        })
    }

    private fun StrictJsonValue.Obj.obj(key: String) = fields[key] as? StrictJsonValue.Obj
    private fun StrictJsonValue.Obj.string(key: String) = (fields[key] as? StrictJsonValue.Str)?.value
    private fun StrictJsonValue.Obj.number(key: String): Double? {
        val raw = fields[key]
        val text = (raw as? StrictJsonValue.Num)?.lexical ?: (raw as? StrictJsonValue.Str)?.value
        return text?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    }

    private companion object {
        const val ZIP_JSON_MAX_DEPTH = 32
        val SOURCE_ID = Regex("[A-Za-z0-9._:-]{1,200}")
    }
}
