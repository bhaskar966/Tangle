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

### Universal P2P Mesh Network & Bidirectional Local-First Sync (`TanglePeerServer` & `PeerSyncEngine`)
Every Tangle device (**Android**, **iOS**, and **Desktop**) can act as both a **Peer Host** and a **Peer Client** over local Wi-Fi—with zero cloud servers:
- **Universal `commonMain` Ktor CIO Peer Server (`TanglePeerServer`):** Runs directly in `commonMain` on port `8462` across Android, iOS, and Desktop, mounting three modular route groups:
  - **Discovery & Handshake (`/api/v1/peer/info`, `/api/v1/health`):** Reports device metadata, platform badge, workspace counts (`spaceCount`, `itemCount`), and whether local `.litertlm` models are ready (`isHostingAi`).
  - **Shared AI Inference (`/api/v1/ai/generate`, `/api/v1/ai/embed`):** Any device with `"Share My AI Models with Other Devices"` enabled can serve `ModelRole.REASONING`, `ModelRole.ACTION`, and `ModelRole.EMBEDDING` requests to any other peer on the network via `CompositeInferenceClient` and `CompositeVectorEmbeddingClient`, with automatic on-device fallback if the peer disconnects.
  - **Bidirectional Local-First Sync (`PeerSyncEngine`):** Conflict-free, idempotent merging of `Spaces` (preserving `isUserCreated = true` and deduplicating normalized names), `Items`, `ClusterExplanation` signals, pre-computed float vector embeddings (`VectorStoreRepository`), `ChatMessageEntity` conversation history, and raw binary media files (`GET /api/v1/sync/file/{fileName}` into `shared_items/`).
- **1-Tap `/24` Subnet Auto-Discovery (`PeerNetworkController.scanForNearbyPeers`):** Scans the local private `/24` Wi-Fi subnet (`Semaphore(32)`, `300ms` per-probe timeout) so users can discover and connect to nearby phones, tablets, or laptops with a single tap.
- **Live AI & Mesh Telemetry Pill:** The top status bar displays the active backend (`On-Device LiteRT-LM` vs. `Peer AI (<DeviceName>)`), current RAM-resident model role (`REASONING`, `ACTION`, `IDLE`), connected mesh peer badge, last task latency, and a 1-click **Evict RAM** control.

### Native Platform Extraction & Inference Matrix

| Capability | Android (`androidMain`) | iOS (`iosMain`) | Desktop (`jvmMain`) |
| :--- | :--- | :--- | :--- |
| **LLM Runtime** | Koog `LiteRTLLMClient` + `litertlm-android` | `CLiteRTLM.xcframework` C-interop (`litertlm.def`) | `litertlm-jvm` (`Engine` / `Conversation`) |
| **Embeddings** | LiteRT-LM `EmbeddingEngine` | `CLiteRTLM` `LiteRtLmEmbeddingEngine` | LiteRT-LM `EmbeddingEngine` |
| **P2P Mesh & Sync** | `TanglePeerServer` (Ktor CIO) + `PeerSyncEngine` | `TanglePeerServer` (Ktor CIO) + `PeerSyncEngine` | `TanglePeerServer` (Ktor CIO) + `PeerSyncEngine` |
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

### Step 3: Optional — Download `.litertlm` Models or Connect the P2P Mesh Network
1. Tap **"Models & Mesh"** in the top telemetry bar (or **"Download AI Model"** on the Inbox screen) to open the **Models & Peer Mesh Network** dialog.
2. Download any of the 3 `.litertlm` models on-demand (Reasoning LLM, Action LLM FunctionGemma 270M, or Embedding Model).
3. On any device, toggle **"Start Local Peer Server (Port 8462)"** (and optionally **"Share My AI Models with Other Devices"**). On a second device on the same Wi-Fi, tap **"📡 Scan Wi-Fi for Devices"** and tap the discovered peer card to connect, share AI inference, and bidirectionally sync all Spaces, Items, vectors, chats, and media files.

### Step 4: Run the Automated Test Suite
```bash
./gradlew :shared:compileKotlinJvm :shared:compileAndroidMain :shared:compileKotlinIosSimulatorArm64 :shared:jvmTest :shared:testAndroidHostTest
```
