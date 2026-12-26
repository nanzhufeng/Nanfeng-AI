package com.nanzhufeng.ai.data.local

import com.nanzhufeng.ai.ai.AttachmentWebSearchPlan
import com.nanzhufeng.ai.data.ChatAccountingJsonCodec
import com.nanzhufeng.ai.domain.*
import org.json.JSONObject

/** Read-only historical display. Never uses a credential or the freshness/retry path. */
internal fun NanfengAiDatabase.failedRetrievalReceipts(
    path: List<MessageNode>, selections: Map<MessageNodeId,List<ContextSelectionAuditRecord>>,
): Map<MessageNodeId,RetrievalReceipt> {
    val assistants = path.filter { it.role == MessageRole.ASSISTANT }
    if (assistants.isEmpty()) return emptyMap()
    val checkpoints = normalChatSearchCheckpointDao()
    val store = RoomNormalChatSendAttemptStore(this)
    val receipts = mutableMapOf<MessageNodeId,RetrievalReceipt>()
    for ((conversation, nodes) in assistants.groupBy { it.conversationId.value }) {
        val ledger = directChatCallAuditDao().forConversation(conversation).mapNotNull { row ->
            runCatching { ChatAccountingJsonCodec.decode(JSONObject(row.recordJson).getJSONObject("accounting")) }
                .getOrNull()?.takeIf { it.callId == row.recordId && it.conversationId == conversation }
        }.groupBy { it.rootAttemptId }
        for (node in nodes) {
            val records = selections[node.id].orEmpty().filter { it.assistantMessageId == node.id && it.conversationId == conversation }
            val ids = records.mapNotNull { it.attemptId?.value }.distinct()
            val sources = records.flatMap {it.selectedSources}
            val session = sources.map {it.stableId}.filter {it.startsWith("attachment-session-")}
                .map {it.removePrefix("attachment-session-")}.distinct().singleOrNull()
            if (session==null && node.deliveryState !in setOf(MessageDeliveryState.FAILED,MessageDeliveryState.CANCELLED)) continue
            val attempt = if (ids.isEmpty()) checkpoints.unambiguousAttempts(node.id.value).singleOrNull()
                else ids.singleOrNull()?.let { normalChatSendAttemptDao().find(it) }
            if (attempt == null || attempt.conversationId != conversation || attempt.messageId != node.parentMessageId?.value ||
                (session==null && attempt.status !in setOf("FAILED","UNKNOWN","CANCELLED"))) continue
            val prefix="display/${node.id.value}/"
            val rows = checkpoints.forReceipt(attempt.attemptId).mapNotNull { row ->
                if(session==null) store.decodeCheckpoint(row)
                else if(row.itemId.startsWith(prefix)) store.decodeCheckpoint(row.copy(itemId=row.itemId.removePrefix(prefix)))
                else null
            }
            val origins=rows.map {it.originCallId}.toSet()
            val calls = ledger[attempt.attemptId].orEmpty().filter {
                session==null || it.callId.startsWith("$session-") || it.callId in origins
            }.associateBy { it.callId }
            val searches = calls.values.filter { it.role == "RETRIEVAL" }
            if (searches.isEmpty()) continue
            // Distinct scopes must not be blended across an explicit retry.
            val accepted = if (rows.map { it.scopeFingerprint }.distinct().size != 1) emptyList()
                else rows.mapNotNull { row ->
                    val call = calls[row.originCallId] ?: return@mapNotNull null
                    if (call.role != "RETRIEVAL" || call.finishedAt == null || call.status != "RELAY_WEB_RETRIEVAL_SUCCEEDED" ||
                        row.actualModelId.isBlank() || row.actualModelId != call.actualModelId ||
                        !RelayCoreModels.sameApiModel(call.providerId,call.requestedModelId,row.actualModelId) ||
                        !row.itemId.matches(Regex("A[1-9][0-9]*")) || !row.evidenceText.startsWith(row.itemId+" ") ||
                        row.sources.isEmpty() || row.sources.any { AttachmentWebSearchPlan.publicUrl(it.url) != it.url ||
                            "来源：${it.url}" !in row.evidenceText }) return@mapNotNull null
                    row
                }
            val evidence=accepted.map {it.evidenceText.removePrefix(it.itemId+" ")}
            val coverage = sources.filter { it.stableId=="attachment-search-coverage-v2" }
                .mapNotNull { Regex("^([0-9]+)/([0-9]+)").find(it.title)?.value }
                .maxByOrNull {it.substringBefore("/").toIntOrNull() ?: -1}
            val progress = sources.filter { it.stableId=="attachment-search-progress-v1" }
                .map { it.title }.maxByOrNull {Regex("提交 ([0-9]+)").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: -1}
            val grouped=accepted.groupBy {it.originCallId}
            var ordinal=0
            val batches=searches.filter { it.callId in grouped || session!=null && it.callId.startsWith("$session-")
                && !it.status.contains("INVENTORY") && !it.status.contains("READING") }
                .sortedWith(compareBy({it.requestedAt},{it.callId.substringAfterLast('-').toIntOrNull()}))
                .map { call ->
                    val items=grouped[call.callId].orEmpty()
                    val label=CnyMoneyDisplay.summaryLabel(listOf(call.cost.withRelayNominalCurrency()))?.let {
                        if(call.costSource==ConversationCostSource.LOCAL_ESTIMATE) "估算 $it" else it
                    } ?: "金额未知"
                    val scope=items.joinToString("、"){it.itemId}.ifEmpty { if(call.finishedAt==null && node.deliveryState==MessageDeliveryState.PARTIAL) "检索中" else "无完整证据" }
                    val title=if(session!=null && !call.callId.startsWith("$session-")) "复用 · 原费用" else "第 ${++ordinal} 批"
                    RetrievalBatchReceipt("$title · $scope · $label",items.map {it.evidenceText})
                }
            val balance=runCatching { store.readBudget(attempt.attemptId,"balance/${node.id.value}") }.getOrNull()
            val headline=listOfNotNull(coverage?.let { "检索 $it 项" } ?: "检索记录",balance?.pauseReason?.takeIf { it.isNotBlank() }).joinToString(" · ")
            val summary = buildString {
                if (coverage==null) append("可回读 ${evidence.size} 项，原计划范围未知\n")
                balance?.let { append(it.summary()) }
                progress?.let { append("\n").append(it) }
                if (session!=null && coverage!=null && node.deliveryState!=MessageDeliveryState.PARTIAL) {
                    val planned=coverage.substringAfter("/").toIntOrNull() ?: 0
                    val covered=coverage.substringBefore("/").toIntOrNull() ?: 0
                    if (planned>covered && covered==accepted.size && planned<=100000) {
                        val done=accepted.map { it.itemId }.toSet()
                        val gaps=(1..planned).map { "A$it" }.filterNot { it in done }
                        append("\n待确认范围 ").append(gaps.joinToString("、"))
                    }
                }
                if (attempt.status == "UNKNOWN" && node.deliveryState==MessageDeliveryState.FAILED) append("。中断请求结果未知，未自动重发")
            }
            val current = calls.values.filter {session==null || it.callId.startsWith("$session-")}
            val costs = current.map { it.cost.withRelayNominalCurrency() }
            val known = costs.filter { it.totalMicros != null && it.currencyCode in setOf("USD","CNY") }
            val cost = CnyMoneyDisplay.summaryLabel(known)?.let { label ->
                (if (current.any { it.costSource==ConversationCostSource.LOCAL_ESTIMATE }) "含估算 " else "") +
                    label + if (known.size < costs.size || current.any { it.finishedAt==null }) " + 未知" else ""
            } ?: "金额未知"
            receipts[node.id] = RetrievalReceipt(summary,evidence,cost,batches,headline)
        }
    }
    return receipts
}
