package com.nanzhufeng.ai.ai

import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
class AttachmentWebSearchCoordinatorTest {
    @Test fun onlyValidExplicitGrantsAndKnownReceiptsCanAdvance() {
        val budget=com.nanzhufeng.ai.domain.RetrievalBudget("",1_000_000)
        for(text in listOf("","0","-1","0.001","1e2","9000000000.01")) assertNull(com.nanzhufeng.ai.domain.RetrievalBudget.parse(text))
        assertEquals(1010000L,com.nanzhufeng.ai.domain.RetrievalBudget.parse("1.01"))
        val half=budget.record("CNY",500_000)
        assertTrue(half.canSearch())
        assertFalse(half.record("CNY",1).canSearch())
        assertFalse(half.record("USD",1).canSearch())
        assertFalse(half.record(null,null).canSearch())
        assertFalse(half.record("CNY",Long.MAX_VALUE).canSearch())
        assertEquals("检索预算 ¥1 · 已用 未知 · 剩余待确认",budget.record(null,null).summary())
    }

    @Test fun cumulativeCostAndPeakReserveControlOnlyNewBatches() {
        val fixture=org.json.JSONObject(java.io.File("../protocol/fixtures/attachment-round-v1.json").readText())
        val rows=fixture.getJSONArray("cases")
        repeat(rows.length()) { index ->
            val row=rows.getJSONObject(index)
            val fees=row.getJSONArray("micros")
            var calls=0
            val seen=mutableListOf<String>()
            val out=AttachmentWebSearchCoordinator.run(plan(),{false},{batch,_ ->
                seen+=batch.items.map {it.id}
                val cost=if (fees.isNull(calls)) null else ProviderReportedCost(fees.getLong(calls),row.getString("currency"),"fixture")
                calls++
                val result=reply(batch)
                result.copy(reply=result.reply.copy(reportedProviderCost=cost,returnedModelId="fixture"))
            },taskBudget=com.nanzhufeng.ai.domain.RetrievalBudget("fixture",70_000)) as RelayCoreWebSearchCompanion.Result.Ready
            assertEquals(row.toString(),row.getInt("calls"),calls)
            assertEquals((1..calls*4).map {"A$it"},seen)
            assertEquals(calls*4,out.coveredCount)
            assertEquals(calls*4<fixture.getInt("items"),out.paused)
        }
    }
    @Test fun unknownChargeOrFailureDoesNotFanOut() {
        val counts=listOf("success","insufficient","WEB_SEARCH_SCOPE_MISMATCH","WEB_SEARCH_NO_SOURCES","RESPONSE_FORMAT").map { kind ->
            var calls=0
            AttachmentWebSearchCoordinator.run(plan(),{false},{ batch,_ ->
                calls++
                when(kind) {
                    "success","insufficient" -> reply(batch, kind=="insufficient")
                    else -> RelayCoreWebSearchCompanion.Result.Failed(kind)
                }
            })
            calls
        }
        assertEquals(listOf(1,1,1,1,1),counts)
    }
    @Test fun ordinaryAttachmentKeepsLongClaimIntact() {
        val claim="公开机构披露2026年数据，"+"公开指标为123,456.75万元，".repeat(6)+"尾项仍属同一事实。"
        assertEquals(listOf(claim), AttachmentWebSearchPlan.build(claim).items.map {it.query})
    }

    @Test fun `native unverified evidence stays visible without supplement`() {
        val two=AttachmentWebSearchPlan.Plan(plan().items.take(2));var calls=0
        val result=AttachmentWebSearchCoordinator.run(two,{false},{batch,_->
            if(++calls==1) reply(batch,true) else RelayCoreWebSearchCompanion.Result.Failed("WEB_SEARCH_SCOPE_MISMATCH")
        }) as RelayCoreWebSearchCompanion.Result.Ready
        assertEquals(1,calls);assertEquals(2,result.coveredCount);assertTrue(result.completeScope)
        assertTrue(result.reply.text.contains("证据不足，仍未核实"));assertEquals(2,result.reply.webSources.size)
        assertFalse(result.reply.text.contains("未完成查询"))
    }
    private fun plan()=AttachmentWebSearchPlan.build((1..20).joinToString("\n") {"- 公开事项$it：机构于2026年发布第${it}项数据。"})
    private fun reply(batch:AttachmentWebSearchPlan.Plan,unverified:Boolean=false):RelayCoreWebSearchCompanion.Result.Ready {
        val text=batch.items.joinToString("\n\n") {"${it.id} ${it.query}\n${if(unverified) "证据不足，仍未核实" else "已核实"}：已执行该项查询。\n来源：https://example.org/${it.id}"}
        return RelayCoreWebSearchCompanion.Result.Ready(ChatAdapterDecodedResult.Text("逐项核验结果：\n$text",10,2,webSearchPerformed=true,
            webSources=batch.items.map {ProviderWebSource("https://example.org/${it.id}","官方资料")}),itemEvidence=batch.items.associate {it.id to "${it.id} ${it.query}\n${if(unverified) "证据不足，仍未核实" else "已核实"}：已执行该项查询。\n来源：https://example.org/${it.id}"})
    }
    @Test fun `known and unknown failures keep original status without supplement`() {
        for (unknown in listOf(true,false)) {
            var calls=0
            val failure=RelayCoreWebSearchCompanion.Result.Failed(if(unknown) "NETWORK" else "WEB_SEARCH_NO_SOURCES",unknown=unknown)
            val result=AttachmentWebSearchCoordinator.run(plan(),{false},{_,_->calls++;failure})
            assertSame(failure,result)
            assertEquals(1,calls)
        }
    }
    @Test fun `one batch retains full plan and accurately marks unsent tail`() {
        val seen=mutableListOf<String>()
        val result=AttachmentWebSearchCoordinator.run(plan(),{false},{batch,_ ->seen+=batch.items.map {it.id};reply(batch)}) as RelayCoreWebSearchCompanion.Result.Ready
        assertEquals((1..4).map {"A$it"},seen)
        assertEquals(20,result.plannedCount)
        assertEquals(4,result.coveredCount)
        assertFalse(result.completeScope)
        assertTrue(result.answerContext().contains("公开事项20"))
        assertTrue(result.reply.text.contains("尚未发起"))
        assertEquals(4,result.reply.webSources.size)
    }
    @Test fun `unknown after cache hit stops without replacing earlier evidence`() {
        val cached=plan().items.take(4)
        val cache=object:AttachmentSearchCheckpointCache {
            override fun load(item:AttachmentWebSearchPlan.Item)=if(item in cached) reply(AttachmentWebSearchPlan.Plan(listOf(item))) else null
            override fun save(item:AttachmentWebSearchPlan.Item,evidence:String,result:RelayCoreWebSearchCompanion.Result.Ready) = error("unknown cannot replace evidence")
        }
        var calls=0
        val result=AttachmentWebSearchCoordinator.run(plan(),{false},{batch,_ ->
            calls++
            assertEquals("A5",batch.items.first().id)
            RelayCoreWebSearchCompanion.Result.Failed("NETWORK",unknown=true)
        },cache=cache) as RelayCoreWebSearchCompanion.Result.Failed
        assertEquals(1,calls);assertTrue(result.unknown);assertEquals("NETWORK",result.code)
    }
    @Test fun `cancellation prevents any later batch and final answer`() {
        var cancelled=false;var calls=0;val result=AttachmentWebSearchCoordinator.run(plan(),{cancelled},{batch,_ ->calls++;cancelled=true;reply(batch)})
        assertEquals(1,calls);assertEquals("USER_CANCELLED",(result as RelayCoreWebSearchCompanion.Result.Failed).code)
    }
    @Test fun `a nearly spent phase does not admit another request even for ordinary research`() {
        var elapsed=0L
        val budget=RetrievalBatchBudget {elapsed}
        repeat(3) {
            val started=requireNotNull(budget.admit())
            elapsed+=39_000L
            budget.finished(started)
        }
        assertNull(budget.admit())
    }

    @Test fun `inventory time is included before the first batch`() {
        var calls = 0
        val result = AttachmentWebSearchCoordinator.run(plan(), { false }, { batch, _ ->
            calls++
            reply(batch)
        }, { 120_000L })
        assertEquals(0, calls)
        assertEquals("WEB_SEARCH_BUDGET_EXHAUSTED", (result as RelayCoreWebSearchCompanion.Result.Failed).code)
        assertFalse(result.unknown)
    }

    @Test fun `whole task deadline leaves explicit scope incompleteness`() {
        var elapsed=0L;var calls=0;val result=AttachmentWebSearchCoordinator.run(plan(),{false},{batch,_ ->calls++;elapsed=600001;reply(batch).let { it.copy(reply=it.reply.copy(returnedModelId="test",reportedProviderCost=ProviderReportedCost(1,"USD","fixture"))) }},{elapsed},taskBudget=com.nanzhufeng.ai.domain.RetrievalBudget("test",0)) as RelayCoreWebSearchCompanion.Result.Ready
        assertEquals(1,calls);assertFalse(result.completeScope);assertTrue(result.reply.text.contains("检索时限"))
    }
}
