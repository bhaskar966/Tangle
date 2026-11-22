package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.ToolInvocation

sealed interface InferenceResult {
    data class Success(
        val rawText: String,
        val toolInvocation: ToolInvocation? = null,
        val truncated: Boolean = false
    ) : InferenceResult
    data class Unavailable(val reason: String) : InferenceResult
    data class Error(val cause: Throwable) : InferenceResult
}
