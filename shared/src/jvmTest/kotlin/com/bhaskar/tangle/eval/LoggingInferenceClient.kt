package com.bhaskar.tangle.eval

import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

class LoggingInferenceClient(
    private val delegate: OnDeviceInferenceClient,
    private val variant: String
) : OnDeviceInferenceClient {

    private val callSeq = AtomicInteger(0)
    val records = mutableListOf<ModelCallRecord>()

    var currentTask: String = "unknown"
    var currentItemId: String = "unknown"
    var currentItemType: String = "unknown"
    var currentSplit: String = "unknown"

    override val isAvailable: Boolean
        get() = delegate.isAvailable

    override val loadedRole: ModelRole?
        get() = delegate.loadedRole

    override val loadedModelPath: String?
        get() = delegate.loadedModelPath

    fun withContext(
        task: String,
        itemId: String,
        itemType: String,
        split: String
    ) {
        currentTask = task
        currentItemId = itemId
        currentItemType = itemType
        currentSplit = split
    }

    fun attachParsedOutputToLast(parsed: String?) {
        if (records.isEmpty()) return
        val last = records.last()
        records[records.lastIndex] = last.copy(parsedOutput = parsed)
    }

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>
    ): InferenceResult = runTask(prompt, availableTools, ModelRole.REASONING)

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>,
        role: ModelRole
    ): InferenceResult {
        val seq = callSeq.incrementAndGet()
        val callId = "call-${seq.toString().padStart(4, '0')}"
        val startNanos = System.nanoTime()
        val result = delegate.runTask(prompt, availableTools, role)
        val latencyMs = (System.nanoTime() - startNanos) / 1_000_000L

        val (rawText, status) = when (result) {
            is InferenceResult.Success -> result.rawText to "SUCCESS"
            is InferenceResult.Unavailable -> "" to "UNAVAILABLE:${result.reason}"
            is InferenceResult.Error -> "" to "ERROR:${result.cause.message}"
        }

        val hitTimeout = latencyMs >= 19_500L
        val resultTruncated = (result as? InferenceResult.Success)?.truncated == true
        val truncated = hitTimeout || resultTruncated

        val record = ModelCallRecord(
            callId = callId,
            task = currentTask,
            itemId = currentItemId,
            itemType = currentItemType,
            split = currentSplit,
            variant = variant,
            role = role.name,
            inputHash = sha256(prompt),
            renderedPrompt = prompt,
            rawOutput = rawText,
            parsedOutput = null,
            latencyMs = latencyMs,
            promptTokensEst = estimateTokens(prompt),
            outputTokensEst = estimateTokens(rawText),
            truncatedOrTimeout = truncated,
            status = status
        )
        synchronized(records) {
            records.add(record)
        }
        return result
    }

    override suspend fun generateResponse(prompt: String, role: ModelRole): String {
        val res = runTask(prompt, emptyList(), role)
        return when (res) {
            is InferenceResult.Success -> res.rawText
            is InferenceResult.Unavailable -> throw IllegalStateException(res.reason)
            is InferenceResult.Error -> throw res.cause
        }
    }

    override suspend fun evictActiveModel() {
        delegate.evictActiveModel()
    }

    private fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        return (text.length + 3) / 4
    }

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }
}
