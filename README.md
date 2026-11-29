# Tangle

**Tangle** is a private, offline-first personal workspace that turns your scattered notes, screenshots, links, and documents into organized **Spaces**—without uploading anything to the cloud.

---

## Why it exists

Important details arrive everywhere: a boarding pass PDF in email, a hotel receipt screenshot, an `.xlsx` expense sheet, and a quick text note. Traditional note apps force you to sort everything into folders by hand. Cloud AI apps make you upload private documents to someone else's server and never explain why they grouped things together.

Tangle keeps everything on your own device, organizes it automatically, and shows its work.

---

## How Tangle solves it

```mermaid
flowchart LR
    A["1. Drop anything in<br/>(note, link, PDF, image)"] --> B["2. Tangle reads it<br/>(text, OCR, web preview)"]
    B --> C["3. Groups into Spaces<br/>(automatic + explainable)"]
    C --> D["4. Shows why<br/>(score + matched clues)"]
    D --> E["5. Ask & act<br/>(Space chat + quick chips)"]
```

1. **Drop anything in:** Paste text, share from another app, or pick files (notes, PDFs, Word/Excel files, CSVs, screenshots, or web links).
2. **Tangle reads it:** Extracts text on your device—including reading text inside images and fetching readable previews for links.
3. **Groups into Spaces:** Automatically places related items into **Spaces** (for example, *Kraków Trip* or *Receipts & Expenses*).
4. **Shows why:** Every item records *why* it was placed in that Space, so you can inspect or move it anytime.
5. **Ask & act:** Ask questions inside any Space (or across everything) and tap quick action chips like copying a booking code or summing expenses.

---

## What you can do

| Feature | What it means for you | Example |
|---|---|---|
| **Zero-friction capture** | Share from other apps, paste, drag-and-drop, or pick files | Share a flight PDF or paste a web link |
| **Auto-grouping into Spaces** | Related items are clustered together automatically | Flight + hotel + receipt land in *Kraków Trip* |
| **"Why is this here?"** | Tap **Why** on any item to see the match score and shared clues | "Shared Date: Oct 14" or "81% similarity" |
| **Move, split, or unsort** | You always have the final say over where an item lives | Move a receipt to another Space or split it into a new one |
| **Ask questions (Scoped Chat)** | Chat with one Space—or all items—and see which notes were cited | "What is my flight confirmation code?" |
| **Instant search** | Search across titles, captions, file text, Spaces, and clues | Type a booking code or city name |
| **Priority cards** | Time-sensitive or actionable items surface at the top of your Inbox | Upcoming flight or unpaid invoice |
| **Smart action chips** | One-tap shortcuts extracted from your items | Copy PNR, sum expenses, set reminder, open link |
| **Works without AI downloads** | Every feature has a built-in fallback if you skip model downloads | Load the 8-item demo dataset immediately |
| **Optional Wi-Fi device sync** | Sync Spaces and optionally share AI models between your own devices | Laptop helps your phone run AI over home Wi-Fi |

---

## Privacy

- **On-device by default:** Your notes, files, and AI processing stay on your device. Nothing is sent to a cloud server.
- **Link previews:** If you save a web URL, Tangle fetches that web page to read its title and text.
- **Optional model downloads:** AI models are downloaded once if you choose to enable them.
- **Optional Wi-Fi mesh:** Device-to-device sync and shared AI only run on your local Wi-Fi when you explicitly turn them on.

---

## Supported platforms

| Platform | How it runs |
|---|---|
| **Android** | Native Android app (supports Share Sheet and background processing) |
| **iOS** | Native iOS app (`iosApp` Xcode project) |
| **Desktop (macOS / Windows / Linux)** | Native JVM desktop app (supports drag-and-drop and keyboard paste) |

---

## How to use it

1. **Open Tangle** on Android, iOS, or Desktop.
2. **Try the built-in demo:** Tap **"Load Demo Dataset (8 Items)"** on the Inbox screen to see Tangle group notes, receipts, and travel info into Spaces right away—no downloads needed.
3. **Add your own items:** Paste text, drop a file, or share a link from another app.
4. **Inspect a Space:** Open **Spaces**, tap any Space to see its items, **Smart Actions**, and tap **Why** on any card to see how it was grouped.
5. **Ask a question:** Open **Chat** inside a Space (or global chat) and ask anything about your saved items. *(Optional: open **Models & Mesh** in the top bar to download local AI models or link another device on your Wi-Fi.)*

---

## For developers

Tangle is a **Kotlin Multiplatform** + **Compose Multiplatform** project (`shared` module + `androidApp`, `desktopApp`, `iosApp` shells) using Room KMP, Koin, Ktor, and LiteRT-LM.

- **Architecture handbook:** Start at [`docs/ai/handbook/README.md`](docs/ai/handbook/README.md) (overview, architecture, clustering, AI tools, RAG, sync, UI, testing).
- **Run Desktop:** `./gradlew :desktopApp:run`
- **Build Android:** `./gradlew :androidApp:assembleDebug`
- **Run shared JVM tests:** `./gradlew :shared:jvmTest`
- **iOS:** Open `iosApp/iosApp.xcodeproj` in Xcode.
- **Older planning docs:** `docs/ai/tangle-prd.md.md`, `docs/ai/implementation-plan.md`, `docs/ai/design-system.md`.
