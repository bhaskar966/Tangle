# Tangle — Local-First Agentic Knowledge Spaces (Kotlin Multiplatform)

**Tangle** is an offline-first, multiplatform personal intelligence workspace built with **Kotlin Multiplatform**, **Compose Multiplatform**, **Jetpack Room KMP**, **Koog**, **LiteRT-LM**, and **Ktor** across **Android**, **iOS (`iosArm64` / `iosSimulatorArm64`)**, and **JVM Desktop**.

Drop or share unstructured fragments—receipts, boarding passes, screenshots, PDFs, Word/Excel spreadsheets, or quick notes—and Tangle extracts text and entities on-device, embeds them into persistent SQLite vector storage, clusters related items into **Spaces** with transparent explainability, generates **Smart Mobile Actions** via `functiongemma-270m-ft-mobile-actions`, and answers multi-turn questions in **Scoped Space Chat**.

---

## 1. The Problem & Tangle's Solution

Important life and work context arrives fragmented across apps and formats: a flight confirmation PDF, a hotel receipt screenshot, an `.xlsx` expense sheet, and a quick checklist note. Traditional note apps force manual filing into folders, while cloud AI wrappers upload private documents to third-party servers and act as opaque black boxes.

**Tangle solves this end-to-end on your device:**
1. **Zero-Friction Multi-Format Capture:** Share via the Android Share Sheet, drag-and-drop onto the Desktop window, or import via native document pickers (`ActivityResultContracts.OpenDocument`, `UIDocumentPickerViewController`, `java.awt.FileDialog`) across text, Markdown, CSV/TSV, PDF, DOCX, XLSX, and images.
2. **Hybrid Vector + LLM Clustering:**
   - **Fast-Path (`DETERMINISTIC_SIMILARITY`):** Computes cosine similarity against persistent Space embeddings combined with extracted entity/date overlap and token overlap.
   - **Ambiguous-Zone Escalation (`AGENT_JUDGMENT`):** Escalates borderline candidates (`0.35..0.60` similarity) to the Reasoning LLM (`SuggestSpaceTool`) and generates concise 2–3 word Space titles (`SummarizeSpaceTool`).
3. **Transparent Explainability ("Why Cluster?"):** Every clustered item records its `DecisionMethod` (`DETERMINISTIC_SIMILARITY`, `AGENT_JUDGMENT`, or `USER_MANUAL`), `similarityScore`, and `matchedSignals` (shared entities, shared dates, token overlap, or manual override), inspectable in the **Cluster Explain Sheet**.
4. **Scoped RAG Chat & FunctionGemma Smart Actions:** Each Space provides persistent multi-turn RAG chat grounded in top-K vector search (`ScopedChatUseCase`) plus clickable **Smart Action Chips** (`COPY_VALUE`, `SUM_EXPENSES`, `REMINDER`, `OPEN_LINK`, `SUMMARY_NOTE`) powered by `ModelRole.ACTION`.

---

## 2. Systems & Multiplatform Architecture

### 3-Model On-Device Cascade with Exclusive RAM Residency
Running multiple local LLMs concurrently on mobile devices quickly exhausts unified memory. Tangle orchestrates a **3-model `.litertlm` cascade** (`ModelRole.EMBEDDING`, `ModelRole.REASONING`, `ModelRole.ACTION`) with a `Mutex`-guarded exclusive residency lifecycle in `AndroidInferenceClient`, `DesktopInferenceClient`, and `IosInferenceClient`:
- **`ModelRole.EMBEDDING` (`embeddinggemma-2-text-270m.litertlm`):** Native `EmbeddingEngine` (`litertlm-android`, `litertlm-jvm`, and `CLiteRTLM` `LiteRtLmEmbeddingEngine` on iOS) with a deterministic 128-dim feature+stem+bigram L2-normalized fallback when no model is downloaded.
- **`ModelRole.REASONING` (`gemma-3n-E2B-it-int4.litertlm` / `gemma-4-E2B-it.litertlm`):** Handles ambiguous-zone Space classification (`SuggestSpaceTool`), Space naming (`SummarizeSpaceTool`), and grounded multi-turn RAG (`AnswerFromContextTool`).
- **`ModelRole.ACTION` (`functiongemma-270m-ft-mobile-actions.litertlm`):** Powers `SuggestSpaceActionsTool` to synthesize structured Space shortcuts. Switching between `REASONING` and `ACTION` automatically evicts the previously loaded engine before initializing the next model, and seamlessly falls back if only one LLM is downloaded.

### Koog & Constrained Plain-Text Tool Engineering
Sub-billion-parameter and 2B quantized models frequently hallucinate brackets or fail strict JSON schema parsers in standard agent loops. Tangle pairs **Koog** (`LiteRTLLMClient` / `SingleLLMPromptExecutor`) with **constrained plain-text emission** (`TYPE | LABEL | PAYLOAD`, single-line category selection, and roleplay-marker stripping) validated by deterministic Kotlin parsers and regex fallbacks—achieving 100% tool reliability both with and without downloaded weights.

### Local PC LAN AI Bridge (`DesktopLanInferenceServer` & `CompositeInferenceClient`)
When working at a desk, mobile devices can offload heavy LLM and embedding inference to the Desktop app over local Wi-Fi:
- **Desktop Host (`jvmMain`):** `DesktopLanInferenceServer` runs an embedded Ktor CIO server on port `8462` (`GET /api/v1/health`, `POST /api/v1/generate`, `POST /api/v1/embed`) and auto-detects the machine's LAN IPv4 address.
- **Composite Client (`commonMain`):** `CompositeInferenceClient` and `CompositeVectorEmbeddingClient` route requests to `http://<desktop-ip>:8462` when enabled, and **automatically fall back to on-device inference** if the PC goes offline or times out.
- **Live AI Telemetry Pill:** The top status bar displays the active backend (`On-Device LiteRT-LM` vs. `LAN Host`), current RAM-resident model role (`REASONING`, `ACTION`, `IDLE`), last task latency, and a 1-click **Evict RAM** control.

### Native Platform Extraction & Inference Matrix

| Capability | Android (`androidMain`) | iOS (`iosMain`) | Desktop (`jvmMain`) |
| :--- | :--- | :--- | :--- |
| **LLM Runtime** | Koog `LiteRTLLMClient` + `litertlm-android` | `CLiteRTLM.xcframework` C-interop (`litertlm.def`) | `litertlm-jvm` (`Engine` / `Conversation`) + Ktor LAN Host |
| **Embeddings** | LiteRT-LM `EmbeddingEngine` | `CLiteRTLM` `LiteRtLmEmbeddingEngine` | LiteRT-LM `EmbeddingEngine` |
| **Image OCR** | Google ML Kit Text Recognition | Apple `Vision` (`VNRecognizeTextRequest`) | macOS `Vision` (`/usr/bin/swift`) + `tesseract` fallback |
| **PDF Extraction** | `pdfbox-android` + `PdfRenderer` preview | Apple `PDFKit` (`PDFDocument`) | Apache PDFBox `3.0.8` (`Loader.loadPDF` + `PDFRenderer`) |
| **DOCX / XLSX** | `ZipFile` + `DocumentPreviewParser` | `IosZipReader` (`platform.zlib` raw inflate) | `ZipFile` + `DocumentPreviewParser` |
| **Persistence** | Room KMP + `BundledSQLiteDriver` | Room KMP (`@ConstructedBy`) + `BundledSQLiteDriver` | Room KMP + `BundledSQLiteDriver` (`~/.tangle/tangle.db`) |

---

## 3. Zero-Friction Judge Evaluation Guide

### Step 1: Build & Run Any Target
- **Desktop (macOS / Linux / Windows):**
  ```bash
  ./gradlew :desktopApp:run
  ```
- **Android:**
  ```bash
  ./gradlew :androidApp:assembleDebug
  ```
  Or run the `androidApp` configuration in Android Studio.
- **iOS:**
  Open `iosApp/iosApp.xcodeproj` in Xcode and run on an iOS Simulator or physical device (`CLiteRTLM.xcframework` is automatically downloaded and linked by the `:shared:downloadLiteRtLmFramework` Gradle task).

### Step 2: 1-Click Contest Demo Dataset (Works Immediately — Zero Downloads Required!)
1. Launch Tangle and click **"✨ Load Demo Dataset (8 Items)"** on the Inbox screen.
2. Watch Tangle ingest 8 realistic items and automatically organize them into 3 Spaces (**Kraków KotlinConf Trip**, **Receipts & Cloud Expenses**, and **On-Device AI & KMP Architecture Notes**).
3. Tap **"Why: ..."** on any item card to open the **Cluster Explain Sheet** and inspect the cosine similarity score and matched entity/date signals.
4. Open the **Spaces** tab → tap a Space to view **⚡ Smart Actions (FunctionGemma)** (e.g., summed expenses, flight PNR copy, reminder dates, and links) and open **💬 Scoped Chat** (persisted across restarts in Room).

### Step 3: Optional — Download `.litertlm` Models or Enable the LAN AI Bridge
1. Tap **"Cascade & LAN"** in the top telemetry bar (or **"Download AI Model"** on the Inbox screen) to open the **3-Model Cascade & LAN Settings** dialog.
2. Download any of the 3 `.litertlm` models on-demand (Reasoning LLM, Action LLM FunctionGemma 270M, or Embedding Model), or toggle **"Host LAN AI Server (Port 8462)"** on Desktop and connect your Android/iOS device over local Wi-Fi.

### Step 4: Run the Automated Test Suite
```bash
./gradlew :shared:compileKotlinJvm :shared:compileAndroidMain :shared:compileKotlinIosSimulatorArm64 :shared:jvmTest :shared:testAndroidHostTest
```
