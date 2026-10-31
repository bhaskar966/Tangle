# Tangle — Implementation Plan

> **Prerequisite reading:** [`docs/tangle-prd.md.md`](docs/ai/tangle-prd.md.md) — read it once, then use
> this document as your working checklist. Where PRD decisions are relevant to a step they are
> restated inline here; you should not need to flip back to the PRD mid-step.

---

## Codebase state at the time this plan was written

**What exists:**

| Path | Contents |
|---|---|
| `settings.gradle.kts` | Three modules: `:androidApp`, `:desktopApp`, `:shared` |
| `gradle/libs.versions.toml` | AGP 9.1.1 · Kotlin 2.4.20 · Compose Multiplatform 1.12.1 · coroutines 1.11.0 |
| `:shared/build.gradle.kts` | KMP library — targets `iosArm64`, `iosSimulatorArm64`, `jvm`, `android` |
| `:shared/src/commonMain/…` | Boilerplate `App.kt` (greeting UI), `Greeting.kt`, `Platform.kt` (expect `getPlatform()`) |
| `:shared/src/androidMain/…` | `Platform.android.kt` (actual) |
| `:shared/src/jvmMain/…` | `Platform.jvm.kt` (actual) |
| `:shared/src/iosMain/…` | `MainViewController.kt`, `Platform.ios.kt` (actual) |
| `:androidApp` | `MainActivity.kt` — hosts `App()` via `setContent { App() }` |
| `:desktopApp` | `main.kt` — hosts `App()` in a Compose Desktop window |

**What does NOT exist yet:** domain layer, data layer, presentation layer, Room 3 schema, vector
store, inference abstraction, parsing pipeline, WorkManager integration, share-sheet handling, any
meaningful UI.

**Module strategy:** Rather than adding new Gradle modules (which would require restructuring
`settings.gradle.kts` and creating new `build.gradle.kts` files), all shared code lives as
packages inside the existing `:shared` KMP library. Platform-entry-point modules (`:androidApp`,
`:desktopApp`) remain thin shells that call into `:shared`. This avoids any AGP 9 multi-module
KMP complexity and keeps the dependency graph simple. Concrete package layout:

```
shared/src/commonMain/kotlin/com/bhaskar/tangle/
  domain/
    model/
    repository/
    usecase/
    inference/
    tools/
  data/
    persistence/
    vectorstore/
    parsing/
    network/
    inference/
    platform/
  presentation/
    inbox/
    spaces/
    chat/
    clusterexplain/
```

---

## Dependency version additions required

Add these to `gradle/libs.versions.toml` before any implementation step:

```toml
[versions]
koin            = "4.0.0"
ktor            = "3.0.0"
# Already present: agp, kotlin, composeMultiplatform, kotlinx-coroutines, etc.
room3           = "3.0.3"
sqlite          = "2.7.1"
ksp             = "2.4.20-1.0.29"          # must align with kotlin = "2.4.20"
workmanager     = "2.10.2"
mlkit-text      = "16.0.1"
pdfbox-android  = "2.0.27.0"              # pdfbox-android (Apache licensed)
docx4j-lite     = "11.4.12"               # or apache-poi-ooxml-lite
koog            = "1.2.0-beta"
kotlinx-datetime = "0.7.0"

[libraries]
koin-core               = { module = "io.insert-koin:koin-core", version.ref = "koin" }
koin-android            = { module = "io.insert-koin:koin-android", version.ref = "koin" }
koin-compose            = { module = "io.insert-koin:koin-compose", version.ref = "koin" }
koin-compose-viewmodel  = { module = "io.insert-koin:koin-compose-viewmodel", version.ref = "koin" }
# Ktor Networking
ktor-client-core        = { module = "io.ktor:ktor-client-core", version.ref = "ktor" }
ktor-client-okhttp      = { module = "io.ktor:ktor-client-okhttp", version.ref = "ktor" }
ktor-client-darwin      = { module = "io.ktor:ktor-client-darwin", version.ref = "ktor" }
# Room 3 KMP
androidx-room3-runtime  = { module = "androidx.room3:room3-runtime",    version.ref = "room3" }
androidx-room3-compiler = { module = "androidx.room3:room3-compiler",   version.ref = "room3" }
androidx-sqlite-bundled = { module = "androidx.sqlite:sqlite-bundled",  version.ref = "sqlite" }

# WorkManager (Android only)
androidx-work-runtime   = { module = "androidx.work:work-runtime-ktx",  version.ref = "workmanager" }

# ML Kit OCR (Android only)
mlkit-text-recognition  = { module = "com.google.mlkit:text-recognition", version.ref = "mlkit-text" }

# PDF parsing
pdfbox-android          = { module = "com.tom-roush:pdfbox-android",   version.ref = "pdfbox-android" }

# DOCX parsing
apache-poi-ooxml-lite   = { module = "org.apache.poi:poi-ooxml-lite",  version = "5.4.0" }

# Koog agent framework
koog-litert             = { module = "ai.koog:prompt-executor-litert-client-android", version.ref = "koog" }
koog-ollama             = { module = "ai.koog:prompt-executor-clients-ollama",        version.ref = "koog" }
koog-agents             = { module = "ai.koog:agents-core",                           version.ref = "koog" }

# kotlinx-datetime (for Instant in domain model)
kotlinx-datetime        = { module = "org.jetbrains.kotlinx:kotlinx-datetime",       version.ref = "kotlinx-datetime" }

[plugins]
ksp            = { id = "com.google.devtools.ksp",  version.ref = "ksp" }
androidx-room3 = { id = "androidx.room3",            version.ref = "room3" }
```

Add the `ksp` and `androidx-room3` plugins to the root `build.gradle.kts` `plugins { }` block
with `apply false`. Add them applied (without `apply false`) to `shared/build.gradle.kts`.

---

## Phase 1 — Domain Layer (zero platform dependencies)

> **PRD anchor:** Build order step 1. This phase produces code that must compile and pass its unit
> tests with no Android or JVM target configured — the domain layer has zero platform/framework deps.

---

### Step 1.1 — Domain model data classes

**What exists:** nothing in `domain/model/`.

**Files to create** (all in `shared/src/commonMain/kotlin/com/bhaskar/tangle/domain/model/`):

| File | Contents |
|---|---|
| `ItemId.kt` | `@JvmInline value class ItemId(val value: String)` |
| `SpaceId.kt` | `@JvmInline value class SpaceId(val value: String)` |
| `ContentType.kt` | `enum class ContentType { TEXT, PDF, DOCX, IMAGE, UNKNOWN }` |
| `ExtractionStatus.kt` | `enum class ExtractionStatus { PENDING, SUCCESS, FAILED }` |
| `DecisionMethod.kt` | `enum class DecisionMethod { DETERMINISTIC_SIMILARITY, AGENT_JUDGMENT, USER_MANUAL }` |
| `MatchedSignal.kt` | `data class MatchedSignal(val label: String, val detail: String)` |
| `ClusterExplanation.kt` | `data class ClusterExplanation(val matchedSignals: List<MatchedSignal>, val similarityScore: Float?, val decisionMethod: DecisionMethod)` |
| `Item.kt` | Full `data class Item(…)` per PRD §5 — use `kotlinx.datetime.Instant` for `capturedAt` |
| `Space.kt` | `data class Space(val id: SpaceId, val name: String, val createdAt: Instant, val itemCount: Int)` |
| `AgentToolSpec.kt` | `data class AgentToolSpec(val name: String, val description: String)` (no Koog types — this is the domain's view of a tool) |
| `ToolInvocation.kt` | `data class ToolInvocation(val toolName: String, val rawResponse: String)` |

**Architecture rule:** `Item.kt` must import only `kotlinx.datetime.Instant`, the domain's own value classes, and the domain's own enums. No `android.*`, `androidx.*`, or `ai.koog.*` imports anywhere in `domain/`.

**Done when:** `./gradlew :shared:compileKotlinJvm` passes with these files present, with no warnings about missing imports.

---

### Step 1.2 — Repository interfaces

**Files to create** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/domain/repository/`:

| File | Interface | Key methods |
|---|---|---|
| `ItemRepository.kt` | `interface ItemRepository` | `suspend fun save(item: Item)`, `suspend fun update(item: Item)`, `fun observeAll(): Flow<List<Item>>`, `suspend fun getById(id: ItemId): Item?`, `suspend fun getBySpaceId(spaceId: SpaceId): List<Item>` |
| `SpaceRepository.kt` | `interface SpaceRepository` | `suspend fun save(space: Space)`, `suspend fun update(space: Space)`, `fun observeAll(): Flow<List<Space>>`, `suspend fun getById(id: SpaceId): Space?`, `suspend fun delete(id: SpaceId)` |
| `VectorStoreRepository.kt` | `interface VectorStoreRepository` | `suspend fun storeEmbedding(itemId: ItemId, vector: FloatArray, spaceId: SpaceId?)`, `suspend fun findSimilar(vector: FloatArray, topK: Int, threshold: Float): List<SimilarityResult>`, `suspend fun findSimilarWithinSpace(vector: FloatArray, spaceId: SpaceId, topK: Int): List<SimilarityResult>` |
| `SimilarityResult.kt` | data class (not interface) | `data class SimilarityResult(val itemId: ItemId, val score: Float, val spaceId: SpaceId?)` |

**Architecture rule:** These interfaces import only domain model types. `Flow` from `kotlinx.coroutines.flow` is permitted — it is a pure Kotlin library with no platform dependency.

**Done when:** `./gradlew :shared:compileKotlinJvm` still passes and `./gradlew :shared:compileKotlinAndroid` also passes.

---

### Step 1.3 — Inference interface

**File:** `shared/src/commonMain/kotlin/com/bhaskar/tangle/domain/inference/OnDeviceInferenceClient.kt`

```kotlin
package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.model.ToolInvocation

interface OnDeviceInferenceClient {
    val isAvailable: Boolean
    suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec> = emptyList()
    ): InferenceResult
}

sealed interface InferenceResult {
    data class Success(val rawText: String, val toolInvocation: ToolInvocation?) : InferenceResult
    data class Unavailable(val reason: String) : InferenceResult
    data class Error(val cause: Throwable) : InferenceResult
}
```

> **PRD §4.3 callout — critical:** This interface is the **only** thing domain/presentation code may
> depend on for inference. **No file outside `data/inference/` may import a Koog type.** Enforce
> this by checking imports at code review time: grep for `import ai.koog` in any file under
> `domain/` or `presentation/` — there must be zero results.

**Done when:** file compiles cleanly; `grep -r "import ai.koog" shared/src/commonMain` returns empty.

---

### Step 1.4 — Agent tool interfaces

**Files** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/domain/tools/`:

| File | Contents |
|---|---|
| `AgentTool.kt` | `interface AgentTool<Input, Output> { suspend fun execute(input: Input): Output }` |
| `SuggestSpaceInput.kt` | `data class SuggestSpaceInput(val itemText: String, val candidateSpaceNames: List<String>)` |
| `SuggestSpaceOutput.kt` | `data class SuggestSpaceOutput(val suggestedName: String?)` — `null` means "none" |
| `SummarizeSpaceInput.kt` | `data class SummarizeSpaceInput(val itemSummaries: List<String>)` |
| `SummarizeSpaceOutput.kt` | `data class SummarizeSpaceOutput(val description: String)` |
| `AnswerFromContextInput.kt` | `data class AnswerFromContextInput(val question: String, val relevantItemTexts: List<String>)` |
| `AnswerFromContextOutput.kt` | `data class AnswerFromContextOutput(val answer: String)` |

> **PRD §6 callout:** Tools are implemented as **narrow, single-purpose, plain-text-output
> functions**. The interfaces here define the contract; the implementations that call
> `OnDeviceInferenceClient.runTask()` live in `data/inference/tools/` (not here). Adding a new
> tool = new class implementing `AgentTool<I,O>`, never modifying existing tool classes
> (Open/Closed Principle).

**Done when:** all files compile; `./gradlew :shared:commonTest` can reference the types.

---

### Step 1.5 — Use cases

**Files** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/domain/usecase/`:

| File | Use case class | Constructor deps | Core method |
|---|---|---|---|
| `CaptureItemUseCase.kt` | `class CaptureItemUseCase(private val itemRepo: ItemRepository)` | `ItemRepository` | `suspend fun execute(contentType: ContentType, rawPath: String): Item` — creates an `Item` with `ExtractionStatus.PENDING`, saves it, returns it |
| `ClusterItemUseCase.kt` | `class ClusterItemUseCase(private val vectorStore: VectorStoreRepository, private val itemRepo: ItemRepository, private val spaceRepo: SpaceRepository, private val suggestSpaceTool: AgentTool<SuggestSpaceInput, SuggestSpaceOutput>)` | four deps | `suspend fun execute(item: Item, embedding: FloatArray)` — runs the full §4.4 steps 4a–4d |
| `ScopedChatUseCase.kt` | `class ScopedChatUseCase(private val vectorStore: VectorStoreRepository, private val answerTool: AgentTool<AnswerFromContextInput, AnswerFromContextOutput>)` | two deps | `suspend fun execute(question: String, spaceId: SpaceId): String` |
| `OverrideClusterUseCase.kt` | `class OverrideClusterUseCase(private val itemRepo: ItemRepository)` | `ItemRepository` | `suspend fun execute(itemId: ItemId, targetSpaceId: SpaceId)` — updates assignment with `DecisionMethod.USER_MANUAL` |
| `ExplainClusteringUseCase.kt` | `class ExplainClusteringUseCase(private val itemRepo: ItemRepository)` | `ItemRepository` | `suspend fun execute(itemId: ItemId): ClusterExplanation?` |

**Architecture rule:** No use case may have a constructor parameter whose type comes from
`data.*` or `presentation.*` or any platform package. All deps are interfaces from `domain/`.

**Done when:** All use cases compile; move to Step 1.6.

---

### Step 1.6 — Domain layer unit tests

**Files** in `shared/src/commonTest/kotlin/com/bhaskar/tangle/domain/`:

Create fake in-memory implementations of `ItemRepository`, `SpaceRepository`,
`VectorStoreRepository`, and `AgentTool<*, *>`. These are plain Kotlin classes with `MutableList`
backing stores — no mocking framework needed.

| Test file | What it tests |
|---|---|
| `CaptureItemUseCaseTest.kt` | Saved item has `ExtractionStatus.PENDING`; returned item has a non-blank id |
| `ClusterItemUseCaseTest.kt` | High-similarity match (score > threshold) → deterministic path, no agent call; ambiguous match → agent called; result stored with correct `DecisionMethod`; tool returns "none" → new Space created |
| `ScopedChatUseCaseTest.kt` | Vector search results are passed to `AnswerFromContextInput`; tool output is returned verbatim |
| `OverrideClusterUseCaseTest.kt` | After execute, `itemRepo.getById(id)` returns item with updated `spaceId` and `DecisionMethod.USER_MANUAL` |

**Done when:** `./gradlew :shared:jvmTest` (or `:shared:commonTest` if the runner supports it) reports all tests passing. **This is the Phase 1 completion gate.**

---

### Step 1.7 — Dependency Injection (Koin) Setup

**Files** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/di/`:

| File | Contents |
|---|---|
| `AppModule.kt` | `val appModule = module { ... }` — defines singletons for repositories, use cases, and tools. |
| `KoinInit.kt` | `fun initKoin(appDeclaration: KoinAppDeclaration = {}) = startKoin { appDeclaration(); modules(appModule, platformModule()) }` |
| `PlatformModule.kt` | `expect fun platformModule(): Module` — provides platform-specific implementations (e.g., Room DB builder, InferenceClient). |

**Architecture rule:** Koin `module` declarations map domain interfaces to data implementations. The `actual platformModule()` in `androidMain`, `jvmMain`, and `iosMain` provide dependencies requiring platform contexts. ViewModels are injected via `koinViewModel()` in Compose.

**Done when:** Koin modules compile, and `initKoin` can be called from tests.

---

## Phase 2 — Desktop Inference Spike

> **PRD anchor:** Build order step 2. §3.3 explicitly flags this as not yet validated — do not
> proceed to Phase 3 (Android full implementation) without completing this spike first.

---

### Step 2.1 — Add Koog + LiteRTLLMClient to Desktop

> **PRD §3.1 / §3.3 callout:** Koog + `LiteRTLLMClient` is confirmed working on Android physical
> hardware. Desktop (JVM) uses the same underlying client but has **not** been tested on JVM yet.
> This spike's only job is to confirm or refute that it works.

**Files to modify:**

- `shared/build.gradle.kts` — add to `jvmMain.dependencies`:
  ```kotlin
  implementation(libs.koog.litert)
  implementation(libs.koog.agents)
  ```
- `shared/src/jvmMain/kotlin/com/bhaskar/tangle/data/inference/JvmInferenceClient.kt` — create a
  minimal `OnDeviceInferenceClient` actual that wraps Koog's `AIAgent` + `LiteRTLLMClient`.

**Spike code (not production-quality yet — just enough to verify JVM works):**

```kotlin
// shared/src/jvmMain/kotlin/com/bhaskar/tangle/data/inference/JvmInferenceClient.kt
package com.bhaskar.tangle.data.inference

import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec

class JvmInferenceClient(private val modelPath: String) : OnDeviceInferenceClient {
    override val isAvailable: Boolean = true

    override suspend fun runTask(prompt: String, availableTools: List<AgentToolSpec>): InferenceResult {
        return try {
            // Wrap Koog LiteRTLLMClient here. Plain-text prompting only (PRD §3.2):
            // do NOT use Koog's @Tool/@ToolRegistry/AIAgent.builder() structured interception.
            // Prompt the model to respond with a single line of text; parse your own response.
            val rawText: String = runKoogLiteRTInference(modelPath, prompt)
            InferenceResult.Success(rawText = rawText, toolInvocation = null)
        } catch (e: Throwable) {
            InferenceResult.Error(cause = e)
        }
    }
}
```

> **PRD §3.2 callout — do not use Koog's structured tool-calling:** prompt the model with plain
> text instructions like "respond with only the category name, nothing else" and validate the
> response in your own Kotlin code. Koog's `@Tool`/`ToolRegistry`/`AIAgent.builder()` JSON
> interceptor is confirmed unreliable at 270M model size — do not use it.

**Spike runner** — create a simple JVM main in `desktopApp/src/main/kotlin/com/bhaskar/tangle/InferenceSpike.kt`:

```kotlin
fun main() {
    val client = JvmInferenceClient(modelPath = System.getProperty("model.path") ?: error("set -Dmodel.path"))
    val result = kotlinx.coroutines.runBlocking {
        client.runTask("Respond with only the word 'hello'.")
    }
    println("Result: $result")
    check(result is InferenceResult.Success) { "Spike FAILED: $result" }
    println("Spike PASSED")
}
```

Run: `./gradlew :desktopApp:run -Dmodel.path=/path/to/mobile_actions_q8_ekv1024.litertlm`

**Done when (success path):** program prints "Spike PASSED" and the `rawText` contains a plausible single-word response.

**Done when (failure path — Ollama fallback):** If the JVM `LiteRTLLMClient` throws or produces consistently wrong output, implement `JvmInferenceClient` using Koog's `OllamaClient` instead (confirmed real, non-stub). Add `implementation(libs.koog.ollama)` to `jvmMain.dependencies`. The `OnDeviceInferenceClient` interface contract doesn't change — just the implementation inside `JvmInferenceClient`. Document which path was taken in a `spike-results.md` committed to `docs/`.

**Phase 2 completion gate:** A `JvmInferenceClient` implementation exists, compiles, and the spike runner demonstrates it returns an `InferenceResult.Success` on a real JVM process.

---

## Phase 3 — Android End-to-End Vertical Slice

> **PRD anchor:** Build order step 3. This is the first complete, demoable path through the app on
> the platform with the most de-risked inference story.

> **PRD §3.1 callout — emulator will crash:** all inference-touching tests and manual verification
> **must run on physical Android hardware**, not the emulator. The crash is a SIGILL in the
> ARM SIMD/int8 instruction path through the Apple Silicon hypervisor. Document this in
> `androidApp/src/androidTest/README.md` so no future contributor wastes time debugging it.

---

### Step 3.1 — Build system: add KSP + Room 3 + WorkManager

**Files to modify:**

1. `build.gradle.kts` (root) — add to `plugins {}`:
   ```kotlin
   alias(libs.plugins.ksp) apply false
   alias(libs.plugins.androidx.room3) apply false
   ```

2. `shared/build.gradle.kts` — add plugins and dependencies:
   ```kotlin
   plugins {
       // existing plugins …
       alias(libs.plugins.ksp)
       alias(libs.plugins.androidx.room3)
   }

   kotlin {
       sourceSets {
           commonMain.dependencies {
               // existing …
               implementation(libs.androidx.room3.runtime)
               implementation(libs.androidx.sqlite.bundled)
               implementation(libs.kotlinx.datetime)
           }
           androidMain.dependencies {
               // existing …
               implementation(libs.androidx.work.runtime)
               implementation(libs.mlkit.text.recognition)
           }
       }
   }

   // Room 3 schema export dir
   room { schemaDirectory("$projectDir/schemas") }

   dependencies {
       // KSP for Room 3 — must be declared for each compilation target
       add("kspAndroid", libs.androidx.room3.compiler)
       add("kspJvm", libs.androidx.room3.compiler)
       add("kspIosArm64", libs.androidx.room3.compiler)
       add("kspIosSimulatorArm64", libs.androidx.room3.compiler)
   }
   ```

3. `androidApp/build.gradle.kts` — add WorkManager if using it from the app module directly (it is
   declared in `shared/androidMain` so this may not be needed — confirm after Gradle sync).

**Done when:** `./gradlew :shared:compileKotlinAndroid` succeeds with Room 3 on the classpath.

---

### Step 3.2 — Room 3 entities and DAOs (`data/persistence`)

**Files to create** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/data/persistence/`:

| File | Contents |
|---|---|
| `ItemEntity.kt` | `@Entity(tableName = "items") data class ItemEntity(…)` — maps all `Item` fields; use `Long` for `capturedAt` (epoch-millis), store `spaceId` as nullable `String`, `contentType`/`extractionStatus`/`decisionMethod` as `String` |
| `SpaceEntity.kt` | `@Entity(tableName = "spaces") data class SpaceEntity(@PrimaryKey val id: String, val name: String, val createdAt: Long, val itemCount: Int)` |
| `EmbeddingEntity.kt` | `@Entity(tableName = "embeddings", primaryKeys = ["item_id"]) data class EmbeddingEntity(val itemId: String, val vector: FloatArray, val spaceId: String?)` — use `@ColumnTypeConverter` for `FloatArray ↔ ByteArray` |
| `ItemDao.kt` | `@Dao interface ItemDao` — all methods `suspend` or `Flow`, per Room 3 KMP rules |
| `SpaceDao.kt` | `@Dao interface SpaceDao` |
| `EmbeddingDao.kt` | `@Dao interface EmbeddingDao` — `suspend fun insert(e: EmbeddingEntity)`, `suspend fun findAll(): List<EmbeddingEntity>` (cosine search runs in Kotlin, not SQL, for v1) |
| `TangleDatabase.kt` | `@Database(entities = [ItemEntity::class, SpaceEntity::class, EmbeddingEntity::class], version = 1) abstract class TangleDatabase : RoomDatabase()` |
| `FloatArrayConverter.kt` | `@ColumnTypeConverter` class converting `FloatArray ↔ ByteArray` via `ByteBuffer` |
| `DatabaseFactory.kt` | `expect fun createTangleDatabase(): TangleDatabase` (commonMain expect) |

> **Room 3 API callout:**
> - Use `@ColumnTypeConverter` / `@ColumnTypeConverters` (NOT `@TypeConverter` — that's Room 2.x).
> - DAO transactions use `useWriterConnection { it.immediateTransaction { … } }` (NOT `withTransaction`).
> - `RoomDatabase.Builder` needs a platform file path — put it in the `actual` factories below.

**Files to create — actual `DatabaseFactory` implementations:**

- `shared/src/androidMain/kotlin/…/data/persistence/DatabaseFactory.android.kt`:
  ```kotlin
  actual fun createTangleDatabase(): TangleDatabase =
      Room.databaseBuilder<TangleDatabase>(applicationContext, "tangle.db")
          .setDriver(BundledSQLiteDriver())
          .build()
  ```
  (Pass `Context` via a platform service locator or via DI — a simple `lateinit var applicationContext: Context` initialized from `MainActivity.onCreate` is sufficient for v1.)

- `shared/src/jvmMain/kotlin/…/data/persistence/DatabaseFactory.jvm.kt`:
  ```kotlin
  actual fun createTangleDatabase(): TangleDatabase =
      Room.databaseBuilder<TangleDatabase>(File(System.getProperty("user.home"), ".tangle/tangle.db").absolutePath)
          .setDriver(BundledSQLiteDriver())
          .build()
  ```

- `shared/src/iosMain/kotlin/…/data/persistence/DatabaseFactory.ios.kt`:
  ```kotlin
  actual fun createTangleDatabase(): TangleDatabase =
      Room.databaseBuilder<TangleDatabase>("${NSHomeDirectory()}/Documents/tangle.db")
          .setDriver(BundledSQLiteDriver())
          .build()
  ```

**Done when:** `./gradlew :shared:kspKotlinAndroid` produces no errors and the generated Room
code is visible under `shared/build/generated/ksp/android/`.

---

### Step 3.3 — Repository implementations

**Files** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/data/persistence/`:

| File | Implements | Notes |
|---|---|---|
| `RoomItemRepository.kt` | `ItemRepository` | Maps `ItemEntity ↔ Item`; uses `ItemDao`; `observeAll()` wraps DAO's `Flow<List<ItemEntity>>` and maps to domain |
| `RoomSpaceRepository.kt` | `SpaceRepository` | Maps `SpaceEntity ↔ Space` |
| `InMemoryVectorStoreRepository.kt` | `VectorStoreRepository` | For Phase 3: store embeddings in the Room `EmbeddingEntity` table; load all vectors into memory at query time; compute cosine similarity in Kotlin. Scale is in the hundreds — a brute-force scan is fine for v1. |

**Done when:** Unit tests from Step 1.6 still pass when the fakes are replaced by these real
implementations backed by an in-memory Room database (use `inMemoryDatabaseBuilder` in tests).

---

### Step 3.4 — Content parsing pipeline (`data/parsing`)

**Files** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/data/parsing/`:

```kotlin
interface ContentExtractor {
    suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent
}

data class ExtractedContent(
    val text: String?,           // null if extraction yielded nothing useful
    val detectedEntities: List<String>,  // simple regex-based for v1 (dates, capitalised phrases)
    val detectedTimestamp: Instant?
)
```

| Implementation | Source set | Library | Notes |
|---|---|---|---|
| `TextExtractor.kt` | `commonMain` | Kotlin stdlib `File.readText()` | Plain `.txt`/`.md` — trivial |
| `PdfExtractor.kt` | `androidMain` | `pdfbox-android` | Reads text layer; if empty, logs extraction failure and returns `null` text — **never silently drops the item** |
| `DocxExtractor.kt` | `jvmMain` | `apache-poi-ooxml-lite` | Reads body paragraphs; same empty-check rule |
| `ImageOcrExtractor.kt` | `androidMain` | `com.google.mlkit:text-recognition` | Async — wrap ML Kit `Task` in `suspendCoroutine`; on empty result, return `null` text |

> **PRD §4.4 step 2 callout:** If extraction yields empty/garbage output, the item is still saved,
> flagged `ExtractionStatus.FAILED`, and surfaced to the user for a manual caption. Never silently
> drop, never pass empty context to the agent.

**Open/Closed callout:** adding a new content type (e.g. CSV in future) = new class implementing
`ContentExtractor`, registered with a `ContentExtractorFactory` that dispatches by `ContentType`.
Do not modify `TextExtractor` or any existing extractor.

**Done when:** Unit tests for each extractor pass with synthetic inputs:
- `TextExtractor` reads a test `.txt` string and returns non-null text.
- `PdfExtractor` (Android instrumented test) reads a bundled test PDF and returns non-empty text.
- `ImageOcrExtractor` returns `ExtractedContent(text = null, …)` on a blank test image without crashing.

---

### Step 3.5 — Android `OnDeviceInferenceClient` actual

**File:** `shared/src/androidMain/kotlin/com/bhaskar/tangle/data/inference/AndroidInferenceClient.kt`

```kotlin
package com.bhaskar.tangle.data.inference

// Only file in the entire project where Koog imports are allowed outside of jvmMain sibling
import ai.koog.…

class AndroidInferenceClient(private val modelPath: String) : OnDeviceInferenceClient {
    override val isAvailable: Boolean get() = File(modelPath).exists()

    override suspend fun runTask(prompt: String, availableTools: List<AgentToolSpec>): InferenceResult {
        return try {
            // Use Koog LiteRTLLMClient with PLAIN TEXT prompting (PRD §3.2).
            // Do NOT use @Tool / ToolRegistry / AIAgent.builder() structured interception —
            // confirmed unreliable at 270M model size. Build a minimal constrained prompt and
            // parse the single-line response yourself (see Step 3.6 tool impls for examples).
            val rawText = runKoogLiteRT(modelPath, prompt)
            InferenceResult.Success(rawText = rawText.trim(), toolInvocation = null)
        } catch (e: Throwable) {
            InferenceResult.Error(cause = e)
        }
    }
}
```

**Model file placement:** the `.litertlm` file is too large for the APK. Place it in Android's
external files dir: `context.getExternalFilesDir(null)/models/mobile_actions_q8_ekv1024.litertlm`.
Add a `ModelDownloadManager` (simple `CoroutineScope` + **Ktor** client (`io.ktor:ktor-client-core`)) that checks
for the file on app launch and downloads it if absent. Show a progress indicator in the UI during
download.

> **PRD §3.1 callout:** use the **hardware-agnostic** build:
> `mobile_actions_q8_ekv1024.litertlm` (289 MB, int8, chip-agnostic). Do **not** use the
> Tensor-G5/G6-specific builds — they are chip-locked and will fail on other hardware.

> **PRD §3.1 callout — emulator:** This actual cannot be tested on the Android emulator; it
> SIGILL-crashes. All instrumented tests for this class must include a `assumeTrue(isPhysicalDevice())`
> guard. Document this in the test file's KDoc.

**Done when (physical device only):** Run the Android app on physical hardware; verify via Logcat that `AndroidInferenceClient.runTask()` returns `InferenceResult.Success` with non-empty `rawText` for a simple prompt.

---

### Step 3.6 — Agent tool implementations (`data/inference/tools`)

**Files** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/data/inference/tools/`:

> These classes are in `commonMain` because they only depend on `OnDeviceInferenceClient` (a
> domain interface) and the domain tool I/O types. No Koog types leak here.

| File | Implements | Prompt strategy |
|---|---|---|
| `SuggestSpaceTool.kt` | `AgentTool<SuggestSpaceInput, SuggestSpaceOutput>` | Prompt: "You are given a note and a list of category names. Reply with exactly one category name from the list, or the word 'none' if nothing fits. Do not add any other words.\n\nNote: {text}\n\nCategories: {names joined by comma}\n\nCategory:" — Parse response: trim, check if it equals one of the candidate names (case-insensitive); if not, treat as "none". |
| `SummarizeSpaceTool.kt` | `AgentTool<SummarizeSpaceInput, SummarizeSpaceOutput>` | Prompt: "Summarise these notes in one sentence: {summaries joined by newline}" — Take first line of response as output. |
| `AnswerFromContextTool.kt` | `AgentTool<AnswerFromContextInput, AnswerFromContextOutput>` | Prompt: "Answer the question using only the provided notes. If the answer is not in the notes, say 'I don't know'.\n\nNotes:\n{texts}\n\nQuestion: {question}\n\nAnswer:" |

> **PRD §6 callout:** Each tool is responsible for its own output validation against known-good
> constraints. "Model returns something not in the candidate list" → treat as `null`/`"none"`,
> never guess or pass raw unvalidated model text through.

> **Open/Closed callout:** adding a new tool = new class, new I/O types. Do not modify
> `SuggestSpaceTool` or any existing tool class.

**Done when:** Unit tests covering malformed responses pass:
- `SuggestSpaceTool` given a fake `OnDeviceInferenceClient` that returns `"  Japan Trip  "` → `SuggestSpaceOutput("Japan Trip")` (trimmed, case-matched).
- `SuggestSpaceTool` given response `"I think it goes in Japan Trip"` → `SuggestSpaceOutput(null)` (full-string match fails → null).
- `SuggestSpaceTool` given response `"none"` → `SuggestSpaceOutput(null)`.

---

### Step 3.7 — Background processing: WorkManager integration (Android)

**Files:**

- `shared/src/androidMain/kotlin/com/bhaskar/tangle/data/platform/ItemProcessingWorker.kt`
  - Extends `CoroutineWorker`
  - Receives `itemId` as `inputData` string
  - Orchestrates: load item → extract content → generate embedding → run `ClusterItemUseCase`
  - On failure: updates item to `ExtractionStatus.FAILED`; does NOT throw (returns `Result.failure()`)

- `shared/src/androidMain/kotlin/com/bhaskar/tangle/data/platform/WorkManagerScheduler.kt`
  - `fun scheduleItemProcessing(itemId: ItemId)` — enqueues a `OneTimeWorkRequest` using
    `ExistingWorkPolicy.APPEND_OR_REPLACE` so multiple items are serialized, not concurrent.

> **PRD §4.5 callout — serialization is a hard requirement:** use
> `ExistingWorkPolicy.APPEND_OR_REPLACE` with a **unique work name** (e.g. `"tangle_item_processing"`)
> so that when a user shares 5 photos simultaneously, items are processed one at a time, not
> concurrently. Concurrent on-device inference calls compete for memory/GPU and are not safe with
> a 300 MB model.

- `shared/src/androidMain/kotlin/com/bhaskar/tangle/data/platform/ShareIntentHandler.kt`
  - Called from `MainActivity.onNewIntent()` and `MainActivity.onCreate()`
  - Handles `Intent.ACTION_SEND` and `Intent.ACTION_SEND_MULTIPLE`
  - Extracts content URI(s), determines `ContentType` from MIME type, writes raw bytes to
    `context.getExternalFilesDir("items")`, calls `CaptureItemUseCase`, then enqueues
    `ItemProcessingWorker`

**Add to `androidApp/src/main/AndroidManifest.xml`:**
```xml
<intent-filter>
    <action android:name="android.intent.action.SEND" />
    <action android:name="android.intent.action.SEND_MULTIPLE" />
    <category android:name="android.intent.category.DEFAULT" />
    <data android:mimeType="*/*" />
</intent-filter>
```

**Done when:** Share a photo from Android Gallery to Tangle; Logcat shows `ItemProcessingWorker`
enqueued and executing; Room database now contains a row in `items` table with the item.

---

### Step 3.8 — Basic Android UI: Inbox + Spaces screens (MVI)

**Files** in `shared/src/commonMain/kotlin/com/bhaskar/tangle/presentation/`:

> **MVI callout (PRD §4.1):** Every screen follows `Intent → Reducer → State → View`.
> State is a sealed class or data class. ViewModels use `StateFlow<ScreenState>`. No direct UI
> mutation from outside the reducer.

**Inbox screen (`presentation/inbox/`):**

| File | Contents |
|---|---|
| `InboxIntent.kt` | `sealed interface InboxIntent { object Load : InboxIntent; data class DeleteItem(val id: ItemId) : InboxIntent }` |
| `InboxState.kt` | `data class InboxState(val items: List<Item> = emptyList(), val isLoading: Boolean = true)` |
| `InboxViewModel.kt` | `ViewModel` holding `StateFlow<InboxState>`; handles intents; observes `ItemRepository.observeAll()` |
| `InboxScreen.kt` | Composable receiving `state: InboxState` and `onIntent: (InboxIntent) -> Unit` |

**Spaces screen (`presentation/spaces/`):**

| File | Contents |
|---|---|
| `SpacesIntent.kt` | `sealed interface SpacesIntent { object Load; data class OpenSpace(val id: SpaceId) }` |
| `SpacesState.kt` | `data class SpacesState(val spaces: List<Space> = emptyList(), val isLoading: Boolean = true)` |
| `SpacesViewModel.kt` | Observes `SpaceRepository.observeAll()` |
| `SpacesScreen.kt` | List of Space cards with item count |
| `SpaceDetailState.kt` | `data class SpaceDetailState(val space: Space?, val items: List<Item>)` |
| `SpaceDetailScreen.kt` | Items in a selected Space |

**Wire into `App.kt`:** Replace the boilerplate greeting UI in `App.kt` with a bottom-nav scaffold
that hosts `InboxScreen` and `SpacesScreen`. Keep `App.kt` in `commonMain` — it is pure Compose
Multiplatform.

**Done when:**
- `./gradlew :androidApp:assembleDebug` succeeds.
- App launches on Android; bottom nav shows Inbox and Spaces tabs.
- Inbox lists items previously added via share-sheet (from Step 3.7).
- MVI reducer unit tests in `commonTest` pass for both ViewModels.

---

## Phase 4 — Desktop Implementation

> **PRD anchor:** Build order step 4. Reuse all `domain/` and most `data/` code.
> Only `data/inference` (JvmInferenceClient, already done in Phase 2) and
> `data/platform` (file-pick dialog, no share-sheet) differ meaningfully from Android.

---

### Step 4.1 — Desktop file ingestion UI

**Files:**

- `shared/src/jvmMain/kotlin/com/bhaskar/tangle/data/platform/DesktopFileIngestion.kt`
  - Uses `java.awt.FileDialog` (or Swing `JFileChooser`) to open a native file picker.
  - Copies picked file to `~/.tangle/items/` and calls `CaptureItemUseCase`.
  - Processing runs synchronously/immediately (no WorkManager on Desktop — PRD §4.5).

- `desktopApp/src/main/kotlin/com/bhaskar/tangle/main.kt` — update to wire up the database
  factory and DI before opening the window.

**Done when:** User can drag a `.txt` file onto the Desktop app window (or use a menu button) and
see it appear in the Inbox list after processing completes.

---

### Step 4.2 — Desktop-specific parsing (DOCX via JVM POI)

`DocxExtractor.kt` (already placed in `jvmMain` in Step 3.4) is now exercised on Desktop.

**Done when:** Share a `.docx` file via the Desktop file picker; the item appears in Inbox with
extracted text visible in item detail view.

---

### Step 4.3 — Desktop inference wiring

The `JvmInferenceClient` from Phase 2 is connected to `ClusterItemUseCase` and the tool
implementations. No new code needed if Phase 2's spike implementation was production-quality.
If it was a throwaway spike, clean it up now.

**Done when:** Add a `.txt` file to the Desktop app; after processing, it is auto-assigned to a
Space (or creates one); the Space appears in the Spaces tab.

---

## Phase 5 — Scoped Chat + "Why this cluster" UI

> **PRD anchor:** Build order step 5. Core capture/cluster flow must be solid on both platforms
> before adding these features.

---

### Step 5.1 — Scoped chat screen (`presentation/chat/`)

| File | Contents |
|---|---|
| `ChatIntent.kt` | `sealed interface ChatIntent { data class SendMessage(val text: String) : ChatIntent; object Load : ChatIntent }` |
| `ChatState.kt` | `data class ChatState(val messages: List<ChatMessage>, val isThinking: Boolean, val spaceId: SpaceId)` |
| `ChatMessage.kt` | `data class ChatMessage(val text: String, val isFromUser: Boolean)` |
| `ChatViewModel.kt` | On `SendMessage`: calls `ScopedChatUseCase.execute(question, spaceId)`; adds result as assistant message |
| `ChatScreen.kt` | Standard chat bubble UI; shows "thinking…" while `isThinking = true` |

**RAG reminder (PRD §6):** `ScopedChatUseCase` must use `VectorStoreRepository.findSimilarWithinSpace()`
to narrow context before passing to `AnswerFromContextTool`. Do **not** dump the entire Space into
the prompt — this causes context-window overflow as Spaces grow and is explicitly called out in the PRD.

**Done when:** From a Space detail screen, open chat; type a question; receive a response grounded
in that Space's items only.

---

### Step 5.2 — "Why this cluster" explainability UI (`presentation/clusterexplain/`)

| File | Contents |
|---|---|
| `ClusterExplainState.kt` | `data class ClusterExplainState(val explanation: ClusterExplanation?, val isLoading: Boolean)` |
| `ClusterExplainViewModel.kt` | Calls `ExplainClusteringUseCase.execute(itemId)` |
| `ClusterExplainSheet.kt` | `BottomSheet` Composable showing matched signals, similarity score, and decision method badge (DETERMINISTIC / AI JUDGMENT / MANUAL) |

**Done when:** Long-press an item in Inbox or Space detail; bottom sheet appears showing why it
was assigned to its Space.

---

## Phase 6 — iOS Stub

> **PRD anchor:** Build order step 6. Per PRD §9.2, the iOS app should build and run with full
> value for non-AI features. AI features degrade gracefully.

---

### Step 6.1 — iOS `OnDeviceInferenceClient` actual (stub)

**File:** `shared/src/iosMain/kotlin/com/bhaskar/tangle/data/inference/IosInferenceClient.kt`

```kotlin
package com.bhaskar.tangle.data.inference

import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec

// Deliberate, honest, testable stub — not a crash, not a silent no-op.
// See docs/tangle-prd.md.md §9 for the ecosystem blockers that justify this deferral.
class IosInferenceClient : OnDeviceInferenceClient {
    override val isAvailable: Boolean = false
    override suspend fun runTask(prompt: String, availableTools: List<AgentToolSpec>): InferenceResult =
        InferenceResult.Unavailable("iOS on-device inference not yet implemented — see §9 of the PRD for the roadmap.")
}
```

**UI handling for `InferenceResult.Unavailable`:** every screen that depends on inference
(auto-cluster disambiguation, scoped chat) must show a clear, friendly message:
*"On-device AI is not yet available on this platform. You can still browse, organise, and
caption items manually."* Do not hide or suppress this state.

### Step 6.2 — iOS database factory actual

Already scaffolded in Step 3.2 (`DatabaseFactory.ios.kt`). Verify it compiles for `iosArm64`
and `iosSimulatorArm64`.

### Step 6.3 — iOS Xcode project build verification

`./gradlew :shared:linkDebugFrameworkIosArm64` must succeed. The iOS Xcode project (if present)
should build and launch in Simulator with the stub inference client active and a visible
"on-device AI not yet available" message in any AI-dependent UI.

**Done when:** `./gradlew :shared:linkDebugFrameworkIosArm64` exits 0.

---

### Step 6.4 (stretch, time-permitting) — Llamatik iOS inference

> **PRD §9.4 callout:** If iOS inference becomes viable before Dec 7, implement **Llamatik**
> (`github.com/ferranpons/Llamatik`) first — it has the strongest independent verification.
> Do NOT attempt the raw LiteRT-LM Swift path first; the spike history shows it has cost
> disproportionate time relative to payoff. Do NOT attempt the Koog Apple Foundation Models
> client (JetBrains/koog#2102) — it is an unmerged RFC.

Implement by replacing `IosInferenceClient` with a `LlamatikInferenceClient` that calls
Llamatik's API. Zero changes to any use case, tool, or UI code — the interface boundary guarantees
this (PRD §4.3).

---

## Phase 7 — Submission Artifacts

> **PRD anchor:** Build order step 7. Do not leave these to the final days — they are judged criteria.

### Step 7.1 — `README.md`

Must include (per PRD §11 honesty checklist):
- What Tangle is and what problem it solves (one paragraph).
- Platform support matrix with honest iOS status ("builds and runs; AI features deferred pending ecosystem maturity — see §9 of the design doc for the full evidence-based story").
- Build instructions for each platform (Android: physical device required for AI features; Desktop: model path setup; iOS: Xcode required).
- Architecture overview diagram or reference to the PRD.
- Why deterministic vector similarity handles most decisions and the agent is invoked only for genuinely ambiguous cases — state this explicitly.
- Why Koog structured tool-calling was not used (tested, found unreliable at 270M scale, plain-text approach was validated).
- Model attribution: `litert-community/functiongemma-270m-ft-mobile-actions`.

### Step 7.2 — `LICENSE`

Apache 2.0, MIT, or BSD-3-Clause (contest requirement). Create `LICENSE` at the repo root.
Verify no bundled libraries have incompatible licenses (ML Kit is Apache 2.0; pdfbox-android
is Apache 2.0; Apache POI is Apache 2.0; Koog is Apache 2.0).

### Step 7.3 — Submission essay (separate document or README section)

Explicitly address the judging criteria as listed in PRD §11:
- Deterministic clustering as the primary path; AI as the exceptional case.
- Real spiking/debugging story for tool-calling failure and the plain-text resolution.
- iOS architecture-ready, inference deferred — more credible than either ignoring iOS or silently faking it.
- "Why this cluster" explainability as a design principle, not a feature checkbox.

### Step 7.4 — Screencast

Record a ~2 minute screen capture showing:
1. Share a photo and a PDF from Android to Tangle.
2. Both items appear in Inbox.
3. After processing, they are auto-assigned to a Space.
4. Tap the Space → tap an item → "Why this cluster" bottom sheet.
5. Open scoped chat in the Space → ask a question → receive a grounded answer.
6. (Desktop) Add a `.txt` file, same flow.

---

## Cross-cutting constraints checklist

Before marking any step "done", verify these invariants:

- [ ] `grep -r "import ai.koog" shared/src/commonMain` → 0 results
- [ ] `grep -r "import ai.koog" shared/src/domain` → 0 results
- [ ] `grep -r "import android\." shared/src/commonMain/kotlin/com/bhaskar/tangle/domain` → 0 results
- [ ] Every new content-type extractor is a **new class** implementing `ContentExtractor` — no modification to existing extractors
- [ ] Every new agent tool is a **new class** implementing `AgentTool<I,O>` — no modification to existing tools
- [ ] Every DAO function in Room 3 is either `suspend` or returns `Flow` (required by Room 3 KMP rules)
- [ ] `WorkManager` work enqueued with `ExistingWorkPolicy.APPEND_OR_REPLACE` under a single named work chain (serialized, not concurrent)
- [ ] `InferenceResult.Unavailable` is handled gracefully in every UI screen that uses inference — no crash, no silent no-op
- [ ] Physical-device-only tests have `assumeTrue(isPhysicalDevice())` guards and a comment explaining why
- [ ] `LICENSE` file exists at repo root before submission
