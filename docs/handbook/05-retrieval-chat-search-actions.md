# 05 · Retrieval, Chat, Search & Actions

*(Unfamiliar term? See the [Glossary](09-glossary.md).)*

Four ways users get value *out* of stored items.

## 1. Scoped chat (hybrid RAG): `ScopedChatUseCase.execute`

```mermaid
flowchart TD
    Q[Question] --> QE[Embed as SEARCH_QUERY]
    Q --> LEX[Lexical: computeKeywordScore + BM25]
    QE --> VEC[Vector: findSimilarWithinSpace<br/>or findSimilar for global chat]
    VEC --> FUSE[Fuse: 0.6 vector + 0.4 keyword<br/>+ small RRF bonus]
    LEX --> FUSE
    FUSE --> TOP[Top items]
    TOP --> TOOL[AnswerFromContextTool<br/>salient chunks + history]
    TOOL --> ANS[Answer + cited items]
```

| Piece | Detail | Why |
|---|---|---|
| Scope | `spaceId` = a Space, or `GLOBAL_SPACE_ID` = all items | One code path for both chats |
| `HybridRetrievalDefaults` | `VECTOR_WEIGHT 0.6`, `KEYWORD_WEIGHT 0.4`, BM25 (`k1 1.5`, `b 0.75`), `RRF_K 60`, own tokenizer + stopwords | Exact identifiers (PNR, amounts, dates) must outrank "semantically similar" notes. Digits/long tokens are weighted higher |
| Whole-token matching | `"in"` never matches inside `"invoice"` | Avoids false positives |
| No embedding available | Falls back to lexical only | Still answers offline/without models |
| Broad question handling | `isBroadOverviewQuestion` → more context | "What's in this Space?" needs breadth, not top-1 |
| `ChatViewModel` | Persists history (`ChatRepository`/`RoomChatRepository`), passes recent history, `matchCitedItems` links answer → source items | Multi-turn memory + verifiable answers |

## 2. Full-database search: `FullDatabaseSearchMatcher.match(item, space, query)`

Pure lexical, no model. Searches 6 fields (title/filename, caption, extracted text, Space name, content type, signals).
Hard relevance gate (zero token matches → `null`), then tiers: metadata phrase **100** → content phrase **80** → all tokens (AND) **60** → prefix **30**. Returns `SearchMatchResult` with a highlight snippet.
*Why:* instant, deterministic, explainable, no index dependency. `SearchViewModel` (+ `SearchTypeFilter`) drives `SearchScreen`; `ItemRepository.searchDatabase` is the data hook.

## 3. Priority spotlight: `PrioritySpotlightRanker.rank`

Scores items that look time-sensitive/actionable (PNR/booking codes, currency, dates, URLs via regexes), returns top 4 `PriorityItem(score, reasonLabel, primaryAction)`. Powers the Inbox "spotlight" cards. *Why:* surfaces what matters without any LLM call.

## 4. Smart actions

| Level | Source | Class |
|---|---|---|
| Item shortcuts | Scanned once at clustering, stored in signals | `ClusterItemUseCase` → `withPersistedShortcuts` |
| Space shortcuts | Merged from item shortcuts | `SpaceDetailViewModel.mergeSpaceItemShortcuts`, `SuggestSpaceActionsToolImpl` |

Action types (`SpaceActionType`): `COPY_VALUE`, `SUM_EXPENSES`, `REMINDER`, `OPEN_LINK`, `SUMMARY_NOTE` (max 3/space, `InferenceConstants.MAX_ACTIONS_PER_SPACE`). Model output first (`ModelRole.ACTION`), deterministic extraction (currency sum, dates, codes, link classification via `classifyUrlAction`) as fallback. UI: `ShortcutTicket` chips.

## How it works, in plain words

### Hybrid scoring, BM25 & rank fusion (`HybridRetrievalDefaults`)
- **What it does:** Combines "similar meaning" search with "exact word" search so neither misses what you meant.
- **How it works:** `ScopedChatUseCase` blends `0.6` vector similarity + `0.4` keyword/BM25 score, plus a small RRF (rank fusion) bonus; digits and long words get extra weight, and `tokenize` matches whole words.
- **Why this approach:** Embeddings understand *synonyms* ("lodging" ≈ "hotel"), while BM25 catches *exact codes* like PNR `LO384` that embeddings blur together. Whole-token matching stops `"in"` from matching `"invoice"`.
- **Instead of…:** Vector-only search (misses exact IDs) or keyword-only search (misses paraphrases).

### Search tiers (`FullDatabaseSearchMatcher`) & spotlight (`PrioritySpotlightRanker`)
- **What it does:** Gives instant, zero-AI search and highlights urgent items at the top of Inbox.
- **How it works:** `FullDatabaseSearchMatcher.match` rejects zero-token matches, then scores: metadata phrase (**100**) → content phrase (**80**) → all tokens (**60**) → prefix (**30**). `PrioritySpotlightRanker.rank` scores PNRs, currency, dates, and URLs to return the top 4 `PriorityItem`s.
- **Why this approach:** Fast, deterministic, and works offline without loading any model.
- **Instead of…:** Running an LLM over the whole database on every keystroke.

### Smart action fallbacks (`SuggestSpaceActionsToolImpl`)
- **What it does:** Extracts one-tap chips (Copy PNR, Sum Expenses, Open Link) even if the Action LLM isn't downloaded.
- **How it works:** Tries `ModelRole.ACTION` first; if empty or unparseable, `extractDeterministicFallbackActions` scans for currency totals, dates, booking codes, and URLs (`classifyUrlAction`).
- **Why this approach:** Guarantees useful shortcuts on every device, with or without downloaded weights.
- **Instead of…:** Showing an empty Space header whenever the 270M model is missing.

Tests: `ScopedChatUseCaseTest`, `PrioritySpotlightAndClipboardTest`, `SpotlightAndClipboardTest`, `AgentToolsValidationTest`.

Next: [Persistence & Peer Sync →](06-persistence-and-sync.md)
