# 04 · AI Inference & Tools

*(Unfamiliar term? See the [Glossary](09-glossary.md).)*

## Three models, one in RAM

| `ModelRole` | Model (`.litertlm`) | Used by |
|---|---|---|
| `EMBEDDING` | EmbeddingGemma 2 270M (`embeddinggemma-2-text-270m.litertlm`) | `VectorEmbeddingClient` (cluster, chat retrieval) |
| `REASONING` | Gemma 4 E2B (`gemma-4-E2B-it.litertlm`, default; matches `gemma-*.litertlm`) | `SuggestSpaceTool`, `SummarizeSpaceTool`, `AnswerFromContextTool`, web summary |
| `ACTION` | FunctionGemma 270M (`mobile-actions_q8_ekv1024.litertlm`, with legacy fallback) | `SuggestSpaceActionsTool` |

`ModelDownloader` (`expect getModelDownloader()`) tracks `ModelStatus`/`ModelDownloadState` and resolves file names by role (`findReasoningFileName`, …); if only one LLM exists it serves both roles. `ModelSettingsSheet` also lets users override download URLs per role (`AppState.reasoningUrl` / `actionUrl` / `embeddingUrl`).

**Why exclusive residency:** loading several LLMs exhausts mobile RAM. Platform clients (`AndroidInferenceClient`, `DesktopInferenceClient`, `IosInferenceClient`) guard a single `Engine` with a `Mutex`; switching role calls `evictUnlocked()` first. `loadedRole` exposes what's resident; `InferenceBackend` (GPU/CPU) is a user preference with automatic CPU fallback.

## Client stack

```mermaid
flowchart TD
    T[AgentTool impls] --> C[CompositeInferenceClient]
    E[ProcessItem / Chat] --> CE[CompositeVectorEmbeddingClient]
    C --> R{Peer AI enabled<br/>and reachable?}
    R -- yes --> P[tryRemoteGenerate -> peer /api/v1/ai/generate]
    R -- no/fail --> L[OnDeviceInferenceClient]
    CE --> R2{same check} --> P2[peer /ai/embed]
    R2 --> LE[local VectorEmbeddingClient]
    L --> F[Blank/Unavailable -> deterministic fallback in tool]
```

| Class | Role |
|---|---|
| `InferenceClient` | `generateResponse(prompt, role)`, `evictActiveModel()` |
| `OnDeviceInferenceClient` | adds `isAvailable`, `loadedRole`, backend prefs, `runTask → InferenceResult` |
| `InferenceResult` | sealed: `Success` / `Unavailable` / `Error`, so callers branch without exceptions |
| `BaseOnDeviceInferenceClient` | shared: prompt sanitizing (`sanitizeForNativeJsonUtf8`), token budget (`maxOutputTokensForPrompt`), early stop (`shouldStopGeneration`) |
| `CompositeInferenceClient` | **Decorator**: tries peer, falls back local; publishes `InferenceTelemetryState` (backend, resident role, last latency) for the status pill |
| `LanInferenceController` / `LanRemoteTransport` | remote endpoint state & transport |
| `InferenceConstants` | temperature 0.2, top-p 0.95, max tokens, action limits (one tuning place) |

Low temperature = deterministic-ish output for classification tasks.

## Embeddings

`VectorEmbeddingClient.getEmbedding(text, EmbeddingTask)` prepends the task prefix required by EmbeddingGemma (`formatForEmbeddingGemma2`: `DOCUMENT` vs `SEARCH_QUERY`) and L2-normalizes (`normalizeVectorL2`) so cosine = dot product. Fallback: `computeFallbackEmbedding` (128-d).

## Tool pattern (the core AI technique)

```kotlin
interface AgentTool<Input, Output> { suspend fun execute(input: Input): Output }
```

| Tool (impl in `data/tools`) | Input → Output | Technique |
|---|---|---|
| `SuggestSpaceToolImpl` | note + candidate names → name or null | Prompt demands *exact name or `none`*; first line parsed, markdown/prefix stripped; unknown → null |
| `SummarizeSpaceToolImpl` | item views → 2–3 word title | Sanitized single line; caller falls back to `deriveSpaceName` |
| `AnswerFromContextToolImpl` | question + chunks + history → answer | Greeting short-circuit, follow-up rewriting, keyword re-rank, salient-chunk selection (≈5 items, ≤2400 chars) |
| `SuggestSpaceActionsToolImpl` | space/item snippets → ≤3 `SpaceAction` | `TYPE \| LABEL \| PAYLOAD` lines parsed by `parseActionLines`; `extractDeterministicFallbackActions` if model silent |

### Why plain-text contracts instead of JSON/tool-calling

Sub-1B / 2B quantized models break JSON schemas and brackets. So: **constrained single-line or pipe-delimited output + strict Kotlin parsers + deterministic fallbacks** → reliability is owned by code, not the model. Every tool therefore works with no model downloaded (degraded but functional).

> [!TIP]
> New AI capability checklist: `domain/tools/XInput`+`XOutput` → `AgentTool` impl in `data/tools` (prompt + parser + fallback) → Koin `named(...)` binding in `AppModule` → fake in `commonTest/fakes` → validation test (see `AgentToolsValidationTest`).

## How it works, in plain words

### One-model-in-RAM rule (`OnDeviceInferenceClient`)
- **What it does:** Keeps only one AI model loaded in memory at a time.
- **How it works:** Platform clients (`AndroidInferenceClient`, `DesktopInferenceClient`, `IosInferenceClient`) guard a single `Engine` with a `Mutex`; switching `ModelRole` calls `evictUnlocked()` before loading the next `.litertlm` file.
- **Why this approach:** Loading Embedding + Reasoning + Action models together can exceed mobile RAM and get the app killed by the OS.
- **Instead of…:** Keeping all three models warm in memory.

### Peer-first routing (`CompositeInferenceClient`) *(WIP)*
- **Status:** Peer AI sharing is currently WIP and not exposed in the UI; `CompositeInferenceClient` falls back directly to on-device AI.
- **What it does:** Uses a connected peer device's AI if enabled, and silently falls back to on-device AI.
- **How it works:** `tryRemoteGenerate` calls the peer's `/api/v1/ai/generate`; if off, unreachable, or failing, `localClient` runs it and updates `InferenceTelemetryState`.
- **Why this approach:** A laptop on home Wi-Fi can do the heavy thinking for a phone, with zero single point of failure if the laptop sleeps.
- **Instead of…:** Hardcoding local-only or remote-only execution.

### Task prefixes for embeddings (`formatForEmbeddingGemma2`)
- **What it does:** Tells the embedding model whether text is a saved note or a search question.
- **How it works:** Prepends `EmbeddingTask.DOCUMENT` (`"task: search result | text: "`) when saving, and `SEARCH_QUERY` (`"task: search query | text: "`) when searching, then L2-normalizes (`normalizeVectorL2`).
- **Why this approach:** EmbeddingGemma was trained with these prefixes; omitting them degrades retrieval quality.
- **Instead of…:** Embedding raw text identically for documents and queries.

### Plain-text tool contracts & deterministic fallbacks
- **What it does:** Prompts tiny models for simple, line-based text instead of JSON, and backs them up with code.
- **How it works:** `SuggestSpaceActionsToolImpl` asks for `TYPE | LABEL | PAYLOAD` lines; `parseActionLines` splits on `|`, validates `SpaceActionType`, checks `OPEN_LINK` URLs, and falls back to `extractDeterministicFallbackActions` if nothing parses.
- **Why this approach:** Sub-1B/2B models often break JSON brackets; pipe-delimited lines are easy to parse and safe to validate.
- **Instead of…:** Strict JSON schema tool-calling that fails whenever a model drops a quote.

*Mini example (`parseActionLines`):* Model outputs `COPY_VALUE | Copy PNR | LO384` → parsed into `SpaceAction(COPY_VALUE, "Copy PNR", "LO384")`. If the model outputs gibberish or isn't downloaded → `extractDeterministicFallbackActions` still finds `LO384` and currency totals via code.

Tests: `InferenceCascadeTest`, `LanCompositeInferenceTest`, `AgentToolsValidationTest`, `AppModuleToolsTest`.

Next: [Retrieval, Chat, Search & Actions →](05-retrieval-chat-search-actions.md)
