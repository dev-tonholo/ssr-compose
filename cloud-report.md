# Triage of the remaining tasks and issues

Base: `main` at `fb75ea90`. Every statement comes from reading the code and documents, except where a command is named under "Commands".

Path prefixes: `P/` is `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`, `C/` is `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`, `K/` is `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/`. Sizes are changed lines, estimated.

## Tasks of `tasks.md`

| Task, issue | Title | State | What exists | What is missing | Blocker | Files that change | Size |
|---|---|---|---|---|---|---|---|
| T030 #33 | Experiment, the Kotlin toolchain | done | `samples/toolchain-probe/`; research.md R2 and R5 (`research.md:40`, `:74`); PR #458 merged 2026-12-20 | only the tick and closing #33 | none | `tasks.md:100` | 1 |
| T043 #47 | TestKit tests of the catalog tasks | blocked | other TestKit tests in `gradle-plugin/src/functionalTest/`; none of the three named files | all of it. The tests should ship with the code of T047 (#51), not alone | T047 #51, which needs #49 and #50 | `gradle-plugin/src/functionalTest/` | 800 |
| T103 #112 | Load test source set and task | partly done | source set and `loadTest` task in `producer/build.gradle.kts`; `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/` | 10 catalog versions, time to accept, the invalid input phase, the state write phase | #386 (branches `test/386/*`) | `producer/src/loadTest/` | 300 |
| T105 #114 | Collect the parts of several modules | blocked | `CatalogBundleStep.run(catalogVersion, partFiles, outputFolder)` on `feat/49/catalog-part-and-bundle` already takes any part files | the Gradle wiring `gradle-plugin/.../tasks/BundleInputs.kt`, `MultiModuleCatalogTest.kt` | T047 #51 | `gradle-plugin/` | 300 |
| T106 #115 | `docs/editor-setup.md` | open, can start | facts in `design/R16-scale-and-build-performance.md`, "Named bridges in the real plugin" | the page. The owner's hand check needs T047 | none for the page | `docs/editor-setup.md`, `research.md` R13 | 80 |
| T107 #116 | ADRs 0003 to 0008 | open, can start | research.md R1, R2, R4, R6, R9, R10, R11, R17; numbers 0003 to 0008 are free | six files and six index rows | none | `docs/adr/` | 300 |
| T108 #117 | API documentation of public types | partly done | explicit API mode (`PublishingConventionPlugin.kt:55`); the public list in `data-model.md` | KDoc on about 40 declarations in `K/` | none. Goes after #294 slice A (same file `DocumentNode.kt`) | `K/` | 150 |
| T109 #118 | Agent files | partly done | module map in `.ai/guidelines.md` already has `catalog-model` | `registry.md` and `build-and-verify` only know `poc/`; `architecture.md` rule 1 and the `testing.md` table are stale | part 1: none. Part 2 (`guidelines.md`, `rules/`): owner approval | `.ai/` | 120 + 60 |
| T110 #119 | README, CONTRIBUTING, CHANGELOG, getting started | partly done | README is current for most of story 1 | `CONTRIBUTING.md` setup runs only `poc/`; `CHANGELOG.md` lists only the PoC; no getting started page | the page: #51, #52, #59. The rest can start (no brief, see below) | `README.md`, `CONTRIBUTING.md`, `CHANGELOG.md` | 80 now, 200 later |
| T111 #120 | Security check of the whole diff | blocked | none | the check | it is the last task: all six stories | any | unknown |
| T114 #129 | TestKit tests for build performance | blocked | `SsrComposeBuildCacheTest.kt` covers the compile, not the catalog steps | `CatalogBuildCacheTest.kt`. Ship it with T047 | T047 #51 | `gradle-plugin/src/functionalTest/` | 400 |
| T115 #131 | Measure the finished build at 20,000 components | blocked | `SyntheticCatalog.kt` in `catalog-model/src/testFixtures/` | all of it | T047, T105, T114, and two machines with a shared cache | `gradle-plugin/src/functionalTest/`, research.md R16 | 400 |

## Issues without a line in `tasks.md`

| Issue | Title | State | What exists | What is missing | Blocker | Files that change | Size |
|---|---|---|---|---|---|---|---|
| #452 | dp rounding in `ScreenProblemMessageTest` | open, can start | `assertDpEquals` with 1 dp of tolerance (`consumer/src/androidDeviceTest/.../testing/DpAssertions.kt:6`) | use it at `ScreenProblemMessageTest.kt:60-61` | none to repair. A phone to see it pass there | one test file | 5 |
| #474 | A component that changes size late overlaps | open | `LocalStateLedMeasurements`, off by default (`C/LocalStateLedMeasurements.kt:9`) | the decision on the default; the cut at the old box | owner (question 2), then a device | `C/` | 100 to 300 |
| #473 | Material 3 in server screens | open | refusals listed in the issue and `docs/limitations.md:69` | a list of every refused component, then one design for each cause | design (system-architect) | `P/internal/reader/`, `K/document/` | large |
| #472 | Coroutines in `producer` | partly done | `Revisions`, `SnapshotNotifier` and `SceneThread` are converted | `MeasuringEventQueue` (brief) and `SceneLock` | `SceneLock`: owner (question 1) | `P/internal/measuring/MeasuringEventQueue.kt` | 200 |
| #442 | Key navigation and a far focusable | open | limit written at `docs/limitations.md:115` | a look at `BringIntoViewRequester`; a focus aware band | the owner accepted the limit; needs a device. A desktop test could check bring into view | `C/internal/document/` | unknown |
| #294 | Immutable collections | partly done | catalog entry `kotlinx-collections-immutable = 0.5.2`; `producer` and `consumer` use the library in part | R21 slices A to F | A: none (brief). B: #52. C to E: #52 and #343. F: after E | A: `core`, `build-logic` | A 200 |
| #287 | Dialog and Popup in the off-screen tree | open | the limit is in `contracts/consumer-api.md` | a design | design (system-architect) | `C/internal/measure/` | unknown |
| #280 | Intrinsic sizes of app components | open | refusal `ComponentIntrinsicSize` (`P/internal/reader/NotSendableReason.kt:39`) | wire fields, device measuring | design and a public wire change (question 8) | `core`, `producer`, `consumer` | large |
| #240 | Dependency check plugin | open, can start | ADR 0027 | the plugin, baselines, an ADR | none | build files (brief) | 100 plus baselines |
| #250 | Server text with several styles | open | refusal `SeveralStyles` | a design | design (system-architect) | `core`, `producer`, `consumer`, `producer-text-layoutlib` | large |
| #224 | Text style fields that change layout | partly done | every listed field is refused, not dropped (`P/internal/reader/TextReading.kt:163-170`) | carry the fields, or accept Material's default | owner (question 4) | `K/document/TextStyleSpec.kt`, both sides | 300 |
| #223 | Frame budget | partly done | measured: `producer/src/test/.../animation/AnimatingScreensScaleTest.kt`, report on `crew/report-223-animating-screens` | a decision; unchanged frames still render about 60 times a second | owner (question 5) | `P/internal/LiveScreen.kt` (held by #486) | 150 |
| #222 | `em` line heights | open | refusal `RelativeLineHeight` (`P/internal/reader/TextReading.kt:66`) | a way to carry or convert | owner (question 6) | `P/internal/reader/`, `P/internal/text/` | 150 |
| #213 | Text with its own decoration | open | refusals in the reader | a design with stable ids | design (question 7) | `P/internal/reader/`, `K/document/` | 300 |
| #194 | Open content model | partly done, mostly replaced | `Screen.content` is a `ScreenDocument` (`K/message/ProducerMessage.kt:21`); `ScreenContent` no longer exists; slots hold document nodes (`K/document/SlotContent.kt:18`) | nothing of the issue's own "Done when" still applies | owner (question 9) | none | 0 |
| #189 | Stand-ins in Dialog and Popup windows | open | device tests pin the limit (`SsrScreenProblemTest.kt`) | a design and a probe of paused composition | design, then a device. The comment reports two failures on a Moto G5 | `C/` | unknown |
| #186 | Report a mismatch outside the screen | open | none | who receives it | owner (question 10) | `core`, both sides | 300 |
| #183 | Stable placement identity | partly done | components are keyed by node id (`C/internal/document/PlacedNodes.kt:71`, `BoundComponent.kt:27`); `ChildStateKeptTest.kt:123` keeps state through reorder | a producer test that a server `key()` keeps the id, and the promise in the contract | owner (question 11) | `contracts/messages.md`, producer test | 100 |

## Briefs, in the order to start them

1. `briefs/472-queue-state-flow.md`
2. `briefs/294-immutable-slice-a.md`
3. `briefs/452-dp-rounding.md`
4. `briefs/117-public-kdoc.md` (after 2: both edit `DocumentNode.kt`)
5. `briefs/116-catalog-adrs.md`
6. `briefs/118-agent-files.md`
7. `briefs/240-dependency-guard.md` (after 2: both edit `gradle/libs.versions.toml`; after 5: both add rows to `docs/adr/README.md`)
8. `briefs/115-editor-setup.md`

1, 2, 3, 5, 6 and 8 change different files and can run at the same time. The part of T110 that can start now has no brief, because of the limit of eight.

## Questions for the owner

1. #472, `SceneLock` uses `synchronized`. Options: keep it as a recorded exception; a `Mutex`, which forces suspend all the way up and is not reentrant; remove it. Advice: keep it.
2. #474, `LocalStateLedMeasurements`. Options: on by default and remove the switch; keep it off. Advice: on by default, since content that never moves is worse than one round trip in the old box.
3. T109 part 2 changes `.ai/guidelines.md` and `.ai/rules/`, which the crew changes only with your approval. Do you approve? Advice: yes.
4. #224. Options: carry `lineHeightStyle` and the rest in the document; accept Material's default `lineHeightStyle` and refuse other values. Advice: carry `lineHeightStyle`, keep refusing the others. This also unblocks a part of #473.
5. #223. The measurement shows no need for a budget up to about 64 animating screens. Options: close with that; stop or slow frames that change nothing. Advice: a small issue for the unchanged frames, after #486, and close #223.
6. #222. Options: the document carries a unit; the producer sends the sp value whose converted size is the em result, with no wire change. Advice: the second, after a system-architect checks it against the 1.03 to 1.05 band of ADR 0023.
7. #213. Options: `Text` carries a decoration; the producer splits into a box and a text. Advice: ask the system-architect. Splitting needs an id that does not come from semantics.
8. #280 changes the wire. Do you want a design now? Advice: later, after story 3.
9. #194. Options: close it as replaced by the positioned document; keep it as the parent of the Server Rendering feature. Advice: keep only if #35 needs it, else close.
10. #186. Who receives the report: the server, an app callback, or both? Advice: an app callback first, with no wire change.
11. #183. Should the contract promise that a node keeps its id while the server keeps its `key()`? Advice: yes, with a producer test.

## Lines of `tasks.md` that are wrong or out of date

- T030 (line 100): "leave open until independent evidence review and merge complete" is met. It should be ticked.
- T043 and T114 (lines 188, 189): they are tests only. They should say that they land with T047.
- T103 (line 332): there is no `SessionLoadTest.kt`. The program is in `producer/src/loadTest/.../producer/load/` and T129 built its first part.
- T105 (line 198): `PartCollection.kt` in `tooling` may not be needed, since `CatalogBundleStep` takes the part files from its caller.
- T107 (line 336) is right. The title of issue #116 says ADR 0002, which is taken.
- T108 (line 337): the font types are public without a marker and `data-model.md` already lists them.

## Also out of date, outside `tasks.md`

- `design/R21-immutable-collections.md` pins `compose-runtime-annotation` 1.12.1 for Compose 1.12.2. The repository is on 1.13.0, which resolves `runtime-annotation:1.13.0`. ADR 0033 names 1.12.1 too.
- `research.md` R11 (line 302) no longer lists the right modules and targets.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :consumer:tasks --all -q` | 1, Maven Central answered 429 |
| the same with `-I <init script outside the repository>` that puts a Maven Central mirror first | 0 |
| `./gradlew -I <mirror> :consumer:compileAndroidDeviceTest` | 0 |
| `./gradlew -I <mirror> :<module>:dependencies --configuration <name>` for the four configurations of #240 | 0 each |

No test ran and no product file changed. No full build ran.

## Skipped and not checked

- Nothing that needs a device.
- #240: the plugin itself was not run. Its settings come from its 0.5.0 sources jar.
- #116 and #115: the worker reads the design files. This run read only the parts the briefs quote.
- The branches of #49, #50 and #486 were read only where a row names them.

## Noticed

- `git` history of this checkout is shallow, so old branches could not be compared with `main`.
- Other runs cover story 3 (`crew/report-triage-story-3`) and story 4 (`crew/report-triage-story-4`). Their briefs change `ScreenReader.kt`, `DrawnDocument.kt`, the compiler consumer checker and `RemoteAction`. None of the eight briefs here changes those files.
