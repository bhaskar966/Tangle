# Tangle Handbook

Developer/agent guide to Tangle's architecture. Read in order; each doc stands alone and links onward.
**Start here if you're new:** read [00 · Overview](00-overview.md) and keep [09 · Glossary](09-glossary.md) open for any unfamiliar terms.
Names are **classes/functions** (no line numbers) so docs survive refactors. Source of truth is always the code.

| # | Doc | Answers |
|---|-----|---------|
| 0 | [Overview](00-overview.md) | What is Tangle, what are the features, how does data flow end to end? |
| 1 | [Architecture & Principles](01-architecture-principles.md) | Layers, MVI, Clean Arch, SOLID, coupling/cohesion, KMP, DI, TDD: *why* it scales |
| 2 | [Capture & Processing](02-capture-and-processing.md) | How a file/note/URL becomes searchable text |
| 3 | [Clustering & Explainability](03-clustering-and-explainability.md) | How items are routed into Spaces and why users can trust it |
| 4 | [AI Inference & Tools](04-ai-inference-and-tools.md) | 3-model cascade, local/peer routing, tool design for tiny LLMs |
| 5 | [Retrieval, Chat, Search & Actions](05-retrieval-chat-search-actions.md) | Hybrid RAG, lexical search, spotlight, smart actions |
| 6 | [Persistence & Peer Sync](06-persistence-and-sync.md) | Room, vector store, LAN mesh *(WIP)*, merge rules |
| 7 | [Presentation & Navigation](07-presentation-and-navigation.md) | MVI ViewModels, screens, NavigationCore, theme |
| 8 | [Testing & Quality](08-testing-and-quality.md) | TDD style, fakes, eval loop, build/run |
| 9 | [Glossary](09-glossary.md) | Plain-English definitions for technical terms |

## Instructions for an agent working on this repo

1. Read 00 → 01 first. They define the vocabulary used everywhere.
2. Pick the doc for the area you touch; open the classes it names, then their tests (`../../shared/src/commonTest`).
3. Respect the dependency rule (doc 01 §Layers): new logic goes in `domain` behind an interface; platform code goes in `expect/actual`.
4. Write the failing test first, using fakes in `commonTest/.../domain/fakes`.
5. If behavior changes, update the matching doc in the same change (class names, not line numbers).
6. When docs and code disagree, **code wins**. Fix the doc.

## Older planning docs & architecture notes
[tangle-prd.md](../ai/tangle-prd.md), [implementation-plan.md](../ai/implementation-plan.md), [codebase-audit.md](../ai/codebase-audit.md), [design-system.md](../ai/design-system.md), [ai-quality-eval-loop-plan.md](../ai/ai-quality-eval-loop-plan.md), [on-device-ai-optimization.md](../architecture/on-device-ai-optimization.md), [ios-litertlm-gradle-setup.md](../architecture/ios-litertlm-gradle-setup.md).
