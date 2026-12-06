# 06 · Persistence & Peer Sync

*(Unfamiliar term? See the [Glossary](09-glossary.md).)*

## Persistence

```mermaid
erDiagram
    SPACE ||--o{ ITEM : contains
    ITEM ||--o| EMBEDDING : has
    SPACE ||--o{ CHAT_MESSAGE : "scoped chat"
    ITEM { string id PK
      string contentType
      string rawStoragePath
      string extractedText
      string extractionStatus
      long capturedAt
      string spaceId
      string decisionMethod
      float similarityScore
      string matchedSignalsJson }
```

| Piece | What | Why |
|---|---|---|
| `TangleDatabase` (Room KMP, version 2) | Entities: `ItemEntity`, `SpaceEntity`, `EmbeddingEntity`, `ChatMessageEntity`; DAOs per entity | One schema on all targets; `createTangleDatabase()` is `expect/actual` (`BundledSQLiteDriver`, desktop path `~/.tangle/tangle.db`) |
| `Room*Repository` | Map entity ⇄ domain model, expose `Flow` | Domain never sees Room; `observeAll()` flows drive UI reactively |
| `FloatArrayConverter` | Vector ⇄ blob | Embeddings stored in SQLite |
| `InMemoryVectorStoreRepository` | Hydrates all embeddings into a `Mutex`-guarded map, brute-force cosine in `findSimilar` / `findSimilarWithinSpace` | Personal-scale data (hundreds–thousands) → brute force is fast and has zero native-ANN dependency; swappable behind `VectorStoreRepository` |
| `matchedSignalsJson` | Signals serialized in one column | Simplicity in v1 (no join table); see hidden-shortcut note in [03](03-clustering-and-explainability.md) |

Domain contracts: `ItemRepository`, `SpaceRepository`, `ChatRepository`, `VectorStoreRepository`.

## Peer mesh (LAN, no cloud) — WIP

> [!WARNING]
> **WIP:** Peer Mesh is currently a work in progress and its top-bar UI launcher button is hidden behind `PeerNetworkConstants.SHOW_PEER_MESH_UI = false`. The underlying server, sync engine, and `PeerMeshSheet` remain in the codebase.

Every device can be **server and client**. `TanglePeerServer` (Ktor CIO, port `8462`, in `commonMain`) exposes routes defined in `PeerNetworkConstants`:

| Route group | Purpose |
|---|---|
| `ROUTE_PEER_INFO`, `ROUTE_HEALTH` | Handshake: device name/platform, counts, `isHostingAi` |
| `ROUTE_AI_GENERATE`, `ROUTE_AI_EMBED` (+ legacy aliases) | Lend this device's models |
| `ROUTE_SYNC_SNAPSHOT`, `ROUTE_SYNC_MERGE`, `ROUTE_SYNC_FILE` | State sync + binary file pull |

```mermaid
sequenceDiagram
    participant A as Device A (PeerNetworkController)
    participant B as Device B (TanglePeerServer)
    A->>B: GET peer/info (connectToPeer)
    A->>B: GET sync/snapshot
    A->>A: PeerSyncEngine.mergeSnapshot(remote)
    A->>B: POST sync/merge (local snapshot)
    A->>B: GET sync/file/{name} for missing media
```

| Class | Role |
|---|---|
| `PeerNetworkController` | UI-facing state: coupled `setPeerSyncEnabled` (local server + auto-sync), start/stop server, connect, `syncWithConnectedPeer`, `triggerAutoSyncIfEnabled`, `scanForNearbyPeers` (private `/24` scan, bounded concurrency, short timeout) |
| `PeerSyncEngine` | `buildLocalSnapshot` / `mergeSnapshot`; syncs Spaces, Items, embeddings, chat; pulls missing files into shared storage |
| `PeerNetworkTransport` / `KtorPeerNetworkTransport` | Interface + Ktor impl, so the engine is testable |
| `PeerServerBridge` | Lets DI/UI control the server without depending on its concrete class |

### Merge rules (`selectBetterItemVersion`)

Deterministic, idempotent tie-breaking, in order: better extraction status (`SUCCESS > PENDING > FAILED`) → `USER_MANUAL` decision wins → assigned beats unassigned → newer `capturedAt`. Spaces dedupe by normalized name and preserve `isUserCreated`.
*Why:* repeat syncs converge to the same state, and a user's manual choice is never overwritten by an AI guess.

> [!NOTE]
> No auth/encryption on the LAN server: it assumes a trusted local network. Treat this as a known limitation before exposing it more widely.

## How it works, in plain words

### In-memory brute-force vector search (`InMemoryVectorStoreRepository`)
- **What it does:** Finds the most similar items in milliseconds without a native vector database.
- **How it works:** Hydrates all `EmbeddingEntity` rows from Room into a `Mutex`-guarded map and computes cosine similarity across them in `findSimilar` / `findSimilarWithinSpace`.
- **Why this approach:** Personal workspaces hold hundreds to a few thousand items—scanning a few thousand floats in RAM takes <1ms and needs zero C++ ANN libraries.
- **Instead of…:** Bundling FAISS/HNSW native binaries per OS; if scale ever grows, it's swappable behind `VectorStoreRepository`.

### Snapshots & merge rules (`PeerSyncEngine.selectBetterItemVersion`)
- **What it does:** Syncs two devices over Wi-Fi without conflicts or duplicates.
- **How it works:** Devices exchange full snapshots (`buildLocalSnapshot` / `mergeSnapshot`). For each matching item, `selectBetterItemVersion` picks: `SUCCESS > PENDING > FAILED` → `USER_MANUAL` wins → assigned Space beats unassigned → newer `capturedAt`.
- **Why this approach:** State-based snapshots are idempotent—syncing twice produces the exact same result, even after offline edits.
- **Instead of…:** An operation log (CRDT/event-sourcing), which is much harder to debug and migrate.

*Mini example:* Phone has an item as `FAILED` (offline OCR failed); Laptop synced it, ran OCR (`SUCCESS`), and you moved it to *Taxes* (`USER_MANUAL`). On next sync, both devices converge on Laptop's `SUCCESS` + *Taxes* version.

### Subnet auto-discovery (`PeerNetworkController.scanForNearbyPeers`)
- **What it does:** Finds other Tangle devices on your Wi-Fi with one tap.
- **How it works:** Reads the local `/24` subnet prefix and probes port `8462` with bounded concurrency and a short timeout.
- **Why this approach:** Works on any home/office Wi-Fi without needing mDNS/Bonjour permissions across Android, iOS, and Desktop.
- **Instead of…:** Requiring users to type IP addresses by hand every time.

Tests: `PeerSyncAndMeshTest`, `LanCompositeInferenceTest`.

Next: [Presentation & Navigation →](07-presentation-and-navigation.md)
