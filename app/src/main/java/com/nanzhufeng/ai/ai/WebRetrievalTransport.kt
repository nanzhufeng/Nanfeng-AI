package com.nanzhufeng.ai.ai

import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import com.nanzhufeng.ai.ai.NormalChatOpenRouterExecutor.Code

internal fun ProviderChatOutcome.NetworkFailure.retrievalFailureCode(): Code =
    if (exceptionClass == "WebRetrievalDeadlineExceeded" && stage == ProviderTransportStage.RESPONSE_BODY)
        Code.WEB_SEARCH_STAGE_TIMEOUT else retrievalFailureCode(stage, kind == ProviderNetworkFailureKind.TIMEOUT)

internal fun retrievalFailureCode(stage: ProviderTransportStage?, timedOut: Boolean): Code = when (stage) {
    ProviderTransportStage.OPEN_REQUEST -> if (timedOut) Code.WEB_SEARCH_CONNECT_TIMEOUT else Code.WEB_SEARCH_CONNECT_FAILED
    ProviderTransportStage.REQUEST_BODY -> if (timedOut) Code.WEB_SEARCH_SEND_TIMEOUT else Code.WEB_SEARCH_SEND_FAILED
    ProviderTransportStage.RESPONSE_HEADERS -> if (timedOut) Code.WEB_SEARCH_HEADERS_TIMEOUT else Code.WEB_SEARCH_HEADERS_FAILED
    ProviderTransportStage.RESPONSE_BODY, ProviderTransportStage.RESPONSE_CLOSE ->
        if (timedOut) Code.WEB_SEARCH_READ_TIMEOUT else Code.WEB_SEARCH_READ_FAILED
    null -> if (timedOut) Code.WEB_SEARCH_TIMEOUT else Code.WEB_SEARCH_NETWORK_FAILED
}

/** Do not launch another paid call into the last few seconds of a shared deadline.
 * Only finished calls in this phase contribute to the estimate, never cached items. */
internal class RetrievalBatchBudget(private val elapsedMillis: () -> Long) {
    private var total = 0L
    private var calls = 0
    fun admit(): Long? {
        val now = elapsedMillis()
        val expected = if (calls == 0) 0L else total / calls
        return now.takeIf { MAX_DURATION_MILLIS - now > expected }
    }

    fun finished(start: Long) {
        total += (elapsedMillis() - start).coerceAtLeast(0)
        calls++
    }

    companion object {
        const val MAX_DURATION_MILLIS = 120_000L
        fun monotonicClock(): () -> Long {
            val start = System.nanoTime()
            return { TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) }
        }
    }
}

/** One monotonic deadline shared by every physical call in a retrieval stage. */
internal class WebRetrievalTransport(
    private val delegate: ProviderChatTransport,
    totalTimeoutMillis: Long = RetrievalBatchBudget.MAX_DURATION_MILLIS,
) : ProviderChatTransport {
    private data class ObservedResponse(val stage: ProviderTransportStage, val httpStatus: Int?)
    private val startNanos = System.nanoTime()
    fun elapsedMillis() = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos)
    private val deadlineNanos = startNanos + TimeUnit.MILLISECONDS.toNanos(totalTimeoutMillis)

    override fun execute(request: ProviderChatRequest, credential: CharArray): ProviderChatOutcome {
        if (request.cancellation?.isCancelled() == true) return ProviderChatOutcome.Cancelled
        if (deadlineNanos - System.nanoTime() <= 0) return deadlineFailure(null)

        val cancellation = ProviderChatCancellation(request.cancellation)
        val response = AtomicReference<ObservedResponse>()
        val accepted = AtomicBoolean()
        val workerCredential = credential.copyOf()
        val accounting = AtomicReference<ProviderChatOutcome.StreamedResponse>()
        // Publish decoded protocol results independently of potentially blocking close/disconnect.
        // The worker still owns cleanup. Only the caller thread invokes acceptance callbacks.
        val result = CompletableFuture<ProviderChatOutcome>()
        fun publish(outcome: ProviderChatOutcome) {
            workerCredential.fill('\u0000')
            if (deadlineNanos - System.nanoTime() > 0) result.complete(outcome)
        }
        val task = FutureTask {
            if (cancellation.isCancelled()) ProviderChatOutcome.Cancelled
            else if (deadlineNanos - System.nanoTime() <= 0) deadlineFailure(null)
            else delegate.execute(request.copy(
                cancellation = cancellation,
                onAccepted = { accepted.set(true) },
                requireStreamTerminal = true,
                onStreamAccounting = accounting::set,
                onDecodedResponse = ::publish,
                onTransportStage = { stage, status -> response.set(ObservedResponse(stage, status)) },
            ), workerCredential)
        }
        workers.execute {
            try {
                task.run()
                if (!task.isCancelled) publish(task.get())
            } catch (error: ExecutionException) {
                result.completeExceptionally(error.cause ?: error)
            } finally { workerCredential.fill('\u0000') }
        }
        fun stop() {
            val connection = cancellation.stop()
            task.cancel(true)
            if (connection != null) workers.execute { runCatching { connection.disconnect() } }
        }
        fun cancelled(): ProviderChatOutcome {
            // Deliver the last usage snapshot on the caller thread. A cancelled body is never evidence.
            val snapshot = accounting.get()
            stop()
            snapshot?.let { request.onStreamAccounting?.invoke(it) }
            return ProviderChatOutcome.Cancelled
        }
        try {
            while (true) {
                if (request.cancellation?.isCancelled() == true) {
                    return cancelled()
                }
                if (accepted.getAndSet(false)) request.onAccepted()
                val remaining = deadlineNanos - System.nanoTime()
                if (remaining <= 0 && !result.isDone) {
                    val timedOutAt = response.get()
                    stop()
                    return deadlineFailure(timedOutAt).copy(partialResponse = accounting.get())
                }
                val outcome = try {
                    result.get(minOf(remaining, ACCEPTANCE_POLL_NANOS), TimeUnit.NANOSECONDS)
                } catch (_: TimeoutException) { continue }
                if (accepted.getAndSet(false)) request.onAccepted()
                return if (request.cancellation?.isCancelled() == true || outcome == ProviderChatOutcome.Cancelled) cancelled() else outcome
            }
        } catch (error: ExecutionException) {
            throw error.cause ?: error
        } catch (error: InterruptedException) {
            stop()
            Thread.currentThread().interrupt()
            throw java.util.concurrent.CancellationException("Retrieval interrupted").apply { initCause(error) }
        } catch (error: Throwable) {
            stop()
            throw error
        }
    }

    private fun deadlineFailure(response: ObservedResponse?) = ProviderChatOutcome.NetworkFailure(
        ProviderNetworkFailureKind.TIMEOUT, exceptionClass = "WebRetrievalDeadlineExceeded",
        stage = response?.stage, httpStatus = response?.httpStatus,
    )

    private companion object {
        val ACCEPTANCE_POLL_NANOS = TimeUnit.MILLISECONDS.toNanos(50)
        val workers = Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "nanfeng-retrieval-io").apply { isDaemon = true }
        }
    }
}
