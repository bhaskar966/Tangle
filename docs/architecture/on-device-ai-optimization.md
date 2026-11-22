# Optimizing On-Device AI in Tangle

This document summarizes the quality issues we encountered with Tangle's on-device AI (`gemma-4-E2B-it.litertlm`, `embeddinggemma-2-text-270m.litertlm`, and `mobile-actions_q8_ekv1024.litertlm`), how we diagnosed them, the fixes we shipped across Android, Desktop (JVM), and iOS, and the native crashes we resolved along the way.

---

## 1. How We Identified the Issues

Instead of guessing from one-off prompts, we built a **120-item golden evaluation corpus** (`15` items per type across `ARTICLE`, `REDDIT`, `MEDIA_DOC`, `RECEIPT`, `PDF`, `IMAGE`, `SHEET_DOC`, `NOTE`, `85` chat questions, and `70` retrieval queries) and ran paired scoring against a cloud teacher model:

- **Main-branch baseline (`main-120`):** Exposed `7` decode failures, `10/45` XML/tag leaks, `6.7%` empty outputs on web summaries, `15.3%` chat hallucination rate, and weak clustering (`0.126` pairwise F1).
- **Live device testing (Android & Desktop):** Revealed multi-turn chat lock-ups, redundant shortcut recomputation on every Space launch, and native C++ crashes (`SIGSEGV` on Android, `SIGABRT` on Desktop).

---

## 2. Core Quality & UX Fixes

| Problem | Root Cause | Solution |
| :--- | :--- | :--- |
| **Android-only Koog overhead & format leaks** | `koog-litert` wrapped LiteRT-LM only on Android with `Session` API, causing `<unused>` / XML leaks and diverging from Desktop/iOS. | Removed Koog; unified Android and Desktop on `com.google.ai.edge.litertlm` `Conversation` API with `ThinkingConfig(false, 0)` and task-specific `maxOutputToken` caps. |
| **Weak semantic retrieval & clustering** | `EmbeddingGemma 2` was called with raw text (missing asymmetric task prefixes) and `Thumbnail Path:` / `Source URL:` metadata polluted embeddings. | Added `EmbeddingTask` prefixes (`DOCUMENT`, `SEARCH_QUERY`, `CLUSTERING`, `CLASSIFICATION`, `SIMILARITY`), clean task views (`toCleanEmbeddingView`), and **Okapi BM25 + RRF** hybrid ranking. |
| **Multi-turn chat getting stuck repeating *"I couldn't find that..."*** | 1) `isShortFollowUpFragment` rewrote standalone queries like `"flight number?"` into `"<previous failed question> (flight number?)"`.<br>2) Abstentions & greetings in `Recent Chat` caused the 2B model to echo them.<br>3) `Source URL:` was stripped from chat context. | Added `sanitizeConversationHistory()` to strip abstentions/greetings, restricted follow-up rewriting to true prepositional/pronoun cues, expanded `"what's it about"` into a space summary prompt, and preserved `Source URL:` in chat context only. |
| **Shortcuts recomputed on every Space launch** | `SpaceDetailViewModel` re-ran `SuggestSpaceActionsTool` whenever a Space opened. | Added per-item content fingerprinting (`contentFingerprint()`) and persisted scanned `SpaceAction`s inside `Item.clusterExplanation` (hidden from the Cluster Explainability UI). Items are scanned **once** unless edited. |
| **No user control over GPU vs CPU** | Android hardcoded GPU, while Desktop/iOS used defaults and Android lacked OpenCL manifest entries. | Added `<uses-native-library>` for `libOpenCL.so` / `libvndksupport.so`, unified `GPU -> CPU` fallback across all 3 platforms, and added a persistent **Inference Backend** toggle in the **On-Device AI Models** sheet. |

### Multi-Turn Chat & Retrieval Flow

```mermaid
flowchart LR
    Q["User Question"] --> G{"Greeting?"}
    G -- "Yes ('hi')" --> GR["Immediate friendly reply\n(not stored in prompt history)"]
    G -- "No" --> H["Sanitize History\n(strip abstentions & greetings)"]
    H --> F{"Pronoun or\nprepositional follow-up?"}
    F -- "Yes" --> EXP["Attach last valid turn"]
    F -- "No ('flight number?')" --> KEEP["Keep standalone query"]
    EXP --> RET["Hybrid Retrieval\n(EmbeddingGemma 2 + BM25 + RRF)"]
    KEEP --> RET
    RET --> SAN["sanitizeForNativeJsonUtf8()\n(strip emojis / surrogates)"]
    SAN --> LLM["LiteRT-LM Conversation API"]
```

---

## 3. Native Crashes After Fixing & How We Resolved Them

### Crash 1: Android `SIGSEGV` in `liblitertlm_jni.so` (`callback_thread`)

- **Symptom:** `Fatal signal 11 (SIGSEGV), fault addr 0x0 in tid callback_thread` when opening a Space with multiple items.
- **Why it happened:**
  1. `SuggestSpaceActionsToolImpl` loaded `ModelRole.ACTION` (`FunctionGemma 270M`, 930 OpenCL nodes) on the Adreno GPU, failed to parse its `<start_function_call>` output, evicted it, and loaded `ModelRole.REASONING` (`Gemma 4 E2B`, 2068 OpenCL nodes)—repeating this GPU teardown/recreate cycle for every item.
  2. `AndroidInferenceClient` called `conversation.cancelProcess()` **from inside `MessageCallback.onMessage()`** (running on the native C++ `callback_thread`) and closed the conversation before native callbacks finished draining.
- **Fix:**
  - Routed `SuggestSpaceActionsToolImpl` directly to `ModelRole.REASONING` so **one LLM engine stays resident** in GPU memory.
  - Removed re-entrant `cancelProcess()` from inside `onMessage()`; instead, `stopCollected` stops appending tokens and lets `onDone()` complete naturally under `maxOutputTokensForPrompt(prompt)`. Timeout/cancellation paths await callback completion in `NonCancellable` before calling `conversation.close()`.

### Crash 2: Desktop `SIGABRT` (`nlohmann::detail::parse_error: ill-formed UTF-8 byte`)

- **Symptom:** `libc++abi: terminating due to uncaught exception of type nlohmann::detail::parse_error` (`exit value 134`) when chatting over a saved YouTube note containing emojis.
- **Why it happened:** JNI's `GetStringUTFChars` encodes supplementary-plane characters (emojis `U+10000..U+10FFFF`) as **Modified UTF-8 (CESU-8 surrogate pairs)**, and `String.take(N)` can also slice a surrogate pair in half. LiteRT-LM's C++ `Conversation` layer parses the prompt JSON with `nlohmann::json`, which rejects CESU-8 / unpaired surrogates with a fatal exception.
- **Fix:** Added `sanitizeForNativeJsonUtf8` (LLM clients) and `sanitizeBmpUtf8` (Embedding clients) to strip UTF-16 surrogates (`U+D800..U+DFFF`) and non-whitespace C0 control characters before crossing the JNI/C-API boundary.

---

## 4. Measured Impact (`main-120` → `h1-conversation`)

| Metric | Before (`main-120`) | After (`h1-conversation`) | Change |
| :--- | :---: | :---: | :---: |
| **Web Title & Summary** | `3.197` | `3.844` | **`+20.3%`** (`DECODE` failures `7 -> 0`, tag leaks `10 -> 0`) |
| **Space Name Probe** | `4.013` | `4.171` | **`+0.158`** (`0.928` of cloud teacher) |
| **Space Match** | `4.522` | `4.652` | **`+0.130`** (`0.930` of cloud teacher) |
| **Grounded Chat** | `1.106` | `1.141` | **`+0.035`** (hallucination rate `15.3% -> 5.9%`) |
| **Clustering Pairwise F1** | `0.126` | `0.138` | **`+0.012`** |
