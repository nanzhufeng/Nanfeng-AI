package com.nanzhufeng.ai.ai

import com.nanzhufeng.ai.domain.RetrievalBudget

/** One complete task, not a prefix sample. HTTP/SSE and recipient rules remain in adapters. */
internal object AttachmentWebSearchCoordinator {
    const val BATCH_SIZE = 4
    fun batchSize(route:OfficialWebSearchRoute)=when(route) {
        OfficialWebSearchRoute.ZHIPU_CHAT_COMPLETIONS->1
        else->BATCH_SIZE
    }
    const val MAX_CALLS = 24
    fun run(plan:AttachmentWebSearchPlan.Plan, cancelled:()->Boolean, execute:(AttachmentWebSearchPlan.Plan,Int)->RelayCoreWebSearchCompanion.Result,
            elapsedMillis:()->Long = RetrievalBatchBudget.monotonicClock(),cache:AttachmentSearchCheckpointCache=AttachmentSearchCheckpointCache.None,taskBudget:RetrievalBudget?=null,batchSize:Int=BATCH_SIZE,supplementSingleUnverified:Boolean=false,onReuse:(Int)->Unit={},onBatch:(Int,List<AttachmentWebSearchPlan.Item>)->Unit={_,_->}):RelayCoreWebSearchCompanion.Result {
        val parts=linkedMapOf<String,String>();val sources=mutableListOf<ProviderWebSource>();var calls=0;var stop:String?=null
        val failedItems=mutableSetOf<String>()
        val budget = RetrievalBatchBudget(elapsedMillis)
        var limit = taskBudget?.copy(planned=plan.items.size)
        var reason=""
        var followupAffordable=false
        var template:ChatAdapterDecodedResult.Text?=null;var label=RelayCoreWebSearchCompanion.label
        fun invoke(items:List<AttachmentWebSearchPlan.Item>):RelayCoreWebSearchCompanion.Result {
            if(cancelled()) return RelayCoreWebSearchCompanion.Result.Failed("USER_CANCELLED")
            if((supplementSingleUnverified && calls>0 && !followupAffordable) || calls >= (if(supplementSingleUnverified) 2 else MAX_CALLS)) return RelayCoreWebSearchCompanion.Result.Failed("WEB_SEARCH_BUDGET_EXHAUSTED")
            val started = budget.admit() ?: return RelayCoreWebSearchCompanion.Result.Failed("WEB_SEARCH_BUDGET_EXHAUSTED")
            limit?.let { cache.persistBudget(it.copy(uncertain=true)) }
            val result=execute(AttachmentWebSearchPlan.Plan(items),++calls)
            budget.finished(started)
            val cost=when(result) {
                is RelayCoreWebSearchCompanion.Result.Ready -> result.reply.reportedProviderCost
                is RelayCoreWebSearchCompanion.Result.Failed -> result.partialReply?.reportedProviderCost
            }
            limit=limit?.record(cost?.currencyCode,cost?.totalMicros)
            if (result is RelayCoreWebSearchCompanion.Result.Failed) {
                limit?.let { cache.persistBudget(if (result.stopsFollowup) it.copy(uncertain=true) else it) }
            }
            followupAffordable=if(supplementSingleUnverified) cost?.currencyCode=="USD" && cost.totalMicros in 0L..10_000L else limit?.canSearch()==true
            return result
        }
        fun retain(result:RelayCoreWebSearchCompanion.Result.Ready,items:List<AttachmentWebSearchPlan.Item>) {
            limit=limit?.copy(covered=parts.size+items.count { it.id in result.itemEvidence })
            cache.saveBatchWithBudget(items,result,limit)
            template=result.reply;label=result.sourceLabel;sources+=result.reply.webSources
            items.forEach {item ->
                result.itemEvidence[item.id]?.let {part ->
                    parts[item.id]=part;failedItems.remove(item.id)
                }
            }
        }

        try {
        var reused=0
        for(item in plan.items) cache.load(item)?.let {saved ->
            template=saved.reply;label=saved.sourceLabel;sources+=saved.reply.webSources;parts[item.id]=saved.reply.text;reused++
        }
        if (!cache.canResume(parts.keys)) return RelayCoreWebSearchCompanion.Result.Failed("LOCAL_SEARCH_REUSE_UNAVAILABLE")
        if (limit!=null && (limit?.covered!=reused || limit?.uncertain==true && reused<plan.items.size))
            return RelayCoreWebSearchCompanion.Result.Failed("LOCAL_SEARCH_REUSE_UNAVAILABLE")
        limit?.let { cache.persistBudget(it) }
        onReuse(reused)
        val pending = plan.items.filterNot { it.id in parts }
        for (batch in pending.chunked(batchSize)) {
            if (limit?.canSearch()==false || calls > 0 && (!followupAffordable || calls >= MAX_CALLS || supplementSingleUnverified)) {
                reason=when {
                    limit?.uncertain==true -> "本批费用未确认，已暂停检索"
                    limit?.canSearch()==false -> "预算已用完或不足以预留下一批费用"
                    calls>=MAX_CALLS -> "已达本轮检索次数上限"
                    else -> "本轮检索已暂停"
                }
                stop="WEB_SEARCH_BUDGET_EXHAUSTED"
                break
            }
            // Do not turn a single very long indivisible claim into an unbounded prompt.
            if (!supplementSingleUnverified && batch.any { it.query.length > 8192 }) {
                return RelayCoreWebSearchCompanion.Result.Failed("LOCAL_SEARCH_ITEM_TOO_LONG")
            }
            val first = invoke(batch)
            val gaps = when (first) {
                is RelayCoreWebSearchCompanion.Result.Ready -> {
                    if (limit!=null && first.reply.returnedModelId==null && first.originCallId!=null)
                        return RelayCoreWebSearchCompanion.Result.Failed("WEB_SEARCH_MODEL_CHANGED")
                    retain(first,batch)
                    if (!supplementSingleUnverified) {
                        onBatch(parts.size,batch)
                        if (first.reply.returnedModelId==null) followupAffordable=false
                        if (batch.any { it.id !in parts }) {
                            failedItems += batch.filter { it.id !in parts }.map { it.id }
                            reason="部分事项缺少匹配的编号或来源"
                            stop="WEB_SEARCH_SCOPE_MISMATCH"
                            break
                        }
                        continue
                    }
                    batch.filter { parts[it.id]?.contains("证据不足，仍未核实") == true }
                }
                is RelayCoreWebSearchCompanion.Result.Failed -> {
                    if (first.stopsFollowup) return first
                    if (!supplementSingleUnverified) {
                        reason=when(first.code) {
                            "WEB_SEARCH_BUDGET_EXHAUSTED" -> "已达本轮检索时限"
                            "WEB_SEARCH_NO_SOURCES" -> "本批没有可验证的网页来源"
                            "WEB_SEARCH_SCOPE_MISMATCH" -> "本批编号、结论或来源未能逐项匹配"
                            "RESPONSE_FORMAT" -> "本批返回格式无法解析"
                            else -> return first
                        }
                        if (first.code!="WEB_SEARCH_BUDGET_EXHAUSTED") {
                            // Only a settled, identified response can authorize another stage.
                            val decoded=first.partialReply ?: return first
                            if (decoded.returnedModelId==null) return first
                            template=template ?: decoded
                        }
                    }
                    if (first.code != "WEB_SEARCH_BUDGET_EXHAUSTED") failedItems += batch.map { it.id }
                    stop = first.code
                    if (!supplementSingleUnverified) break
                    if (first.code in setOf("WEB_SEARCH_SCOPE_MISMATCH","WEB_SEARCH_NO_SOURCES","RESPONSE_FORMAT")) batch else emptyList()
                }
            }
            if (gaps.isNotEmpty() && !followupAffordable && stop==null) stop="WEB_SEARCH_BUDGET_EXHAUSTED"
            if (gaps.isNotEmpty() && followupAffordable) {
                when (val extra = invoke(gaps)) {
                    is RelayCoreWebSearchCompanion.Result.Ready -> { retain(extra,gaps); stop=null }
                    is RelayCoreWebSearchCompanion.Result.Failed -> {
                        if (extra.stopsFollowup || parts.isEmpty()) return extra
                        if (extra.code !in setOf("WEB_SEARCH_SCOPE_MISMATCH","WEB_SEARCH_NO_SOURCES","RESPONSE_FORMAT")) stop=extra.code
                    }
                }
            }
        }
        if(cancelled()) return RelayCoreWebSearchCompanion.Result.Failed("USER_CANCELLED")
        val complete=!plan.limited && parts.size==plan.items.size && stop==null
        if (!complete && !supplementSingleUnverified) {
            if (reason.isBlank()) reason="仍有事项未完成"
            limit?.let { cache.persistBudget(it.copy(pauseReason=reason)) }
        }
        val body=buildString {
            append("逐项检索结果：\n")
            if(reused>0) append("其中${reused}项复用了本任务已完成查询的证据，并未再次发送这些查询；不称为本次新搜索。\n")
            plan.items.forEach {append(parts[it.id] ?: "${it.id} ${it.query}\n未完成查询：${if(it.id in failedItems) "查询失败或结果未确认，没有取得完整检索证据。" else "尚未发起该项查询。"}").append("\n\n")}
            if(!complete) append("本轮核验未完成：仍有未处理或被材料长度限制的事项。原因：${reason.ifBlank { "服务未返回完整的逐项检索结果" }}。不得把未完成查询称为搜过没找到。")
        }
        val reply=template ?: if (limit!=null && stop=="WEB_SEARCH_BUDGET_EXHAUSTED" && !supplementSingleUnverified)
            ChatAdapterDecodedResult.Text("",null,null)
        else return RelayCoreWebSearchCompanion.Result.Failed(stop ?: "WEB_SEARCH_SCOPE_MISMATCH")
        return RelayCoreWebSearchCompanion.Result.Ready(reply.copy(text=body,inputTokens=null,outputTokens=null,
            webSources=sources.distinctBy {it.url}.filter {body.contains(it.url)},webSearchPerformed=parts.isNotEmpty()),complete,plan.items.size,parts.size,label,paused=stop=="WEB_SEARCH_BUDGET_EXHAUSTED")
        } catch(cancelled:java.util.concurrent.CancellationException) {throw cancelled} catch(_:Exception) {return RelayCoreWebSearchCompanion.Result.Failed("LOCAL_ATTEMPT_PERSISTENCE")}
    }
}
