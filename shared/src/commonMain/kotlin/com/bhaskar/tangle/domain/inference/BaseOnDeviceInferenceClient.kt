package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec

abstract class BaseOnDeviceInferenceClient : OnDeviceInferenceClient {
    override val loadedRole: ModelRole? get() = null
    override val loadedModelPath: String? get() = null

    @kotlin.concurrent.Volatile
    override var preferredBackend: InferenceBackend = InferenceBackend.GPU
        protected set

    @kotlin.concurrent.Volatile
    override var activeHardwareBackend: InferenceBackend? = null
        protected set

    override suspend fun setPreferredBackend(backend: InferenceBackend) {
        if (preferredBackend == backend) return
        preferredBackend = backend
        evictActiveModel()
    }

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>
    ): InferenceResult = runTask(prompt, availableTools, ModelRole.REASONING)

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>,
        role: ModelRole
    ): InferenceResult = InferenceResult.Unavailable("runTask not implemented")

    override suspend fun generateResponse(
        prompt: String,
        role: ModelRole
    ): String {
        return when (val result = runTask(prompt = prompt, availableTools = emptyList(), role = role)) {
            is InferenceResult.Success -> result.rawText
            is InferenceResult.Unavailable -> ""
            is InferenceResult.Error -> throw result.cause
        }
    }

    override suspend fun evictActiveModel() {}

    internal fun isConversationalPrompt(prompt: String): Boolean {
        return prompt.contains("Saved Notes:") && prompt.contains("Question:")
    }

    /**
     * Sanitizes a string before passing it across the JNI / C-API bridge to LiteRT-LM's
     * internal C++ `nlohmann::json` parser.
     *
     * JNI's `GetStringUTFChars` returns Modified UTF-8 (which encodes supplementary plane
     * characters such as emojis U+10000..U+10FFFF as two 3-byte CESU-8 surrogates `0xED 0xA0..`
     * and encodes U+0000 as `0xC0 0x80`), and arbitrary `String.take(N)` slices can leave
     * an unpaired UTF-16 high/low surrogate at the boundary. Standard RFC-8259 `nlohmann::json`
     * throws a fatal uncaught C++ `nlohmann::detail::parse_error` (`SIGABRT`) on any
     * CESU-8 surrogate pair or unpaired surrogate!
     *
     * This function keeps only valid BMP characters (excluding UTF-16 surrogates U+D800..U+DFFF
     * and non-whitespace C0 control chars), guaranteeing 100% valid standard UTF-8 across JNI.
     */
    internal fun sanitizeForNativeJsonUtf8(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch.isHighSurrogate() -> {
                    // Skip the high surrogate (and its paired low surrogate if present)
                    if (i + 1 < input.length && input[i + 1].isLowSurrogate()) {
                        i += 2
                    } else {
                        i += 1
                    }
                }
                ch.isLowSurrogate() -> {
                    i += 1
                }
                ch == '\n' || ch == '\r' || ch == '\t' -> {
                    sb.append(ch)
                    i += 1
                }
                ch.code < 0x20 || ch.code == 0x7F || ch.code == 0xFFFE || ch.code == 0xFFFF -> {
                    i += 1
                }
                else -> {
                    sb.append(ch)
                    i += 1
                }
            }
        }
        return sb.toString()
    }

    internal fun maxOutputTokensForPrompt(prompt: String): Int {
        return when {
            prompt.contains("Return ONLY the category title") || prompt.contains("Return ONLY the exact matching candidate") -> 24
            prompt.contains("TYPE | LABEL | PAYLOAD") -> 72
            prompt.contains("Respond in EXACTLY two lines:") -> 96
            isConversationalPrompt(prompt) -> 180
            else -> 256
        }
    }

    internal fun shouldStopGeneration(trimmed: String, prompt: String = ""): Boolean {
        if (trimmed.length < 12) return false
        if (
            trimmed.contains("\nQuestion:") ||
            trimmed.contains("\nUser:") ||
            trimmed.contains("\nNotes:") ||
            trimmed.contains("\nSpace Notes:") ||
            trimmed.contains("\nSaved Notes:") ||
            trimmed.contains("\nRecent Chat:")
        ) {
            return true
        }

        val isTwoLineTitleSummary =
            prompt.contains("SUMMARY:") || trimmed.startsWith("TITLE:", ignoreCase = true)
        val isMultiLineActions =
            prompt.contains("TYPE | LABEL | PAYLOAD")

        if (trimmed.contains("\n\n")) {
            when {
                isTwoLineTitleSummary -> {
                    val summaryIdx = trimmed.indexOf("SUMMARY:", ignoreCase = true)
                    if (summaryIdx != -1) {
                        val afterSummary = trimmed.substring(summaryIdx + "SUMMARY:".length).trimStart()
                        if (afterSummary.contains("\n\n")) return true
                    }
                }
                isMultiLineActions -> {
                    val nonBlankLines = trimmed.lineSequence().count { it.isNotBlank() }
                    if (nonBlankLines >= 3) return true
                }
                else -> return true
            }
        }

        // Detect if the model starts repeating its opening phrase
        if (trimmed.length >= 60) {
            val prefix = trimmed.take(28)
            if (trimmed.indexOf(prefix, startIndex = 28) != -1) {
                return true
            }
        }

        val softLimit = if (prompt.isBlank()) 360 else 720
        val hardLimit = if (prompt.isBlank()) 440 else 900

        if (trimmed.length >= softLimit && (trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?"))) {
            return true
        }
        return trimmed.length >= hardLimit
    }
}
