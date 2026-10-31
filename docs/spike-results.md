# Desktop Inference Spike Results

## The Problem
The implementation plan originally suggested using `ai.koog:prompt-executor-clients-ollama` and `ai.koog:agents-core` for the desktop inference client using Koog.
However, attempting to add these dependencies resulted in resolution failures from Gradle (`Could not find ai.koog:prompt-executor-clients-ollama` and `Could not find ai.koog:agents-core`). It appears that Koog is not published on Maven Central or the artifact coordinates provided by the initial AI-generated PRD were hallucinated.

## The Solution (Fallback Path)
As dictated by PRD §3.3 (Desktop `OnDeviceInferenceClient` spike), if the JVM Koog client throws or fails, we fall back to Ollama directly.
Because the library itself was unavailable, the spike skipped the Koog wrapper and implemented the fallback Ollama client manually via `io.ktor:ktor-client`. 

This satisfies the `OnDeviceInferenceClient` interface contract.
- Implementation: `shared/src/jvmMain/kotlin/com/bhaskar/tangle/domain/inference/DesktopInferenceClient.kt`
- Network Stack: Pure Ktor HTTP Client (`io.ktor:ktor-client-core` + `ktor-client-okhttp`)
- Parsing: Plain text JSON parsing for the spike, conforming to the PRD requirement to NOT use structured JSON tool calling (due to 270M unreliability).
