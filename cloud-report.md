# Report: #194, contract text that is no longer true

## What was done

Six documents corrected against the code at `32636dd5`. No code changed. Branch `docs/194/contract-text`, last commit `26f6adc`.

| Commit | Subject |
|---|---|
| `6c61d06` | docs(spec): correct the producer contract to match the code |
| `67093c1` | docs(spec): correct the consumer contract to match the code |
| `41125f6` | docs(spec): mark the unbuilt parts of the messages contract |
| `d4798d2` | docs(spec): mark the unbuilt parts of the font bundle contract |
| `c8dc96e` | docs: correct the limitations to match the code |
| `26f6adc` | docs(spec): mark the quickstart steps that are not built yet |

I folded two small wording fixes into the producer and consumer commits after the first push, and updated my own branch with `--force-with-lease`.

## Path prefixes

- `P/` is `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`
- `C/` is `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`
- `K/` is `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/`
- `CP/` is `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/`
- `G/` is `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/`
- `S/` is `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/`

Line numbers in the first column are in the corrected files. "Added" means the old words stay and a short note was added.

## producer-api.md

| Line | Old words | New words | Proof |
|---|---|---|---|
| 42 | "like any composable:" | added: named families, choice parameters, callbacks with no argument and `LocalSwitcher` are not built (T128, T048, T065, T066, T127) | `P/ConsumerFonts.kt:20-21`, `CP/producer/BridgeParameterMapping.kt:12-19`, no `LocalSwitcher` or `RemoteAction0` in `P/` |
| 76 | "`clickable`" listed as supported | added: the click is not sent (T126) | `P/internal/reader/ScreenReader.kt:28,205` |
| 78 | `LocalSwitcher` described as working | added: not built (T127) | no declaration in `P/` |
| 79 | "when the app reports a change, the screen recomposes" | added: the producer ignores `DeviceChanged` | `P/internal/session/Conversation.kt:114-121` |
| 81 | bundles from the build or `fonts(...)` in `Producer { }` | added: not built, every `fontVersion` is refused (T128) | `P/ProducerBuilder.kt:43-51`, `P/internal/admission/Admission.kt:82` |
| 85 | `sceneTaskLimit` and `SceneThreadHeld` | added: not built | `P/ProducerLimits.kt:11-16`, `P/ProducerEvent.kt:57` is never constructed |
| 88 | "App components through the bridge:" | added: what created bridges accept today (T048, T065, T066, T076) | `CP/producer/BridgeParameterMapping.kt:12-19` |
| 93 | a throwing lambda emits `ActionFailed` | added: not built (T067) | `P/internal/session/Conversation.kt:114-121` |
| 94 | `RemoteAction0` runs on tap | added: only `RemoteAction1` exists | `P/RemoteAction1.kt:8`, `P/internal/reader/ScreenReader.kt:165` |
| 97 | optional slot with arguments gets no parameter | added: not built, the component gets no bridge (T076) | `CP/producer/BridgeParameterMapping.kt:18`, `CP/producer/NamedBridgeComponents.kt:19-31` |
| 141 | transitional `actions: ImmutableMap<...> = persistentMapOf()`; "The maps are `ImmutableMap`" | `actions: Map<...> = emptyMap()`; `Map` today, `ImmutableMap` with #294 | `P/ConsumerComponent.kt:23-29` |
| 143 | example bridge | added: does not compile until T065 | no `Callback` in `P/` |
| 167 | `items` is an `ImmutableList` | "a `List` (an `ImmutableList` with #294)" | `K/data/DataValue.kt:35` |
| 176 | callback sketch | added: not built (T065, T067) | no `Callback` in `P/` |
| 200 | required nullable parameter | added: not built for created bridges (T048) | `CP/producer/BridgeParameterMapping.kt:13` |
| 226 | events list | added: five events are not emitted | `P/ProducerEvent.kt:29-57`, no construction anywhere in `producer/src/main` |
| 236 | public API list | added: what is not built, and `ProducerBuilder`, `CatalogScope`, `ProducerDsl` | `P/ProducerBuilder.kt:14`, `P/CatalogScope.kt:9`, `P/ProducerDsl.kt:7` |
| 237-239 | "`Callback` ... (added in T065)"; "Everything else ... is internal" | "not built yet"; `ScaledBasicText` is public too | `P/ScaledBasicText.kt:43-45` |

## consumer-api.md

| Line | Old words | New words | Proof |
|---|---|---|---|
| 25 | the example marks a callback | added: callback and `ImmutableList` parameters fail the build (T064, #294) | `CP/consumer/ParameterKindMapper.kt:45-61,95-103,122-138` |
| 50 | `fonts` of `SsrScreen` | added: not built (T128) | `C/SsrScreen.kt:63-73` |
| 51 | "The developer supplies only `app`" | added: not built (T047) | `C/SsrScreen.kt:66` |
| 52 | "Nothing has to be registered by hand" | added: not built (T055) | `C/SsrScreen.kt:65` |
| 58 | `callback` can send a trigger | added: not built (T068) | `C/PlacedComponentScope.kt:47-96` |
| 92 | `ImmutableList<DataValue>` | `List<DataValue>` | `C/PlacedComponentScope.kt:87`, `C/PlacedComponentScopeOrNull.kt:57` |
| 95 | `list` gives an `ImmutableList`, `DataValue` is `@Immutable` | added: not built (#294) | `K/data/DataValue.kt:10-11` |
| 97 | a parameter can be `ImmutableList<T>` | `List<T>`, and `ImmutableList<T>` once #294 is built | `CP/consumer/ParameterKindMapper.kt:96` |
| 127 | `Mismatch` for an unknown family | added: not built (T128) | `C/internal/document/DocumentText.kt:21` |
| 284 | "Everything else in `consumer` is internal" | the `OrNull` reads and `LocalStateLedMeasurements` are public | `C/LocalStateLedMeasurements.kt:8-9` |

## messages.md

| Line | Old words | New words | Proof |
|---|---|---|---|
| 13, 17, 18 | `FontVersionChanged`, `Trigger`, `Switched` rows | added: not built | `C/internal/session/ConsumerSession.kt:255-297` sends none of them |
| 61 | `click` and `Switcher` | added: not built (T126, T127) | `P/internal/reader/ScreenReader.kt:28`, `C/internal/document/DrawnDocument.kt:47-77` |
| 91 (3c) | unknown family is a mismatch | added: such a text is not drawn (T128) | `C/internal/document/DocumentText.kt:21` |
| 93 (3e) | font switch | added: not built (T128) | `P/internal/session/Conversation.kt:115` |
| 102-104 (4, 5, 4a) | triggers and `Switched` | added: not built (T067, T127) | `P/internal/session/Conversation.kt:114-121` |
| 106-108 (6, 7, 7a) | limits, languages, failing lambda | added: not built; every reason is English | `P/internal/reason/ReasonTexts.kt:8-36` |
| 109-110 (7b, 8) | trigger limit, frame limit | added: not built (T067, T127, T088) | `P/internal/session/Conversation.kt:125-132` |

Rules 3b, 3f, 13, the paragraph above rule 1, the pending paragraph of `consumer-api.md` and everything about resizing were not touched.

## font-bundle.md

| Line | Old words | New words | Proof |
|---|---|---|---|
| 49 | the producer checks font files at start | added: not built (T128) | `P/ProducerBuilder.kt:43-51` |
| 54 | how the two sides agree | added: what is not built (T128) | `C/SsrScreen.kt:63-73`, `C/internal/session/ConsumerSession.kt:204-209`, `P/ConsumerFonts.kt:20-21` |

## docs/limitations.md

| Line | Old words | New words | Proof |
|---|---|---|---|
| 15 | "refused even if their font bundle version passes admission" | no version can pass; the app is refused (#385) | `P/internal/admission/Admission.kt:82`, `P/ProducerBuilder.kt:43-51` |
| removed section "Unplaced measured children" | an unplaced child can still appear (#268) | section removed; #268 is closed | `P/internal/reader/ScreenReader.kt:98`, `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReaderTest.kt:115` |
| 135 | unknown family shows `Mismatch` | not drawn; mismatch not built (#385) | `C/internal/document/DocumentText.kt:21` |
| 218 | Kotlin 2.4.21 | Kotlin 2.5.0 | `gradle/libs.versions.toml:3` |

## quickstart.md

| Line | Old words | New words | Proof |
|---|---|---|---|
| 72 (section 2) | dump, copy, sync read as working | added: not built (T047) | `G/SyncHook.kt:15-18`, run below |
| 128 (3) | a tap runs a lambda | added: not built (T067 to T070) | `P/internal/session/Conversation.kt:114-121` |
| 139 (4) | two composables in a slot | added: not built (T075, T079, T080) | `S/HomeScreenV1.kt:47` |
| 149 (5) | catalogs 1, 2, 3 | added: not built (T093, T094) | `samples/app/src/main/kotlin/dev/tonholo/ssrcompose/samples/app/MainActivity.kt:28`, `S/Main.kt:52-57` |
| 163 (6) | the screen follows the device | added: not built (T097, T099, T100) | `P/internal/session/Conversation.kt:114` |
| 182 (7) | the offline build needs catalogs and the publication | added: catalogs not built; build once online first | offline run below |
| 186, 196, 210 (8, 9, 10) | load test, toolchain sample, cache test | added: not built (T103, T101, T102, T047, T114) | runs below |

## Commands

Every Gradle shell had `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command | Exit | What it printed |
|---|---|---|
| `./gradlew build detekt` | 1 | `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" failed (runs as root). BUILD FAILED |
| `./gradlew build detekt --continue` | 1 | the same single failure and no other. I ran this form to see the rest of section 1 |
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 | BUILD SUCCESSFUL |
| `./gradlew -p samples/server -Dorg.gradle.jvmargs=... run` | stopped by me | "Sample server listening" |
| `./gradlew -p samples/app -Dorg.gradle.jvmargs=... assembleEmptyCatalogDebug` | 0 | wrote `sample-app-emptyCatalog-debug.apk` |
| `./gradlew -p samples/app ssrCatalogDump` | 1 | Task 'ssrCatalogDump' not found |
| `cp -R samples/app/ssr/catalogs/1 samples/catalogs/1` | 1 | cannot stat, no such file |
| `./gradlew -p samples/server ssrCatalogSync` | 0 | "ssrCatalogSync stand-in executed" |
| `./gradlew -p samples/server run` | stopped by me | "Sample server listening" |
| `./gradlew -p samples/app assembleCurrentDebug` | 0 | wrote `sample-app-current-debug.apk` |
| the Wi-Fi server command, with the loopback address for `<server-lan-ip>` | stopped by me | "Sample server listening" |
| the Wi-Fi assemble command, with the same address | 0 | BUILD SUCCESSFUL |
| `./gradlew --offline -p samples/server build`, before any online build of it | 1 | could not resolve `ktor-server-test-host` |
| `./gradlew -p samples/server build` | 0 | BUILD SUCCESSFUL |
| `./gradlew --offline -p samples/server build`, after it | 0 | BUILD SUCCESSFUL |
| `./gradlew :producer:loadTest` | 1 | task 'loadTest' not found |
| `./gradlew publishToMavenLocal` | 0 | BUILD SUCCESSFUL |
| `kotlin do ssrCatalogSync` and `kotlin build` | 127 | `kotlin: command not found` |
| `./gradlew :gradle-plugin:functionalTest --tests '*CatalogBuildCacheTest*'` | 1 | No tests found for given includes |
| `./gradlew -p samples/app assembleCurrentDebug`, twice | 0, 0 | BUILD SUCCESSFUL; no catalog step exists to report |
| `python3 .ai/scripts/check-links.py` | 0 | 284 relative links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | nothing |
| `git diff --stat 32636dd5` | 0 | six Markdown files |

There are no new tests, so there is no red output. Network could not be disconnected; `--offline` stood in for it.

## The code may be wrong

Nothing was changed for these.

1. `messages.md` rule 5a says an unreadable frame over the trigger limit is dropped without being decoded. `P/internal/session/Conversation.kt:125-131` decodes every frame first and only limits the report. A client can make the server decode without limit.
2. A text in an unknown font family is silently not drawn (`C/internal/document/DocumentText.kt:21`), while the contracts say the screen is a mismatch. Our producer never sends a family, and T128 lists the report as open work.
3. `S/PrintProducerEvents.kt:19` and the quickstart expect an accepted introduction in the server output, but `P/ProducerEvent.kt:10-59` has no event for it.

## The three records marked "Proposed"

No record was edited.

### ADR 0021

- Decision: every scene of the process runs on one daemon thread, with a lock as a guard and a watchdog that reports a screen that holds it.
- Built: the thread and lock yes (`P/internal/scene/SceneThread.kt:7-17`, `SceneLock.kt:3-6`, `LiveScreen.kt:73,108`). The watchdog and `sceneTaskLimit` no (`P/ProducerLimits.kt:11-16`).
- No longer true: `ImageComposeScene` of Compose 1.12.2 (now `P/internal/compat/SkikoSceneHost.kt:93`, 1.13.0); `ProducerObserver.onSceneThreadHeld`; the throughput figures predate layoutlib text.
- Changed by: ADR 0034 (the report goes through `Producer.events`). ADR 0029 and 0030 build on it.
- Accepting means: one composition that blocks stops every screen of the process, one process uses one core for scenes, and the watchdog is still owed.

### ADR 0022

- Decision: the Gradle plugin adds generated resources to each Android variant through AGP's variant API, with `compileOnly` on `gradle-api`.
- Built: yes, for the font version only (`gradle-plugin/build.gradle.kts:17`, `G/AndroidFontVersions.kt:17-47`, `K/font/FontVersionResource.kt:9`). The catalog version and renderer index are not (T047, T055), and the consumer reads no resource yet (T128).
- No longer true: "AGP 9.5.1" (now 9.5.3, `gradle/libs.versions.toml:4`); "the consumer is Android only" (point 4 of the supported types).
- Changed by: ADR 0036 (the consumer also targets Compose Desktop). No record replaces the decision.
- Accepting means: an AGP API the plugin is compiled against, the same class loader scope rule for apps, and no resource for a desktop app.

### ADR 0023

- Decision: the compiler plugin rewrites server `BasicText` into `ScaledBasicText`, which applies the device's font scale curve, and the reader refuses other text.
- Built: yes (`CP/producer/text/TextCallRewriter.kt`, `P/ScaledBasicText.kt:43-160`, `P/internal/reader/TextReading.kt:56-67,93-102`).
- No longer true: in a producer screen the copy does not call `BasicText`, layoutlib measures (`P/ScaledBasicText.kt:61-70`); the mark and reader order differ; "amended by ADR 0025" in the status, since 0025 was not chosen; T123 was dropped; Compose 1.12.2.
- Changed by: ADR 0026 (accepted, keeps 0023 in force), ADR 0038 (`onTextLayout` refused). `onScreenNotSendable` is now an event (ADR 0034).
- Accepting means: a plugin rewrite that must run before the Compose compiler and follow each `BasicText` overload, and refusal of Material `Text`, `autoSize` and inline content.

## Skipped

- Every step that needs a device: section 1b, install, launch, screenshots, taps and `adb`.
- The full Gradle check of the common rules: the brief says it is not needed.
- `contracts/build-tooling.md` and `catalog-bundle.md`: not in the brief.
- Compiler limits in `limitations.md` (150 functions, 255 bytes) were only spot checked, and the measured numbers in the contracts (throughput, draw counts, emulator observations) were not measured again.
- `producer-text-layoutlib` sources were not read line by line; no corrected sentence rests on them.

## Noticed and not changed

- `docs/limitations.md` still says "Last reviewed: 2026-12-13".
- The ADR 0023 row of `docs/adr/README.md` says "amended by 0025", which was not chosen.
- `messages.md` "Seams in core" says the sketch predates `ViewportChanged` and `ComponentMeasured`. It dates the sketch and is not wrong about it.

## Open questions

1. The scene watchdog has no task in `tasks.md` and I found no issue. I wrote "research.md slice 3a". Should it get an issue?
2. Is item 1 under "The code may be wrong" a bug to file? I left the contract as it is.
3. The callback build failure in `consumer-api.md` comes from reading the compiler plugin; no compile test was run for it.
