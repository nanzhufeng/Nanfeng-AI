package com.nanzhufeng.ai.ai

import java.io.ByteArrayOutputStream
import java.io.BufferedReader
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Base64
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import javax.net.ssl.HttpsURLConnection

/**
 * Small common transport for the three reviewed, fixed OpenAI-compatible endpoints.  It does
 * not accept a user-supplied URL, persist a request, or log headers/body/response.
 */
data class ProviderChatRequest(
    val endpoint: String,
    val jsonBody: String,
    /** Optional streaming body; when absent, [jsonBody] is sent as ordinary UTF-8 JSON. */
    val body: ProviderChatRequestBody? = null,
    val expectsStream: Boolean = false,
    val onTextDelta: (String) -> Unit = {},
    val onAccepted: () -> Unit = {},
    /** Provider-specific JSON projection. Framing remains transport-owned, fields do not. */
    val streamEventDecoder: (String) -> ProviderSseEvent? = { null },
    val idempotencyKey: String = UUID.randomUUID().toString(),
    /** Adapter-selected per-read deadline; a supported long document may need a longer first token. */
    val readTimeoutMillis: Int = DEFAULT_READ_TIMEOUT_MS,
    /** Visible streaming is immediate by default; exact provider protocol traces may be buffered. */
    val streamTextMode: ProviderStreamTextMode = ProviderStreamTextMode.IMMEDIATE,
    /** Total stream lifetime. Active junk output must not keep a request alive indefinitely. */
    val maxStreamDurationMillis: Int = DEFAULT_MAX_STREAM_DURATION_MS,
    /** Derived from the resolved model output ceiling; never a fixed UI text-truncation limit. */
    val maxResponseBytes: Int = ProviderResponseByteBudget.DEFAULT_BYTES,
    val cancellation: ProviderChatCancellation? = null,
    val onTransportStage: ((ProviderTransportStage, Int?) -> Unit)? = null,
    val requireStreamTerminal: Boolean = false,
    /** Retrieval only. The accounting projection never carries generated content or sources. */
    val onStreamAccounting: ((ProviderChatOutcome.StreamedResponse) -> Unit)? = null,
    val onDecodedResponse: ((ProviderChatOutcome) -> Unit)? = null,
) {
    init {
        require(readTimeoutMillis in 1_000..300_000)
        require(maxStreamDurationMillis in 1_000..600_000)
        require(maxResponseBytes in ProviderResponseByteBudget.MIN_BYTES..ProviderResponseByteBudget.ABSOLUTE_MAX_BYTES)
    }

    internal fun effectiveBody(): ProviderChatRequestBody = body ?: ProviderChatRequestBody.Utf8Json(jsonBody)
}

enum class ProviderStreamTextMode {
    IMMEDIATE,
    /** Relay Chat Completions must receive an explicit stop or DONE before success. */
    COMPLETIONS_API,
    /** Qwen Chat Completions fallback: provider search XML is never user-visible. */
    FILTER_QWEN_WEB_SEARCH,
    /** Responses API emits semantic tool/status events and requires an explicit terminal event. */
    RESPONSES_API,
    /** Messages requires both end_turn and message_stop, never clean EOF alone. */
    MESSAGES_API,
    /** Internal scoped search: intermediate text is not final evidence. */
    MESSAGES_SEARCH_API,
}

/**
 * Request data is written directly to the socket.  Attachment bytes are never expanded into a
 * whole Base64 String in memory merely to form a Chat Completions JSON body.
 */
sealed interface ProviderChatRequestBody {
    val contentLength: Long
    fun writeTo(output: OutputStream)

    data class Utf8Json(private val json: String) : ProviderChatRequestBody {
        private val bytes by lazy { json.toByteArray(Charsets.UTF_8) }
        override val contentLength: Long get() = bytes.size.toLong()
        override fun writeTo(output: OutputStream) = output.write(bytes)
    }

    data class Segmented(private val parts: List<Part>) : ProviderChatRequestBody {
        init { require(parts.isNotEmpty()) }
        override val contentLength: Long = parts.fold(0L) { total, part -> Math.addExact(total, part.contentLength) }
        override fun writeTo(output: OutputStream) {
            parts.forEach { part -> part.writeTo(output) }
        }
    }

    sealed interface Part {
        val contentLength: Long
        fun writeTo(output: OutputStream)

        data class Utf8(val text: String) : Part {
            private val bytes by lazy { text.toByteArray(Charsets.UTF_8) }
            override val contentLength: Long get() = bytes.size.toLong()
            override fun writeTo(output: OutputStream) = output.write(bytes)
        }

        /** The opener is an opaque, already hash-verified app-private source. */
        data class Base64File(val byteCount: Long, val open: () -> InputStream) : Part {
            init { require(byteCount > 0) }
            override val contentLength: Long get() = ((byteCount + 2L) / 3L) * 4L
            override fun writeTo(output: OutputStream) {
                open().use { input ->
                    Base64.getEncoder().wrap(NonClosingOutputStream(output)).use { encoded ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            copied = Math.addExact(copied, read.toLong())
                            if (copied > byteCount) throw IOException("附件流长度变化")
                            encoded.write(buffer, 0, read)
                        }
                        if (copied != byteCount) throw IOException("附件流长度变化")
                    }
                }
            }
        }
    }
}

private class NonClosingOutputStream(output: OutputStream) : FilterOutputStream(output) {
    override fun close() = flush()
}

private const val DEFAULT_READ_TIMEOUT_MS = 90_000
private const val DEFAULT_MAX_STREAM_DURATION_MS = 300_000

/**
 * A bounded transport allocation, scaled from the resolved model's declared output capacity.
 * The generous UTF-8/JSON factor handles non-ASCII text and envelope fields; this does not
 * change the provider's requested token budget or clip a decoded answer.
 */
object ProviderResponseByteBudget {
    const val DEFAULT_BYTES = 1 * 1024 * 1024
    const val MIN_BYTES = 64 * 1024
    const val MAX_BYTES = 8 * 1024 * 1024
    /** Large non-streaming document projections may legitimately exceed the chat envelope. */
    const val DOCUMENT_MAX_BYTES = 32 * 1024 * 1024
    const val ABSOLUTE_MAX_BYTES = DOCUMENT_MAX_BYTES
    private const val JSON_UTF8_BYTES_PER_TOKEN = 16L
    private const val ENVELOPE_BYTES = 64L * 1024L

    fun forMaxOutputTokens(maxOutputTokens: Long?): Int {
        if (maxOutputTokens == null) return DEFAULT_BYTES
        return (maxOutputTokens.coerceAtLeast(1) * JSON_UTF8_BYTES_PER_TOKEN + ENVELOPE_BYTES)
            .coerceIn(DEFAULT_BYTES.toLong(), MAX_BYTES.toLong()).toInt()
    }
}

/** Provider-neutral projection emitted by an Adapter after it decodes one SSE data payload. */
data class ProviderSseEvent(
    val text: String? = null,
    /** Kept separate from visible text; ordinary chat never merges provider reasoning into an answer. */
    val reasoning: String? = null,
    val inputTokens: Long? = null,
    val outputTokens: Long? = null,
    /** The final provider SSE event may carry this authoritative amount. */
    val reportedProviderCost: ProviderReportedCost? = null,
    /** Normal chat never runs tools; retaining this fact prevents a false empty-answer success. */
    val toolCallEncountered: Boolean = false,
    val toolCallDeltas: List<ChatToolCallDelta> = emptyList(),
    /** Provider-reported cache hits used by the transparent local estimate fallback. */
    val cachedInputTokens: Long? = null,
    /** Provider-reported subset of output tokens spent on hidden reasoning. */
    val reasoningTokens: Long? = null,
    /** Public URLs returned by a provider-owned search tool; never parsed from generated prose. */
    val webSources: List<ProviderWebSource> = emptyList(),
    /** Responses streams are not complete merely because the socket reached EOF. */
    val terminal: ProviderStreamTerminal? = null,
    val webSearchPerformed: Boolean = false,
    val returnedModelId: String? = null,
    val messageEndTurn: Boolean = false,
    val terminalFailureCode: String? = null,
    val nativeSearchResultBoundary: Boolean = false,
    /** Adapter-owned requirement; ordinary Messages replies can legitimately have no search. */
    val requiresNativeWebSources: Boolean = false,
)

enum class ProviderStreamTerminal { COMPLETED, INCOMPLETE, FAILED }

/** Cancels one in-flight request without retaining headers, body, or response content. */
class ProviderChatCancellation(private val parent: ProviderChatCancellation? = null) {
    private val cancelled = AtomicBoolean(false)
    private val connection = java.util.concurrent.atomic.AtomicReference<HttpsURLConnection>()

    fun cancel() {
        stop()?.disconnect()
    }

    internal fun stop(): HttpsURLConnection? =
        if (cancelled.compareAndSet(false, true)) connection.getAndSet(null) else null

    internal fun attach(connection: HttpsURLConnection) {
        this.connection.set(connection)
        parent?.attach(connection)
        if (isCancelled()) connection.disconnect()
    }

    internal fun detach(connection: HttpsURLConnection) {
        this.connection.compareAndSet(connection, null)
        parent?.detach(connection)
    }

    fun isCancelled(): Boolean = cancelled.get() || parent?.isCancelled() == true
}

sealed interface ProviderChatOutcome {
    data class HttpResponse(val statusCode: Int, val responseBody: String) : ProviderChatOutcome
    /** Text was parsed incrementally from SSE and is never retained as a raw Provider payload. */
    data class StreamedResponse(
        val statusCode: Int,
        val text: String,
        val reasoning: String?,
        val inputTokens: Long?,
        val outputTokens: Long?,
        val reportedProviderCost: ProviderReportedCost?,
        val toolCallEncountered: Boolean,
        val toolCalls: List<ChatToolCall> = emptyList(),
        val cachedInputTokens: Long? = null,
        val reasoningTokens: Long? = null,
        val webSources: List<ProviderWebSource> = emptyList(),
        /** Present only when an execution adapter owns encrypted remote events. */
        val durableTaskId: String? = null,
        val durableTerminalSequence: Long? = null,
        val finishReason: String? = null,
        val webSearchPerformed: Boolean = false,
        val returnedModelId: String? = null,
    ) : ProviderChatOutcome
    data object TimedOut : ProviderChatOutcome
    /**
     * Only diagnosticCode is safe for diagnostics. The optional decoded partial stays inside
     * execution/accounting; it is never a completed answer or permission to repeat a request.
     */
    data class NetworkFailure(val kind: ProviderNetworkFailureKind, val exceptionClass: String? = null, val causeClass: String? = null,
        val partialResponse: StreamedResponse? = null, val stage: ProviderTransportStage? = null,
        val httpStatus: Int? = null) : ProviderChatOutcome {
        val failureCode: String get() = if (kind == ProviderNetworkFailureKind.TIMEOUT) "TIMEOUT" else "NETWORK"
        fun diagnosticCode(): String = "TRANSPORT_${kind.name}" +
            (exceptionClass?.takeIf { it.matches(Regex("[A-Za-z0-9_]{1,80}")) }?.let { "_$it" } ?: "") +
            (causeClass?.takeIf { it.matches(Regex("[A-Za-z0-9_]{1,80}")) }?.let { "_CAUSE_$it" } ?: "") +
            (stage?.let { "_AT_${it.name}" } ?: "")
        override fun toString(): String = "NetworkFailure(${diagnosticCode()}, partialResponsePresent=${partialResponse != null})"
    }
    data object ResponseTooLarge : ProviderChatOutcome
    data object Cancelled : ProviderChatOutcome
}

enum class ProviderNetworkFailureKind { DNS, TLS, CONNECT, PROTOCOL, IO, TIMEOUT }
/** Local operation only; it does not identify which network peer caused a disconnect. */
enum class ProviderTransportStage { OPEN_REQUEST, REQUEST_BODY, RESPONSE_HEADERS, RESPONSE_BODY, RESPONSE_CLOSE }

internal fun classifyProviderNetworkFailure(error: Throwable): ProviderNetworkFailureKind = when (error) {
    is SocketTimeoutException -> ProviderNetworkFailureKind.TIMEOUT
    is UnknownHostException -> ProviderNetworkFailureKind.DNS
    is SSLException -> ProviderNetworkFailureKind.TLS
    is ConnectException, is NoRouteToHostException -> ProviderNetworkFailureKind.CONNECT
    is ProtocolException -> ProviderNetworkFailureKind.PROTOCOL
    else -> ProviderNetworkFailureKind.IO
}

interface ProviderChatTransport {
    fun execute(request: ProviderChatRequest, credential: CharArray): ProviderChatOutcome
}

class OfficialProviderChatTransport(
    private val openConnection: (String) -> HttpsURLConnection = { java.net.URL(it).openConnection() as HttpsURLConnection },
) : ProviderChatTransport {
    override fun execute(request: ProviderChatRequest, credential: CharArray): ProviderChatOutcome =
        executeAttempt(request, credential, reconnectBeforeBody = true)

    private fun executeAttempt(request: ProviderChatRequest, credential: CharArray, reconnectBeforeBody: Boolean): ProviderChatOutcome {
        var bodyStarted = false
        var stage = ProviderTransportStage.OPEN_REQUEST
        var responseStatus: Int? = null
        fun entering(next: ProviderTransportStage) {
            stage = next
            request.onTransportStage?.invoke(next, responseStatus)
        }
        return runCatching {
        entering(ProviderTransportStage.OPEN_REQUEST)
        val requestBody = request.effectiveBody()
        val connection = openConnection(request.endpoint).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            doInput = true
            doOutput = true
            useCaches = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = request.readTimeoutMillis
            setRequestProperty("Accept", if (request.expectsStream) "text/event-stream" else "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Idempotency-Key", request.idempotencyKey)
            setFixedLengthStreamingMode(requestBody.contentLength)
        }
        request.cancellation?.attach(connection)
        try {
            if (request.cancellation?.isCancelled() == true) return ProviderChatOutcome.Cancelled
            connection.setRequestProperty("Authorization", "Bearer ${credential.concatToString()}")
            if (request.endpoint in setOf("https://api.deepseek.com/anthropic/v1/messages","https://api.relaycore.cn/v1/messages")) {
                connection.setRequestProperty("x-api-key", credential.concatToString())
                connection.setRequestProperty("anthropic-version", "2023-06-01")
            }
            connection.outputStream.use {
                entering(ProviderTransportStage.REQUEST_BODY)
                if (request.cancellation?.isCancelled() == true) return ProviderChatOutcome.Cancelled
                bodyStarted = true
                requestBody.writeTo(it)
            }
            if (request.cancellation?.isCancelled() == true) return ProviderChatOutcome.Cancelled
            entering(ProviderTransportStage.RESPONSE_HEADERS)
            val status = connection.responseCode
            responseStatus = status.takeIf { it in 100..599 }
            if (status in 200..299) invokeLocalCallback(request.onAccepted)
            entering(ProviderTransportStage.RESPONSE_BODY)
            if (status in 200..299 && request.expectsStream) {
                val stream = connection.inputStream
                var closeFailure: IOException? = null
                val streamed: ProviderSseDecoder.Result
                val response: ProviderChatOutcome.StreamedResponse
                try {
                    streamed = ProviderSseDecoder.read(
                        stream,
                        { delta -> invokeLocalCallback { request.onTextDelta(delta) } },
                        request.streamEventDecoder,
                        request.streamTextMode,
                        request.maxResponseBytes,
                        request.maxStreamDurationMillis,
                        requireTerminal = request.requireStreamTerminal,
                        accountingStatus = status,
                        onAccounting = request.onStreamAccounting,
                    )
                    if (request.cancellation?.isCancelled() == true) return ProviderChatOutcome.Cancelled
                    response = ProviderChatOutcome.StreamedResponse(
                        status, streamed.text, streamed.reasoning, streamed.inputTokens, streamed.outputTokens,
                        streamed.reportedProviderCost, streamed.toolCallEncountered, streamed.toolCalls,
                        streamed.cachedInputTokens, streamed.reasoningTokens, webSources = streamed.webSources,
                        webSearchPerformed = streamed.webSearchPerformed, finishReason = streamed.finishReason,
                        returnedModelId = streamed.returnedModelId,
                    )
                    if (streamed.readFailure == null && streamed.finishReason != null && streamed.finishReason != "MISSING_COMPLETION") {
                        request.onDecodedResponse?.invoke(response)
                    }
                } finally {
                    entering(ProviderTransportStage.RESPONSE_CLOSE)
                    try { stream.close() } catch (error: IOException) { closeFailure = error }
                }
                if (request.cancellation?.isCancelled() == true) return ProviderChatOutcome.Cancelled
                // Only a parsed protocol terminal makes a cleanup failure irrelevant.
                // A partial answer plus a close error must remain UNKNOWN.
                val hasTerminal = streamed.finishReason != null && streamed.finishReason != "MISSING_COMPLETION"
                val failure = streamed.readFailure ?: closeFailure.takeUnless { hasTerminal }
                return if (failure == null) response else ProviderChatOutcome.NetworkFailure(
                    classifyProviderNetworkFailure(failure), failure.javaClass.simpleName,
                    generateSequence(failure.cause) { it.cause }.take(8).lastOrNull()?.javaClass?.simpleName,
                    partialResponse = response,
                    stage = if (streamed.readFailure != null) ProviderTransportStage.RESPONSE_BODY else ProviderTransportStage.RESPONSE_CLOSE,
                    httpStatus = responseStatus,
                )
            }
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            try {
                val body = stream?.readAtMost(request.maxResponseBytes)
                if (request.cancellation?.isCancelled() == true) return ProviderChatOutcome.Cancelled
                val response = if (stream != null && body == null) ProviderChatOutcome.ResponseTooLarge
                    else ProviderChatOutcome.HttpResponse(status, body?.toString(Charsets.UTF_8).orEmpty())
                request.onDecodedResponse?.invoke(response)
                response
            } finally {
                // Only a fully read response may be handed off before cleanup.
                try { stream?.close() } catch (_: IOException) { }
            }
        } finally {
            try { connection.disconnect() } finally { request.cancellation?.detach(connection) }
        }
    }.getOrElse { error ->
        // Local persistence/progress callbacks belong to the execution owner. Mapping their
        // IOExceptions to NETWORK hides a local failure behind a provider outage diagnostic.
        if (error is ProviderLocalCallbackException) {
            if (request.cancellation?.isCancelled() == true) return@getOrElse ProviderChatOutcome.Cancelled
            throw error.original
        }
        when {
            request.cancellation?.isCancelled() == true -> ProviderChatOutcome.Cancelled
            // A peer reset/EOF during TLS setup has sent no request body. Reconnect once
            // with the same request/recipient; never retry after writing begins, or for
            // certificate validation/protocol errors. TLS verification stays untouched.
            reconnectBeforeBody && !bodyStarted && transientTlsDisconnect(error) ->
                executeAttempt(request, credential, reconnectBeforeBody = false)
            error is SocketTimeoutException && request.onTransportStage == null -> ProviderChatOutcome.TimedOut
            error is ProviderResponseTooLargeException -> ProviderChatOutcome.ResponseTooLarge
            else -> ProviderChatOutcome.NetworkFailure(classifyProviderNetworkFailure(error),
                error.javaClass.simpleName.takeIf { it.matches(Regex("[A-Za-z0-9_]{1,80}")) },
                generateSequence(error.cause) { it.cause }.take(8).lastOrNull()?.javaClass?.simpleName?.takeIf { it.matches(Regex("[A-Za-z0-9_]{1,80}")) },
                stage = stage, httpStatus = responseStatus)
        }
    }
    }

    private fun invokeLocalCallback(callback: () -> Unit) {
        try { callback() } catch (error: Exception) { throw ProviderLocalCallbackException(error) }
    }

    private fun transientTlsDisconnect(error: Throwable): Boolean {
        if (error !is javax.net.ssl.SSLHandshakeException) return false
        val causes = generateSequence(error.cause) { it.cause }.take(8).toList()
        if (causes.any { it is java.security.cert.CertificateException || it is java.security.cert.CertPathValidatorException }) return false
        return causes.any { it is java.io.EOFException || it is java.net.SocketException }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 8_000
    }
}

/**
 * Minimal tolerant SSE framing for ordinary chat. Provider-specific JSON is decoded by the
 * Adapter; comments and empty events are ignored, and one malformed chunk does not discard
 * prior visible text. The raw event JSON never escapes this method.
 */
internal object ProviderSseDecoder {
    data class Result(
        val text: String,
        val reasoning: String?,
        val inputTokens: Long?,
        val outputTokens: Long?,
        val reportedProviderCost: ProviderReportedCost?,
        val toolCallEncountered: Boolean,
        val toolCalls: List<ChatToolCall>,
        val cachedInputTokens: Long? = null,
        val reasoningTokens: Long? = null,
        val webSources: List<ProviderWebSource> = emptyList(),
        val finishReason: String? = null,
        val webSearchPerformed: Boolean = false,
        val returnedModelId: String? = null,
        val readFailure: IOException? = null,
    )

    fun read(
        input: java.io.InputStream,
        onDelta: (String) -> Unit,
        decodeEvent: (String) -> ProviderSseEvent?,
        textMode: ProviderStreamTextMode = ProviderStreamTextMode.IMMEDIATE,
        maxResponseBytes: Int = ProviderResponseByteBudget.DEFAULT_BYTES,
        maxDurationMillis: Int = DEFAULT_MAX_STREAM_DURATION_MS,
        requireTerminal: Boolean = false,
        accountingStatus: Int? = null,
        onAccounting: ((ProviderChatOutcome.StreamedResponse) -> Unit)? = null,
        nanoTime: () -> Long = System::nanoTime,
    ): Result {
        var inputTokens: Long? = null
        var outputTokens: Long? = null
        var cachedInputTokens: Long? = null
        var reasoningTokens: Long? = null
        var reportedProviderCost: ProviderReportedCost? = null
        var returnedModelId: String? = null
        var toolCallEncountered = false
        data class PendingToolCall(var id: String? = null, var name: String? = null, val arguments: StringBuilder = StringBuilder())
        val pendingToolCalls = linkedMapOf<Int, PendingToolCall>()
        val webSources = linkedMapOf<String, ProviderWebSource>()
        var webSearchPerformed = false
        var requiresNativeWebSources = false
        var terminal: ProviderStreamTerminal? = null
        var terminalFailureCode: String? = null
        var done = false
        var nativeProtocolEnded = false
        val output = StringBuilder()
        val traceFilter = ProviderWebSearchToolTraceFilter()
        var messageEndTurn = false
        val reasoning = StringBuilder()
        var decodedTextBytes = 0L
        val startedAtNanos = nanoTime()
        fun enforceDuration() {
            val elapsedMillis = (nanoTime() - startedAtNanos) / 1_000_000L
            if (elapsedMillis > maxDurationMillis) throw ProviderHardStreamTimeoutException()
        }
        var readFailure: IOException? = null
        // The transport owns resource cleanup. Keep read errors separate from decoder and
        // persistence callback errors; never turn the latter into a partial network result.
        run {
            val reader = BufferedReader(InputStreamReader(BoundedProviderResponseInput(input,maxResponseBytes), Charsets.UTF_8))
            var eventData = StringBuilder()
            fun consumeEvent() {
                val data = eventData.toString().trim()
                eventData = StringBuilder()
                if (data == "[DONE]") { done = true; return }
                if (data.isBlank()) return
                decodeEvent(data)?.let { event ->
                    if(textMode==ProviderStreamTextMode.MESSAGES_SEARCH_API && event.nativeSearchResultBoundary) output.clear()
                    event.text?.let { delta ->
                        decodedTextBytes += delta.toByteArray(Charsets.UTF_8).size
                        if (decodedTextBytes > maxResponseBytes) throw ProviderResponseTooLargeException()
                        val visible = if (textMode == ProviderStreamTextMode.FILTER_QWEN_WEB_SEARCH) traceFilter.feed(delta) else delta
                        if (visible.isNotEmpty()) { output.append(visible); if(textMode!=ProviderStreamTextMode.MESSAGES_SEARCH_API) onDelta(visible) }
                    }
                    event.reasoning?.let(reasoning::append)
                    event.inputTokens?.let { inputTokens = it }
                    event.outputTokens?.let { outputTokens = it }
                    event.cachedInputTokens?.let { cachedInputTokens = it }
                    event.reasoningTokens?.let { reasoningTokens = it }
                    event.reportedProviderCost?.let { reportedProviderCost = it }
                    event.returnedModelId?.let { returnedModelId = if (returnedModelId == null || returnedModelId == it) it else "inconsistent-response-model" }
                    if (onAccounting != null && accountingStatus != null &&
                        (event.inputTokens != null || event.outputTokens != null || event.cachedInputTokens != null ||
                            event.reasoningTokens != null || event.reportedProviderCost != null || event.returnedModelId != null)) {
                        onAccounting(ProviderChatOutcome.StreamedResponse(
                            accountingStatus, "", null, inputTokens, outputTokens, reportedProviderCost, false,
                            cachedInputTokens = cachedInputTokens, reasoningTokens = reasoningTokens,
                            returnedModelId = returnedModelId, finishReason = "MISSING_COMPLETION",
                        ))
                    }
                    toolCallEncountered = toolCallEncountered || event.toolCallEncountered
                    event.toolCallDeltas.forEach { delta ->
                        val pending = pendingToolCalls.getOrPut(delta.index) { PendingToolCall() }
                        delta.id?.let { pending.id = it }
                        delta.name?.let { pending.name = it }
                        pending.arguments.append(delta.argumentsDelta)
                    }
                    webSearchPerformed = webSearchPerformed || event.webSearchPerformed
                    requiresNativeWebSources = requiresNativeWebSources || event.requiresNativeWebSources
                    event.webSources.forEach { source -> webSources.putIfAbsent(source.url, source) }
                    messageEndTurn = messageEndTurn || event.messageEndTurn
                    event.terminal?.let { incoming ->
                        terminal = when { terminal == ProviderStreamTerminal.FAILED || incoming == ProviderStreamTerminal.FAILED -> ProviderStreamTerminal.FAILED
                            terminal == ProviderStreamTerminal.INCOMPLETE || incoming == ProviderStreamTerminal.INCOMPLETE -> ProviderStreamTerminal.INCOMPLETE
                            else -> incoming }
                    }
                    if (event.terminalFailureCode in setOf("CONTENT_FILTER","STREAM_PROVIDER_ERROR")) terminalFailureCode = event.terminalFailureCode
                    if (textMode in setOf(ProviderStreamTextMode.MESSAGES_API, ProviderStreamTextMode.MESSAGES_SEARCH_API, ProviderStreamTextMode.RESPONSES_API) &&
                        event.terminal == ProviderStreamTerminal.COMPLETED) nativeProtocolEnded = true
                }
            }
            while (true) {
                try { enforceDuration() } catch (error: SocketTimeoutException) { readFailure=error;break }
                val line = try { reader.readLine() } catch (error: IOException) {
                    if (error is ProviderResponseTooLargeException) throw error
                    readFailure = error
                    break
                } ?: break
                try { enforceDuration() } catch (error: SocketTimeoutException) { readFailure=error;break }
                when {
                    line.isEmpty() -> consumeEvent()
                    line.startsWith(":") -> Unit
                    line.startsWith("data:") -> {
                        if (eventData.isNotEmpty()) eventData.append('\n')
                        eventData.append(line.removePrefix("data:").trimStart())
                        val tail=eventData.toString().trim()
                        val nativeEnd=if(textMode in setOf(ProviderStreamTextMode.RESPONSES_API,ProviderStreamTextMode.MESSAGES_API,ProviderStreamTextMode.MESSAGES_SEARCH_API)) runCatching {val value=org.json.JSONObject(tail);value.optString("type")=="message_stop" || (value.optString("type")=="response.completed" && value.optJSONObject("response")?.optString("status")=="completed")}.getOrDefault(false) else false
                        if(tail=="[DONE]" || nativeEnd) consumeEvent()
                    }
                }
                // DONE ends the protocol, even if a proxy leaves the HTTP socket open.
                // A choice finish_reason alone must still allow trailing usage events.
                if (done || nativeProtocolEnded) break
            }
            if (readFailure == null) consumeEvent()
        }
        if (textMode == ProviderStreamTextMode.FILTER_QWEN_WEB_SEARCH) {
            traceFilter.finish().takeIf(String::isNotEmpty)?.let { visible -> output.append(visible); if(textMode!=ProviderStreamTextMode.MESSAGES_SEARCH_API) onDelta(visible) }
        }
        val finishReason = when {
            readFailure != null -> "MISSING_COMPLETION"
            terminalFailureCode != null -> terminalFailureCode
            terminal == ProviderStreamTerminal.INCOMPLETE -> "INCOMPLETE"
            terminal == ProviderStreamTerminal.FAILED -> "FAILED"
            textMode in setOf(ProviderStreamTextMode.MESSAGES_API,ProviderStreamTextMode.MESSAGES_SEARCH_API) && !messageEndTurn -> "MISSING_COMPLETION"
            textMode == ProviderStreamTextMode.COMPLETIONS_API -> if (terminal == ProviderStreamTerminal.COMPLETED || done) "COMPLETED" else "MISSING_COMPLETION"
            terminal == ProviderStreamTerminal.COMPLETED && requiresNativeWebSources && webSources.isEmpty() -> "FAILED"
            terminal == ProviderStreamTerminal.COMPLETED -> "COMPLETED"
            requireTerminal && textMode in setOf(ProviderStreamTextMode.IMMEDIATE, ProviderStreamTextMode.FILTER_QWEN_WEB_SEARCH) ->
                if (done) "COMPLETED" else "MISSING_COMPLETION"
            // Preserve an explicit stop terminal in ordinary chat too; strict readers consume it.
            textMode !in setOf(ProviderStreamTextMode.RESPONSES_API, ProviderStreamTextMode.MESSAGES_API, ProviderStreamTextMode.MESSAGES_SEARCH_API) -> null
            else -> "MISSING_COMPLETION"
        }
        if(textMode==ProviderStreamTextMode.MESSAGES_SEARCH_API && output.isNotEmpty()) onDelta(output.toString())
        return Result(
            output.toString(), reasoning.toString().takeIf(String::isNotBlank), inputTokens, outputTokens,
            reportedProviderCost, toolCallEncountered,
            pendingToolCalls.values.mapNotNull { pending -> pending.name?.let { ChatToolCall(pending.id, it, pending.arguments.toString().ifBlank { "{}" }) } },
            cachedInputTokens, reasoningTokens, webSources.values.toList(), finishReason, webSearchPerformed, returnedModelId, readFailure,
        )
    }
}

/** Bound raw SSE bytes, including reasoning, tools, comments and a line without a newline. */
private class BoundedProviderResponseInput(private val source: java.io.InputStream,private val maximum:Int):java.io.InputStream() {
    private var consumed=0L
    private fun count(bytes:Int) {if(bytes>0) {consumed+=bytes;if(consumed>maximum) throw ProviderResponseTooLargeException()}}
    override fun read():Int = source.read().also {if(it>=0) count(1)}
    override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
        if(length==0) return 0
        val allowed=minOf(length.toLong(),maximum.toLong()-consumed+1).toInt()
        return source.read(buffer,offset,allowed).also(::count)
    }
}

private class ProviderLocalCallbackException(val original: Exception) : RuntimeException()
private class ProviderHardStreamTimeoutException : SocketTimeoutException("stream duration exceeded")
private class ProviderResponseTooLargeException : IOException("provider response too large")

/**
 * Qwen's Chat Completions search fallback has occasionally emitted its internal XML protocol as
 * ordinary content. Buffering the complete stream lets us remove exact machine blocks atomically,
 * including tags split across SSE deltas. A preamble followed only by tool traffic is incomplete,
 * so it becomes an empty response-format failure instead of a false successful answer.
 */
internal object ProviderWebSearchToolTraceText {
    private val completeToolBlock = Regex("<tool_(?:use|result)>[\\s\\S]*?</tool_(?:use|result)>")
    private val openingToolTag = Regex("<tool_(?:use|result)>")

    fun visibleText(raw: String): String {
        val matches = completeToolBlock.findAll(raw).toList()
        if (matches.isEmpty()) {
            val unterminated = openingToolTag.find(raw)
            return (unterminated?.let { raw.substring(0, it.range.first) } ?: raw).trim()
        }
        val afterLastToolBlock = raw.substring(matches.last().range.last + 1)
        if (afterLastToolBlock.isBlank()) return ""
        val withoutCompleteBlocks = completeToolBlock.replace(raw, "")
        val unterminated = openingToolTag.find(withoutCompleteBlocks)
        return (unterminated?.let { withoutCompleteBlocks.substring(0, it.range.first) } ?: withoutCompleteBlocks).trim()
    }
}

private fun java.io.InputStream.readAtMost(maxBytes: Int): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val read = read(buffer)
        if (read <= 0) break
        if (output.size() + read > maxBytes) return null
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}

/** Incremental, bounded tag filtering: only a possible tag prefix is held between chunks. */
internal class ProviderWebSearchToolTraceFilter {
    private val openings = listOf("<tool_use>", "<tool_result>")
    private var closing: String? = null
    private val pending = StringBuilder()
    fun feed(delta: String): String = buildString {
        for (character in delta) {
            pending.append(character)
            val close = closing
            if (close != null) {
                while (pending.isNotEmpty() && !close.startsWith(pending.toString())) pending.deleteCharAt(0)
                if (pending.toString() == close) { closing = null; pending.clear() }
            } else {
                while (pending.isNotEmpty() && openings.none { it.startsWith(pending.toString()) }) {
                    append(pending[0]); pending.deleteCharAt(0)
                }
                openings.firstOrNull { it == pending.toString() }?.let { opening ->
                    closing = opening.replace("<", "</"); pending.clear()
                }
            }
        }
    }
    fun finish(): String { pending.clear(); return "" } // A truncated protocol tag never becomes visible.
}
