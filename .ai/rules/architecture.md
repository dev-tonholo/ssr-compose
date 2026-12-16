# Architecture

Deliverables, module boundaries and shared contracts. The source is principles I, II, III, IV, VIII and IX of the [constitution](../../.specify/memory/constitution.md).

## Rules

1. The project ships four things: a consumer library, a producer library, a core library, and a Kotlin compiler plugin. The root build has their module shapes (`core`, `consumer`, `producer`, `compiler-plugin`), plus the published test-support module `core-testing`. `core` and `core-testing` hold the messages, the handshake types and the in-memory connection; `consumer`, `producer` and `compiler-plugin` still have one trivial class each and no feature code yet. Do not add feature code to a module without a spec.
2. Everything both sides agree on has one definition, in the core library: document format, catalog, handshake, messages and action bindings.
3. The consumer library never depends on the producer library, and the producer library never depends on the consumer library. Both depend on core only.
4. The core library does not depend on Android, a server framework or a transport. It never depends on `core-testing`; other modules add `core-testing` as a test dependency only.
5. The producer library runs on a plain JVM. It never needs Android classes, stubs or an emulator.
6. Shipped artifacts never depend on AndroidX Remote Compose. The document format is ours.
7. The producer never sends a reference to a component that is not in the consumer's catalog.
8. The contract is versioned. A producer keeps serving every consumer version it still supports, and refuses the others with a clear error.
9. No public API exposes a transport type, or a third-party type that is alpha, experimental or restricted.
10. Keep public API small. Implementations are internal, behind interfaces or factories. Inject dependencies through constructors and depend on abstractions. Every published module builds in Kotlin explicit API mode, turned on by the publishing convention plugin, so every public declaration says `public` and its type.
11. A public API change is its own piece of work. Never mix it into a cleanup.
12. Library code never depends on `poc/`. Carry a lesson over through a spec, not by copying code.
13. A library or architecture choice gets an ADR. See [the ADR blueprint](../blueprints/adr.md).
14. The core is server-side rendering, never server-driven rendering (principle I). The producer measures and arranges every screen and sends a positioned document. The consumer places each node where the producer put it, a child of a scroll only while its own box is within one viewport of what is visible (a scroll inside the slot of an app component places every child), and never arranges content on its own, in its public API or inside. No wire type, slot or screen holds only consumer catalog components.
15. The zero-catalog path and two-way referencing stay open in every feature. An app with no `@ConsumerComposable` (an empty catalog and an empty renderer index) still connects and renders server screens, meaning server-rendered documents. Consumer slots that accept `any` or `@ProducerComposable` content stay able to receive server-rendered content. `producer` handles every node kind, so it never filters for catalog components only.

## Known violations (do not copy them)

The proof of concept breaks several of these on purpose. It proved the idea and is kept as a reference only.

- `poc/server/src/main/kotlin/dev/tonholo/ssrcompose/server/tree/RemoteFragment.kt` and `poc/app/src/main/kotlin/dev/tonholo/ssrcompose/app/presentation/ui/components/FragmentPlayer.kt` depend on AndroidX Remote Compose, including restricted API.
- `poc/server/src/main/kotlin/dev/tonholo/ssrcompose/server/screen/CounterBanner.kt` sizes a document in raw pixels.
- `poc/protocol/src/main/kotlin/dev/tonholo/ssrcompose/protocol/ScreenService.kt` has no version, no handshake and no catalog.
- `poc/server/src/main/kotlin/dev/tonholo/ssrcompose/server/tree/Reference.kt` needs a hand-written server stub and ID per shared component.
- `poc/protocol/build.gradle.kts` puts kotlinx.rpc, a transport, in the shared contract.

## Check

- A new module's build file does not name the other side's library.
- `grep -rn 'androidx.compose.remote' --include='*.kt' --include='*.kts' --include='*.toml' .` only finds files under `poc/`.
- Each new library or architecture choice has a file in `docs/adr/` and a row in its index.
- `git grep -n -E 'foundation.layout.(Column|Row)' -- consumer/src/commonMain ':!consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/problem'` finds nothing once the fallback is gone. The excluded folder is the problem message, the app's own UI.
- `ScreenDocument.root` is a `DocumentNode.Box`.
- `SemanticsVisibilityTest` exists in `producer`.
- The consumer draws every node through one exhaustive `when` over `DocumentNode`.
- Renderer loading and screen registration have a test for an app with no `@ConsumerComposable` (rule 15).

Templates: [adr](../blueprints/adr.md). Agent: [reviewer](../agents/reviewer.md).
