# 02 · Capture & Processing

*(Unfamiliar term? See the [Glossary](09-glossary.md).)*

Goal: turn *anything* the user drops in into clean text + an embedding, reliably and without blocking the UI.

## Pipeline

```mermaid
sequenceDiagram
    participant UI as AppViewModel / ShareIntentHandler
    participant Cap as CaptureItemUseCase
    participant Sch as ItemProcessingScheduler
    participant Proc as ProcessItemUseCase
    participant Ext as ContentExtractor
    participant Web as WebLinkExtractor
    participant Emb as VectorEmbeddingClient
    participant Clu as ClusterItemUseCase
    UI->>Cap: execute(contentType, rawPath)
    Cap-->>UI: Item(PENDING, spaceId=null)
    UI->>Sch: scheduleItemProcessing(id)
    Sch->>Proc: execute(id) (under Mutex)
    Proc->>Ext: extract(rawPath, type)
    opt text contains URL
        Proc->>Web: enrichTextIfContainsUrl
    end
    Proc->>Proc: save text, status=SUCCESS
    Proc->>Emb: getEmbedding(DOCUMENT) (fallback on error)
    Proc->>Clu: execute(item, embedding)
```

## Components

| Class / function | What | Why |
|---|---|---|
| `CaptureItemUseCase.execute` | Creates `Item` (UUID, `ExtractionStatus.PENDING`, `spaceId = null`) and saves it | Capture is instant and durable; heavy work is deferred, so a crash never loses input |
| `ItemProcessingScheduler` (interface) | `scheduleItemProcessing(itemId)` | Android uses `WorkManagerScheduler` → `ItemProcessingWorker` (survives app kill); others run in-process |
| `ProcessItemUseCase.execute` | Resolves type, extracts text, enriches URLs, embeds, hands to clustering | Orchestrator only; each step is delegated |
| `ProcessItemUseCase` queue (`tryEnqueue`, `drainPendingQueue`, `isItemAlreadyClustered`) | Single `Mutex`, de-duplicated queue, progress in `clusteringProgress: StateFlow<ClusteringProgress>` | Only one on-device model can be in RAM; serial processing avoids OOM and gives UI a progress bar. Idempotent: re-enqueue is safe |
| `ProcessItemUseCase.captionAndCluster` | Re-clusters an image/file after the user adds a caption | OCR can fail; caption gives text to cluster on |
| `ContentExtractorFactory.getExtractor(type)` | Platform-specific extractor | PDF/OCR/DOCX APIs differ per OS (see [01](01-architecture-principles.md)) |
| `TextExtractor` | txt / md / csv / tsv (up to 200 rows × 24 cols) | Common code, no platform need |
| `WebLinkExtractor` + `WebLinkParser` | Fetch HTML with Ktor, parse readable text/title/image, clean truncation via `WebLinkParser.truncateAtBoundary` (`MAX_READABLE_CHARS` = 250k chars); Reddit JSON path; downloads linked remote files; optional LLM `synthesizeWebTitleAndSummary` | A bare URL has no meaning to an embedding; the page content does |
| `extractSignalsFromText` | Pulls `Entity:` / `Date:` signals | Cheap deterministic features reused by clustering and sort |
| `normalizeExtractedDocumentText`, `toCleanEmbeddingView` | Cleans noise before embedding | Better vectors, less junk |
| `computeFallbackEmbedding` | 128-dim hashed feature/bigram vector | If the neural model is missing/failing, the pipeline still completes |

## Platform extraction matrix

| Type | Android | iOS | Desktop |
|---|---|---|---|
| PDF (up to 200 pages) | `PdfExtractor` (pdfbox-android) | PDFKit | Apache PDFBox |
| Image OCR | `ImageOcrExtractor` (ML Kit) | Vision | `DesktopImageOcrExtractor` (Vision via swift, tesseract fallback) |
| DOCX/XLSX (up to 200 rows × 24 cols) | zip + `DocumentPreviewParser` | `IosZipReader` | `DocxExtractor` / zip |

Large extracted texts and tables are paired with chunked `LazyColumn` / capped table rendering in `MediaPreviewSheet` / `MediaPreviewDialog` ([07](07-presentation-and-navigation.md)).

## States & failure handling

`ExtractionStatus`: `PENDING → SUCCESS | FAILED`. Failures are **persisted** (not retried forever); blank text → `FAILED`. A failed item stays visible in Inbox (`InboxState.failedCount`) so the user can caption it manually.

> [!TIP]
> Adding a new file type: add a `ContentType` value, an extractor in the relevant platform source set, register it in that platform's `ContentExtractorFactory`, add a test in `ProcessItemPipelineTest`.

## How it works, in plain words

### Capture-now, process-later (`CaptureItemUseCase` + `ItemProcessingScheduler`)
- **What it does:** Saves your note or file immediately, then extracts text and clusters it in the background.
- **How it works:** `CaptureItemUseCase.execute` writes an `Item` with `ExtractionStatus.PENDING` to Room, then `WorkManagerScheduler` (Android) or an in-process coroutine runs `ProcessItemUseCase.execute`.
- **Why this approach:** Sharing a 20-page PDF feels instant, and if the OS kills the app mid-extraction, the `PENDING` item is still on disk to finish later.
- **Instead of…:** Blocking the UI until OCR/embedding finishes, which would freeze the screen or lose data on app kill.

### Processing queue + `Mutex` (`ProcessItemUseCase`)
- **What it does:** Processes items one at a time in a predictable order.
- **How it works:** `tryEnqueue` adds items to `queuedItemIds` (ignoring duplicates), `drainPendingQueue` loops through them, and `execute` acquires a `Mutex` lock so only one item runs at a time.
- **Why this approach:** Only one local AI model fits in phone RAM; running 5 items in parallel would crash the app with out-of-memory errors.
- **Instead of…:** Unbounded `launch` per shared file, which causes memory spikes and race conditions.

### URL enrichment (`WebLinkExtractor` + `WebLinkParser`)
- **What it does:** Turns a bare web link into readable title + summary text.
- **How it works:** Detects URLs via `WebLinkParser`, fetches HTML with Ktor (with a Reddit JSON path and remote file download), parses readable text, and optionally summarizes it with the LLM.
- **Why this approach:** A raw URL like `https://example.com/a/123` has no meaning for search or clustering; the page's content does.
- **Instead of…:** Storing only the URL string, which would dump all links into random Spaces.

### Fallback embedding & persisted failures
- **What it does:** Keeps the pipeline working even with no AI model downloaded, and never silently hides broken extractions.
- **How it works:** If `VectorEmbeddingClient` fails or has no model, `computeFallbackEmbedding` builds a 128-number word/bigram fingerprint; if extraction yields blank text, status is saved as `ExtractionStatus.FAILED`.
- **Why this approach:** Users can try Tangle immediately with zero downloads, and failed OCR items stay visible in Inbox so the user can add a manual caption (`captionAndCluster`).
- **Instead of…:** Crashing, infinite-retrying, or deleting failed items.

*Mini example:* Drop a blurry screenshot → OCR returns `""` → saved as `FAILED` → user types `"Hotel receipt Kraków 420 PLN"` via `captionAndCluster` → clustered into *Kraków Trip*.

Next: [Clustering & Explainability →](03-clustering-and-explainability.md)
