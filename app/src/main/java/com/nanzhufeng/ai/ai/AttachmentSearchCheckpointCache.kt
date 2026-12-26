package com.nanzhufeng.ai.ai

import com.nanzhufeng.ai.domain.*
import java.time.Clock
import java.security.MessageDigest

private val timeSensitiveSearch=Regex(
    """当前|最新|实时|今日|今天|现在|股价|汇率|收益率|天气|气温|价格|(?i:\b(?:today|current(?:ly)?|latest|real[ -]?time|right now|live price|weather)\b)"""
)

internal interface AttachmentSearchCheckpointCache {
    fun load(item:AttachmentWebSearchPlan.Item):RelayCoreWebSearchCompanion.Result.Ready?
    fun save(item:AttachmentWebSearchPlan.Item,evidence:String,result:RelayCoreWebSearchCompanion.Result.Ready)
    fun persistBudget(value:RetrievalBudget) {}
    fun saveBatchWithBudget(items:List<AttachmentWebSearchPlan.Item>,result:RelayCoreWebSearchCompanion.Result.Ready,budget:RetrievalBudget?) = saveBatch(items,result)
    fun canResume(reused:Set<String>)=true
    fun saveBatch(items:List<AttachmentWebSearchPlan.Item>, result:RelayCoreWebSearchCompanion.Result.Ready) {
        items.forEach {item -> result.itemEvidence[item.id]?.let {save(item,it,result)} }
    }
    object None:AttachmentSearchCheckpointCache {
        override fun load(item:AttachmentWebSearchPlan.Item)=null
        override fun save(item:AttachmentWebSearchPlan.Item,evidence:String,result:RelayCoreWebSearchCompanion.Result.Ready) {}
    }
}
internal class AttemptAttachmentSearchCache(private val store:NormalChatSendAttemptStore,private val attempt:NormalChatSendAttemptId,
    val fingerprint:String,private val model:ResolvedModel,private val clock:Clock,private val knownCalls:Map<String,ChatCallAccounting>,private val assistant:MessageNodeId?=null,
    private val previous:Set<String>?=null, question:String=""):AttachmentSearchCheckpointCache {
    private val volatileQuestion=timeSensitiveSearch.containsMatchIn(question)
    override fun canResume(reused:Set<String>)=previous==null || reused.containsAll(previous)
    override fun load(item:AttachmentWebSearchPlan.Item):RelayCoreWebSearchCompanion.Result.Ready? {
        if(previous!=null && item.id !in previous) return null
        if(volatileQuestion || timeSensitiveSearch.containsMatchIn(item.query)) return null
        val row=store.loadSearchCheckpoint(attempt,fingerprint,item.id) ?: return null
        val age=clock.millis()-row.createdAt.toEpochMilli()
        val call=knownCalls[row.originCallId] ?: return null
        if(row.createdAt.toEpochMilli()<0 || age<0 || !RelayCoreModels.sameApiModel(model.providerId,model.modelId,row.actualModelId) || call.finishedAt==null || call.role!="RETRIEVAL" || call.providerId!=model.providerId || !RelayCoreModels.sameApiModel(model.providerId,call.requestedModelId,model.modelId) || !call.status.endsWith("SUCCEEDED") || !row.evidenceText.startsWith("${item.id} ${item.query}\n")) return null
        val sources=row.sources.mapNotNull {source ->AttachmentWebSearchPlan.publicUrl(source.url)?.let {ProviderWebSource(it,source.title)}}
        if(sources.any { "来源：${it.url}" !in row.evidenceText.lineSequence() } || sources.size!=row.sources.size || sources.isEmpty() || call.actualModelId!=row.actualModelId) return null
        if(assistant!=null) store.saveSearchBatch(attempt,assistant,listOf(row),true)
        return RelayCoreWebSearchCompanion.Result.Ready(ChatAdapterDecodedResult.Text(row.evidenceText,null,null,webSources=sources,webSearchPerformed=true,returnedModelId=row.actualModelId),sourceLabel=row.sourceLabel,originCallId=row.originCallId,originAt=row.createdAt,itemEvidence=mapOf(item.id to row.evidenceText))
    }
    override fun save(item:AttachmentWebSearchPlan.Item,evidence:String,result:RelayCoreWebSearchCompanion.Result.Ready) =
        saveBatch(listOf(item),result.copy(itemEvidence=mapOf(item.id to evidence)))

    override fun persistBudget(value:RetrievalBudget) = store.saveSearchBatch(attempt,assistant,emptyList(),false,value)
    override fun saveBatch(items:List<AttachmentWebSearchPlan.Item>, result:RelayCoreWebSearchCompanion.Result.Ready) =
        saveBatchWithBudget(items,result,null)
    override fun saveBatchWithBudget(items:List<AttachmentWebSearchPlan.Item>, result:RelayCoreWebSearchCompanion.Result.Ready,budget:RetrievalBudget?) {
        val modelId=result.reply.returnedModelId ?: return
        val call=result.originCallId ?: return
        if(!RelayCoreModels.sameApiModel(model.providerId,model.modelId,modelId)) return
        val rows=items.mapNotNull { item ->
            val evidence=result.itemEvidence[item.id] ?: return@mapNotNull null
            val sources=result.reply.webSources.filter {source -> evidence.lineSequence().any {it=="来源：${source.url}"} }
            NormalChatSearchCheckpoint(fingerprint,item.id,evidence,sources.map {NormalChatSearchSource(it.url,it.title)},
                modelId,result.sourceLabel,result.originAt ?: clock.instant(),call)
        }
        store.saveSearchBatch(attempt,assistant,rows,false,budget)
    }
    companion object {
        fun fingerprint(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") {"%02x".format(it)}
    }
}

/** Service checkpoints keep a service identity and original physical-call facts, never a model. */
internal class AttemptIndependentSearchCache(private val store:NormalChatSendAttemptStore,private val attempt:NormalChatSendAttemptId,
    private val scope:String,private val clock:Clock,private val knownCalls:Map<String,ChatCallAccounting>) {
    fun load(item:AttachmentWebSearchPlan.Item):NormalChatSearchCheckpoint? {
        if(timeSensitiveSearch.containsMatchIn(item.query)) return null
        val row=store.loadSearchCheckpoint(attempt,scope,item.id) ?: return null
        if(row.actualModelId.isNotEmpty() || row.serviceId!=IndependentSearchServiceGrant.SERVICE_ID || row.serviceEngineId!=IndependentSearchServiceGrant.ENGINE_ID || row.planVersion!=PLAN_VERSION || row.createdAt.toEpochMilli() !in 0..clock.millis() || !row.evidenceText.startsWith("${item.id} ${item.query}\n") || row.sources.size>3 || row.originCallIds.isEmpty()) return null
        if(row.originCallIds.any {id->val c=knownCalls[id]; c==null || c.finishedAt==null || c.serviceId!=row.serviceId || c.serviceEngineId!=row.serviceEngineId || c.requestedModelId.isNotEmpty() || c.actualModelId!=null || !c.status.endsWith("SUCCEEDED")}) return null
        if(row.sources.any {AttachmentWebSearchPlan.publicUrl(it.url)!=it.url}) return null
        return row
    }
    fun save(item:AttachmentWebSearchPlan.Item,text:String,sources:List<ProviderWebSource>,calls:List<String>) {
        store.saveSearchCheckpoint(attempt,NormalChatSearchCheckpoint(scope,item.id,text,sources.map {NormalChatSearchSource(it.url,it.title)},"",IndependentSearchServiceGrant.LABEL,clock.instant(),calls.last(),IndependentSearchServiceGrant.SERVICE_ID,IndependentSearchServiceGrant.ENGINE_ID,PLAN_VERSION,calls))
    }
    companion object {const val PLAN_VERSION="independent-semantic-v2"}
}
