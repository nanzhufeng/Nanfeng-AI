package com.nanzhufeng.ai.ai

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class WebRetrievalTransportTest {
    @Test fun `total deadline stops a blocked response and blocks further calls`() {
        val calls = AtomicInteger()
        val stopped = CountDownLatch(1)
        val transport = WebRetrievalTransport(object : ProviderChatTransport {
            override fun execute(request: ProviderChatRequest, credential: CharArray): ProviderChatOutcome {
                calls.incrementAndGet()
                request.onTransportStage?.invoke(ProviderTransportStage.RESPONSE_BODY, 200)
                try { CountDownLatch(1).await(10, TimeUnit.SECONDS) }
                finally { stopped.countDown() }
                return ProviderChatOutcome.HttpResponse(200, "{}")
            }
        }, totalTimeoutMillis = 400)
        val parent = ProviderChatCancellation()
        val request = ProviderChatRequest("https://example.invalid/", "{}", cancellation = parent)
        val started = System.nanoTime()
        val result = transport.execute(request, charArrayOf('x')) as ProviderChatOutcome.NetworkFailure
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 3000)
        assertEquals(ProviderNetworkFailureKind.TIMEOUT, result.kind)
        assertEquals(ProviderTransportStage.RESPONSE_BODY, result.stage)
        assertEquals(200, result.httpStatus)
        assertEquals(NormalChatOpenRouterExecutor.Code.WEB_SEARCH_STAGE_TIMEOUT, result.retrievalFailureCode())
        assertTrue(stopped.await(2, TimeUnit.SECONDS))
        assertFalse(parent.isCancelled())

        val next = transport.execute(request, charArrayOf('x')) as ProviderChatOutcome.NetworkFailure
        assertEquals(ProviderNetworkFailureKind.TIMEOUT, next.kind)
        assertNull(next.stage)
        assertEquals(1, calls.get())
    }

    @Test fun `connection send and header failures have distinct conversation labels`() {
        val expected = mapOf(
            ProviderTransportStage.OPEN_REQUEST to "联网检索在建立连接时失败。",
            ProviderTransportStage.REQUEST_BODY to "联网检索在发送请求时中断。",
            ProviderTransportStage.RESPONSE_HEADERS to "联网检索在等待服务响应时中断。",
        )
        for ((stage, label) in expected) {
            assertEquals(label, retrievalFailureCode(stage, timedOut = false).retrievalFailureLabel)
        }
    }
    private fun streamRequest() = ProviderChatRequest("https://example.invalid/", "{}", expectsStream = true,
        streamEventDecoder = { ProviderSseEvent(text = "synthetic", inputTokens = 12, outputTokens = 3,
            reportedProviderCost = ProviderReportedCost(782, "USD", "synthetic-v1"), returnedModelId = "model",
            webSources = listOf(ProviderWebSource("https://example.org/", "source"))) })

    @Test fun `complete stream and HTTP body survive blocked cleanup without spending the remaining budget`() {
        for (stream in listOf(true, false)) for (close in listOf(true, false)) {
            val release = CountDownLatch(1)
            val entered = CountDownLatch(1)
            val connection = InterruptedStreamConnection(if (stream) "data: item\n\ndata: [DONE]\n" else "{}")
            val block = { entered.countDown(); release.await(3, TimeUnit.SECONDS); Unit }
            if (close) connection.beforeClose = block else connection.beforeDisconnect = block
            val transport = WebRetrievalTransport(OfficialProviderChatTransport { connection }, 600)
            try {
                val outcome = transport.execute(streamRequest().copy(expectsStream = stream), charArrayOf('x'))
                assertTrue(entered.await(1, TimeUnit.SECONDS))
                if (stream) {
                    assertTrue(outcome is ProviderChatOutcome.StreamedResponse)
                    val reply = outcome as ProviderChatOutcome.StreamedResponse
                    assertEquals("COMPLETED", reply.finishReason)
                    assertEquals(782L, reply.reportedProviderCost?.totalMicros)
                    assertEquals("https://example.org/", reply.webSources.single().url)
                } else assertEquals(ProviderChatOutcome.HttpResponse(200, "{}"), outcome)
            } finally { release.countDown() }
        }
    }

    @Test fun `deadline during a live stream retains only accounting and never promotes partial sources`() {
        val connection = InterruptedStreamConnection("data: item\n\n")
        val release = CountDownLatch(1)
        connection.beforeEof = { release.await(3, TimeUnit.SECONDS) }
        val transport = WebRetrievalTransport(OfficialProviderChatTransport { connection }, 500)
        try {
            val failure = transport.execute(streamRequest(), charArrayOf('x')) as ProviderChatOutcome.NetworkFailure
            assertEquals(ProviderNetworkFailureKind.TIMEOUT, failure.kind)
            assertEquals(ProviderTransportStage.RESPONSE_BODY, failure.stage)
            val partial = requireNotNull(failure.partialResponse)
            assertEquals("MISSING_COMPLETION", partial.finishReason)
            assertEquals(782L, partial.reportedProviderCost?.totalMicros)
            assertEquals("model", partial.returnedModelId)
            assertEquals(12L, partial.inputTokens)
            assertTrue(partial.text.isEmpty() && partial.webSources.isEmpty())
        } finally { release.countDown() }
    }

    @Test fun cancellationKeepsOnlyObservedUsageAndNeverWaitsForDisconnect() {
        val parent=ProviderChatCancellation()
        val connection=InterruptedStreamConnection("data: item\n\n")
        val release=CountDownLatch(1)
        connection.beforeEof={ parent.cancel();release.await(3,TimeUnit.SECONDS) }
        val caller=Thread.currentThread()
        val observations=mutableListOf<ProviderChatOutcome.StreamedResponse>()
        val request=streamRequest().copy(cancellation=parent,onStreamAccounting={
            assertSame(caller,Thread.currentThread());observations+=it
        })
        try {
            assertEquals(ProviderChatOutcome.Cancelled, WebRetrievalTransport(OfficialProviderChatTransport {connection},1000)
                .execute(request,charArrayOf('x')))
            assertEquals(782L,observations.single().reportedProviderCost?.totalMicros)
            assertTrue(observations.single().text.isEmpty())
        } finally { release.countDown() }
    }

    @Test fun `retrieval clean EOF without a terminal is still incomplete`() {
        val transport = WebRetrievalTransport(OfficialProviderChatTransport { InterruptedStreamConnection("data: item\n\n") })
        val outcome = transport.execute(streamRequest(), charArrayOf('x')) as ProviderChatOutcome.StreamedResponse
        assertEquals("MISSING_COMPLETION", outcome.finishReason)
    }
}
