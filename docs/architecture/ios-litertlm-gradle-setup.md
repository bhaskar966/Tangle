# iOS LiteRT-LM Gradle + C-Interop Setup

How Tangle fetches, links, and updates `CLiteRTLM.xcframework` on iOS using a dedicated Gradle task and Kotlin/Native `cinterop`—avoiding Xcode Swift Package Manager (SwiftPM) graph failures.

---

## 1. The Problem

Adding `https://github.com/google-ai-edge/LiteRT-LM` as a Swift Package Manager dependency in Xcode failed during package resolution with:

```text
LiteRT-LM:
    Fetching from https://github.com/google-ai-edge/LiteRT-LM (cached)
    Creating working copy
    Checking out 0.20.0
unexpectedly did not find the new dependency in the package graph: sourceControl(identity: litert-lm, location: SwiftPM.SPMPackageDependency.SourceControlLocation.remote(SwiftPM.SPMSourceControlURL(sourceControlURL: https://github.com/google-ai-edge/LiteRT-LM)), requirement: 0.12.0 – Next Major, traits: Set(["default"]))
```

Beyond the SwiftPM package-graph error, Kotlin Multiplatform's `iosMain` needs **direct `cinterop` access** to the LiteRT-LM C/Objective-C API (`IosInferenceClient` and `VectorEmbeddingClient.ios.kt`), which a Swift-side SwiftPM package alone does not expose cleanly to Kotlin/Native.

---

## 2. Credits & Inspiration

This Gradle-managed XCFramework + KMP `cinterop` pattern was adapted from **Philipp Lackner**'s walkthrough video and reference project:

- **Video:** https://youtu.be/fW1wKSBDBHA
- **Reference repo:** https://github.com/philipplackner/TodoAI

---

## 3. How Our Solution Works

```mermaid
flowchart LR
    V["gradle/libs.versions.toml<br/>(litertlm version)"] --> Task[":shared:downloadLiteRtLmFramework<br/>(curl + Java URI fallback)"]
    Task --> XC["iosApp/Frameworks/<br/>CLiteRTLM.xcframework + CLiteRTLM.version"]
    XC --> CInterop["cinteropLitertlm* tasks<br/>(litertlm.def)"]
    CInterop --> Bindings["com.bhaskar.tangle.litertlm<br/>(Kotlin/Native bindings)"]
    Bindings --> Code["IosInferenceClient &<br/>VectorEmbeddingClient.ios.kt"]
    Code --> Xcode["Xcode Compile Kotlin Framework<br/>(:shared:embedAndSignAppleFrameworkForXcode)"]
```

---

## 4. Component Breakdown

| Component | Location | What it does |
|---|---|---|
| **Single version pin** | `gradle/libs.versions.toml` | Defines `litertlm` once so Android (`litertlm-android`), Desktop (`litertlm-jvm`), and iOS (`CLiteRTLM.xcframework.zip`) stay on the exact same release. |
| **Download Gradle task** | `shared/build.gradle.kts` (`downloadLiteRtLmFramework`) | Downloads `CLiteRTLM.xcframework.zip` from GitHub Releases using `curl` (with `--retry 3` and `--connect-timeout 20`) and a Java `URI(...).toURL().openStream()` fallback, unzips into `iosApp/Frameworks/CLiteRTLM.xcframework`, and writes `CLiteRTLM.version`. Uses Gradle `inputs`/`outputs` plus an `onlyIf` check against `CLiteRTLM.version` so it only runs when missing or upgraded. |
| **Target slice & C-Interop** | `shared/build.gradle.kts` & `shared/src/nativeInterop/cinterop/litertlm.def` | Maps `iosArm64` → `ios-arm64` and `iosSimulatorArm64` → `ios-arm64-simulator`. Registers `cinterops.create("litertlm")` (`language = Objective-C`, `modules = CLiteRTLM`, `package = com.bhaskar.tangle.litertlm`) with `-F<slicePath>` compiler opts and `-F<slicePath> -framework CLiteRTLM -rpath <slicePath>` linker opts. |
| **Automatic task wiring** | `shared/build.gradle.kts` | Hooks `tasks.matching { it.name.startsWith("cinteropLitertlm") }.configureEach { dependsOn(downloadLiteRtLmFramework) }`, so any iOS compile or Xcode build downloads the framework automatically first. |
| **Direct `iosMain` calls** | `IosInferenceClient`, `VectorEmbeddingClient.ios.kt` | Imports `com.bhaskar.tangle.litertlm.*` directly (`litert_lm_engine_*`, `litert_lm_conversation_*`, `litert_lm_embedding_engine_*`). |
| **Xcode & Git hygiene** | `iosApp/iosApp.xcodeproj/project.pbxproj`, `.gitignore` | Xcode's `Compile Kotlin Framework` build phase invokes `./gradlew :shared:embedAndSignAppleFrameworkForXcode`, with `@executable_path/Frameworks` in `LD_RUNPATH_SEARCH_PATHS`. `iosApp/Frameworks/` is in `.gitignore` so prebuilt binaries are never committed. |

---

## 5. Upgrading, Commands & Trade-offs

- **Upgrade LiteRT-LM:** Bump `litertlm` in `gradle/libs.versions.toml` and rebuild; `CLiteRTLM.version` mismatch automatically triggers a fresh download.
- **Manual / forced refresh:** Run `./gradlew :shared:downloadLiteRtLmFramework` (delete `iosApp/Frameworks/CLiteRTLM.version` first to force re-downloading the same version).

| Aspect | SwiftPM in Xcode | Gradle `downloadLiteRtLmFramework` + `cinterop` |
|---|---|---|
| **Package resolution** | Failed on `litert-lm` package-graph check | Downloads the prebuilt release `CLiteRTLM.xcframework.zip` directly |
| **KMP `iosMain` access** | Needs extra Swift/Obj-C wrapper bridges | Direct `cinterop` bindings in `com.bhaskar.tangle.litertlm` |
| **Version sync** | Separate from Gradle catalog | Single `litertlm` version in `gradle/libs.versions.toml` across Android, Desktop, and iOS |
| **Repo size** | Clean (managed by Xcode) | Clean (`iosApp/Frameworks/` is gitignored and fetched on demand) |
