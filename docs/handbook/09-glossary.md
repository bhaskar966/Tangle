# 09 · Glossary

Plain-English definitions for technical terms used across the handbook.

| Term | Plain-English meaning | Where it's used |
|---|---|---|
| **Item** | Any single thing the user saves: a note, link, PDF, image, or spreadsheet. | [02](02-capture-and-processing.md), [03](03-clustering-and-explainability.md) |
| **Space** | A folder-like group of related Items (e.g., *Kraków Trip*). | [03](03-clustering-and-explainability.md), [05](05-retrieval-chat-search-actions.md) |
| **Embedding** | A list of numbers that acts like a "fingerprint of meaning" for a piece of text. | [02](02-capture-and-processing.md), [04](04-ai-inference-and-tools.md) |
| **Vector / Cosine similarity** | A 0-to-1 score of how close two meaning fingerprints are (1 = identical topic). | [03](03-clustering-and-explainability.md), [05](05-retrieval-chat-search-actions.md) |
| **Threshold** | A cutoff score that decides whether to auto-match, ask the AI, or start a new Space. | [03](03-clustering-and-explainability.md) |
| **LLM** | Large Language Model—an AI that reads and writes text. | [04](04-ai-inference-and-tools.md) |
| **On-device model** | An AI model file (`.litertlm`) stored and run directly on your phone or laptop. | [04](04-ai-inference-and-tools.md) |
| **Model role** | Which job a model does: `EMBEDDING` (fingerprints), `REASONING` (thinking/chat), `ACTION` (quick shortcuts). | [04](04-ai-inference-and-tools.md) |
| **RAM residency / eviction** | Keeping only one AI model loaded in memory at a time, unloading ("evicting") the old one before loading the next. | [04](04-ai-inference-and-tools.md) |
| **Deterministic** | Always produces the exact same output for the same input (normal code, no randomness). | [03](03-clustering-and-explainability.md), [04](04-ai-inference-and-tools.md) |
| **Fallback** | A simpler, code-only backup path that runs when an AI model isn't downloaded or fails. | [02](02-capture-and-processing.md), [04](04-ai-inference-and-tools.md) |
| **RAG** | Retrieval-Augmented Generation: find the most relevant saved notes first, then hand them to the AI to answer a question. | [05](05-retrieval-chat-search-actions.md) |
| **BM25** | A classic keyword-scoring formula that rewards rare, exact words (like booking codes) over common words. | [05](05-retrieval-chat-search-actions.md) |
| **RRF (Reciprocal Rank Fusion)** | A simple way to combine two ranked lists (meaning-based + keyword-based) into one fair ranking. | [05](05-retrieval-chat-search-actions.md) |
| **Hybrid search** | Combining meaning-based (vector) search with exact-word (keyword/BM25) search. | [05](05-retrieval-chat-search-actions.md) |
| **MVI** | Model-View-Intent: UI sends `Intent`s, ViewModel updates `State`, UI renders `State`. | [01](01-architecture-principles.md), [07](07-presentation-and-navigation.md) |
| **Intent / State / Effect** | `Intent` = user action; `State` = current screen snapshot; `Effect` = one-time event (e.g., navigation/toast). | [01](01-architecture-principles.md), [07](07-presentation-and-navigation.md) |
| **Use case** | A single, focused business action (e.g., `CaptureItemUseCase`, `ClusterItemUseCase`). | [01](01-architecture-principles.md) |
| **Repository** | An interface that hides where data lives (SQLite, memory, network) from the rest of the app. | [01](01-architecture-principles.md), [06](06-persistence-and-sync.md) |
| **`expect/actual`** | Kotlin Multiplatform's way to declare a function in shared code and implement it differently per OS. | [01](01-architecture-principles.md) |
| **Koin / DI** | Dependency Injection: a central wiring file (`AppModule`) that builds and hands out classes automatically. | [01](01-architecture-principles.md) |
| **Mutex** | A lock that ensures only one task runs a sensitive section at a time (prevents two models loading into RAM together). | [02](02-capture-and-processing.md), [04](04-ai-inference-and-tools.md) |
| **Flow / StateFlow** | A live stream of values; when the database changes, the UI updates automatically. | [01](01-architecture-principles.md), [07](07-presentation-and-navigation.md) |
| **Room** | The SQLite database library used to store items, spaces, embeddings, and chat history on disk. | [06](06-persistence-and-sync.md) |
| **Peer mesh** *(WIP)* | Direct device-to-device connection over local Wi-Fi with no cloud server *(work in progress; currently hidden in UI)*. | [06](06-persistence-and-sync.md) |
| **Snapshot merge** | Exchanging a summary of all items/spaces between two devices and picking the best version of each. | [06](06-persistence-and-sync.md) |
| **Idempotent** | Safe to run multiple times without duplicating data or breaking state. | [02](02-capture-and-processing.md), [06](06-persistence-and-sync.md) |
| **OCR** | Optical Character Recognition: reading text out of an image or screenshot. | [02](02-capture-and-processing.md) |
| **WorkManager** | Android's background task runner that finishes work even if the user leaves the app. | [02](02-capture-and-processing.md) |
