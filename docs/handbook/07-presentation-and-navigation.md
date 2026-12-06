# 07 · Presentation & Navigation

*(Unfamiliar term? See the [Glossary](09-glossary.md).)*

## Screens and ViewModels

```mermaid
flowchart LR
    App[App.kt<br/>TangleTheme + Scaffold] --> NH[AppNavHost / NavDisplay]
    NH --> Inbox[InboxScreen]
    NH --> Spaces[SpacesScreen]
    NH --> Search[SearchScreen]
    NH --> SD[SpaceDetailScreen]
    NH --> Chat[ChatScreen]
    App --> Overlays["AppGlobalOverlays<br/>(ClusterExplainSheet, ModelSettingsSheet, PeerMeshSheet [WIP])"]
```

`MediaPreviewSheet` (also wrapped by `MediaPreviewDialog`) is opened directly from feature screens (`Inbox`, `SpaceDetail`, `Chat`).

| Feature package | ViewModel | Responsibility |
|---|---|---|
| `app` | `AppViewModel` | Cross-cutting: navigation (`TopLevelBackStack<Screen>` via `AppState.backStack` and `NavigateTopLevel`/`NavigateTo`/`NavigateBack`), model download/backends & custom URLs, peer mesh sheet & drafts *(WIP, hidden via `PeerNetworkConstants.SHOW_PEER_MESH_UI`)*, file/clipboard ingestion (`IngestPickedFiles`, `handleClipboardShortcutPaste`), toasts, `explainingItemId` |
| `inbox` | `InboxViewModel` | Observe items+spaces, filters, add note, seed demo data, `ReclusterAll`, caption/move/split/delete |
| `spaces` | `SpacesViewModel`, `SpaceDetailViewModel` | Space grid; per-Space items, shortcuts (`mergeSpaceItemShortcuts`), move/unsort/split via `OverrideClusterUseCase` |
| `search` | `SearchViewModel` | Query → `FullDatabaseSearchMatcher`; emits `SearchEffect` |
| `chat` | `ChatViewModel(spaceId)` | `ScopedChatUseCase`, persisted history, citations |
| `clusterexplain` | `ClusterExplainViewModel(itemId)` | Loads `ClusterExplanation` for the sheet |

Each feature = `XState` / `XIntent` / `XViewModel` / `XScreen` (MVI, see [01](01-architecture-principles.md)). Screens are stateless: they render state and emit intents. UI drafts and modal states (composer text/mode, rename/merge/move/caption/delete dialogs, preview target IDs) live inside each feature's `*State` and update via `*Intent` rather than local Compose `remember` state. Heavy work uses `Dispatchers.IO/Default` inside use cases, not in composables.

### Why the shared `AppViewModel`
Top-level concerns (navigation stack, models, mesh, ingestion) outlive any single screen and are reachable from the status pill and dock everywhere.

## Navigation (`navigation/NavigationCore.kt`)

Custom Navigation-3-style implementation (portable across KMP targets):

| Piece | Role |
|---|---|
| `Screen` (sealed, in `App.kt`) | Type-safe destinations: `Inbox`, `Spaces`, `Search`, `SpaceDetail(spaceId)`, `Chat(spaceId, initialQuery)` |
| `TopLevelBackStack` | Pure Kotlin (`LinkedHashMap<T, MutableList<T>>` + immutable `backStack: List<T>`), owned by `AppViewModel` and exposed via `AppState.backStack`. Maintains separate stacks per top-level tab (`addTopLevel`), supports `add`, `removeLast`, `canGoBack` |
| `NavDisplay` / `NavEntry` / `EntryProviderBuilder` / `NavDisplayTransitions` | Renders active key inside `AnimatedContent` with `transitionSpec`, `popTransitionSpec`, per-entry `metadata` transition overrides (horizontal tab slide for `Inbox`/`Search`/`Spaces`; vertical sheet popup/popdown for `SpaceDetail` and `Chat`), `rememberSaveableStateHolder` with delayed cleanup of popped keys, and system Back handling |
| `NavigationCore.{android,ios,jvm}` | Platform `PlatformBackHandler` |

*Why:* back stack is plain observable state → trivially unit-tested (`TopLevelBackStackTest`), no dependency on a platform navigator. Only `Inbox`, `Spaces`, and `Search` are top-level tabs showing the responsive `TangleDock`; global `Chat` (`Screen.Chat(SpaceId(GLOBAL_SPACE_ID))`) opens on top via `AppIntent.NavigateTo` with the vertical sheet transition.

## Design system

| File | Content |
|---|---|
| `theme/TangleTheme`, `TangleColors`, `TangleTypography`, `TangleDimens`, `TangleAnimation` | Single source of tokens: bundled static fonts in `TangleTypographyTokens` (`Hanken Grotesk` for UI/display/numerals, `Geist Mono` for diagnostics/metadata), `SpacePigment` per-Space color accents, spacing, motion |
| `components/*` | Reusable UI: `FragmentCard`, `SpaceTile`, `Composer`, `AskBar`, `TangleDock`, `ShortcutTicket`, `SortingStrip`, dotted-matrix visuals (`DotField`, `DotMeter`, `DotPulse`), `TangleToast` |
| `preview/MediaPreviewDialog` | `MediaPreviewSheet` / `MediaPreviewDialog` with chunked `LazyColumn` rendering (`splitIntoDisplayChunks`) for texts >4k chars and capped `ReadOnlyTablePreview` (60 rows) for spreadsheets |
| `util/ClipboardPasteHandler`, `ClipboardUtil` | `expect/actual` paste/clipboard |

Full visual spec: `../ai/design-system.md`.

## How it works, in plain words

### State / Intent / Effect in action
- **What it does:** Keeps UI interactions predictable from tap to database update.
- **How it works (mini example — tapping "Move" in Inbox):** `InboxScreen` calls `handleIntent(InboxIntent.MoveItem(id, spaceId))` → `InboxViewModel` runs `OverrideClusterUseCase` → Room updates → `observeAll()` `Flow` emits → `InboxState` updates → UI re-renders. (`SearchViewModel` also emits one-shot `SearchEffect`s.)
- **Why this approach:** Screens never mutate data directly and can't get out of sync with Room.
- **Instead of…:** Updating a local `mutableStateListOf` in the composable and hoping it matches the DB.

### `TopLevelBackStack` per-tab stacks
- **What it does:** Remembers where you were inside each bottom-bar tab when you switch tabs.
- **How it works:** Keeps a separate plain Kotlin `MutableList` stack per top-level tab (`Inbox`, `Spaces`, `Search`) inside `AppViewModel`, and publishes an immutable `AppState.backStack: List<Screen>` to `NavDisplay`.
- **Why this approach:** Pure Kotlin observable state—works identically on Android, iOS, and Desktop, and is unit-tested in `TopLevelBackStackTest`.
- **Instead of…:** Platform-specific navigation controllers that behave differently on iOS/Desktop.

### Shared `AppViewModel`
- **What it does:** Owns app-wide state that doesn't belong to a single screen.
- **How it works:** Holds the navigation back stack, model downloads/backends, peer mesh sheet *(WIP, hidden via `PeerNetworkConstants.SHOW_PEER_MESH_UI`)*, file/clipboard ingestion (`IngestPickedFiles`, `handleClipboardShortcutPaste`), toasts, and `explainingItemId`.
- **Why this approach:** You can navigate, open the Models sheet, or paste a screenshot from *any* screen without duplicating state in 5 ViewModels.
- **Instead of…:** Passing callbacks through every screen or duplicating controllers.

Entry points per platform: `androidApp/MainActivity` (+ `TangleApplication` starts Koin, `ShareIntentHandler` for share sheet), `desktopApp/main.kt`, `iosApp` + `MainViewController`.

Next: [Testing & Quality →](08-testing-and-quality.md)
