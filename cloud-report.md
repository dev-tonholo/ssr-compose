# Which promises of User Story 1 have no test (#35)

Base and last code commit: `32636dd5`. This run changed no code. The only commit is this report.

## Result in short

- Five promises are not true. The two that matter most to a user are lost scroll content and a deeply nested screen that the app cannot read.
- The worst untested area is how the app draws text: color, size, alignment, line height, `maxLines` and overflow have no test at all.
- Several drawing promises are held only by device tests. The workflow in `.github/workflows/pull_request.yml` runs no device test.

Short names used below: `consumer` paths are under `consumer/src/<set>/kotlin/dev/tonholo/ssrcompose/consumer/`, `producer` paths under `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/`, `core` paths under `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/`.

## Not true

Each was shown with a temporary probe test on the real producer and consumer, then deleted.

### 1. A scroll that the server moved or reversed loses content

Promises: spec US1 scenario 3 ("the remaining content is visible in the order and positions the producer laid out"), FR-034, and `verticalScroll` as supported in `producer-api.md`.

The producer reads child positions relative to the server's current scroll offset. The device always starts at offset 0 and cannot scroll before it. A column of five 200 dp rows in a 300 dp viewport was sent as:

```text
rememberScrollState(initial = 600 px, 120 dp at density 5)
  Scroll(h=300.0, contentH=1000.0, ys=[-120.0, 80.0, 280.0, 480.0, 680.0])
verticalScroll(reverseScrolling = true)
  Scroll(h=300.0, contentH=1000.0, ys=[-700.0, -500.0, -300.0, -100.0, 100.0])
```

A user would not reach the first 120 dp in the first case and would see blank space at the end. In the reversed case most rows are above the reachable area. The probe checked the document that the app received, not pixels on a screen. The cause is in `producer/.../internal/reader/ScrollReading.kt` and `ScreenReader.readScrollIn`.

Smallest test: `given a scroll the server moved, when read, then its children are placed from the content start`, in `producer`, `ScreenReaderTest` with the `ReadScene` fixture, and the same with `reverseScrolling`.

### 2. A deeply nested screen ends the conversation as unreadable

Promises: `messages.md` rule 3 (the producer sends `ScreenUnavailable` for a screen it cannot express as a document) and rule 11.

The codec refuses JSON nesting over 128 levels only when it decodes. The producer does not check depth when it encodes. With nested `Box`es that have a background:

```text
nested 60, 61, 62: shown
nested 63:         Problem(problem=AnswerUnreadable)
```

The user sees "The app could not read the answer from the server", a retry gives the same screen again, and no producer event was printed. Only boxes that are sent count, so a real screen needs about 63 of them inside each other. That is unusual, but the server developer gets no hint.

Smallest test: `given a screen nested past the frame limit, when opened, then it is refused as not sendable`, in `producer`, `ProducerSessionScreenTest` with `screenProducer`.

### 3. A blocked screen is never reported

Promise: `producer-api.md`, "When one task of a screen holds the scene thread longer than `sceneTaskLimit`, the producer emits `ProducerEvent.SceneThreadHeld`", and `ProducerLimits also has ... sceneTaskLimit`.

`ProducerLimits` has no `sceneTaskLimit`. `SceneThreadHeld` is declared and nothing emits it. A screen with `Thread.sleep(5_000)` in composition:

```text
PROBE first screen after 5587 ms
PROBE done            (no event was collected)
```

This matters because one blocked screen freezes every screen of the process. `research.md` plans it as R20 slice 3a, and `tasks.md` has no task for that slice.

### 4. A frame over a limit is decoded, not refused

Promises: rule 8 and the size part of FR-056. There is no frame limit. An `OpenScreen` padded to 67,108,943 bytes was decoded and the screen was shown (`PROBE state Showing`). `tasks.md` T088 (US5) says the frame limit is still open, so this is a known gap, listed here because rule 8 is in the brief's range.

### 5. `ScreenUnavailable` over an unhandled `Screen` sends `ScreenApplied`

Promise: rule 13, "A `ScreenUnavailable` that replaces a held `Screen` sends no `ScreenApplied` for it". `onUnavailable` calls `replaceWithProblem`, which always acknowledges. Probe in `ConsumerSessionAcknowledgementTest`:

```text
expected:<[]> but was:<[ScreenApplied(revision=1, shown=false)]>
```

A user sees nothing, because the producer ignores it. Either the code or the sentence is wrong.

## Not held, worst for a user first

1. The app draws server text in its color and size (FR-034, FR-082). Break B10 (color removed) passed every consumer host test. I did not break the size. I found no test, on host or device, that reads the color or the size of a drawn text. A user could see black text on a dark box, so a blank looking screen. Test: `given a text with a color and size, when drawn, then it is laid out with both`, `consumer` `jvmTest`, with `DesktopScene` and a `DocumentNode.Text`, reading the text layout result.
2. The app keeps `maxLines` and overflow (FR-034). Break B09 passed. A clipped or ellipsized text would wrap over the content below. Test: `given a text with one line and ellipsis, when drawn, then it shows one line ending in an ellipsis`, same place.
3. The app keeps alignment and line height (FR-034). Break B28 passed. Centered text would move left and lines would overlap or spread. Test: `given a centered text with a line height, when drawn, then it is laid out with both`.
4. The app draws italic (FR-034). Break B27 passed. Test: add italic to the test of item 1.
5. The producer reads the alignment of a text into the document. Break B40 passed all producer tests. `TextAlignReadingTest` tests only the mapping function. Test: `given a centered text, when read, then the document says center`, `producer`, `ScreenReaderTest` with `ReadScene`.
6. The producer reads italic. Break B41 passed all producer tests. Test: `given an italic text, when read, then the document says italic`, same place.
7. The producer reads the role of a box or text (FR-082). Break B42 passed all producer tests. An accessibility service would not say "button" or "switch". Test: `given a box marked as a switch, when read, then it is sent with that role`, same place.

## Half held

Held only by a device test, which no pipeline runs. Each break below passed all consumer host tests.

| Promise | Break | Device test that reads it |
|---|---|---|
| Background, border and shape are drawn | B11b | `androidDeviceTest/.../internal/document/DocumentDecorationTest.kt:30`, `DrawnDocumentPlacementTest.kt:66` |
| Accessibility description, heading and role reach the device | B12b | `androidDeviceTest/.../internal/document/DocumentSemanticsTest.kt:43` |
| The retry button of the default message works | B17b | `androidDeviceTest/.../SsrScreenTest.kt:193` |
| Text is drawn with the bundled Roboto, not the system font (FR-084) | B29 | `androidDeviceTest/.../internal/document/DocumentTextTest.kt:42` |
| Text weight is kept | B27 | same test |
| A document Compose cannot measure gives `AnswerUnreadable`, not a crash (rule 10) | B14 | `androidDeviceTest/.../SsrScreenSizeTest.kt:105` |

These device tests were read and not run.

Other parts that are open:

- Producer description of a node: break B39 fails only `producer .../internal/LiveScreenWakeTest.kt:224` and `:255`, which are about waking a screen. `ScreenReaderTest` checks no description.
- Semantics of a server text: break B43 fails only the same two tests. No test reads a heading on a text.
- Device font scale and layout direction reach the layout (FR-074): B21 and B22 fail `internal/scene/SceneDensityTest.kt:12` and `SceneSetupTest.kt:21`, which check the setup object. No session test opens a screen for a right to left or large font device and reads the document. `LiveScreenTest.kt:230` uses its own setup.
- The confirmed show across both sides (rule 3f): `contract-tests` `ConfirmedShowContractTest` failed 2 of 6 runs on untouched `main`, both right after a compile. See "What I noticed".

## Held

"Break" names the run in the next section. "read" means I read the assertion and did not break the code.

| Promise | Test | Break |
|---|---|---|
| A pending document is not shown (3b) | `consumer commonTest internal/session/ConsumerSessionShownDocumentTest.kt:42`, `:59` | B01 |
| A confirmed document is shown only after its report leaves (3f) | `consumer commonTest internal/session/ConsumerSessionConfirmedShowTest.kt:34` | B02 |
| One pixel or slot difference means not confirmed (3f) | `consumer commonTest internal/measure/PendingConfirmedTest.kt:91` | B03 |
| One `Screen` at a time on the app (13) | `consumer commonTest internal/session/ConsumerSessionOneFrameTest.kt:24` | B04 |
| A `ScreenUnavailable` shows its reason | `consumer commonTest internal/session/ConsumerSessionTest.kt:393` | B05 |
| Retry asks for the screen again | `consumer commonTest internal/session/ConsumerSessionTest.kt:508`, `:548` | B06 |
| Content with a problem is not placed (FR-037) | `consumer jvmTest internal/screen/PlacedOnlyWithoutProblemsTest.kt:30` | B07 |
| A `Screen` is done one frame after its first draw (13) | `consumer commonTest internal/screen/HandledEffectTest.kt:39` | B08 |
| Vertical scroll on the device, no message (AS3) | `consumer jvmTest internal/document/ScrollWindowTest.kt:75` | B13 |
| Horizontal scroll on the device | `consumer jvmTest internal/document/ScrollWindowTest.kt:91` | B30 |
| The problem screen's retry is wired | `consumer jvmTest SsrScreenViewportTest.kt:214` | B15 |
| A component with no binding is a mismatch | `consumer commonTest internal/document/DrawnDocumentBindingsTest.kt:296` | B16 |
| Every part is at the producer's place (FR-034) | `consumer jvmTest internal/document/PlacedGeometryChangeTest.kt:45`, `StableLayoutTest.kt:113` | B31 |
| A refusal or an ended connection reaches the user | `consumer commonTest internal/session/ConsumerSessionTest.kt:217`, `:302` | B32 |
| One `Screen` in flight on the producer (14) | `producer internal/LiveScreenWindowTest.kt:83`, `:110` | B18 |
| A state change sends a new screen (AS2) | `producer internal/LiveScreenTest.kt:82` | B19 |
| A failed or unsendable screen gives `ScreenUnavailable` (FR-052) | `producer internal/session/ProducerSessionScreenTest.kt:140` | B20 |
| `maxLines` is read into the document | `producer internal/reader/ExampleOneReaderTest.kt:57` | B23 |
| A vertical scroll holds all its content | `producer internal/reader/ScreenReaderTest.kt:236` | B24 |
| A horizontal scroll holds all its content | `producer internal/reader/ScreenReaderTest.kt:274` | B38 |
| A heading on a box is read | `producer internal/reader/ScreenReaderTest.kt:371` | B25 |
| A failing effect or composition is reported | `producer internal/session/ProducerSessionScreenTest.kt:163` | B26 |
| The latest of two queued screen requests is opened | `producer internal/session/ProducerSessionScreenTest.kt:676` | B33 |
| A pending screen is marked pending | `producer internal/session/ProducerSessionScreenTest.kt:514` | B34 |
| A refusal carries the right reason (FR-030) | `producer internal/session/ProducerSessionTest.kt:110`, `:127` | B35 |
| Background and border are read | `producer internal/reader/ScreenReaderTest.kt:142` | B36 |
| Text color is read | `producer internal/reader/ExampleOneReaderTest.kt:57` | B37 |
| An app with an empty catalog shows a server screen (AS1, FR-077) | `samples/server/.../EmptyCatalogScreenTest.kt:41`, `contract-tests` `FirstScreenContractTest.kt:128` | read |
| The app shows the newer text with no new request (AS2) | `consumer jvmTest DesktopSsrScreenTest.kt:58` | read |
| Server text is real text on the device (AS4) | `consumer jvmTest DesktopSsrScreenTest.kt:37` | read |
| Viewport is the space the app gives | `consumer jvmTest SsrScreenViewportTest.kt:50` | read |
| Device values are collected (FR-028) | `consumer androidHostTest internal/device/ComposeDeviceValuesTest.kt:73`, `:87` | read |
| Font size and line height follow the device curve | `producer ScaledBasicTextSizeTest.kt:43`, `ScaledBasicTextLineHeightTest.kt:73` | read |
| Introduce first, contract prefix (1, 9) | `producer internal/admission/AdmissionTest.kt:206`, `:224`, `core message/JsonMessageCodecTest.kt:454` | read |
| `Accepted` comes before any screen (2) | `producer internal/session/ProducerSessionTest.kt:73` | read |
| Unknown screen keeps the session (11, FR-052) | `producer internal/session/ProducerSessionScreenTest.kt:108` | read |
| Component from another catalog is not sent (3) | `producer internal/session/ProducerSessionScreenTest.kt:232` | read |
| Component and slot caps, document bytes (3) | `producer internal/reader/ComponentCapTest.kt:20`, `:35`, `ProducerSessionScreenTest.kt:266` | read |
| Document checks while decoding (3a) | `core document/DocumentRulesTest.kt:36` and the tests after it | read |
| Measuring round limit (3b, FR-076) | `producer internal/measuring/LiveScreenRoundLimitTest.kt:64` | read |
| Untrusted measurements are bounded (5a) | `core message/MeasurementMessagesTest.kt:222`, `:356`, `:393`, `producer internal/session/ProducerSessionTest.kt:211` | read |
| Registration fails on duplicates, serves only registered versions (FR-046) | `producer ProducerRegistrationTest.kt:32`, `:97`, `:115` | read |

## Breaks run

43 breaks of production code gave a usable result. Each was one edit, then a test run, then the file restored.

| Id | Break | Tests run | Failed assertion, or result |
|---|---|---|---|
| B01 | pending `Screen` shown at once | `ConsumerSessionShownDocumentTest` | `expected = SessionState.Connecting`, got `Showing(revision=1)` |
| B02 | confirm does not wait for the report | `ConsumerSessionConfirmedShowTest` | 4 fail, `document is never shown` |
| B03 | every pending document confirmed | `PendingConfirmedTest` | 10 fail, `expected = listOf(false)`, got `[true]` |
| B04 | next `Screen` taken without waiting | `ConsumerSessionOneFrameTest` | `expected:<[1, 2, 3]> but was:<[3, 3, 3]>` |
| B05 | `ScreenUnavailable` ignored | `ConsumerSessionTest` | expected `SessionState$Problem` |
| B06 | retry opens nothing | `ConsumerSessionTest` | expected two `OpenScreen` |
| B07 | content with a problem placed | `PlacedOnlyWithoutProblemsTest` | `expected:<0> but was:<1>` |
| B08 | handled without a frame | `HandledEffectTest` | `expected:<[]> but was:<[Handled(revision=3, shown=true)]>` |
| B09 | `maxLines` and overflow dropped | all consumer host | passed |
| B10 | text color dropped | all consumer host | passed |
| B11b | no decoration drawn | all consumer host | passed |
| B12b | no semantics on the device | all consumer host | passed |
| B13 | no vertical scroll | all consumer host | 21 fail, `ScrollWindowTest`, `ShownStateTest` |
| B14 | unmeasurable document drawn | all consumer host | passed |
| B15 | retry not wired in `SsrScreen` | all consumer host | `The retry never opened` |
| B16 | missing binding not reported | all consumer host | `expected:<Unknown> but was:<null>` |
| B17b | retry button does nothing | all consumer host | passed |
| B18 | send window always open | `LiveScreenWindowTest` | `Expected no events but found Item(Sent(revision=2` |
| B19 | changed screen not sent | `LiveScreenTest` | `No value produced in 3s` |
| B20 | no `ScreenUnavailable` reply | `ProducerSessionScreenTest` | `No value produced in 3s` |
| B21 | font scale ignored | all producer | `SceneDensityTest`, `expected 1.3`, got `1.0` |
| B22 | direction ignored | all producer | `SceneSetupTest` |
| B23 | `maxLines` not read | all producer | `expected 2`, got `null` |
| B24 | vertical scroll range zero | `ScreenReaderTest` | `contentHeight` 50.0 |
| B25 | box heading not read | all producer | `ScreenReaderTest` heading case |
| B26 | stopped screen not reported | `ProducerSessionScreenTest` | `No value produced in 3s` |
| B27 | weight and italic not drawn | all consumer host | passed on the second run |
| B28 | alignment and line height not drawn | all consumer host | passed |
| B29 | system font used | all consumer host | passed |
| B30 | no horizontal scroll | all consumer host | `expected:<[row-2]> but was:<[]>` |
| B31 | x position ignored | all consumer host | `expected:<[(16, 8), (24, 64)]> but was:<[(0, 8), (0, 64)]>` |
| B32 | ending of a conversation not published | `ConsumerSessionTest` | 19 fail, expected `SessionState$Problem` |
| B33 | queued screen request lost | `ProducerSessionScreenTest` | `No value produced in 3s` |
| B34 | pending flag lost | `ProducerSessionScreenTest` | `assertTrue(actual = screen.pending)` |
| B35 | two refusal reasons swapped | all producer | `ProducerSessionTest` expected reason differs |
| B36 | decoration not read | `ScreenReaderTest` | `decoration=null` |
| B37 | style color not read | all producer | `ExampleOneReaderTest` color differs |
| B38 | horizontal content width short | `ScreenReaderTest` | `contentWidth=50.0` |
| B39 | description and role not read | all producer | only `LiveScreenWakeTest`, `No item was found` |
| B40 | text alignment not read | all producer | passed |
| B41 | italic not read | all producer | passed |
| B42 | role not read | all producer | passed |
| B43 | text semantics not read | all producer | only `LiveScreenWakeTest` |

"All consumer host" is `:consumer:jvmTest :consumer:testAndroidHostTest`. "All producer" is `:producer:test`. Named classes ran as `:consumer:jvmTest --tests` or `:producer:test --tests`.

Attempts with no usable result: B11 and B12 did not compile and were replaced by B11b and B12b. B17 failed 113 tests with `NoClassDefFoundError: InnerNodeCoordinator` and was replaced by B17b. The first B27 run failed only with `Dispatchers.Main is used concurrently` in `SsrScreenViewportSidesTest`, and the rerun passed. My script restored the first B37 run into the wrong place, so I restored that file with `git checkout`, fixed the script and ran B37 again.

## Left out as known missing

- Switcher (T127): `LocalSwitcher`, `Switched`, rule 4a, FR-081 beyond scrolling.
- Fonts (T128): font bundles, `FontVersionChanged`, rules 3c to 3e. Today a text in a family the app does not have is silently not drawn, with no `Mismatch` (`DocumentText.kt`, and `DocumentTextTest.kt:59` expects it). The real producer cannot send such a text yet.
- Load (T129): FR-083, SC-005, SC-011.
- Patches (T143, T144).
- Device numbers (T145, SC-017 to SC-021).
- Live resize of an open screen (#340): `ViewportChanged`.
- Device changes during a session (US6, T095 to T098, `docs/limitations.md`): the producer ignores `DeviceChanged`, so FR-054 and part of FR-075 do not work. `producer-api.md` and the KDoc of `Consumer.device` say that the screen recomposes, which is not true today.
- Callbacks, clicks and click labels (US3, T126): `Trigger`, rules 4, 6, 7a, 7b.
- Reasons in other languages (rule 7): English only, as `producer-api.md` says.

## Commands

All from the repository root with `LANG=C.UTF-8 LC_ALL=C.UTF-8`, all with `--configuration-cache`.

| Command | Exit |
|---|---|
| `./gradlew :core:jvmTest :consumer:jvmTest :producer:test :contract-tests:jvmTest --continue` | 1, only `ConfirmedShowContractTest` |
| `./gradlew :contract-tests:jvmTest --rerun`, five times | 1, 0, 0, 0, 0 |
| The break runs above | 0 where "passed", else 1 |
| `./gradlew :contract-tests:jvmTest --tests '*ProbeTest' -i`, four probe runs | 0 |
| `./gradlew :consumer:jvmTest --tests '*ConsumerSessionAcknowledgementTest'` with the probe | 1, the probe |
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 |
| `./gradlew -p samples/server test` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

No new test was kept, so there is no red output of new tests beyond the probes above.

## What I noticed and did not change

- `ConfirmedShowContractTest` is flaky. It failed in the first full run and in the first rerun with `expected:<[ScreenSent, MeasuredReceived, AppliedReceived]> but was:<[ScreenSent, MeasuredReceived]>`. It then passed four times. It seems to assert before the acknowledgement arrives.
- `SsrScreenViewportSidesTest` failed once with `Dispatchers.Main is used concurrently with setting it`.
- The `[US1]` tasks in `tasks.md` name only SC numbers and no FR numbers.

## What I did not check

- No device or emulator. No `androidDeviceTest` and no `samples/app` test ran, and nothing was looked at on a screen.
- `./gradlew build` was not run, because there is no code commit. `detekt`, `:core:testAndroidHostTest` and `:contract-tests:testAndroidHostTest` did not run.
- Rows marked "read" were not broken.
- `producer-text-layoutlib` text measuring, the Gradle plugin and the compiler plugin were not audited.
- Smaller sentences of `producer-api.md` about threads, cancellation, the event buffer and startup failures have tests by name in `ProducerSessionTest` and `ProducerStartupTest`. I did not judge them one by one.

## Open questions

- Which requirements count as User Story 1, since its tasks name none? I took those the story's text and contracts need, and left the other stories' parts out.
- Are `DeviceChanged` and the unknown font family part of closing #35? I treated both as known missing.
- Should device-only promises count as held? I counted them as half held, because no pipeline runs them.
