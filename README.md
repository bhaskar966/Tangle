<div align="center">

# Tangle

**An offline-first personal workspace that turns scattered notes, links, screenshots, and documents into organized, explainable Spaces—right on your device.**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.12.2-4285F4?logo=jetpackcompose&logoColor=white)](gradle/libs.versions.toml)
[![Platforms](https://img.shields.io/badge/Platforms-Android%20%7C%20iOS%20%7C%20Desktop-2EA44F)](#cross-platform-architecture--parity)
[![On-Device AI](https://img.shields.io/badge/On--Device%20AI-Google%20LiteRT--LM%200.20.0-FF6F00?logo=google&logoColor=white)](#on-device-ai-models--measured-evaluation)
[![Contest](https://img.shields.io/badge/KotlinConf%202027-KMP%20Contest-7F52FF)](#credits--license)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE.md)

</div>

---

## Demo

Watch the 4-minute walkthrough on YouTube: **[youtu.be/ifnYoGmXb3s](https://youtu.be/ifnYoGmXb3s)**

[![Watch the Tangle 4-Minute Demo](https://img.youtube.com/vi/ifnYoGmXb3s/maxresdefault.jpg)](https://youtu.be/ifnYoGmXb3s)

1. **Local Multi-Format Capture:** Drop flight PDFs, receipt screenshots, `.xlsx` spreadsheets, and web links into **Inbox** with live local extraction (`SortingStrip`) and GPU/CPU model selection in **On-Device AI Models**.
2. **Explainable Spaces & Manual Control:** Open auto-grouped **Spaces**, inspect similarity scores and shared signals in `ClusterExplainSheet` via a card's **Space pill**, and move or split items with locked manual overrides.
3. **Shortcuts, Grounded Chat & Search:** Trigger one-tap **Shortcuts** (`Copy PNR`, `Sum Expenses`, `Open Link`), ask questions in Space & Global Chat via **EmbeddingGemma 2 + Okapi BM25 / RRF** with **Referenced Memory** cards, and search instantly across all saved items.
4. **Kotlin Multiplatform Parity:** Run the shared Compose Multiplatform UI and navigation natively across Android, Desktop, and iOS, and verify shared logic with `./gradlew :shared:jvmTest`.

---

## Why Tangle?

Important details—flight tickets, blog articles, `.xlsx` expense sheets, and receipt screenshots—usually end up dumped in a WhatsApp or Telegram *"Saved Messages"* thread. Over time, that self-chat becomes unsearchable, while cloud AI organizers require uploading personal files to remote servers without explaining how items were grouped.

**Tangle** is an offline-first workspace across **Android, iOS, and Desktop**. Drop in notes, web links, PDFs, DOCX/XLSX/CSV/TSV files, or screenshots: native extractors pull out text locally, **Google LiteRT-LM** models embed and organize items into explainable **Spaces**, hybrid dense-vector + **Okapi BM25 / RRF** retrieval powers cited Q&A chat, and one-tap **Shortcuts** surface actionable details—100% on-device, with deterministic fallbacks when no models are downloaded.

```mermaid
flowchart LR
    A["1. Drop anything in<br/>(note, link, PDF, image, sheet)"] --> B["2. Reads & extracts<br/>(native text, OCR, web preview)"]
    B --> C["3. Groups into Spaces<br/>(vector similarity + shared clues + Gemma 4)"]
    C --> D["4. Shows why<br/>(score + matched signals)"]
    D --> E["5. Ask & act<br/>(Space chat + Shortcuts)"]
```

---

## Key Features

| Feature | What it does | Example |
|---|---|---|
| **Multi-format capture** | Paste text, share from other apps, drag-and-drop on Desktop, or pick files (notes, web links, PDF, DOCX, XLSX, CSV/TSV, images) | Drop a boarding pass PDF, `.xlsx` expense sheet, or web article |
| **Automatic Spaces** | Groups related items into Spaces automatically using on-device vector similarity, shared entity signals, and Gemma 4 E2B for ambiguous cases | Flight ticket, hotel receipt, and expense sheet land in *Kraków Trip* |
| **Transparent Explainability (`ClusterExplainSheet`)** | Tap the **Space pill** on any card (or `⋯` → **"Why is this here?"**) to inspect the similarity score, decision method, and matched clues | `"Vector Match: Cosine similarity 84%"` or `"Shared Entity: Krakow"` |
| **Full manual control** | Move items between Spaces, split into a new Space, or remove from a Space anytime—manual choices stay locked | Move a receipt into *Taxes* or split out a sub-project |
| **Space & Global Q&A Chat** | Ask questions inside a single Space or across your entire library using hybrid vector + Okapi BM25/RRF retrieval and clickable **Referenced Memory** cards | *"What is my flight confirmation code and how much did the hotel cost?"* |
| **Instant search & Priority cards** | Lexical search across titles, captions, file text, Spaces, and clues; time-sensitive items surface in Priority Spotlight | Booking codes, dates, amounts, and links highlight automatically |
| **One-tap Shortcuts** | Actionable `ShortcutTicket` chips surfaced at the top of each Space | `Copy PNR`, `Sum Expenses`, `Reminder`, `Open Link` |
| **Works with zero downloads** | Built-in deterministic fallbacks (feature-hashing embeddings, entity clustering, snippet QA, regex shortcuts) work out of the box | Tap **Load sample items (8)** on first launch |
| **Optional Wi-Fi Peer Mesh** *(WIP, hidden in UI)* | Sync Spaces & Items across your own devices over local Wi-Fi | Sync notes and Spaces between phone and desktop at home |

### Human-in-the-Loop Control

Lightweight on-device models can occasionally misclassify an ambiguous document. Rather than hiding sorting behind a black box:

- Tapping any sorted card's **Space pill** (or `⋯` → **"Why is this here?"**) opens **`ClusterExplainSheet`**, displaying the cosine similarity score, decision method (*Pattern match*, *Tangle judgment*, or *Moved by you*), and exact matched signals (`Vector Match`, `Shared Entity`, `Shared Date`).
- Moving an item to another Space or splitting it into a new Space (`OverrideClusterUseCase`) records `DecisionMethod.USER_MANUAL`, locking your override so re-sorting (`Re-sort all items`) preserves your manual placement and user-created Spaces.

---

## Cross-Platform Architecture & Parity

Over **80%** of Tangle's codebase (~83.6% of all production LOC) lives in `shared/src/commonMain`—covering Clean Architecture domain models & use cases, MVI ViewModels, Room KMP + bundled SQLite persistence, a custom Navigation-3-style `TopLevelBackStack` & `NavDisplay` ([`NavigationCore.kt`](shared/src/commonMain/kotlin/com/bhaskar/tangle/navigation/NavigationCore.kt)), and the entire Compose Multiplatform UI. OS-specific extraction, OCR, persistence drivers, and LiteRT-LM bindings sit behind clean `expect/actual` boundaries:

| Capability | Android | iOS | Desktop (macOS / Windows / Linux) |
|---|---|---|---|
| **PDF & Document Extraction** | `PdfExtractor` (`pdfbox-android`), `AndroidDocxExtractor` (`ZipFile` + `DocumentPreviewParser` for DOCX/XLSX) | `IosPdfExtractor` (Apple `PDFKit`), `IosDocxExtractor` (`IosZipReader` + `DocumentPreviewParser` for DOCX/XLSX) | `JvmPdfExtractor` (Apache `PDFBox`), `DocxExtractor` (`ZipFile` + `DocumentPreviewParser` for DOCX/XLSX) |
| **Image OCR** | `ImageOcrExtractor` (Google ML Kit Text Recognition) | `IosImageOcrExtractor` (Apple `Vision` `VNRecognizeTextRequest`) | `DesktopImageOcrExtractor` (Apple `Vision` via Swift on macOS; `Tesseract` fallback) |
| **On-Device AI Runtime** | `AndroidInferenceClient` (`litertlm-android` `Conversation` API, GPU/CPU toggle) | `IosInferenceClient` (`CLiteRTLM.xcframework` via Gradle + Kotlin/Native `cinterop`, GPU/CPU fallback) | `DesktopInferenceClient` (`litertlm-jvm` `Conversation` API, GPU/CPU toggle) |
| **Vector Embeddings** | `AndroidVectorEmbeddingClient` (`EmbeddingEngine` CPU + fallback hashing) | `IosVectorEmbeddingClient` (`LiteRtLmEmbeddingEngine` C-API + fallback hashing) | `JvmVectorEmbeddingClient` (`EmbeddingEngine` CPU + fallback hashing) |
| **Background Processing** | `WorkManagerScheduler` + `ItemProcessingWorker` (AndroidX WorkManager) | `IosItemProcessingScheduler` (in-process coroutines on `Dispatchers.Default`) | `DesktopItemProcessingScheduler` (in-process coroutines on `Dispatchers.IO`) |

---

## Privacy First

- **On-device by default:** Your notes, files, embeddings, and AI inference stay on your device. No cloud accounts or remote inference servers are used.
- **Direct link previews:** When you save a web URL, Tangle fetches that page directly over HTTP(S) to extract its readable title and text.
- **Optional model downloads:** On-device AI weights are downloaded once only if you choose to enable them in **AI Models**.
- **Local-only Peer Mesh:** Device-to-device sync runs strictly over your local Wi-Fi network *(WIP)*.

---

## Installation & Running

### Prerequisites
- **JDK 21** (if not installed locally, Gradle auto-provisions Azul Zulu 21 via Foojay)
- **Android Studio** (for Android builds)
- **Xcode on macOS** (for iOS builds)

### Desktop (macOS / Windows / Linux)

```bash
git clone https://github.com/bhaskar966/Tangle.git
cd Tangle
./gradlew :desktopApp:run
```

To package a native installer (`.dmg`, `.msi`, or `.deb`) for your current OS:

```bash
./gradlew :desktopApp:packageDistributionForCurrentOS
```

### Android (Android 8.0+ / API 26+)

```bash
./gradlew :androidApp:assembleDebug
```

Or open the repository in **Android Studio** and run the `androidApp` configuration on a device or emulator.

### iOS

Open `iosApp/iosApp.xcodeproj` in **Xcode** and run on a Simulator or physical device. During the Gradle build, `:shared:downloadLiteRtLmFramework` automatically downloads and links `CLiteRTLM.xcframework` into Kotlin/Native via `cinterop`—avoiding Xcode SwiftPM package-graph resolution issues (see [`docs/architecture/ios-litertlm-gradle-setup.md`](docs/architecture/ios-litertlm-gradle-setup.md)).

### Quick First-Run Walkthrough
1. Launch Tangle and tap **Load sample items (8)** on the **Inbox** screen (works immediately with zero model downloads).
2. Drop or paste your own text note, web link, screenshot, PDF, or `.xlsx` spreadsheet.
3. Switch to **Spaces**, tap a card's **Space pill** (or `⋯` → **Why is this here?**) to view grouping clues, or open **Chat** to ask questions grounded in your notes.
4. *(Optional)* Open **AI Models** in the top bar to download on-device Gemma `.litertlm` models and switch between **GPU (Accelerated)** and **CPU (Compatibility)**.

---

## On-Device AI Models & Measured Evaluation

Tangle runs quantized `.litertlm` models locally via **Google LiteRT-LM (`0.20.0`)** with **single-LLM RAM residency** (only one LLM engine stays loaded in RAM at a time, while `EmbeddingGemma 2` runs in its own lightweight `EmbeddingEngine`) and a persistent **GPU / CPU** backend switch with automatic CPU fallback. All three models are optional, and custom `.litertlm` URLs can be configured in **AI Models**.

| Role | Default Model | Artifact | Used For |
|---|---|---|---|
| **Reasoning** | **Gemma 4 E2B** | `gemma-4-E2B-it.litertlm` | Ambiguous Space matching, Space naming, Space/Global Q&A chat, link summaries, and shortcut extraction (`ModelRole.REASONING`) |
| **Embeddings** | **EmbeddingGemma 2 270M** | `embeddinggemma-2-text-270m.litertlm` | Semantic vector fingerprints (`EmbeddingTask` prefixes) for clustering and hybrid BM25 + vector retrieval |
| **Action *(Optional Fallback)*** | **FunctionGemma 270M** | `mobile-actions_q8_ekv1024.litertlm` | Optional lightweight Action LLM slot (fallback when Gemma 4 E2B is not downloaded; deterministic extractors run when zero models are present) |

### Measured Quality & Stability (`main-120` → `h1-conversation`)

Benchmarked on our **120-item golden evaluation corpus** (`15` items per type across articles, Reddit threads, media docs, receipts, PDFs, images, spreadsheets, and notes, plus `85` chat questions and `70` retrieval queries) against a cloud teacher model:

| Metric | Before (`main-120`) | After (`h1-conversation`) | Impact |
|---|---|---|---|
| **Web Title & Summary** | `3.197` | `3.844` | **`+20.3%`** (`0` decode failures, `0` tag leaks) |
| **Space Name Probe** | `4.013` | `4.171` | **`+0.158`** (`0.928` of cloud teacher) |
| **Space Match** | `4.522` | `4.652` | **`+0.130`** (`0.930` of cloud teacher) |
| **Grounded Chat** | `1.106` | `1.141` | **`+0.035`** (hallucination rate `15.3% → 5.9%`) |
| **Clustering Pairwise F1** | `0.126` | `0.138` | **`+0.012`** |

All targets share the unified LiteRT-LM `Conversation` API with asymmetric `EmbeddingTask` prefixes + **Okapi BM25 / RRF** hybrid retrieval, eliminating earlier Android OpenCL `SIGSEGV` (`liblitertlm_jni.so`) and Desktop `SIGABRT` (JNI CESU-8 UTF-8 surrogate) native crashes. Full diagnosis and architecture write-up: [`docs/architecture/on-device-ai-optimization.md`](docs/architecture/on-device-ai-optimization.md).

---

## Top Libraries & Tech Stack

Exact pinned versions live in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

| Category | Libraries |
|---|---|
| **Multiplatform & UI** | Kotlin Multiplatform (`2.4.21`), Compose Multiplatform (`1.12.2`), Material 3, AndroidX Lifecycle ViewModel Compose |
| **On-Device AI** | Google LiteRT-LM (`0.20.0`: `litertlm-android`, `litertlm-jvm`, `CLiteRTLM.xcframework`) |
| **Persistence** | Jetpack Room KMP (`2.8.5`), Bundled SQLite (`sqlite-bundled`), KSP |
| **Networking & LAN Mesh** | Ktor (`3.6.2`: OkHttp on Android/JVM, Darwin on iOS), Ktor CIO Server, Content Negotiation |
| **Serialization & Async** | `kotlinx-serialization-json`, `kotlinx-coroutines`, `kotlinx-datetime` |
| **Document & Web Parsing** | Ksoup (HTML parsing), Apache PDFBox / PDFBox-Android / Apple PDFKit, Google ML Kit & Apple Vision (OCR) |
| **DI, Files & Background** | Koin (`4.2.2`), FileKit (`0.17.1`), AndroidX WorkManager (`2.12.0`) |

---

## Development Guide

### Module Layout

| Module | Purpose |
|---|---|
| `shared` | Kotlin Multiplatform core: `domain`, `data`, `presentation`, `navigation`, `di`, `expect/actual` platform implementations, and tests |
| `androidApp` | Thin Android application shell |
| `desktopApp` | JVM Compose Desktop shell (with drag-and-drop ingestion) |
| `iosApp` | Xcode project wrapping the `Shared` framework |

### Common Commands

```bash
./gradlew :shared:jvmTest            # Run unit & AI eval harness tests on JVM
./gradlew :desktopApp:run            # Launch Desktop app
./gradlew :androidApp:assembleDebug  # Build Android debug APK
```

### Documentation Index

- **Architecture Handbook:** [`docs/handbook/README.md`](docs/handbook/README.md) — full system guide across capture, clustering, AI inference, RAG/search, persistence, UI/navigation, and testing
- **Plain-English Glossary:** [`docs/handbook/09-glossary.md`](docs/handbook/09-glossary.md) — quick reference for core domain & architecture terms
- **iOS LiteRT-LM Gradle + C-Interop Setup:** [`docs/architecture/ios-litertlm-gradle-setup.md`](docs/architecture/ios-litertlm-gradle-setup.md) — how `:shared:downloadLiteRtLmFramework` & `cinterop` replace SwiftPM
- **On-Device AI Optimization Report:** [`docs/architecture/on-device-ai-optimization.md`](docs/architecture/on-device-ai-optimization.md) — 120-item eval methodology, chat/retrieval fixes, and native crash resolutions
- **Testing Strategy:** Business logic lives in `shared/src/commonMain` behind interfaces and is tested in `shared/src/commonTest` and `shared/src/jvmTest` using hand-written in-memory fakes (no emulator required). Run `./gradlew :shared:jvmTest` before committing.

---

## Credits & License

- **Built for:** KotlinConf 2027 Kotlin Multiplatform Contest
- **iOS LiteRT-LM `cinterop` Setup:** Adapted from **Philipp Lackner**'s Gradle-managed XCFramework + Kotlin/Native `cinterop` walkthrough ([youtu.be/fW1wKSBDBHA](https://youtu.be/fW1wKSBDBHA)), which resolved Xcode SwiftPM graph errors when integrating LiteRT-LM on iOS.
- **License:** Licensed under the **Apache License 2.0** — see [`LICENSE.md`](LICENSE.md) for details.
