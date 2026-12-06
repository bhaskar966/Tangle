# 00 · Overview

**Tangle** is a local-first, on-device "knowledge spaces" app. Users dump messy fragments (notes, URLs, PDFs, DOCX/XLSX/CSV, screenshots). Tangle extracts text, embeds it, **auto-groups** items into *Spaces*, explains every grouping, answers questions per Space, and suggests quick actions. Nothing leaves the device unless the user links a peer on their own LAN.

Targets: Android, iOS, Desktop (JVM), one Kotlin Multiplatform module (`shared`) + thin app shells (`androidApp`, `iosApp`, `desktopApp`).

## Features at a glance

| Feature | What the user sees | Main classes | Doc |
|---|---|---|---|
| Capture | Paste, share sheet, file picker, drag-drop, clipboard | `CaptureItemUseCase`, `AppViewModel`, `ShareIntentHandler` | [02](02-capture-and-processing.md) |
| Extraction | Text pulled from any format, URLs enriched | `ProcessItemUseCase`, `ContentExtractorFactory`, `WebLinkExtractor` | [02](02-capture-and-processing.md) |
| Auto-clustering | Items land in Spaces automatically | `ClusterItemUseCase` | [03](03-clustering-and-explainability.md) |
| "Why this Space?" | Sheet with score + matched signals | `ClusterExplanation`, `ClusterExplainViewModel` | [03](03-clustering-and-explainability.md) |
| Manual override | Move / split / unsort | `OverrideClusterUseCase` | [03](03-clustering-and-explainability.md) |
| On-device AI | 3 local models, optional peer AI *(WIP)* | `CompositeInferenceClient`, `*InferenceClient` | [04](04-ai-inference-and-tools.md) |
| Scoped chat | Ask a Space (or everything) | `ScopedChatUseCase`, `AnswerFromContextToolImpl` | [05](05-retrieval-chat-search-actions.md) |
| Search & spotlight | Lexical search, "priority" cards | `FullDatabaseSearchMatcher`, `PrioritySpotlightRanker` | [05](05-retrieval-chat-search-actions.md) |
| Smart actions | Copy PNR, sum expenses, open link | `SuggestSpaceActionsToolImpl` | [05](05-retrieval-chat-search-actions.md) |
| Peer mesh *(WIP)* | Local Wi-Fi sync between devices *(hidden in UI)* | `TanglePeerServer`, `PeerSyncEngine`, `PeerNetworkController` | [06](06-persistence-and-sync.md) |

## End-to-end flow

```mermaid
flowchart LR
    U[User input] --> CAP[CaptureItemUseCase<br/>save Item = PENDING]
    CAP --> SCH[ItemProcessingScheduler<br/>WorkManager on Android]
    SCH --> PROC[ProcessItemUseCase]
    PROC --> EXT[Extract text<br/>+ enrich URLs]
    EXT --> EMB[VectorEmbeddingClient]
    EMB --> CLU[ClusterItemUseCase]
    CLU --> DB[(Room: items, spaces,<br/>embeddings, chat)]
    DB -->|Flow| VM[ViewModels - MVI state]
    VM --> UI[Compose UI]
    UI -->|Intent| VM
    DB --> CHAT[ScopedChatUseCase<br/>hybrid RAG]
    CHAT --> UI
```

## Module map

```
shared/src/commonMain/kotlin/com/bhaskar/tangle
├─ domain/        pure business logic: model, repository (interfaces), usecase, tools, inference, network, search
├─ data/          implementations: persistence (Room), parsing, tools impl, network transports
├─ presentation/  Compose screens + ViewModels (MVI) per feature, theme, components
├─ navigation/    Navigation-3-style back stack
├─ di/            Koin modules (AppModule + platform modules)
└─ App.kt         root composable + Screen keys
shared/src/{android,ios,jvm}Main   expect/actual platform code
shared/src/commonTest              fakes + unit tests
```

## Key design bets (the "why")

| Bet | Reason |
|---|---|
| Deterministic first, LLM only when ambiguous | Small models are slow/flaky; code is fast and testable |
| Always have a fallback (hash embeddings, regex actions) | App works with **zero** downloaded models |
| Every AI decision is stored as a `ClusterExplanation` | Trust + debuggability |
| One shared codebase, `expect/actual` at the edges | Same behavior on 3 platforms, tests run on JVM |
