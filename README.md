# Tangle

**An offline-first personal workspace that turns scattered notes, links, screenshots, and documents into organized, explainable Spaces—right on your device.**

Android · iOS · Desktop (macOS / Windows / Linux) · Kotlin Multiplatform · Local-First AI

---

## What is Tangle?

Important details arrive fragmented across apps: a flight confirmation PDF in email, a hotel receipt screenshot, an `.xlsx` expense sheet, and a quick text note. Traditional note apps force you to sort everything into folders by hand, while cloud AI tools require uploading private files to remote servers without explaining how they organize your data.

**Tangle solves this locally on your device:**

```mermaid
flowchart LR
    A["1. Drop anything in<br/>(note, link, PDF, image)"] --> B["2. Reads & extracts<br/>(text, OCR, web preview)"]
    B --> C["3. Groups into Spaces<br/>(automatic + local)"]
    C --> D["4. Shows why<br/>(score + shared clues)"]
    D --> E["5. Ask & act<br/>(Space chat + quick chips)"]
```

---

## Key Features

| Feature | What it does | Example |
|---|---|---|
| **Multi-format capture** | Paste text, share from other apps, drag-and-drop, or pick files (notes, web links, PDF, DOCX, XLSX, CSV/TSV, images) | Share a boarding pass PDF or paste a web article |
| **Automatic Spaces** | Groups related items into Spaces automatically using on-device similarity and local AI | Flight, hotel receipt, and itinerary land in *Kraków Trip* |
| **Transparent "Why" sheet** | Tap **Why** on any card to inspect the match score and shared clues behind the grouping | "Shared Date: Oct 14" or "81% similarity" |
| **Full manual control** | Move items between Spaces, split into a new Space, or unsort anytime—manual choices always stick | Move a receipt into *Taxes* or split out a sub-project |
| **Space & Global Q&A Chat** | Ask questions inside a single Space or across your entire library, with clickable source citations | "What is my flight confirmation code?" |
| **Instant search & Priority cards** | Search across titles, captions, file text, Spaces, and clues; time-sensitive items surface in Inbox | Booking codes, dates, amounts, and links highlight automatically |
| **Smart Action chips** | One-tap shortcuts extracted from your Space items | Copy PNR, sum expenses, set reminder, open link |
| **Works with zero downloads** | Built-in deterministic fallbacks mean every feature works even without downloaded AI weights | Load the 8-item sample dataset on first launch |
| **Optional Wi-Fi Peer Mesh** *(WIP)* | Sync Spaces & Items across your own devices over local Wi-Fi *(currently hidden in UI while under development)* | Sync notes and Spaces between phone and desktop at home |

---

## Privacy First

- **On-device by default:** Your notes, files, embeddings, and AI inference stay on your device. No cloud accounts or remote servers are used.
- **Link previews:** When you save a web URL, Tangle fetches that page directly to extract its readable title and text.
- **Optional model downloads:** On-device AI models are downloaded once only if you choose to enable them.
- **Local-only Peer Mesh** *(WIP)*: Device-to-device sync runs strictly over your own Wi-Fi network when explicitly enabled *(UI entry point is currently hidden while under development)*.

---

## Installation & Running

### Prerequisites
- **JDK 21** (if not installed locally, Gradle auto-provisions Azul Zulu 21 via Foojay)
- **Android Studio** (for Android builds)
- **Xcode on macOS** (for iOS builds)

### Desktop (macOS / Windows / Linux)

```bash
git clone <repo-url>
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

Open `iosApp/iosApp.xcodeproj` in **Xcode** and run on a Simulator or physical device. During the Gradle build, `:shared:downloadLiteRtLmFramework` automatically fetches and links `CLiteRTLM.xcframework` (see [docs/architecture/ios-litertlm-gradle-setup.md](docs/architecture/ios-litertlm-gradle-setup.md) for why Gradle manages this instead of SwiftPM).

### Quick First-Run Walkthrough
1. Launch Tangle and tap **Load sample items (8)** on the **Inbox** screen (works immediately with zero model downloads).
2. Add your own text note, web link, screenshot, PDF, or spreadsheet.
3. Switch to **Spaces**, tap **Why** on any item to view grouping clues, or open **Chat** to ask questions grounded in your notes.
4. *(Optional)* Open **AI Models** in the top bar to download on-device Gemma models. *(Peer Mesh Wi-Fi sync is currently WIP and hidden in the UI.)*

---

## On-Device AI Models

Tangle runs quantized `.litertlm` models locally via **Google LiteRT-LM** (with strict single-model RAM residency and GPU/CPU backend selection). All three models are optional—custom `.litertlm` URLs can also be configured in **AI Models**.

| Role | Default Model | Artifact | Used For |
|---|---|---|---|
| **Reasoning** | **Gemma 4 E2B** | `gemma-4-E2B-it.litertlm` | Ambiguous Space matching, Space naming, Space Q&A chat, link summaries |
| **Smart Actions** | **FunctionGemma 270M** | `mobile-actions_q8_ekv1024.litertlm` | Extracting one-tap shortcut chips (`COPY_VALUE`, `SUM_EXPENSES`, `REMINDER`, `OPEN_LINK`) |
| **Embeddings** | **EmbeddingGemma 2 270M** | `embeddinggemma-2-text-270m.litertlm` | Semantic vector fingerprints for clustering and hybrid retrieval |

---

## Top Libraries & Tech Stack

Exact pinned versions live in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

| Category | Libraries |
|---|---|
| **Multiplatform & UI** | Kotlin Multiplatform, Compose Multiplatform, Material 3, AndroidX Lifecycle ViewModel Compose |
| **On-Device AI** | Google LiteRT-LM (`litertlm-android`, `litertlm-jvm`, `CLiteRTLM.xcframework`) |
| **Persistence** | Jetpack Room KMP, Bundled SQLite (`sqlite-bundled`), KSP |
| **Networking & LAN Mesh** *(WIP)* | Ktor Client (OkHttp on Android/JVM, Darwin on iOS), Ktor CIO Server, Content Negotiation |
| **Serialization & Async** | `kotlinx-serialization-json`, `kotlinx-coroutines`, `kotlinx-datetime` |
| **Document & Web Parsing** | Ksoup (HTML parsing), Apache PDFBox / PDFBox-Android / Apple PDFKit, Google ML Kit & Apple Vision (OCR) |
| **DI, Files & Background** | Koin (`koin-core`, `koin-compose-viewmodel`), FileKit, AndroidX WorkManager |

---

## Development Guide

### Module Layout

| Module | Purpose |
|---|---|
| `shared` | Kotlin Multiplatform core: `domain`, `data`, `presentation`, `navigation`, `di`, `expect/actual` platform implementations, and tests |
| `androidApp` | Thin Android application shell |
| `desktopApp` | JVM Compose Desktop shell |
| `iosApp` | Xcode project wrapping the `Shared` framework |

### Common Commands

```bash
./gradlew :shared:jvmTest            # Run unit & AI eval harness tests on JVM
./gradlew :desktopApp:run            # Launch Desktop app
./gradlew :androidApp:assembleDebug  # Build Android debug APK
```

### Architecture & Contributing
- **Architecture Handbook:** Read [`docs/handbook`](docs/handbook/README.md) (and the plain-English [`09-glossary.md`](docs/handbook/09-glossary.md)) for Clean Architecture layers, MVI state management, clustering cascade, AI tool contracts, hybrid RAG, LAN sync, and NavigationCore.
- **Testing:** Business logic lives in `shared/src/commonMain` behind interfaces and is tested in `shared/src/commonTest` using hand-written in-memory fakes (no emulator required). Always run `./gradlew :shared:jvmTest` before committing.
