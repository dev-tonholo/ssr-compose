# Implementation Plan: Consumer Catalog and Bridge

**Branch**: `001-consumer-catalog-bridge` | **Date**: 2026-11-15 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/001-consumer-catalog-bridge/spec.md`

**Note**: This template is filled in by the `/speckit-plan` command; its definition describes the execution workflow.

## Summary

An app developer marks composables with `@ConsumerComposable`. The app's build produces a catalog that describes them. A catalog is a bundle: one manifest, and one part for each app module that has marked composables. Each module produces its own part from its own compilation, so the build tool can cache it per module, and one step in the module that sets the catalog version collects the parts and writes the manifest.

A server project, which may be in another repository, is given the address of each catalog's manifest. It fetches the manifest and the parts via `ssrCatalogSync` (wired into IDE sync through JetBrains `idea-ext` `afterSync`, unverified in Android Studio, and runnable directly), checks them, saves them and pins them. A cacheable build step turns each saved catalog into an index, and the compiler reads that index to create one bridge per held catalog, in a package the server developer names for it: one `@Composable` function for each component the module names and one enum per choice list, with the same names and parameters and none of the app's code. Every bridge function carries its catalog version as a constant.

A server developer writes screens per catalog version and registers them under that version. The app connects, introduces itself, and gets the screen registered under the name it asked for, for its own catalog version. The producer composes each screen with Compose UI foundation, measures and places it with the device's density, size, font scale and layout direction, and sends a positioned document. The app draws that document as it is, measures the app components the screen places and reports their sizes, and the producer places them ([research.md R20](research.md#r20-server-rendered-content-194)). App components render with their own composable, slots hold server-rendered content again, and callbacks run lambdas on the server. A guard stops a screen that places a component from the bridge of another catalog version.

The catalog is build time only. Its model, validation, reader, writer and index live in a JVM library, `catalog-model`, that `tooling`, `compiler-plugin` and the two build-tool plugins (for the compiler plugin's id and option names only) use. `core`, `consumer` and `producer` never depend on it, and the running producer holds no catalog. The fingerprint of a catalog or font file is in `core`, since the producer needs it for fonts ([research.md R17](research.md#r17-the-catalog-is-build-time-only)).

The approach rests on two experiments run before the design, both successful (see [research.md](research.md)):

- A K2 compiler plugin can create the bridge from a file, and the Compose compiler treats the result like hand-written code, as long as the bridge plugin runs first.
- A K2 compiler plugin can read marked composables, but under incremental compilation it sees only the changed files. So it writes one fragment per source file, and a build step merges them, here into the module's part.

This is the first feature, so it also creates the root build, all four deliverables, the build-time catalog library, and two thin build-tool plugins.

## Technical Context

**Language/Version**: Kotlin 2.5.0 with the K2 compiler. JVM bytecode target 17.

**Primary Dependencies**: Compose Multiplatform 1.13.0 (runtime, UI and foundation for desktop on the producer, with Skiko 0.150.2 and the Skiko runtime of each server OS, [ADR 0015](../../docs/adr/0015-producer-renders-with-compose-ui-foundation.md), and the Roboto font files on both sides, [ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md); runtime, foundation and UI on the consumer), kotlinx.serialization 1.13.0, kotlinx.coroutines 1.11.0, the Kotlin compiler's plugin API (`kotlin-compiler-embeddable` 2.5.0), Android Gradle Plugin 9.5.3. The samples also use Ktor for a WebSocket. No transport and no logging library in `core`, `consumer` or `producer`.

**Storage**: none at run time. Catalogs (a manifest and its parts per version) and a lock file are kept in the repositories that use them. The catalog index is a build output and is never committed or shared.

**Testing**: `kotlin.test` with power-assert, Turbine and `kotlinx-coroutines-test`, hand-written fakes. Compile tests for the compiler plugin with kotlin-compile-testing (`dev.zacsweers.kctfork:core` 0.14.0), reading their sources from `*.fixture.kt` files under `compiler-plugin/src/test/resources/fixtures/`. Gradle TestKit for the Gradle plugin, including build cache checks. Compose UI tests on a device for the consumer. Contract tests in their own module. Checks on a device or emulator with the `android` CLI.

**Target Platform**: `core` for JVM and Android. `consumer` as a Kotlin Multiplatform library for Android (`minSdk` 23) and JVM desktop. `producer`, `catalog-model`, the compiler plugin and the tooling for a plain JVM.

**Project Type**: libraries, a compiler plugin and build-tool plugins.

**Performance Goals**: an app is accepted and shows its first screen in under 1 second on a local network. A tap shows its result in under 300 milliseconds. A device change reaches the screen in under 1 second. With a catalog of 20,000 components, a build with nothing changed does no catalog work, a change in one app module produces again only that module's part and the manifest, catalog outputs are reusable from a build cache shared between machines, and the catalog adds at most 2 seconds to a clean compile of a server module. The owner kept the 2 second figure after T031a measured a prototype, and the real plugin meets it ([research.md R16](design/R16-scale-and-build-performance.md#measurements)).

**Constraints**: the app and the server share only a catalog bundle and, when needed for server text, a separately pinned font bundle. The consumer and producer libraries never depend on each other, and neither depends on `catalog-model`. `core` depends on no Android, server framework or transport. The compiler never uses the network and never parses the catalog's JSON: it reads only the index. Catalog outputs hold no absolute path and no timestamp. Everything the compiler and the build create can be written by hand. Nothing works with only one build tool.

**Scale/Scope**: no hard limit on components or parameters per catalog; tested at 20,000 components with about 80,000 parameters; the manifest and each part capped at 16 MiB by default; 10,000 sessions on one producer; 10 catalog versions and 3 contract versions served at once; callback data up to 1 megabyte.

Checked and not checked, as principle VII asks:

- Checked by experiment: the compiler creating the bridge, the plugin order rule and its guard, the enum workaround, reading marked composables with every parameter kind, precise compile errors, the compile error for a component that cannot be placed (in the module that creates the bridge, and in a module that only reads it when the plugin runs there with `mode=check`), creating a consumer-side renderer for a marked composable with a text parameter, fragments plus merge under incremental compilation, byte-identical output, and the compile-testing library on this Kotlin version.
- Checked against Maven metadata: every version above.
- Checked in the code already written for T011 and T019: the first frame's 4-byte contract version prefix, `Answer` wrapped by `ProducerMessage.Answered`, `MessageDecodingException`, and `MessageCodec.json()`.
- Not checked: the IDE beyond the owner's test of named bridges on IntelliJ IDEA 2026.3 ([research.md R16](design/R16-scale-and-build-performance.md#named-bridges-in-the-real-plugin)); a Kotlin Multiplatform module with an Android target for producing a part, with variants; one module collecting the parts of the modules it depends on; the build cache and the configuration cache for the catalog steps; running the fetch on IDE sync; the Kotlin toolchain plugin itself (including whether it can add the compiler plugin and order flag without literal ids in YAML, [research.md R5](design/R5-build-tool-plugins.md#open-risk-for-t101)); consumer-side renderers against the real `:consumer` library (`PlacedComponentScope` and `PlacedValueException`), for the remaining parameter kinds, defaults, a user function named `<Composable>Renderer` in the same package, the renderer index and real Gradle incremental builds (T055, T064, T075); `RemoteAction0` and `RemoteAction2` to `RemoteAction4` as created parameter types; a required nullable parameter and an optional callback in created functions; the removal of `mode=check`, which research.md R16 found is no longer needed for created bridges (T047, T101); an annotation on a slot's type; the 10,000 session target. Each has a task that settles it, and the riskiest come first. T031a, the scale gate, is done: the owner decided the index format, bridge declarations on demand and the 2 second figure, and the real plugin meets that figure ([research.md R16](research.md#r16-scale-and-build-performance)). T030 checked that the Kotlin toolchain accepts the plugin order flag, can compile a debug Android library with the plugin (the checked-in consumer-mode fixture compiled successfully with the intended flag present, and it did not exercise producer IR ordering), and that the JVM app producer-mode probe needs `-Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin` because omitting the flag or reversing it fails there with `PLUGIN_ORDER`. Android ordering is not checked ([research.md R2](design/R2-plugin-order.md#the-order-of-the-two-compiler-plugins-is-a-correctness-matter) and [R5](design/R5-build-tool-plugins.md#the-kotlin-toolchain-probe-t030)). T030 remains unchecked until independent evidence review and merge complete; T101's plugin option injection remains open.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

Checked against constitution v1.4.0.

| Principle | Result | How the plan meets it |
|---|---|---|
| I. Real SSR, Not SDR | Pass | Screens are Compose code that runs on the producer with state, effects, conditions and loops. The producer measures and arranges every screen and sends a positioned document; the app draws it and arranges nothing. A screen with no app component renders in an app with an empty catalog. App components are places inside server content, and their slots hold server content again. The gate is answered with evidence in [research.md R20](design/R20-server-rendered-content.md#the-principle-i-gate). |
| II. Four Deliverables, One Contract | Pass for contract placement | Runtime contracts live in `core`. The compiler plugin deliverable owns the build-time catalog format in `catalog-model`. The consumer and producer stay independent and neither depends on `catalog-model`. Build-tool parity is tracked by T030, T101 and T102. |
| III. Our Own Document Format | Pass for the current path. Production Layoutlib wiring was T147, now checked. | The producer emits the versioned document from `core` on a server JVM. The consumer validates it during decoding. T146 proved the sample Layoutlib path in [Linux CI](https://github.com/dev-tonholo/ssr-compose/actions/runs/48815608438/job/150090346976). T147 wired the pinned engine into `Producer` after the amendment took effect (constitution 1.4.0, 2026-12-15), and its real-device layout replay checks are recorded in its [T147 acceptance record](tasks.md). |
| IV. Catalogs and Handshake Before Rendering | Pass for design. Mid-session handling is open. | The catalog is a pinned manifest and set of parts fetched at sync. The separately pinned font bundle supplies the app fonts used for server text. The consumer sends its catalog version, and the producer guards against components from another version. T095–T100 cover device changes. #340 slice 2 covers viewport changes, and T128 covers font changes. The producer catalog is a later feature. |
| V. Real-Time, Self-Recovering, Secure Connection | Deviation | This feature ships no transport, so it ships no encryption or recovery. See Complexity Tracking. No public API exposes a transport type. |
| VI. Test-First | Pass | Tests first, hand-written fakes, compile tests for the compiler plugin, a contract test module, build cache tests, and a device check per story. |
| VII. Evidence Over Assumption | Pass | The two riskiest questions were answered by experiment before the design. What is not checked is listed with the task that settles it. Bounds are named, the scale gate measures the build at 20,000 components, and a load test measures the producer. |
| VIII. Small Public API, Simple Design | Pass, with a noted risk | Each contract file lists the few public types. The compiler plugin uses experimental compiler APIs and one workaround in compiler internals. Neither is in a public API of the libraries, and both are covered by tests that must pass before a new Kotlin version is supported. The build-time `catalog-model` boundary is described under Principle II. |
| IX. Versioned Producer, Old Apps Keep Working | Pass | Contract version in the introduction, one saved catalog and one bridge per catalog version, screens registered per catalog version, a version served only while it has screens, clear refusals, and a compatibility matrix in the contract tests. |

The [update pipeline](../../docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md) has a benchmark harness, acknowledgements and render-on-demand flow control (T131–T134). The document reconciler and the remaining apply, measurement and display work (T135–T141) are done. T145 records the device acceptance results, including the SC-020 checkpoint after T140. SC-020 still failed its 50 ms limit once SC-017 and SC-019 were met, so T143 and T144 send only what changed. With it SC-020 is met on the phone, and SC-017 is not ([results](measurements.md#sc-017-to-sc-021-with-patches-on-the-moto-g6-382-and-383)). The Layoutlib gate applied to T147, which is now checked.

## Project Structure

### Documentation (this feature)

```text
specs/001-consumer-catalog-bridge/
├── plan.md              # This file
├── research.md          # Experiment results, decisions, what was checked
├── design/              # One design file per task, linked from research.md
├── data-model.md        # Entities, session states, the guard
├── quickstart.md        # How to prove the feature end to end
├── contracts/
│   ├── catalog-bundle.md # The catalog the two builds share: manifest and parts
│   ├── build-tooling.md # What the build does on each side
│   ├── messages.md      # The messages both sides share
│   ├── producer-api.md  # What a server developer writes
│   └── consumer-api.md  # What an app developer writes
├── checklists/
│   └── requirements.md
└── tasks.md             # Written by /speckit-tasks, not by this command
```

### Source Code (repository root)

```text
settings.gradle.kts
build.gradle.kts
gradle.properties                    # ssrcompose.compiler.plugin.id: the one home of the compiler plugin id
gradle/libs.versions.toml            # versions, libraries, and every plugin id (convention plugins with no version)
build-logic/                         # convention plugins as Plugin classes, registered in gradlePlugin { }

core/                                # Kotlin Multiplatform: jvm, android
└── src/commonMain/kotlin/dev/tonholo/ssrcompose/core/
    ├── annotation/                  # @ConsumerComposable, @ProducerComposable
    ├── catalog/                     # CatalogVersion only: a label
    ├── handshake/                   # Introduction, DeviceContext, AppIdentity, Answer
    ├── data/                        # DataValue, ValueKind (the one definition of value kinds)
    ├── message/                     # messages, MessageFrame, MessageCodec, the CBOR and JSON codecs
    ├── document/                    # ScreenDocument, DocumentNode and the document values (research.md R20)
    ├── font/                        # FontBundleVersion, the font bundle format and its reader (contracts/font-bundle.md)
    ├── fingerprint/                 # Fingerprint, the SHA-256 of a catalog or font file
    └── connection/                  # Connection

core-testing/                        # Kotlin Multiplatform: jvm, android. Published test support for core
└── src/
    ├── commonMain/kotlin/dev/tonholo/ssrcompose/core/testing/   # InMemoryConnection and RandomDocuments
    └── commonTest/kotlin/dev/tonholo/ssrcompose/core/testing/   # InMemoryConnectionTest

catalog-model/                       # Kotlin JVM, build time only
└── src/main/kotlin/dev/tonholo/ssrcompose/catalog/
    ├── model/                       # ChoiceList, Parameter, ComponentDescriptor, PartName (kinds from core)
    ├── bundle/                      # CatalogManifest, CatalogPart, reader, writer, size cap
    ├── validation/                  # one part, and the checks across parts
    ├── index/                       # the index the compiler plugin reads, format from T031a
    └── options/                     # CompilerPluginOptions and the generated plugin id (buildconfig)

consumer/                            # Kotlin Multiplatform: android
└── src/
    ├── commonMain/kotlin/dev/tonholo/ssrcompose/consumer/
    │   ├── SsrScreen.kt
    │   ├── ComponentBindings.kt
    │   ├── ScreenProblem.kt
    │   └── internal/                # session/, document/ (the positioned layout and node drawing), read/ and device/ by role, renderer index
    ├── androidMain/
    ├── commonTest/
    └── androidDeviceTest/

producer/                            # Kotlin JVM
└── src/
    ├── main/kotlin/dev/tonholo/ssrcompose/producer/
    │   ├── Producer.kt, ProducerBuilder.kt, ConsumerComponent.kt
    │   ├── RemoteAction1.kt, Callback.kt, Consumer.kt, LocalConsumer.kt   # T065 folds RemoteAction1 into RemoteAction.kt with the other four
    │   ├── ProducerLimits.kt, ProducerEvent.kt, UnplaceableBridge.kt   # UnplaceableBridge is read by the compiler plugin
    │   ├── ListValues.kt, LocalSwitcher.kt, ConsumerFonts.kt   # list helpers for bridges, the local switcher and the session's font bundle (research.md R18, R20)
    │   └── internal/                # the screen scene and its document reader, holes and measuring rounds, font loading, snapshot notifier, session, screen registry, actions, guard, validation
    ├── test/
    └── loadTest/

compiler-plugin/                     # Kotlin JVM, K2
└── src/
    ├── main/kotlin/dev/tonholo/ssrcompose/compiler/   # SsrCompilerPluginRegistrar, SsrCommandLineProcessor, SsrNames
    │   ├── fir/                     # ComposableAnnotation shared by consumer and producer FIR generators
    │   ├── ir/                      # PluginOrderGuard and PluginOrderDiagnostics shared by consumer and producer IR steps
    │   ├── consumer/                # FIR checker, fragment writer
    │   │   ├── slot/                # SlotParameterMapper
    │   │   └── renderer/            # RendererKey, RendererNames
    │   │       ├── diagnostic/      # RendererDiagnostics
    │   │       ├── fir/             # RendererDeclarationGenerator
    │   │       │   └── checker/     # RendererCheckersExtension, RendererComposableChecker
    │   │       └── ir/              # RendererBodyGenerator, RendererIrGenerationExtension
    │   └── producer/                # BridgeCatalog, BridgeCatalogLoader, BridgeClassRule, BridgeComponent, BridgeKey, BridgeLimits, BridgeParameterDescription, BridgeParameterMapping, BridgeRequest, NamedBridgeComponents, ProducerNames, UnplaceableComponent, BridgeExtensionRegistration
    │       ├── scan/                # ComponentNameSource, ExcludedSources, ScanRoots, SourceNameScan
    │       ├── fir/                 # BridgeDeclarationGenerator, BridgeFirExtensionRegistrar, RefusedBridgeCheckers, UnplaceableBridgeMarker, UnplaceableBridgeCheckers, UnplaceableBridgeCheckRegistrar
    │       ├── ir/                  # BridgeBodyGenerator, BridgeIrGenerationExtension
    │       └── diagnostic/          # the compile error of a component that cannot be placed
    └── test/
        ├── kotlin/                  # compile tests with kotlin-compile-testing
        └── resources/fixtures/      # *.fixture.kt sources, a source folder for the IDE, not compiled

tooling/                             # Kotlin JVM: part, bundle, check, dump, sync, verify, lock file, index step
gradle-plugin/                       # thin Gradle wrapper over tooling: one KotlinCompilerPluginSupportPlugin
toolchain-plugin/                    # thin Kotlin toolchain wrapper over tooling

contract-tests/                      # test-only: producer output through the consumer's reader

samples/
├── catalogs/                        # the only files the two sample builds share: one folder per version
├── app/                             # its own build: Android app with marked composables
├── server/                          # its own build: JVM server with a WebSocket connection
├── toolchain-probe/                 # the smallest Kotlin toolchain project, for the early experiment
└── toolchain-server/                # the sample server set up for the Kotlin toolchain

poc/                                 # unchanged, reference only
```

Module dependencies:

| Module | Depends on |
|---|---|
| `core` | nothing in this repo |
| `core-testing` | `core`. Published, and added by other modules and by library users as a test dependency only. `core` never depends on it |
| `catalog-model` | `core`, for `CatalogVersion`, `ValueKind`, `Fingerprint` and the identifier rule |
| `consumer`, `producer` | `core` |
| `compiler-plugin`, `tooling` | `catalog-model`. The tests of `compiler-plugin` also use `producer`, as a test dependency only, because the compile tests of the bridges need `ConsumerComponent` and `RemoteAction1` on their classpath |
| `gradle-plugin`, `toolchain-plugin` | `tooling`, and `catalog-model` for the compiler plugin's id and option names |

How the build is written, following the owner's pattern in the thunderbird repository (its `build-plugin` and the pii-safe compiler plugin):

- Convention plugins in `build-logic` are Plugin classes, each registered in the `gradlePlugin { plugins { } }` block of `build-logic/build.gradle.kts` with an id `dev.tonholo.ssrcompose.conventions.<concern>` and its implementation class. Each id is listed in `gradle/libs.versions.toml` under `[plugins]` with no version, and a module applies it with `alias(libs.plugins...)`. There is no precompiled script plugin, and no module build file writes a plugin id as a string.
- The compiler plugin id has one home: the `ssrcompose.compiler.plugin.id` property in the root `gradle.properties`. The buildconfig Gradle plugin (`com.github.gmazzo.buildconfig`, listed in the catalog) turns it into one generated constant in `catalog-model`, next to the option names. `compiler-plugin`, `gradle-plugin` and `toolchain-plugin` all read that one constant. It is not a constant in `core`, and no literal compiler plugin id appears anywhere else, including the toolchain plugin's yaml files.
- The option names of the compiler plugin are written once, in `catalog-model` (`options/CompilerPluginOptions.kt`). It is the one module that `compiler-plugin` and both build-tool plugins can see without touching `core`: `compiler-plugin` depends on it already, and `gradle-plugin` and `toolchain-plugin` depend on it for the id and these names, as the module table shows. T113 creates both.
- The Gradle plugin `dev.tonholo.ssrcompose` is one `KotlinCompilerPluginSupportPlugin` class. It adds `core`, which holds `@ConsumerComposable` and `@ProducerComposable`, to the compile classpath of each compilation by itself, at the plugin's own version, so a developer applies this one plugin and adds nothing else to mark composables. It is registered in the `gradlePlugin` block of `gradle-plugin/build.gradle.kts` and listed in the catalog as `ssrcompose`.
- Compile tests use kotlin-compile-testing. Their sources are `*.fixture.kt` files under `compiler-plugin/src/test/resources/fixtures/`. That folder is added as a test source folder, so the IDE reads the fixtures as Kotlin, and `*.fixture.kt` is excluded from test compilation.
- Our own samples apply the Gradle plugin through the catalog with `alias(libs.plugins.ssrcompose)`, from the first task that needs it (T056 and T057); T007 creates the sample builds without it, since the plugin exists only after T024. Each sample build reads the root `gradle/libs.versions.toml` as its `libs` catalog.

Not checked: the buildconfig plugin's version against Maven metadata, which T001 checks when it adds it.

**Structure Decision**: four deliverables as modules at the root (`core`, `consumer`, `producer`, `compiler-plugin`), the published `core-testing` test-support library, the build-time `catalog-model` library, the tooling library and its two build-tool wrappers, one test-only module, and samples as separate builds that share none of their own code: each uses only the root build, its version catalog and the shared folder of catalogs. `poc/` stays a separate Gradle project and nothing depends on it. The reasons are in [research.md](research.md), sections R5, R11 and R17.

How the build handles the catalog:

- On the app side, the compiler plugin writes one fragment per source file. A cacheable step in each module with marked composables, `ssrCatalogPart`, merges that module's fragments into its part. A step in the module that sets the catalog version, `ssrCatalogBundle`, collects the parts of the modules it depends on, runs the checks across parts, and writes the manifest. `ssrCatalogCheck` compares the bundle with the saved one of the same version, and `ssrCatalogDump` saves it.
- On the server side, `ssrCatalogSync` fetches and pins, and `ssrCatalogVerify`, part of the normal check, fails when a saved catalog no longer matches its lock file or its manifest. A cacheable step per held catalog, `ssrCatalogIndex`, turns the saved bundle into an index. The compiler plugin reads only the index. The index is internal, is not shared between builds, and its format is binary ([research.md R16](research.md#r16-scale-and-build-performance)).
- A bridge declaration is created only for a component the server module names, so a module that calls 20 of 20,000 composables does not pay for the rest. Each server module that calls bridges holds the catalogs it needs and creates the bridges it names ([research.md R9](research.md#r9-one-bridge-per-held-catalog)). The plugin finds the names by scanning the source folders of the module on every compile. A real use of a named component with more parameters than a created bridge can compile with, or in a class over the function limit, is a clear compile error. A name that only appears in a comment or a string does not fail the build ([research.md R16](design/R16-scale-and-build-performance.md#named-bridges-in-the-real-plugin)).
- Every step declares its inputs and outputs with relative paths and no timestamps, so the build cache can reuse its results across machines.

Delivery order, with the riskiest unknowns first and something visible on a device early:

1. Root build and the module shape, proved by building it, then the `catalog-model` module and the move of the catalog code out of `core`.
2. Run the remaining catalog variant, renderer, bridge argument, recomposition and build-scale experiments inside the real modules. For T030, the Kotlin toolchain 0.14.0 IR-step probe (Kotlin 2.5.0, Compose Multiplatform 1.13.0) confirmed on the JVM app producer-mode module that explicit intended order passes and rewrites `BasicText` to `ScaledBasicText`, while reversed order and default order (no flag) fail there with `PLUGIN_ORDER`. The Android consumer-mode fixture compiled successfully with the intended flag present and did not exercise producer IR ordering ([research.md R2](design/R2-plugin-order.md#the-order-of-the-two-compiler-plugins-is-a-correctness-matter) and [R5](design/R5-build-tool-plugins.md#the-kotlin-toolchain-probe-t030)). T030 stays unchecked until independent evidence review and merge complete. Whether T101's toolchain plugin can inject the compiler plugin and order flag remains open ([research.md R5](design/R5-build-tool-plugins.md#open-risk-for-t101)).
3. Story 1: render a screen on the producer and draw it on a device in an app with an empty catalog. Verify that server state updates the screen and that the app can scroll and read server text.
4. Story 2: mark, produce, sync, index, bridge and place an app composable inside that screen. Use separate sample builds, collect parts from multiple modules and check the build cache.
5. Story 3: callbacks.
6. Story 4: slots.
7. Story 5: several catalog and contract versions, screens per catalog version, the guard and refusals.
8. Story 6: device values and mid-session changes.
9. Cross-cutting work: the full Kotlin toolchain plugin, load tests, build measurements at 20,000 components, ADRs and documentation.

Decisions that become ADRs when implemented are listed in [research.md](research.md), section R15.

### Viewport on first open and on resize (#340)

The app tells the producer the room a screen has, in the `viewport` of `OpenScreen` and `ViewportChanged` ([messages contract](contracts/messages.md)). Before slice 1 the app sent the full window size and ignored the room `SsrScreen` really gets. The owner approved splitting the fix into two slices, each in its own pull request with `Refs #340`. Issue [#340](https://github.com/dev-tonholo/ssr-compose/issues/340) stays open until slice 2 lands, because the live resize is part of that issue.

Slice 1 is the first viewport, in [PR #453](https://github.com/dev-tonholo/ssr-compose/pull/453), which is awaiting merge. Its loading size is option C of the architect's report on that PR, which the owner approved on 2026-12-19. All of it is in `consumer`: `SsrScreen` gets no viewport parameter, `core` and `producer` do not change, and an older producer reads the same message.

- Measure: a layout modifier after the caller's modifier records the constraints of the real layout pass and passes them on unchanged. A lookahead pass plans a target the screen may never get, so it records nothing, and neither does an intrinsic query. A bounded side is the constraint given, and an unbounded side falls back to the window's side. A side of 0 is not recorded. A side above 100,000 dp is capped there, since `Viewport` and the messages contract (rule 5a) allow each side above 0 and at most 100,000 dp. The session waits for a usable space before it opens the connection, and `OpenScreen` carries the latest space on the first open and on every retry. A retry from an error does nothing while a newer document waits behind it to be measured, because that document takes the error's place once it is measured.
- Lifetime: one session identity (screen, catalog version and app) owns one measured space, and both live and are replaced together. A new screen, catalog version or app at the same place starts with no space and waits for a real, usable measure of its own, also when the constraints did not change. A retry or a reconnect in the same session waits for a real layout of its own loading state and opens with that room, or with the last usable space when that room is 0, even if the pane has collapsed since. A problem records nothing, and a document never records a space to open with.
- Loading size: while the screen shows nothing (`Connecting`), it answers each minimum and maximum intrinsic query with at least the window's side on that axis. The parent's constraints still cap that answer, a fixed 0 from the parent stays 0, and the window never replaces an actual 0. A parent that sizes the screen by intrinsic size therefore gives it room to load, and that room is the viewport sent. While a document shows, each query answers with the window's side and leaves the document out, so the room the parent gives never depends on the document. While a problem shows, the queries pass through. The consumer sizes only its own empty box, so the producer stays the only authority on document layout (rule 14).
- Unchanged: no composition reads the space, so a measured change recomposes nothing. `Introduce` and `DeviceChanged` keep the window size.

Tests come first, through the wire and the host's size. They cover padding in the screen's own modifier, a sibling above the screen, no space yet, a space that changes during the handshake, a retry after a change, a side that drops to 0, a retry or reconnect that waits for its own loading layout, a reply that arrives late during that wait, and a retry tapped while a newer screen waits behind the error. The tests of the window fallback for an unbounded side, of the 100,000 dp cap, of a lookahead target with no real space, of a parent that asks for intrinsic sizes and then gives no room, of a parent that sizes the screen by its minimum height (the room while a document shows, or the problem's own size while a problem shows), of a collapsed parent, of a new screen in the same place, with the same space or with a problem showing, of a new screen, catalog version or app in the same place while the space is 0, of a pane that collapses while a problem shows, of a space that arrives after the session starts and before the app is accepted, of the measure request that only the loading layout answers, and of three intrinsic parents (a minimum or maximum height parent that loads with the room given, a smaller parent that caps a minimum height parent, and minimum and maximum width parents) are in the stacked [PR #454](https://github.com/dev-tonholo/ssr-compose/pull/454), not in this slice. What slice 1 cannot do yet, such as a screen opened under the keyboard keeping the smaller layout until slice 2 or a retry where before it was sized for the full window, is in the Viewport section of [limitations.md](../../docs/limitations.md), which changes with each slice. Slice 1 is checked with `./gradlew :consumer:jvmTest :contract-tests:jvmTest`, then `./gradlew build` and `./gradlew check --configuration-cache`, and on a physical device, where the end of the sample's long screen must sit above the bottom inset. Raw device captures stay in local QA records and are never committed. Their summaries are in [research.md](measurements.md#340-slice-1-device-verification-pr-453).

Slice 2 is live resize. It is not part of T125 part B or T051 slice 7, which are now tracked without it, and it ships ahead of T097 and T128. This supersedes part of decision 3 of 2026-12-05 in [research.md R22](design/T051-producer-and-session.md#the-producer-its-builder-and-the-session-t051-55), which is kept there as superseded. Slice 2 does not restart the session: a `ViewportChanged` updates the open scene, and `OpenScreen` is not sent again, because the producer would close the screen and lose its state.

- 2a, producer, lands first: the scene thread applies the newest size under the scene lock before the next render, keeping one frame in flight. A `ViewportChanged` that arrives while an `OpenScreen` waits must update that request. With no open screen it is dropped, and the next open carries the newest space. Either order is safe on the wire, since each side ignores or never sends the message.
- 2b, consumer: while a document shows, the room is read from the parent's constraints as it is while loading, never from the size of the screen. A side of 0 is no room, and a problem, a lookahead pass and an intrinsic query record nothing. After `OpenScreen`, a room that stayed the same for 100 ms is sent as `ViewportChanged`, unless it equals the last viewport sent. It shares the 20 messages per second limit with `ComponentMeasured` and goes before waiting reports, but after a queued `ScreenApplied` and, once a document is confirmed, after its `ScreenApplied`. A new document or a problem does not drop a waiting viewport. A change of the room does, and an `OpenScreen` replaces it. Until the new document arrives, the old one stays at the top start corner and is not cut. 2b is measured on the Moto G6 before it ships.
- Full rotation no longer waits for T097: the producer now follows the device value, so the orientation changes with it.

The benchmark of [#444](https://github.com/dev-tonholo/ssr-compose/issues/444) must not mix states. Slice 1 changes the benchmark's viewport, so its numbers shift, and the band of placed rows near the viewport changes too ([ADR 0041](../../docs/adr/0041-a-scroll-places-only-the-children-near-its-viewport.md)). Each baseline and candidate pair runs on one #340 state on both sides. Slice 1 merges only after a running series ends, and the pair is run again on the new state.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| Principle V: no encryption and no connection recovery in this feature | The spec puts transport, recovery and encryption in the later connection feature. The libraries ship only a `Connection` interface and an in-memory one for tests. The sample socket is cleartext, bound to the local machine, for development only. | Adding a secure, self-recovering transport now would pull a whole feature into this one, and would pick a transport before the measurements principle V asks for. |
| The consumer side may work from Gradle only, if the Kotlin toolchain cannot do what T030 left unproven for an Android library | The constitution asks for every step to work from every supported build tool. The producer side is expected to work from both. | T030 found that the Kotlin toolchain builds a debug Android library with the compiler plugin (a `kmp/lib` module with the `android` platform, see [research.md R5](design/R5-build-tool-plugins.md#the-kotlin-toolchain-probe-t030)). Still unproven: the release variant, `kotlin package`, publishing the AAR, and a Kotlin Multiplatform library with other targets next to Android. Holding the whole feature until the toolchain can do these was turned down by the owner. This row is removed when they are proven. |
| Experimental compiler APIs and one workaround in compiler internals for enum entries | The owner's design has a real enum per choice list, and the compiler's typed API cannot create enum entries. Top-level generation is itself marked experimental. | A class with one constant per choice is the fallback if the workaround breaks in the IDE or in a new Kotlin version. It was not chosen first because it does not match the owner's example and loses the exhaustive `when`. |
| A test-only module, `contract-tests`, and samples as two separate builds | Principle VI asks for the producer's output to run through the consumer's reader, and principle II forbids the two libraries from depending on each other. The spec requires proof that a server builds with none of the app's code. | Tests inside either library would put the other on its build. Separate sample builds prove the server can build without the app’s code and use the pinned catalog and font bundles. |
| Compose UI desktop and Skiko on the producer, with a process-wide inspector flag ([ADR 0015](../../docs/adr/0015-producer-renders-with-compose-ui-foundation.md)) | Principle I needs the producer to measure and arrange screens, and the owner wanted server developers to write normal Compose. Real foundation laid out on a plain JVM and its result is readable through public semantics and inspector API only with `isDebugInspectorInfoEnabled` set for the process. Skiko needs a native runtime jar for each server OS. | Layout composables of the library's own would need a layout engine of our own on the producer and a second set of names for server developers. A draw-op document turns text into glyphs, and reading the internal `LayoutNode` tree depends on internal API. |
