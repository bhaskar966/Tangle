# 01 · Architecture & Principles

*(Unfamiliar term? See the [Glossary](09-glossary.md).)*

## Layers (Clean Architecture)

```mermaid
flowchart TD
    P[presentation<br/>Compose + ViewModels] --> D[domain<br/>models, use cases, interfaces]
    DA[data<br/>Room, parsers, tool impls, Ktor] --> D
    PL[platform actuals<br/>androidMain / iosMain / jvmMain] --> D
    DI[di - Koin] -.wires.-> P
    DI -.wires.-> DA
    DI -.wires.-> PL
```

**Dependency rule:** arrows point *inward* to `domain`. `domain` defines interfaces (`ItemRepository`, `SpaceRepository`, `VectorStoreRepository`, `InferenceClient`, `AgentTool`); `data`/platform implement them (`RoomItemRepository`, `InMemoryVectorStoreRepository`, `AndroidInferenceClient`, `SuggestSpaceToolImpl`).

| Layer | Holds | Must not know |
|---|---|---|
| `domain/model` | `Item`, `Space`, `ClusterExplanation`, `DecisionMethod`, value classes `ItemId`/`SpaceId` | Room, Compose, Ktor |
| `domain/usecase` | `Capture…`, `Process…`, `Cluster…`, `Override…`, `ScopedChat…`, `ExplainClustering…` | UI |
| `data` | Entities/DAOs, mappers, parsers, tool impls | ViewModels |
| `presentation` | `*State`, `*Intent`, `*ViewModel`, `*Screen` | DAOs, models' storage form |

> [!WARNING]
> **Known pragmatic deviations** (don't copy them into new code): `ProcessItemUseCase` imports `data.parsing` types; `PeerSyncEngine` uses `ChatDao`; `PeerNetworkController` and the Composite clients build Ktor clients (`createLanHttpClient`). Fix path: hide them behind interfaces like `PeerNetworkTransport` already does.

## MVI in the presentation layer

One-way loop per feature: **Intent → ViewModel → State → UI**.

```mermaid
flowchart LR
    UI -- "handleIntent(Intent)" --> VM
    VM -- "StateFlow&lt;State&gt;" --> UI
    VM -- "SharedFlow&lt;Effect&gt; (one-shot)" --> UI
    VM --> UC[Use cases / repos]
```

- `XxxIntent` = sealed interface of everything the user can do (`InboxIntent.MoveItem`, …).
- `XxxState` = immutable data class (derived fields like `filteredItems`, `failedCount`).
- `XxxEffect` = one-shot events (only `SearchEffect` today).
- Why: state is a single snapshot → trivial to unit test, no hidden UI state, survives recomposition and platform differences.

## SOLID, as practiced here

| Principle | Example in code |
|---|---|
| **S**ingle responsibility | Each use case does one thing: `CaptureItemUseCase` only saves a PENDING item; extraction/clustering are separate |
| **O**pen/closed | New AI capability = new `AgentTool<I,O>` impl; no change to inference clients |
| **L**iskov | `CompositeInferenceClient` is usable anywhere an `InferenceClient` is, same for fakes in tests |
| **I**nterface segregation | `InferenceClient` (generate + evict) vs `OnDeviceInferenceClient` (adds backend/role/`runTask`) vs `VectorEmbeddingClient` |
| **D**ependency inversion | Use cases take interfaces via constructor; Koin picks implementations |

## Coupling & cohesion

- **High cohesion:** feature-packaged presentation (`inbox/`, `chat/`, `spaces/`…); retrieval math lives together in `HybridRetrievalDefaults`; shortcut encoding lives with `Item` extensions.
- **Low coupling:** use cases never see a DAO; ViewModels never see a model file; platform differences hide behind `expect fun` (`createTangleDatabase`, `getModelDownloader`, `createContentExtractorFactory`, `getVectorEmbeddingClient`, `loadMediaPreview`).
- **Composition over inheritance:** `CompositeInferenceClient` *wraps* a local client and adds peer routing; the only inheritance is the shared helper `BaseOnDeviceInferenceClient`.

## Kotlin Multiplatform strategy

| Concern | Common | Platform actual |
|---|---|---|
| DB | Room KMP, `TangleDatabase`, DAOs | `DatabaseFactory.{android,ios,jvm}` (`BundledSQLiteDriver`) |
| LLM runtime | `OnDeviceInferenceClient` contract | `AndroidInferenceClient`, `IosInferenceClient` (C-interop), `DesktopInferenceClient` |
| Extraction | `ContentExtractor` | PDF/OCR/DOCX per OS (PDFBox, ML Kit, PDFKit, Vision) |
| Background | `ItemProcessingScheduler` | `WorkManagerScheduler` + `ItemProcessingWorker` (Android) |
| Time/clipboard/device | small `expect`s | per-OS |

Rule of thumb: **maximize `commonMain`; `expect/actual` only for what truly differs.** Tests then run on JVM with no emulator.

## Dependency Injection (Koin)

`di/AppModule.kt` is the composition root; `PlatformModule` (expect/actual) supplies platform bits.
- `single` for stateful/expensive: DB, `InMemoryVectorStoreRepository`, `ProcessItemUseCase` (owns the queue), `CompositeInferenceClient`, peer controllers.
- `factory` for stateless use cases (`ClusterItemUseCase`, `ScopedChatUseCase`).
- `viewModel { (spaceId) -> … }` for parameterized ViewModels.
- Tools use **named qualifiers** (`named("suggestSpace")`, …) because Koin loses generic type info (`AgentTool<A,B>` erasure).

## TDD & testability

Design choices that make tests cheap: constructor injection, interfaces for all I/O, hand-written fakes (`FakeItemRepository`, `FakeVectorStoreRepository`, `FakeSuggestSpaceTool`…), pure `object`s for math/parsing (`HybridRetrievalDefaults`, `FullDatabaseSearchMatcher`). Details in [08](08-testing-and-quality.md).

## How this makes the project scale

| Pressure | Mitigation |
|---|---|
| New platform | Implement the `actual`s; domain/UI untouched |
| New AI skill | Add an `AgentTool` + prompt + deterministic parser |
| Swap model/runtime | Only inference clients change |
| Bigger team | Features are folders; layers have clear ownership |
| Regressions | Domain logic tested on JVM in seconds |

## How it works, in plain words

### MVI loop (`Intent` → `ViewModel` → `State` → UI)
- **What it does:** Keeps every screen predictable by forcing all changes through one loop.
- **How it works:** UI calls `handleIntent(intent)` (e.g., `InboxIntent.MoveItem`); the ViewModel updates a single `StateFlow<State>` snapshot; Compose re-renders.
- **Why this approach:** No scattered booleans or out-of-sync UI flags; tests just send an intent and assert the new state.
- **Instead of…:** Two-way callbacks or mutable fields on screens, which cause stale state across recompositions.

### Dependency rule & interfaces for everything
- **What it does:** Keeps core business rules independent of databases, UI, and OS APIs.
- **How it works:** `domain` defines interfaces (`ItemRepository`, `InferenceClient`, `AgentTool`); `data` and platform modules implement them and Koin wires them together.
- **Why this approach:** You can swap SQLite, a network call, or an AI model without touching a single use case.
- **Instead of…:** Calling Room DAOs or Ktor directly from use cases, which locks tests to a real database or device.

### `expect/actual` (Kotlin Multiplatform)
- **What it does:** Lets shared code call OS-specific features without `if (isAndroid)` branches.
- **How it works:** `commonMain` declares `expect fun createTangleDatabase()`; `androidMain`, `iosMain`, and `jvmMain` each provide `actual fun`.
- **Why this approach:** Keeps 90%+ of code shared and testable on JVM while still using native PDF, OCR, and SQLite drivers.
- **Instead of…:** Duplicating the app per platform or stuffing reflection/runtime checks into shared code.

### Named Koin qualifiers (`named("suggestSpace")`)
- **What it does:** Lets Koin tell apart multiple implementations of the same generic interface.
- **How it works:** All 4 AI tools implement `AgentTool<Input, Output>`; `AppModule` registers each with `named("suggestSpace")`, `named("summarizeSpace")`, etc.
- **Why this approach:** On the JVM, generic types are erased at runtime, so Koin would otherwise see four identical `AgentTool` bindings and collide.
- **Instead of…:** Creating four separate marker interfaces that add boilerplate without changing behavior.

Next: [Capture & Processing →](02-capture-and-processing.md)
