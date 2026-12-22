# Text gate (T123)

Details of [T123](../research.md#text-gate-t123).

Dropped on 2026-11-26, not built. After the first result below, the owner chose that the device measures server text and reports its sizes ([ADR 0025](../../../docs/adr/0025-device-measures-server-text.md), [Text measured on the device (#194)](R20-text-measured-on-the-device.md#text-measured-on-the-device-194)). Nothing under "Boundaries" to "Validation checklist" of this section is to be built; [ADR 0024](../../../docs/adr/0024-text-gate-producer-half-in-contract-tests-jvm.md) is rejected. "First result" and "Results" stay as the record of probes P21 and P22.

Designed on 2026-11-26 for the part of T123 that PR #212 did not build: the producer half, the cases T123 still lacks, and the comparison. Where the producer half lives is [ADR 0024](../../../docs/adr/0024-text-gate-producer-half-in-contract-tests-jvm.md).

## First result, before anything is built

Probe P21 replayed the 60 rows the emulator recorded in PR #212 through the real producer, with the real rewrite, and missed the gate's rule in 10 of 60. That is the stop-and-report case of T123, so this design goes to the owner with it. Nothing below changes the tolerance, the case list or producer code to make it pass.

Two causes, both seen in P21's numbers:

- Each line's height differs by about 1 px between Android and Skia, and the difference adds up with each line. Roboto at 24 sp and font scale 1: the device's lines are 73 px each (219 px for 3 lines, 803 px for 11), the producer's 74 px (222 and 814). Open Sans at 16 sp and font scale 1.3 goes the other way: the device has 730 px for 10 lines, the producer 720. At density 2.625 one line is 0.38 dp off, so 3 lines are over 1 dp.
- A line break at the edge of the width. "Καλημέρα κόσμε" in Roboto at 24 sp and font scale 1.3 is 525.9 px wide on the producer, in a box of 525 px, so it wraps to 2 lines where the device kept 1. Any difference in width between two text engines, however small, flips a break for some text.

The 50 rows that pass are within 0.38 dp. Every text size the producer laid out matched the device's: `density * curve.spToDp(size)` equals each row's `fontSizeInPx` to 0.001 px, so the curve and the rewrite are right and the misses come from line metrics and line breaking. P21 ran on macOS; the producer runs on Linux in CI and in production, and the Linux numbers are unproven.

## Boundaries

- `contract-tests` owns the gate: the case list and file format in `src/textGate/kotlin` (package `dev.tonholo.ssrcompose.contracttests.textgate`), the device half in `src/androidDeviceTest`, and the producer half and the comparison in a new `src/jvmTest`, on a new `jvm()` target (ADR 0024). The JVM tests know the producer only through its public `ScaledBasicText`, reached by the rewrite, and the test fixture below.
- `producer` gains a test fixture, `producer/src/testFixtures/kotlin/dev/tonholo/ssrcompose/producer/textgate/`, not published (the `catalog-model` pattern). It measures one composable in a `ScreenScene` and knows nothing about cases, files or devices.
- `compiler-plugin` is unchanged. It runs on the JVM tests of `contract-tests` in `producer` mode with no catalog.
- `core` gains one function, so the consumer and the device half sample a curve the same way (slice G1).
- `consumer` changes only to call that function. It never learns about the gate.

## Interfaces

The device file, schema version 2. `TextGateMeasurementFiles.SCHEMA_VERSION` becomes 2 and `decode` refuses version 1, as it refuses any other version. Each `TextGateMeasurement` gains two fields and keeps every other one:

- `lineHeightInSp: Float?`, null when the case sets no line height.
- `fontScaleCurve: FontScaleCurve`, the `core` type, sampled at `FontScaleCurve.SAMPLED_SIZES` with the same `Density(density, fontScale)` the case was drawn with, exactly as the consumer samples it for `DeviceContext`. The producer replays each row with this curve, never with one it derives itself.

The case list. `TextGateCase` gains `lineHeightInSp: Float?`; its id adds `/lh<N>sp` when it is set, so the ids of PR #212's 60 cases stay as they are. `TextGateCases.all` becomes 2 fonts, 5 samples, 3 sizes (12, 16, 24 sp), 3 font scales (1, 1.04, 1.3) and 2 line heights (none, and 1.5 times the size: 18, 24 and 36 sp), 180 cases. Font scale 1.04 is inside the band from 1.03 to 1.05 where Android converts a line height in sp on its own (ADR 0023), and 1 and 1.3 are outside it, so the same text is seen under all three line height rules. The device sets each font scale through `LocalDensity`, as `TextGateRecorder` does today, never through a system setting: Compose's own `FontScaleConverterFactory` in `ui-unit-android` 1.12.1 converts sizes for that `Density`, which `Density(context)` also uses (read in the class files, P22).

One file per device. Each recorded file lives at `contract-tests/src/androidHostTest/resources/textgate/<device key>/text-gate-measurements.json`, and a new `TextGateRecordings` object in `src/textGate` lists the device keys, such as `sm-p615-api36`. The device test writes `TextGateMeasurementFiles.FILE_NAME` as now; the worker puts the file under its key. Two devices never share a file.

`core`: `FontScaleCurve.Companion.sample(spToDp: (sp: Float) -> Float): FontScaleCurve`, which calls `spToDp` at each of `SAMPLED_SIZES`. The consumer's internal `Density.fontScaleCurve()` becomes `FontScaleCurve.sample { sp -> sp.sp.toDp().value }`, and the device half calls the same function.

The producer test fixture, public inside the fixture only:

- `ProducerTextScene(widthPx: Int, density: Float, fontScale: Float, curve: FontScaleCurve)`.
- `measureProducerText(scene: ProducerTextScene, content: @Composable () -> Unit): ProducerTextMeasurement`. It opens a `ScreenScene` with `SceneSetup(widthPx, heightPx, Density(density, fontScale), LayoutDirection.Ltr)`, `Dispatchers.Unconfined` and `ScaledTextScene(curve, fontScale)`, as the producer's own test scenes do, sets the content, renders once, and reads the one text node of the unmerged semantics tree. It fails when there is not exactly one text node. The scene's height is a fixed 10,000 px, far above the tallest case (P21's tallest was 1,316 px).
- `ProducerTextMeasurement(lineCount: Int, heightPx: Int, isMarked: Boolean, isSendable: Boolean)`: the line count and height of the node's `TextLayoutResult`, whether it carries `ScaledTextMark`, and whether `readScreen` with the same density and curve gives a document.
- `producerDefaultFamily(): FontFamily` and `producerRobotoRegularBytes(): ByteArray`, giving the producer's own default family and the bytes of its Regular file.

The build wiring of the JVM tests is in ADR 0024.

## Data flow

1. On the device (slice G2), the recorder draws each case with foundation `BasicText` inside `LocalDensity(density, fontScale)` and a 200 dp box, with the case's line height, and writes each row with its curve.
2. On the producer (slice G5), the comparison reads every file `TextGateRecordings` names. For each row it builds the font family: Roboto is `producerDefaultFamily()`, the producer's default family, and Open Sans is `Font(identity, data)` from the bytes of `ph-fonts-open-sans` 5.0.4. It measures the row's text with `measureProducerText`, at the row's `widthInPx`, `density`, `fontScale` and `fontScaleCurve`, through a server text composable in `src/jvmTest` that calls `BasicText` inside a box `widthInDp` wide, with the row's weight, size and line height. That `BasicText` call is what the plugin rewrites.
3. It compares every row, then writes a report and then asserts. A failure of any step is a failure of the gate.

## The comparison

A row passes when the line counts are equal and `abs(producer heightPx - device heightInPx) <= density` (1 dp, in pixels). Before the comparison, each row must also hold all of these, or the gate fails and names the row:

- The font is the same file: the SHA-256 of the bytes the producer used equals the row's `fontSha256`, for Roboto from `producerRobotoRegularBytes()`. Skia must read the bytes as a typeface (`FontMgr.default.makeFromData` not null), since Compose's `Font(identity, data)` falls back to the default font without an error for bytes that are not a font (probe P8). P22 found both fonts are the same bytes on both sides: Roboto `7277cfb8…`, Open Sans `c53aceea…`.
- The curve converts as the device did: `abs(density * curve.spToDp(sizeInSp) - fontSizeInPx) <= 0.01 * density`. At 16 sp this checks the interpolation between the sampled sizes, condition 2 of ADR 0023.
- The rewrite ran: `isMarked` is true.
- A Roboto row is sendable: `isSendable` is true. An Open Sans row is not checked for it, since the reader refuses every family but the bundled Roboto until T128.

No way to pass by comparing nothing:

- `TextGateRecordings.all` is not empty.
- Each file's case ids equal `TextGateCases.all`'s ids, in order, and that list is not empty.
- The number of rows compared equals `TextGateCases.all.size` for each file, counted from the results, not from the input.

The comparison is a pure function, `TextGateComparison` in `src/jvmTest`, from rows and producer measurements to one result per row, so its rule has unit tests with made-up numbers apart from the gate itself.

## When a case fails

The gate test fails and lists every failing row with both line counts, both heights in px and dp, and the difference. It also writes the whole table, failing or not, to `contract-tests/build/reports/text-gate/<device key>.md`. The worker stops there: no change to the tolerance, the case list, the fonts, the producer or the plugin, and no retry on another device to find one that passes. It reports the table to the engineering-manager, who reports to the owner. [R20](R20-server-rendered-content.md#8-slices) says what comes next if the gate fails: measuring on the producer then needs text size reports from the device, a new design.

## Where it runs

- The device half runs by hand on one device the owner names, with `ANDROID_SERIAL` set to it. It is a recording, not a pass or fail test, and runs again only when the case list, the file format or the Compose version changes.
- The comparison is in `./gradlew :contract-tests:jvmTest`, so `./gradlew build` runs it, locally on macOS and in CI's `Build` job on `ubuntu-latest`, on every pull request. The producer ships on Linux, so the Linux run counts. If macOS and Linux give different results, that is a gate result to report too.
- Devices. On 2026-11-26 the owner allowed two devices besides `emulator-5554`: a Pixel 7 Pro (API 37, density 2.975 from an override) and a Samsung SM-P615 tablet on LineageOS (API 36, density 1.5), with the limits in the brief: set the serial on every command, install only our own test APKs, change no setting, unlock nothing. The curve tables are Compose's own, inside the app (P22), so a second device on the same Compose version adds no curve coverage; it adds another text engine (Android 16 against 17) and another density, and the per-line rounding P21 found depends on density. The tablet is the safer first choice: its API level is the one the emulator ran, and the Pixel's Android 17 failed every Compose device test in probe P10. Unproven: whether the device half runs on either device (no device command could run for this design), and whether P10 still fails on the Pixel. Slice G2 proves both, the Pixel first with one run of the existing device test before any new code.

## Invariants

1. One case list and one file format, in `contract-tests/src/textGate`. Check: `git grep -n "data class TextGateMeasurement"` finds one file.
2. The gate's server text is rewritten. Check: `TextRewriteWiringTest` (slice G4) and `isMarked` on every row (slice G5).
3. The plugin runs before the Compose compiler on the JVM tests. Check: the rewrite's own `PLUGIN_ORDER` check fails the compile otherwise (P22).
4. Only the gate's server text is rewritten: `producer`'s main and test compilations never get the plugin. Check: `UnscaledTextRefusalTest` in `producer` still passes, since it relies on a raw `BasicText` being refused.
5. The gate never compares zero cases. Check: the three counts under "The comparison", each with a unit test in `TextGateComparisonRuleTest`.
6. The producer test fixture is not published. Check: `./gradlew :producer:publishToMavenLocal` puts no `test-fixtures` jar in `~/.m2`, and `:producer:verifyMavenPublications` passes.
7. The device sets font scale only through `LocalDensity`. Check: `TextGateRecorder` reads no system setting and changes none; review.

## Risks and edge cases

- The gate fails (P21). Handled by "When a case fails"; the owner decides.
- Linux and macOS differ. Skia reads glyph metrics through a different font backend on each system, which can move both causes of P21 (not checked in Skiko's source). The first CI run of slice G5 shows it.
- A newer text engine on the device. The Pixel on API 37 may differ from API 36. Only a recording there shows it, after P10 is checked.
- Size of the run. P21 opened 120 scenes in one test with no trouble (its time was not measured), and PR #212 drew 60 cases in one device test, so 180 cases stay in one test on each side. The comparison test records its own time in the report so a slow run shows.
- A case near the edge of the width can flip on any change of font, size or engine. The case list is fixed and never tuned to dodge one.
- The device file is stale after a Compose upgrade. The file records `deviceModel` and `sdkInt`; the Compose version is not in it. Slice G2 adds nothing for it; a Compose upgrade re-records by hand, which the testing rules' row should say.

## Principle I

- The producer owns the arrangement. The gate changes no wire type, no reader rule and no producer code. The producer still lays out every text in its scene with `ScaledBasicText` and sends the box; the device draws in it (rule 14 of the architecture rules).
- A screen with no app component renders. The gate's screen is server text only, compiled in `producer` mode with no catalog, the zero-catalog path of rule 15 and T130 item 3.
- Nothing makes the catalog the only content. The gate holds no app component and no catalog. If it fails, the fallback [R20](R20-server-rendered-content.md#8-slices) names keeps the producer measuring and adds a size report from the device, as app components do (ADR 0016); it gives the consumer no layout decision.

## Slices

Each is tests first, one mechanism, compile and detekt on every commit, the tests the change affects plus its new ones while building, and the full suite once before the push. Sizes from the table in `.ai/agents/engineering-manager.md`.

- G1, small. `FontScaleCurve.sample` in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/handshake/FontScaleCurve.kt`, and the consumer's `ComposeDeviceValues.kt` calls it. Test in `core`: a `spToDp` given as a lambda gives one point per sampled size with its dp. Break: skip one size. The consumer's existing tests cover the call.
- G2, medium, needs a device. The device half, version 2, and its recording: `lineHeightInSp` on the case, font scale 1.04 and the line heights in `TextGateCases`, `lineHeightInSp` and `fontScaleCurve` on the measurement, schema 2, `TextGateRecordings`, the recorder drawing the line height and recording the curve with `FontScaleCurve.sample`, and `RecordedTextGateFileTest` reading every recording. Host tests first in `contract-tests/src/androidHostTest/.../textgate/`. Before any new code, one run of the existing device test on the Pixel settles P10. Then the recording on the device the owner named, with `ANDROID_SERIAL` set, and the new file is committed in the same commit as the code, so every commit is green; PR #212's emulator file is removed in that commit, its numbers kept here under "Results". Copying the file off the device is unproven, and PR #212 does not say how it was done. The connected test task removes the test APK after the run, and the app's external files folder goes with it, where `TextGateDeviceTest` writes today. So the device test writes the file to the folder the instrumentation argument `additionalTestOutputDir` names, which the Android Gradle plugin copies to `contract-tests/build/outputs/connected_android_test_additional_output/` after the run, and the worker takes it from there. If that folder stays empty on AGP 9.5.1's Kotlin Multiplatform library plugin, the worker stops and reports; it does not keep the test APK installed or change any device setting to get the file.
- G3, medium. The producer test fixture: `java-test-fixtures` on `producer`, its two variants left out of the publication, and `ProducerTextScene`, `measureProducerText`, `ProducerTextMeasurement` and the two Roboto functions in `producer/src/testFixtures/kotlin/dev/tonholo/ssrcompose/producer/textgate/`. Tests first in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/textgate/ProducerTextMeasurerTest.kt`: `ScaledBasicText` at 16 sp on the emulator curve at density 2.5 and font scale 1.3 is 1 line, 59 px, marked and sendable; a raw `BasicText`, which `producer` does not rewrite, is not marked and not sendable; two texts fail the measure. Break per test.
- G4, complex. The `jvm()` target of `contract-tests` and the plugin wiring of ADR 0024, with one test, `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/textgate/TextRewriteWiringTest.kt`: a server text written as `BasicText`, measured with the fixture, carries the mark. Break: leave the plugin off the classpath and it is not marked; reverse the order and the compile fails with `PLUGIN_ORDER` (reported, not a test). Complex because it is a new pattern that crosses three modules.
- G5, medium. The comparison in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/textgate/`: `ServerText.kt` (the `BasicText` composable), `TextGateFonts.kt` (the producer's family per `TextGateFont`, with the SHA-256 and Skia checks), `TextGateComparison.kt` (the pure rule), `TextGateReport.kt` (the table) and `TextGateComparisonTest.kt` (the gate). Tests first: `TextGateComparisonRuleTest` with made-up rows, one per rule: a line count one off fails; a height exactly 1 dp off passes and one pixel more fails; zero recordings, an empty case list, a missing case and a row compared twice each fail; a wrong SHA-256 or bytes Skia cannot read fail. Then the gate runs on the recorded file. If it fails, stop and report as "When a case fails" says.
- G6, trivial, the system-architect in validate mode. Record the numbers under "Results" below.

## Validation checklist

1. `contract-tests` has a `jvm()` target, and only its `jvmTest` compilation has `:compiler-plugin` on its plugin classpath, with `mode=producer` and the order flag of ADR 0024; `producer` applies no compiler plugin of ours.
2. The plugin id in the wiring comes from the Gradle property `ssrcompose.compiler.plugin.id`.
3. One `TextGateMeasurement`, one `TextGateCases`, both in `contract-tests/src/textGate`.
4. Schema 2 has `lineHeightInSp` and `fontScaleCurve`, and decoding version 1 fails.
5. `TextGateCases.all` holds 180 cases with font scales 1, 1.04 and 1.3, and line heights of none and 1.5 times the size; PR #212's ids are unchanged.
6. The device half and the consumer both sample the curve with `FontScaleCurve.sample`.
7. The recorder sets font scale only through `LocalDensity`.
8. The producer test fixture is not published and is used only by `contract-tests`' JVM tests and `producer`'s own tests.
9. The gate measures through `ScreenScene` with `ScaledTextScene(curve, fontScale)` from each row, never a curve derived on the producer.
10. Every row checks the font's SHA-256, Skia reading the bytes, the curve against `fontSizeInPx`, and the mark; Roboto rows check `isSendable`.
11. The gate cannot pass with zero recordings, zero cases or fewer rows compared than cases, and `TextGateComparisonRuleTest` has a test for each.
12. A failure lists every failing row, and the report file is written before the assertion.
13. No tolerance, case, font or producer change was made after a failing run.
14. `./gradlew build` runs the gate, and CI's `Build` job ran it.
15. The numbers are recorded under "Results", per device and per host system.
16. Principle I: no wire type, reader rule or producer code changed; the gate's screen has no app component and no catalog.

## Results

| Run | Device file | Producer host | Cases | Missed the rule | Largest height difference |
|---|---|---|---|---|---|
| P21, 2026-11-26 | PR #212's emulator file: `sdk_gphone64_arm64`, API 36, density 2.625, schema 1 | macOS arm64 | 60 | 10 | 30.86 dp (a line break), 4.19 dp from line heights |

The 10 rows that missed, device then producer, as line count and height in px:

| Case | Device | Producer | Difference |
|---|---|---|---|
| `roboto-regular/latin-wrapping/24sp/x1.0` | 3, 219 | 3, 222 | 1.14 dp |
| `roboto-regular/latin-long/24sp/x1.0` | 11, 803 | 11, 814 | 4.19 dp |
| `roboto-regular/greek-short/24sp/x1.3` | 1, 81 | 2, 162 | line count |
| `roboto-regular/greek-long/24sp/x1.0` | 9, 657 | 9, 666 | 3.43 dp |
| `open-sans-regular/latin-wrapping/16sp/x1.3` | 3, 219 | 3, 216 | 1.14 dp |
| `open-sans-regular/latin-wrapping/24sp/x1.0` | 3, 255 | 3, 258 | 1.14 dp |
| `open-sans-regular/latin-long/16sp/x1.3` | 10, 730 | 10, 720 | 3.81 dp |
| `open-sans-regular/latin-long/24sp/x1.0` | 11, 935 | 11, 946 | 4.19 dp |
| `open-sans-regular/greek-long/16sp/x1.3` | 8, 584 | 8, 576 | 3.05 dp |
| `open-sans-regular/greek-long/24sp/x1.0` | 9, 765 | 9, 774 | 3.43 dp |
