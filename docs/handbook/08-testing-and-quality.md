# 08 · Testing, Quality & Build

*(Unfamiliar term? See the [Glossary](09-glossary.md).)*

## TDD approach

Red → green → refactor, enabled by the architecture:

```mermaid
flowchart LR
    W[Write failing test<br/>in commonTest] --> F[Use fakes for repos/tools/inference]
    F --> I[Implement in domain/data]
    I --> G[Green on JVM, no emulator]
    G --> R[Refactor safely]
```

| Technique | Where |
|---|---|
| Hand-written fakes (no mocking lib) | `commonTest/.../domain/fakes`: `FakeItemRepository`, `FakeSpaceRepository`, `FakeVectorStoreRepository`, `FakeSuggestSpaceTool`, `FakeAnswerFromContextTool` |
| Pure-logic objects | `HybridRetrievalDefaults`, `FullDatabaseSearchMatcher`, `DocumentPreviewParser`, parsers: tested with plain inputs |
| Tool parsers tested against messy model output | `AgentToolsValidationTest` |
| DI wiring check | `AppModuleToolsTest` |

## Test map

| Area | Tests |
|---|---|
| Capture / pipeline | `CaptureItemUseCaseTest`, `ProcessItemPipelineTest` |
| Clustering | `ClusterItemUseCaseTest`, `OverrideClusterUseCaseTest` |
| Chat / retrieval | `ScopedChatUseCaseTest` |
| Inference & peers | `InferenceCascadeTest`, `LanCompositeInferenceTest`, `PeerSyncAndMeshTest` |
| Search / spotlight / clipboard | `SpotlightAndClipboardTest`, `PrioritySpotlightAndClipboardTest` |
| Parsing | `DocumentPreviewParserTest` |
| Navigation | `TopLevelBackStackTest` |
| Platform smoke | `SharedLogicDesktopTest`, `SharedLogicAndroidHostTest`, `SharedLogicIOSTest` |

## AI quality eval loop

Unit tests prove code; the **eval harness** measures AI quality. Lives in `shared/src/jvmTest/.../eval` (`EvalHarnessRunner`, `EvalHarnessTest`, `EvalMetrics`, `EvalModels`, `LoggingInferenceClient`). Results are recorded in `../ai/eval` (`baseline.md`, `ledger.md`, `runs/`). Rule: no AI-behavior change is "accepted" without numbers in the ledger. Process details: `docs/ai/ai-quality-eval-loop-plan.md`.

## Build & modules

| Module | Purpose |
|---|---|
| `shared` | KMP library: all logic + UI (targets: Android, iOS arm64/simulator, JVM) |
| `androidApp` | Android shell |
| `desktopApp` | JVM Compose shell |
| `iosApp` | Xcode project; links `shared` + `CLiteRTLM.xcframework` (`:shared:downloadLiteRtLmFramework` — see [iOS LiteRT-LM setup](../architecture/ios-litertlm-gradle-setup.md)) |

Stack (see `../../gradle/libs.versions.toml`): Kotlin, Compose Multiplatform, Room KMP, Koin, Ktor, Ksoup, kotlinx (coroutines/serialization/datetime), LiteRT-LM, WorkManager, FileKit.

```bash
./gradlew :shared:jvmTest            # fast unit + eval tests
./gradlew :desktopApp:run            # run desktop
./gradlew :androidApp:assembleDebug  # build Android
```

## How it works, in plain words

### Fakes over mocking libraries
- **What it does:** Tests real use-case logic in milliseconds without a database, network, or emulator.
- **How it works:** `commonTest/.../domain/fakes` provides small in-memory implementations (`FakeItemRepository`, `FakeVectorStoreRepository`, `FakeSuggestSpaceTool`, etc.) that behave like the real contracts.
- **Why this approach:** Works in Kotlin Multiplatform `commonTest` (where JVM-only mocking libraries like Mockito don't run) and breaks loudly if an interface changes.
- **Instead of…:** Reflection-based mocks that silently return `null` and hide real integration bugs.

### Eval harness vs. unit tests
- **What it does:** Measures whether AI *quality* actually improved, not just whether the code compiles.
- **How it works:** `EvalHarnessRunner` / `EvalHarnessTest` runs real prompts against a golden set, scores them with `EvalMetrics`, and logs results in `../ai/eval/ledger.md`.
- **Why this approach:** Unit tests prove `parseActionLines` handles `A | B | C`, but only an eval run proves a prompt change makes Gemma 4 pick the right Space more often.
- **Instead of…:** Guessing from 2 manual examples whether a prompt tweak helped.

## Quality checklist for a change

- [ ] Logic in `domain` behind an interface; platform bits in `expect/actual`
- [ ] Test written first, fakes reused
- [ ] AI feature has a deterministic fallback
- [ ] Decision recorded in `ClusterExplanation` if it affects grouping
- [ ] Handbook doc updated (class names, not line numbers)

Next: [Glossary →](09-glossary.md)
