# 03 · Clustering & Explainability

*(Unfamiliar term? See the [Glossary](09-glossary.md).)*

`ClusterItemUseCase.execute(item, embedding)` decides which **Space** an item joins, or creates one.

## Decision cascade

```mermaid
flowchart TD
    A[Embedding] --> B[vectorStore.findSimilar<br/>topK=5, min threshold]
    B --> C{best score ><br/>high threshold?}
    C -- yes --> D[Join Space<br/>DETERMINISTIC_SIMILARITY]
    C -- no --> E{shared Entity with an<br/>item in a valid Space?}
    E -- yes --> D
    E -- no --> F{candidate Spaces<br/>exist?}
    F -- yes --> G[SuggestSpaceTool - LLM picks name or 'none']
    G -- match --> H[Join Space<br/>AGENT_JUDGMENT]
    G -- none --> I
    F -- no --> I[SummarizeSpaceTool names a new Space<br/>fallback: deriveSpaceName]
    I --> J[Create Space<br/>AGENT_JUDGMENT]
    D --> K[Persist item + explanation + embedding + space count]
    H --> K
    J --> K
```

| Embedding type | High (auto-join) | Min candidate |
|---|---|---|
| Neural (dim > 128) | `0.78` | `0.58` |
| Fallback hash (dim = 128) | `0.75` | `0.25` |

Thresholds differ because hash vectors have a very different score distribution. *(Older docs quote 0.35–0.60; the code values above win.)*

## Why this design

- **Cheap path first:** most items match deterministically → no LLM call, instant, reproducible.
- **LLM only for gray zone:** keeps latency/RAM low on phones.
- **Guards against bad AI output:** `isMeaningfulCategoryName` rejects empty/"unknown"/keyboard-mash/repeated names, so a hallucinated Space name can't pollute the list; `SuggestSpaceTool` is only offered *valid* candidate names and its answer must exactly match one.
- **Shared signals:** entity (≥4 chars, contains-match) and date overlap with existing items strengthen/justify matches.

## Explainability model

```mermaid
classDiagram
    class Item { spaceId; clusterExplanation }
    class ClusterExplanation { similarityScore; decisionMethod; matchedSignals }
    class MatchedSignal { label; detail }
    class DecisionMethod { DETERMINISTIC_SIMILARITY; AGENT_JUDGMENT; USER_MANUAL }
    Item --> ClusterExplanation
    ClusterExplanation --> MatchedSignal
    ClusterExplanation --> DecisionMethod
```

Typical signal labels: `Vector Match`, `Shared Entity`, `Shared Date`, `Agent Match`, `Created Space`, `Manual Override`, plus raw `Entity` / `Date`.
UI: `ExplainClusteringUseCase` → `ClusterExplainViewModel` → `ClusterExplainSheet` (+ `WovenProvenanceCanvas` visual).

> [!NOTE]
> **Hidden metadata trick:** per-item smart-action shortcuts are stored *inside* `matchedSignals` using reserved labels (`_shortcut_scanned`, `_shortcut_action`) via `Item.withPersistedShortcuts` / `persistedShortcuts`. `contentFingerprint()` (length + hash) means an item is scanned once and re-scanned only if text changes. UI must use `ClusterExplanation.visibleProvenanceSignals()` to hide them. Trade-off: avoids a DB migration, at the cost of overloading one field.

## Manual override

`OverrideClusterUseCase.execute(itemId, targetSpaceId)`: sets `DecisionMethod.USER_MANUAL`, keeps shortcut signals, **re-stores the embedding under the new Space**, recounts both old/new Spaces (`syncSpaceCount`) and marks the target `isUserCreated = true`. User intent is sticky: sync merge prefers manual decisions ([06](06-persistence-and-sync.md)); `InboxViewModel.isUserKeepSpace` protects them on re-cluster-all.

Related UI intents (`InboxIntent`): `MoveItem`, `SplitToNewSpace`, `ReclusterAll`, `CaptionItem`.

## How it works, in plain words

### 3-step routing cascade (`ClusterItemUseCase`)
- **What it does:** Groups a new item into an existing Space or creates a new one, using the cheapest reliable method first.
- **How it works:** (1) High vector similarity → join immediately; (2) Shared entity/date with a Space's items → join; (3) Otherwise ask `SuggestSpaceTool` (or `SummarizeSpaceTool` to name a new Space).
- **Why this approach:** Most items are obvious matches; skipping the LLM saves seconds of battery and latency.
- **Instead of…:** Asking the LLM on every single item, which is slow and noisy.

*Mini example (illustrative scores):* A hotel receipt scores `0.81` against *Kraków Trip* (`> 0.78`) → joins automatically with no AI call. A gym receipt scores `0.65` (gray zone `0.58..0.78`) → `SuggestSpaceTool` is asked → replies `none` → `SummarizeSpaceTool` creates *Fitness & Gym*.

### Why two threshold sets & `isMeaningfulCategoryName`
- **What it does:** Adjusts cutoffs for neural vs. fallback vectors, and blocks gibberish Space names.
- **How it works:** Neural embeddings (>128 dims) use `0.78`/`0.58`; 128-dim fallback hashes use `0.75`/`0.25`. `isMeaningfulCategoryName` rejects `"none"`, `"null"`, keyboard mashes (`"asdf"`), and repeated patterns.
- **Why this approach:** Hash vectors have lower raw cosine scores than neural vectors, and tiny local models sometimes echo garbage names.
- **Instead of…:** One fixed threshold and trusting every LLM string verbatim.

### Shared entity/date matching & hidden shortcut signals
- **What it does:** Uses concrete clues (dates, entities) to link items, and caches per-item smart actions without a DB migration.
- **How it works:** `extractSignalsFromText` pulls `Entity:`/`Date:` clues; `withPersistedShortcuts` stores scanned actions inside `matchedSignals` under `_shortcut_scanned` + `contentFingerprint()` (length + hash).
- **Why this approach:** Two items mentioning the same flight date or city belong together even if their wording differs; fingerprinting avoids re-running `ModelRole.ACTION` unless text changes.
- **Instead of…:** Pure vector matching (misses exact dates) or adding new SQLite columns for every metadata flag.

### Manual override (`OverrideClusterUseCase`)
- **What it does:** Moves an item to a Space you choose and makes that choice stick.
- **How it works:** Sets `DecisionMethod.USER_MANUAL`, re-stores the embedding under the new `SpaceId`, updates old/new Space counts, and marks `isUserCreated = true`.
- **Why this approach:** Re-clustering or LAN sync will never overwrite a Space you organized by hand.
- **Instead of…:** Just updating `spaceId` in Room, which would leave the vector index pointing at the old Space.

Tests: `ClusterItemUseCaseTest`, `OverrideClusterUseCaseTest`.

Next: [AI Inference & Tools →](04-ai-inference-and-tools.md)
