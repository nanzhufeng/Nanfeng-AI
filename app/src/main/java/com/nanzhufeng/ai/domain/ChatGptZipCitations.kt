package com.nanzhufeng.ai.domain

import java.net.URI
import java.util.zip.ZipFile

data class ImportedCitationLinks(
    val sources: List<InlinePresentation.Link> = emptyList(),
    val replyWide: Boolean = false,
)

internal object ChatGptZipCitations {
    private val marker = Regex("\uE200(cite|navlist|url|genui)\uE202([\\s\\S]*?)\uE201")
    private val reference = Regex("(?<![A-Za-z0-9_-])turn[0-9][A-Za-z0-9_-]{0,121}[0-9](?![A-Za-z0-9_-])")
    private const val MAX_REFERENCES = 64
    private const val MAX_LINKS = 48

    fun references(text: String): Sequence<String> = marker.findAll(text).flatMap { match ->
        val payload = match.groupValues[2]
        if (match.groupValues[1] == "genui") {
            val citation = runCatching { StrictJsonDocument.parseUtf8(payload.toByteArray(), 12, 4096) }
                .getOrNull().asObject()?.field("citation").asObject()
            (listOfNotNull(citation?.field("ref")) + citation?.field("refs").entries())
                .asSequence().mapNotNull(::referenceId)
        } else reference.findAll(payload).map { it.value }
    }

    fun withoutReferenceMarkers(text: String): String = marker.replace(text) { match ->
        if (references(match.value).any()) "" else match.value
    }

    fun references(blocks: List<String>): List<String> =
        blocks.asSequence().flatMap(::references).distinct().take(MAX_REFERENCES).toList()

    fun read(
        zip: ZipFile,
        sourceConversationId: String,
        sourceMessageId: String,
        references: List<String>,
    ): ImportedCitationLinks {
        if (references.isEmpty()) return ImportedCitationLinks()
        val entries = zip.entries().asSequence()
            .filter { !it.isDirectory && P6K_CHATGPT_NUMBERED_CONVERSATIONS.matches(it.name) }
            .map { it.name }.sorted().toList()
        var metadata: StrictJsonValue.Obj? = null
        var found = false
        ChatGptZipShards(zip, entries).forEachConversation { value ->
            val conversation = value.asObject() ?: return@forEachConversation
            if ((conversation.field("id") ?: conversation.field("conversation_id")).text() != sourceConversationId) return@forEachConversation
            val node = conversation.field("mapping").asObject()?.field(sourceMessageId).asObject()
            val message = node?.field("message").asObject() ?: return@forEachConversation
            if (message.field("author").asObject()?.field("role").text() != "assistant") return@forEachConversation
            check(!found)
            found = true
            metadata = message.field("metadata").asObject()
        }
        val authored = metadata ?: return ImportedCitationLinks()
        val items = sequence {
            for (group in authored.field("content_references").entries().take(256)) {
                yield(group)
                for (slot in listOf("items", "fallback_items", "sources")) {
                    yieldAll(group.asObject()?.field(slot).entries().take(MAX_LINKS))
                }
            }
            for (group in authored.field("search_result_groups").entries().take(64)) {
                yieldAll(group.asObject()?.field("entries").entries().take(MAX_LINKS))
            }
        }
        val all = linkedMapOf<String, InlinePresentation.Link>()
        val byReference = references.associateWith { linkedMapOf<String, InlinePresentation.Link>() }
        for (value in items) {
            val item = value.asObject() ?: continue
            val url = item.field("url").text()?.takeIf { it.length <= 4096 } ?: continue
            val address = runCatching { URI(url) }.getOrNull() ?: continue
            if (address.scheme?.lowercase() !in setOf("http", "https") || address.host.isNullOrBlank() || address.userInfo != null) continue
            val title = (item.field("title").text() ?: item.field("attribution").text()).orEmpty()
                .filterNot(Char::isISOControl).trim().take(240).ifBlank { address.host }
            val link = InlinePresentation.Link(title, address.toASCIIString())
            if (all.size < MAX_LINKS) all.putIfAbsent(link.url, link)
            val ids = listOfNotNull(item.field("ref"), item.field("ref_id")) + item.field("refs").entries().take(16)
            for (id in ids.mapNotNull(::referenceId)) {
                val matches = byReference[id] ?: continue
                if (matches.size < 4) matches.putIfAbsent(link.url, link)
            }
        }
        val exact = byReference.values.flatMap { it.values }
        val replyWide = all.isNotEmpty() && byReference.values.any { it.isEmpty() }
        val fallback = all.values.takeIf { replyWide }.orEmpty()
        return ImportedCitationLinks((exact + fallback).distinctBy(InlinePresentation.Link::url).take(MAX_LINKS), replyWide)
    }

    private fun referenceId(value: StrictJsonValue): String? {
        val objectValue = value.asObject()
        val id = if (objectValue == null) value.text() else {
            val turn = (objectValue.field("turn_index") as? StrictJsonValue.Num)?.lexical ?: return null
            val kind = objectValue.field("ref_type").text() ?: return null
            val index = (objectValue.field("ref_index") as? StrictJsonValue.Num)?.lexical ?: return null
            "turn$turn$kind$index"
        }
        return id?.takeIf(reference::matches)
    }

    private fun StrictJsonValue?.asObject() = this as? StrictJsonValue.Obj
    private fun StrictJsonValue.Obj.field(key: String) = fields[key]
    private fun StrictJsonValue?.entries() = (this as? StrictJsonValue.Arr)?.values.orEmpty()
    private fun StrictJsonValue?.text() = (this as? StrictJsonValue.Str)?.value
}
