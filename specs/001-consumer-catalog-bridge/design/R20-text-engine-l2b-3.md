# L2b-3, server text measured by the layoutlib engine (#194)

Details of [R20, L2b-3](../research.md#l2b-3-server-text-measured-by-the-layoutlib-engine-194).

Written on 2026-12-08 in design mode, against `origin/main` at f94e53fa. It applies [ADR 0026](../../../docs/adr/0026-producer-measures-text-with-layoutlib.md) (L2b) to the producer, and records one new decision, how the engine and its native runtime reach a server, in [ADR 0037](../../../docs/adr/0037-producer-unpacks-the-layoutlib-runtime-from-its-classpath.md).

Why now. On the tablet (SM-P615, density 1.5) the sample server's title "Sample home" at 24 sp draws as "Sample". Both sides use the same Roboto file (SHA-256 7277cfb8...). Desktop Skia measures the text at about 220.4 px, so the producer sends a box 221 px wide; Android measures 222 px, so "home" wraps onto a second line that the box height cuts off. Probe P58 shows the layoutlib engine gives Android's answer.

## Where things stand

| Step | State | Evidence |
|---|---|---|
| L2b-1, the engine started without Paparazzi, from several threads | Merged | #236, PR #239 |
| L2b-2, Compose's text rules and the 360-row replay | Merged | #248, PRs #252 and #253 (0705de5d) |
| layoutlib 17.0.4 | Merged, replay passes | PR #305 ran all 37 tests of `producer-text-layoutlib` with no expected value changed; on 2026-12-08 `./gradlew :producer-text-layoutlib:test --offline` passed again with 37 tests and 0 failures, its result taken from Gradle's build cache for these inputs |
| C0 and C1, the layout-only scene | Merged | #227 closed; `SkikoSceneHost` never draws |
| L2b-4, the engine started on Linux from jars in a plain JVM server | Done | #338 closed, PR #360 |
| Principle III amendment | Applied | `.specify/memory/constitution.md` 1.4.0, amended 2026-12-15 |
| Slices C to E | Implemented on main | Slices C, D and E are on main; the ellipsis line limit fix is PR #449, merged 2026-12-19 |

## Probes

- P58 ran on 2026-12-08 on the owner's Mac (M3 Pro, JDK 25, layoutlib 17.0.4), as a throwaway test in `producer-text-layoutlib`'s test sources, deleted after the run. `LayoutlibTextEngine` laid out "Sample home" in Roboto Regular at 36 px (24 sp at density 1.5, font scale 1), locale `en-US`. At widths 222, 1200 and `Int.MAX_VALUE`: box 222 px wide, 42 px high, one line, both baselines at 33 px. At width 221: two lines, "Sample " and "home", 84 px high. So the engine reproduces Android's 222 px, and a 221 px box reproduces the tablet's cut title.
- P58 also timed 10,000 distinct short texts ("Sample home 0" and up) at 93 ms in all, warm. That is one short text each on a fast Mac, not a design number; P36's 0.12 to 0.19 ms median per new text, over the varied rows, is the one used below.
- P59, read on 2026-12-08: `com.android.tools.layoutlib:layoutlib:17.0.4` is on Google's Maven repository (HTTP 200 for its POM) and not on Maven Central (HTTP 404).
- P60, run on 2026-12-08 with `jq` over the nine files in `producer-text-layoutlib/src/test/resources/text-recordings/`: grouping the rows by file, font, size, font scale and line height, every one of the 3,240 rows has a height equal to the group's one-line height plus its line count less one, times the group's two-line height less its one-line height. 0 rows differ, and every group has a one-line and a two-line row. So on every recorded device a line of one style adds the same height, which is what Compose's `minLines` rule assumes.
- P61 ran on 2026-12-08 on the owner's Mac (M3 Pro, macOS arm64, JDK 25), with Compose UI desktop 1.13.0, Skiko 0.156.1 and layoutlib 17.0.4 in one JVM. It probes `onTextLayout` option 1 (see "onTextLayout") as a throwaway test in `producer-text-layoutlib`'s test sources, with Compose UI, foundation and the macOS Skiko runtime added to that module's test build for the run; both were reverted after it. `./gradlew :producer-text-layoutlib:test --tests '*OnTextLayoutProbeTest*' --offline` ended `BUILD SUCCESSFUL`, exit 0, 1 test, 0 failures. It installed a wrapping backend: `registerSkikoComposeImplementation()`, then `SkikoText` read by reflection (`Class.forName("androidx.compose.ui.text.SkikoText").getField("INSTANCE")`, cast to `PlatformText`), then `PlatformTextRegistry.clear()` and `register` of a `PlatformText` that delegates to `SkikoText`. A thread-local set only while the measure policy builds its `MultiParagraphIntrinsics` routes that text to engine intrinsics and an engine `PlatformParagraph`. The scenes used `SkikoSceneHost`'s calls (`CanvasLayersComposeScene` with a `FrameRecomposer`, laid out, never drawn), not `SkikoSceneHost` itself. Results:
  - Installing from 8 threads at once gave one backend.
  - "Sample home" in Roboto Regular at 24 sp (36 px), density 1.5, `en-US`, in four scenes one after another on one scene thread (221, 222, 221 and 222 px wide): the `TextLayoutResult` handed to the callback equalled `LayoutlibTextEngine.measure` for the same request in size, `lineCount`, `getLineEnd(i, visibleEnd = true)`, `getLineRight`, `getLineBottom`, `firstBaseline` and `lastBaseline`, and `hasVisualOverflow` was false. At 221 px: 221 by 84, 2 lines ending at 6 and 11, baselines 33 and 75. At 222 px: 222 by 42, 1 line ending at 11, baselines 33 and 33.
  - A plain `BasicText` of the same text and style in the same scenes stayed on Skia: 221 by 42, 1 line, `getLineRight(0)` 220.39, at both widths.
  - A `Paragraph` built on another thread while the scene thread was inside an engine measure was Skia's `SkikoParagraph`.
  - `getBoundingBox` called in the callback threw `UnsupportedOperationException` naming the member, out of the scene's measure.
  - Reading a missing class name threw `IllegalStateException` naming it.
  - After install, `registerSkikoComposeImplementation()` threw `IllegalStateException`: "Compose UI text implementation is already registered with a different instance."
  - A second run added the reflection wrapper's guards ([ADR 0038](../../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md), option 2) in a probe form: a self-test at install that lays out a sentinel measurement through the public `MultiParagraphIntrinsics` and `MultiParagraph` constructors, and a check after each measure that the wrapper handed out the engine paragraph. Install passed its self-test. Then, with `PlatformTextRegistry.clear()` and `registerSkikoComposeImplementation()` putting plain `SkikoText` back, measuring an engine text and running the self-test each threw `IllegalStateException`. Same command, `BUILD SUCCESSFUL`, exit 0, 1 test, 0 failures; the build edit and test were removed again.
  - Not covered: the path through `Producer { }` and `SkikoSceneHost` itself, Linux, `hasVisualOverflow` true and `maxLines`.
- Probes S1 to S5 ran on 2026-12-08 on the owner's Mac (M3 Pro, 12 CPUs, JDK 25, Compose 1.13.0, Skiko 0.156.1, layoutlib 17.0.4) to test a reflection-free swap of `PlatformTextRegistry` around one text's build ([ADR 0038](../../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md)):
  - S1: 10,000 swaps alternating 221 px and 222 px matched the engine value by value (221 by 84, 2 lines; 222 by 42, 1 line), Skia remained intact for `TextMeasurer` (220.39453) and `ImageComposeScene` (300 by 100), and restoring after a throw succeeded.
  - S2: 1,000,000 swaps with 1, 4 and 16 foreign threads produced 0 wrong numbers across about 272,000 foreign builds and 0 guard failures; with `defaultFontRasterizationSettings` delegating under lock, 315 to 672 foreign builds failed with "No Compose UI text implementation is registered" (0.47% to 1.4%, about 7.1 to 9.9 ns exposure per swap).
  - S3: one swapped result cost 167 ns at the median (334 ns p99, 1,458 ns p99.9) and allocated 1,080 bytes (against 5,000 ns and 2,665 bytes for a hot engine measure).
  - S4 and S4b: retrying `register` up to 3 times removed scene-thread throws (0 in 69,107,881 swaps vs 24 in 63,284,522 without retry), while 56% to 70% of foreign `ImageComposeScene` creations failed while swaps ran without pause.
  - S5: paced swaps (100/s and 1,000/s) on an oversubscribed machine (36 busy threads on 12 CPUs) for 10 minutes each had 1,123 of 23,885,045 foreign builds fail at 100/s (0.0047%, 1 in 21,000; 470 ns exposure) and 1,739 of 23,434,390 fail at 1,000/s (0.0074%, 1 in 13,500; 74 ns exposure), with 0 wrong numbers.

- P64 ran on rtonholo-server (Linux x86-64, layoutlib 17.0.4) with bundled Roboto Regular at 36 px and locale `en-US`. The throwaway test was deleted after the run. The bundled font's character map lacks both scripts, and layoutlib's fallback supplies both words. The box width, line count and visible line ends were the same for all three heuristics in each row below. Line rights are in px.

| Text | Box width | Line count | Line ends | `FIRSTSTRONG_LTR` rights | `LTR` rights | `RTL` rights |
|---|---:|---:|---|---|---|---|
| سلام | 64 | 1 | 4 | 64 | 64 | 64 |
| Hello سلام world | 255 | 1 | 16 | 255 | 255 | 255 |
| سلام Hello world | 255 | 1 | 16 | 255 | 255 | 255 |
| שלום | 81 | 1 | 4 | 81 | 80.640625 | 81 |
| Hello שלום world | 272 | 1 | 16 | 271.64062 | 271.64062 | 272 |
| שלום Hello world | 272 | 1 | 16 | 272 | 271.64062 | 272 |
| سلام | 160 | 1 | 4 | 160 | 64 | 160 |
| Hello سلام world | 160 | 2 | 10, 16 | 157, 89 | 157, 89 | 160, 160 |
| سلام Hello world | 160 | 2 | 10, 16 | 160, 160 | 157, 89 | 160, 160 |
| שלום | 160 | 1 | 4 | 160 | 80.640625 | 160 |
| Hello שלום world | 160 | 3 | 5, 10, 16 | 84, 80.640625, 89 | 84, 80.640625, 89 | 160, 160, 160 |
| שלום Hello world | 160 | 3 | 4, 10, 16 | 160, 160, 160 | 80.640625, 84, 89 | 160, 160, 160 |

The first six rows used the rounded-up desired width. The next six used a fixed 160 px box. All six texts were ineligible for `BoringLayout` under all three heuristics.

## 1. Boundaries

| Module | Owns | Must not know |
|---|---|---|
| `producer-text-layoutlib` | Every name from `android.*`, `com.android.*` and layoutlib; the `TextEngine` seam and its value types; finding and unpacking the native runtime; starting the bridge; Compose's copied Android text rules | Compose UI, `core`'s document and messages, sessions, the device |
| `producer` | When a server text is measured, what request it becomes (from the `TextStyle`, the device's curve, density and language, and the constraints), which fonts a session uses, what the reader refuses | Any Android or layoutlib type. It names only the seam's types and one function, `startLayoutlibTextEngine` |
| `core`, `consumer`, `core-testing` | Unchanged | |

The document, the messages and the contract version (1) do not change. The device keeps drawing each text with `BasicText` in the box it was sent.

layoutlib stays an `implementation` dependency of `producer-text-layoutlib`, so it is not on `producer`'s compile classpath: the compiler stops `producer` from importing an Android class, and a source test checks it too (invariant 1).

## 2. Interfaces and contracts

In `producer-text-layoutlib`, package `dev.tonholo.ssrcompose.producer.text.layoutlib`:

- `TextEngine`, `TextFont`, `TextRequest`, `TextMeasurement`, `TextOverflow` and `TextLineHeight` keep their shapes and become `public`, each marked `@InternalSsrComposeApi`, the one marker of [ADR 0014](../../../docs/adr/0014-one-opt-in-marker-for-internal-api.md). The module gets `api(projects.core)` for the marker. Explicit API mode, which the publishing convention turns on, needs every public declaration to say `public`. `PublicSignatureMarkerTest` still passes: it fails only on a public signature that names a marked `core` type, and these types name none.
- `TextEngine` gains `fun intrinsics(request: TextRequest): TextIntrinsics`.
- New `public class TextIntrinsics(val minWidthPx: Int, val maxWidthPx: Int)`, marked the same way: Compose's ceiling of the paragraph's min and max intrinsic width. The rule is copied from Compose's `LayoutIntrinsics.android.kt` (ui-text-android, the version Compose Multiplatform 1.13.0 resolves to): the max is the boring width when the text is boring, else `Layout.getDesiredWidth`; the min is the widest segment between line break opportunities of `BreakIterator.getLineInstance(locale)`. The copied file keeps its licence header and adds a "Modified for ssr-compose" line, as the other copied files do.
- New `public fun TextEngine.minLinesHeightPx(request: TextRequest, minLines: Int): Int`, marked the same way, in a new file `ComposeMinLines.kt`: the height Compose gives `minLines` lines of the request's style, before any constraint caps it. The rule is copied from foundation's `MinLinesConstrainer.coerceMinLines` (`foundation`, `text/modifiers/MinLinesConstrainer.kt`, 1.13.0, the version Compose Multiplatform 1.13.0 resolves to): measure `"HHHHHHHHHH"` with `maxLines = 1`, then `"HHHHHHHHHH\nHHHHHHHHHH"` with `maxLines = 2`, both as `request.copy(text = ..., widthPx = Int.MAX_VALUE, maxLines = ..., overflow = TextOverflow.Clip)`, so with the request's font, size, line height and locale; then `(one + (two - one) * (minLines - 1))` in 32-bit floats, rounded with Compose's `fastRoundToInt` behaviour (the worker reads it in `ui-util` 1.13.0; if it is not `Math.round` on the JVM, which saturates at `Int.MAX_VALUE`, copy what it is), and raised to at least 0. It needs only `measure`, so it works on `FakeTextEngine` too. It throws `IllegalArgumentException` when `minLines` is below 1. The file keeps Compose's licence header and adds a "Modified for ssr-compose" line.
- New `public fun startLayoutlibTextEngine(home: Path): TextEngine`, marked the same way. `LayoutlibTextEngine` stays `internal`. It finds the runtime on the class path, unpacks it under `home` when it is not there yet, and starts the bridge, as ADR 0037 says. It throws `IllegalStateException` for each failure in "3. Data flow". Calling it again with the same `home` returns an engine on the bridge already started; `LayoutlibBridge.start` already refuses a second runtime folder.
- A build-generated resource `dev/tonholo/ssrcompose/producer/text/layoutlib/layoutlib.properties` with `version=` the catalog's `layoutlib` version, so the error text and the unpacked folder name come from the one version in the catalog.

In `producer`:

- `Producer { }` starts the engine after the Skiko check. Its KDoc becomes `@throws IllegalStateException if the Skiko runtime or the layoutlib text engine cannot start`. The internal overload used by tests also takes `startTextEngine: () -> TextEngine`.
- `internal class TextEngineRuntime(start: () -> TextEngine)` in `internal/runtime/`, shaped like `SkikoRuntime`: one process-wide instance holds a lazy `Result<TextEngine>`, so a failed start is thrown again for every later `Producer { }` and never retried, since layoutlib does not retry a failed start in the same process. Its default `start` is `startLayoutlibTextEngine(home = layoutlibHome())`, where `layoutlibHome()` reads the system property `ssrcompose.layoutlib.home` or falls back to `${user.home}/.ssr-compose/layoutlib`. This file is the only one in `producer` that names `startLayoutlibTextEngine` (invariant 2).
- `ProducerEnvironment` gains `val textLayout: ServerTextLayout`, with no default, so every test says which engine it uses. `TextEngineRuntime` builds the one `ServerTextLayout` of the process, the engine with its `EngineFonts`, once, right after the engine starts; tests build one per test class around a `FakeTextEngine`. It reaches `ScreenScene` through `ProducerSession`, `ScreenOpening` and `LiveScreen`, by constructor. No screen or session loads a font into the engine: a test opens several screens and finds the fake's `loadFont` called 4 times in all.
- `internal class EngineFonts` in `internal/text/`: the engine's `TextFont` for each font file, keyed by the identity every producer font carries (`sha256:` and its fingerprint, [ADR 0030](../../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md)). `fun fontFor(family: FontFamily?, weight: FontWeight, style: FontStyle): TextFont?` finds the font of `family` with exactly that weight and style and returns its `TextFont`, or null when the family is not one the fonts were built from, or has no such face. The identity is read from Compose's `PlatformFont.identity`; the worker checks in the Compose 1.13.0 sources that it is public, and if it is not, keys by the `Font` instances of `bundledRobotoFaces()`. L2b-3 builds one `EngineFonts` for the process, from the four bundled Roboto faces in `RobotoFace` order, when the engine starts. T128 keeps one per producer. It holds Roboto and every distinct file of the held bundles, keyed by fingerprint, so a font version change does not touch it. Each file's `TextFont` can be shared by every version: the engine's typeface falls back only to the runtime's own system fonts (`Typeface.CustomFallbackBuilder`, read, not run), never to another loaded font, so the reason ADR 0030 gives for separate resolvers does not apply to the engine. Invariant 9's test proves it.
- `ScaledTextScene` gains `val locale: Locale`. `ScreenOpening` builds it with `Locale.forLanguageTag(device.language)`. The language is untrusted input, already capped at 35 characters by `DeviceContext.isWithinBounds`; `forLanguageTag` never throws and gives `Locale.ROOT` for a tag it cannot read, which the engine then lays out with.
- `internal class ServerTextLayout(engine: TextEngine, fonts: EngineFonts)` in `internal/text/`, provided to the screen by `ScreenScene` through `internal val LocalServerTextLayout`, beside `LocalScaledTextScene`. It turns one text into a `TextRequest`:
  - `sizePx` is `density * curve.spToDp(sizeSp)`, with `sizeSp` from the style or 14 sp when unspecified.
  - For a line height in sp: `px` is `density * curve.spToDp(lineHeightSp)`, `sizePxAsSp` is `curve.dpToSp(sizePx / density)` in 32-bit floats, and `fontScale` is the scene's. `FontScaleCurve.dpToSp` is a new internal extension in `producer`, the inverse interpolation of Compose's `FontScaleConverterTable.convertDpToSp`; `core`'s public API does not change.
  - `widthPx` is the max width when the text wraps or ellipsizes (`softWrap`, or `overflow` `Ellipsis`) and the width is bounded, else `Constraints.Infinity`. The engine already lays out at the smaller of that and the text's desired width, and the policy constrains the result, which gives the width of Compose's `finalMaxWidth` (foundation `LayoutUtils.kt`) for every min width: the max width when min and max are equal, the min width when the text is narrower, the text's own width in between. So one engine call measures a text; the intrinsic query is used only for intrinsic measurements.
  - `locale` from the scene and layout direction for paragraph direction; `maxLines` (using `finalMaxLines`: 1 when `softWrap` is false and `overflow` is `Ellipsis`, else `maxLines`); `overflow` `Clip` or `Ellipsis`, and `Clip` for any other overflow, which the reader refuses.
- `ScaledTextMark` gains what the reader read from `TextLayoutInput`: the server's `style` (including what the check needs for `textDirection`, `lineHeightStyle`, `lineBreak` and `hyphens`), `maxLines`, `overflow`, `softWrap` and `hasSeveralStyles`. It does not carry `minLines`: the reader has no use for it, since `minLines` changes only the box, which the reader reads from the node, and the device draws the text at the top of that box as `BasicText` with `minLines` does. The reader reads these from the mark and no longer calls `GetTextLayoutResult`; `NotSendableReason.NoTextLayout` goes, and a text with text semantics but no mark is refused as `UnscaledText`.
- `ScaledBasicText`, inside a producer screen and with no `autoSize` and no `onTextLayout`, no longer calls `BasicText`. It emits one leaf `Layout` with the text semantics `BasicText` sets (`text`) and the mark, draws nothing, and measures with a remembered `ServerTextMeasurePolicy`:
  - `measure` sends the request to `ServerTextLayout`, keeps the last request and its `TextMeasurement` so the same request is not measured twice, and returns `constraints.constrain(IntSize(widthPx, heightPx))` with `FirstBaseline` and `LastBaseline` from the measurement. For `Ellipsis` when `measurement.heightPx > constraints.maxHeight` and `finalMaxLines > 1`, it counts the lines whose bottom is at or below `constraints.maxHeight` and, if that differs, measures again with `maxLines = max(count, 1)`, keeping the second measurement for the box and the mark's `maxLines`. When `EngineFonts` has no font for the style, it returns `constraints.constrain(IntSize.Zero)`, and the reader refuses the text with the reason it gives today.
  - `minIntrinsicWidth` and `maxIntrinsicWidth` come from `TextEngine.intrinsics`, kept per request; `minIntrinsicHeight` and `maxIntrinsicHeight` for a width are the height measured at that width, raised to the `minLines` height when `minLines` is above 1, as Compose's `ParagraphLayoutCache.intrinsicHeight` does.
  - `minLines` above 1, copied from `ParagraphLayoutCache.layoutWithConstraints`: before it builds the request, the policy replaces the incoming constraints with `Constraints(minWidth = c.minWidth, maxWidth = c.maxWidth, minHeight = minLinesHeightPx(request, minLines).coerceAtMost(c.maxHeight), maxHeight = c.maxHeight)`, and measures and constrains with those. The incoming `minHeight` is dropped, as Compose drops it; a parent that asked for more height then centres the smaller node, as it does on the device. The policy keeps the last `minLines` height with the request it came from, with the text and the width left out, so a text that changes and keeps its style costs no extra engine call. Baselines and line data stay the text's own. With `minLines` 1 the constraints pass unchanged.
  - Before it measures, `ScaledBasicText` checks `minLines` and `maxLines` as `BasicText`'s `validateMinMaxLines` does, with the same messages: both above 0, and `minLines` not above `maxLines`, else `IllegalArgumentException`. `BasicText` threw that before L2b-3, and server code keeps getting it.
  - `onTextLayout`: refused for now ([ADR 0038](../../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md)), built in slice G. A server-screen `ScaledBasicText` with `onTextLayout` and no `autoSize` stays on `BasicText` and adds `textLayoutCallbackMark` to its semantics, without writing `scaledTextMark`. The reader refuses the screen with `NotSendableReason.TextLayoutCallback` before the `UnscaledText` check. The callback still fires with Skia's result.
  - Outside a producer screen, or with `autoSize`, `ScaledBasicText` stays `BasicText`, as today.

Every parameter and query of `ScaledBasicText` under L2b-3:

| Input | Under L2b-3 |
|---|---|
| A `String`, or an `AnnotatedString` with no span styles, paragraph styles or inline content | Measured by the engine |
| An `AnnotatedString` with styles or inline content | Refused as `SeveralStyles`, as today; measured as its plain text so layout goes on |
| Font size in sp, or unspecified (14 sp) | Measured with the device's curve |
| Font size or line height in em | Refused, as today |
| Line height in sp | Measured with the copied line height rule (L2b-2) |
| The bundled Roboto, in a weight and style it has a file for | Measured |
| No family, `FontFamily.Default`, another family, a missing face | Refused, as today; laid out as 0 by 0 |
| `maxLines` | Measured |
| `overflow` `Clip` or `Ellipsis` | Measured |
| Any other overflow | Refused as `UnsupportedTextStyle`, as today; measured as `Clip` |
| `softWrap = false` | Refused, as today; measured at an unbounded width |
| `minLines` above 1 | Measured: the box is at least Compose's `minLines` height, from `TextEngine.minLinesHeightPx`; the document does not change |
| `minLines` below 1, or above `maxLines` | `IllegalArgumentException`, as `BasicText` throws |
| `onTextLayout` not null | Stays on `BasicText` with `textLayoutCallbackMark`; the reader refuses the screen as `TextLayoutCallback` before `UnscaledText` ([ADR 0038](../../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md)). The callback still fires with Skia's result. With `autoSize` too, keeps `UnscaledText` |
| `autoSize` | `BasicText`, refused as `UnscaledText`, as today |
| `color` (`ColorProducer`) | The reader reads it through a separate semantics property under its snapshot observer for #242's invariant 2 |
| Letter spacing, decoration, brush, shadow, baseline shift, indent, background, transform, outline | Refused, as today; measured without them |
| `textDirection`, `lineHeightStyle`, `lineBreak`, `hyphens` | Refused as `UnsupportedTextStyle` when set away from Compose's default (finding 2) |
| `TextStyle.localeList` | Refused as `UnsupportedTextStyle`, naming the field, when not empty. Every other text is measured in the device's language, which the device also draws with |
| Empty text | Measured: one line, as Compose lays it out |
| Min and max intrinsic width | From `TextEngine.intrinsics` |
| Min and max intrinsic height | The height measured at the given width, raised to the `minLines` height |
| Right-to-left text or layout | Measured with `TextDirectionHeuristics.LTR` or `RTL` from the layout direction (finding 4, before slice E after probing what it changes); no recording covers it (risks) |

S4 in [Waking and fonts for live sessions](R20-waking-and-fonts.md#waking-and-fonts-for-live-sessions-241-242) (`ScaledBasicText` for a `String` through the `AnnotatedString` node) is replaced by this: neither node lays out server text in a producer screen any more.

## 3. Data flow

1. `Producer { }` checks Skiko, then asks `TextEngineRuntime` for the engine. The first call in the process finds the runtime jar, unpacks it if needed, starts the bridge and loads the four Roboto files into `EngineFonts`. A failure throws `IllegalStateException` from `Producer { }`, and every later call throws the same failure without trying again.
2. A session opens a screen. `ScreenScene` provides `LocalScaledTextScene` (curve, font scale, locale) and `LocalServerTextLayout`.
3. Composition: `ScaledBasicText` writes the mark and emits its `Layout`.
4. Layout, on the scene thread under the scene lock: the policy builds the request and calls the engine, unless the request equals the last one. A changed curve, font scale, text or style recomposes the node and changes the request.
5. The reader reads the box from the node's coordinates and the text's inputs from the mark, and sends the document as today.

Failures:

| Failure | Where it shows |
|---|---|
| Host not in `layoutlib-hosts.properties` | `Producer { }`: "layoutlib has no runtime for <os> <arch>; the producer runs on Linux x86-64 and macOS arm64" |
| No runtime jar on the class path | `Producer { }`: "Add com.android.tools.layoutlib:layoutlib-runtime:<version>:<classifier> to the runtime classpath" |
| `home` cannot be created or written | `Producer { }`: names the folder and `ssrcompose.layoutlib.home` |
| A jar entry would land outside the unpack folder | `Producer { }`: names the entry |
| `Bridge.init` fails | `Producer { }`: today's `LayoutlibBridge.startFailure` message, with layoutlib's first error |
| A bundled Roboto file does not load | `Producer { }` |
| The engine throws while measuring | The frame throws, and the screen fails through the path that keeps the session alive (a929b597) |

## 4. Constraints and numbers

- Scale: SC-011's 10,000 sessions on the reference laptop, at most about 2.8 MB per live 50-row session ([First slices of L2b](R20-text-engine-on-foundation.md#first-slices-of-l2b)).
- Once per process: layoutlib's text classes, at most about 0.4 GB (measured with the whole bridge, so an upper bound); about 100 MB more jars (layoutlib 63 MB, resources 36 MB) plus the server's runtime jar (82 MB for Linux, 80 MB for macOS arm64); the unpacked runtime on disk, about 148 MB for macOS arm64 (from the jar's listing). The four Roboto files sit in direct buffers once.
- Per live session: one kept request and measurement per text node, estimated at 0.2 to 0.3 KB, so about 25 KB for the 100 texts of a 50-row screen and about 250 MB at 10,000 sessions, about 1% of the budget. Not measured. In return the scene no longer builds a Skia paragraph for server text, which should cut part of C1's 2.3 MB of native memory per scene; not measured either. T129 measures both.
- Time: P36's 0.12 to 0.19 ms median per new text (0.38 to 0.51 ms at p90, on the Mac) puts 12 to 19 ms of engine time on the scene thread for a new 50-row screen of 100 texts, less the Skia paragraph layout it replaces (C1 built a whole new screen in 7.9 ms on the laptop). The net cost is unproven; T129 settles it on the laptop. An update measures only the texts whose request changed.
- If T129 shows the scene thread cannot keep up, the first lever is a process-wide, bounded cache from `TextRequest` to `TextMeasurement` on the scene thread, since sessions of one screen share most texts. It is not part of L2b-3.
- Threads: every measure runs on the one scene thread ([ADR 0021](../../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). The engine is safe from several threads and takes no bridge lock (L2b-1's 8-thread test), so the one engine serves every `Producer` in the process. #256 is not touched: server code that measures with `TextMeasurer` still uses Skia, and the reader never sends that.
- Start time: the bridge's text-only start is not measured; L2b-4 logs it on Linux. The first start on a machine also unpacks the runtime.
- Tests: `producer`'s test task does not copy `forkEvery = 1`. `producer-text-layoutlib` needs it for its own tests of a failed start and of the log, which need a fresh process each (38cff07c); `producer`'s tests share one started engine per test JVM.

## 5. Invariants

| # | Invariant | Check |
|---|---|---|
| 1 | No file in `producer/src/main` imports `android.` or `com.android.` | The compiler (layoutlib is not on `producer`'s compile classpath) and a source test in `producer` |
| 2 | Only `internal/runtime/TextEngineRuntime.kt` names `startLayoutlibTextEngine` | Source test |
| 3 | No sendable text is sized by Skia | A test with `FakeTextEngine`, which answers 123 by 45 px for every request, reads a screen of several texts and finds every text node at the fake's size |
| 4 | The title "Sample home" is one line at 24 sp and density 1.5 | The regression test below |
| 5 | A producer that cannot start its engine fails at creation, and a second creation throws the same failure without starting again | `ProducerStartupTest`, with an injected start that counts its calls |
| 6 | The document and the contract version do not change | The existing codec and contract tests |
| 7 | The replay passes for the pinned layoutlib | `producer-text-layoutlib`'s tests in `./gradlew build` on Linux CI |
| 8 | Every published archive carries the root `LICENSE` and `NOTICE` | `verifyMavenPublications` |
| 9 | A font loaded for another session does not change a text's measure | Measure a text with a code point Roboto lacks, load Open Sans, measure again: equal |
| 10 | A failed engine start in `Producer { }` leaves no half-unpacked runtime that a later process would use | Unpacker test: a folder without its `.complete` marker is never used |

The regression test, `SampleHomeTitleTest` in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/scene/`, runs in `./gradlew :producer:test` with the real `LayoutlibTextEngine`, on the Mac and on Linux CI:

- Name: `given the sample home title at 24 sp on the tablet, when the screen is read, then the title is one line 222 px wide`.
- Arrange: the sample home's column (16 dp padding, 12 dp spacing) holding `ScaledBasicText(text = "Sample home", style = TextStyle(fontFamily = bundledRobotoFamily(), fontSize = 24.sp))`, in the SM-P615's portrait viewport (1200 by 2000 px) at density 1.5, font scale 1, with a straight curve.
- Assert: the title's node is 148 dp wide and 28 dp high (222 by 42 px at density 1.5, P58's one-line box).
- Break: lay the text out with `BasicText` again and the node is 221 px wide and the test fails.

## 6. Risks and edge cases

- Class path conflicts. The layoutlib jar carries `android.icu` (5,988 classes), `com.android` (4,745) and `com.google` (311) classes. A server with its own copies of some `com.google` classes could clash. L2b-4 builds the sample server (Ktor, Netty) with it; slice C lists the `com/google` packages in the jar for the docs.
- Hosts. Only Linux x86-64 and macOS arm64 have a runtime in the host table, so an Intel Mac, Windows or Linux arm64 cannot create a producer. Adding a host needs its runtime classifier and a replay run on that host.
- Shaded server jars. The runtime's `build.prop` and `data/` merge into the server's jar; the lookup still finds them through the class loader, but another library's `build.prop` at the jar's root would clash. Documented.
- Right-to-left (finding 4). Compose's `TextDirection.Unspecified` resolves to fixed `Ltr` or `Rtl` from the layout direction, not `FIRSTSTRONG_LTR`. They agree when the first strong letter is left-to-right, and differ when a text in a left-to-right layout starts with an Arabic or Hebrew letter: the device lays it out as left-to-right, while the engine's `FIRSTSTRONG_LTR` lays it out as right-to-left. `TextRequest` carries the layout direction and the engine uses `TextDirectionHeuristics.LTR` or `RTL` in both `StaticLayout` and `BoringLayout.isBoring` (before slice E, after probing Arabic and Hebrew words at 36 px); no recording covers right-to-left text yet, and a recording follows L2b-3.
- Ellipsis in a box too low for all lines (finding 1). When overflow is `Ellipsis`, `measurement.heightPx > constraints.maxHeight` and `maxLines > 1`, Android re-measures with `maxLines` lowered to the number of lines whose bottom fits (at least 1). `TextRequest` has no height, so slice E's policy copies this rule and uses `finalMaxLines` for the engine request.
- Four dropped style fields (finding 2). The reader never reads `textDirection`, `lineHeightStyle`, `lineBreak` or `hyphens` today, so the device uses Compose's defaults (`Unspecified` resolved to layout direction, `LineHeightStyle.Default`, `LineBreak.Simple`, `Hyphens.None`). Slice D refuses a text whose style sets any of the four away from Compose's default as `UnsupportedTextStyle` (PR #397).
- Copied rules from Compose 1.12.1 (finding 3). The engine's copied rules (`ComposeLines.kt`, `ComposeLineEnd.kt`, `ComposeLineHeight.kt`) should be diffed against Compose 1.13.0; `lineEndToVisibleEnd` matches, and Android 1.13.0's single-line line height shortcut does not apply because the consumer always passes `softWrap = true`.
- Line break style (finding 5). The device sets `LINE_BREAK_STYLE_NORMAL` and `LINE_BREAK_WORD_STYLE_NONE`, while the engine sets neither. The Latin replay passes; Japanese and Chinese text may differ (unproven).
- Intrinsic widths. The copied rule is Compose's, but no recording holds intrinsic widths, so equality with the device is unproven. Slice B tests the rule's behaviour; a recording follows.
- `minLines`. No recording draws a text with `minLines`, and the recorder of the 360 cases was never committed (`text-recordings/README.md`). The rule only adds line heights of the text's own style, and P60 shows that on all nine recordings each line of a style adds the same height. So slice B's replay checks the rule against device numbers already recorded: for every row, `minLinesHeightPx(row's request, minLines = row's line count)` equals the row's recorded height. That test will check that the height the rule gives for n lines is the height the device gives n real lines; P60 compared only recorded numbers, and the engine side has not run. What stays unproven is that the device's `BasicText` with `minLines` uses that rule, which is read from Compose's source, not run. A direct recording follows L2b-3, as for intrinsic widths and right-to-left: a recorder test committed in `contract-tests` that draws `BasicText` with `minLines`, 72 rows (Roboto and Open Sans, 12, 16 and 24 sp, font scale 1, 1.04 and 1.3, no line height or 1.5 times the size, `minLines` 2 and 5, on "Hello world" in a 200 dp box), recorded on the SM-P615 tablet, the device of the regression test. It blocks neither slice D, where `BasicText` still measures and honours `minLines`, nor slice E.
- Rounding. The document carries dp, the px box over the density; the device rounds with `Dp.roundToPx()`. 222 / 1.5 = 148 dp gives 222 px again.
- `--enable-native-access`. On JDK 24 and later, layoutlib's native calls print a warning without `--enable-native-access=ALL-UNNAMED`; a later JDK may refuse them. The docs and the sample server add the flag.
- Google's repository. Every server build needs `google()` (P59). The Kotlin toolchain needs it listed too; unproven until T101 and T102.
- Pre-existing Skia numbers in tests. Tests that pin Skia's pixels change to Android's: `ScaledBasicTextSizeTest` (59 and 77 px from ADR 0023's Skia probes; the "no producer screen" case stays Skia, since it is `BasicText`), `ScaledBasicTextLineHeightTest`, `DefaultTextSizeTest`, `BundledRobotoInSceneTest`, `testing/TextProbes.kt`, `testing/TextWidths.kt`, `ExampleOneReaderTest` and `contract-tests`' `FirstScreenContractTest`, and any other the first run of slice E finds. A new expected value comes from a device recording where one has the case, otherwise the test asserts the behaviour (for example one line, or the same height as one line of the same style) rather than a copied number.

## Principles and security

- Principle I holds: the producer still composes, measures and arranges every screen and sends a positioned document; the device draws each text in its box and reports no text size.
- Principle III changes only by the amendment below, and slices C to E wait for it.
- Principle VIII: no public API of `producer` changes. The seam is public in `producer-text-layoutlib` only for `producer`, behind ADR 0014's marker. The runtime folder is a system property, as Skiko's is, not a builder option.
- Security: the producer loads native libraries from the unpacked folder, so whoever can write to `ssrcompose.layoutlib.home` can run code in the producer. The default sits in the server user's home; the docs say to keep the folder writable only by that user. Unpacking refuses an entry that would leave its folder. The device's `language` is untrusted and only becomes a `Locale` through `Locale.forLanguageTag`.

## onTextLayout

The owner decided that server-screen `ScaledBasicText` must support `onTextLayout`. The callback's type is fixed: `(TextLayoutResult) -> Unit`, from `BasicText`'s signature, which the compiler plugin keeps when it rewrites the call, and server lambdas call `TextLayoutResult`'s members. Read in the Compose 1.13.0 sources (`ui-text-desktop`, `ui-skiko-desktop`, `ui-desktop`), not run:

- `TextLayoutResult` is a final class with a public constructor `(layoutInput, multiParagraph, size)`. Every member about lines, offsets and baselines reads `multiParagraph`; `didOverflowHeight` is `multiParagraph.didExceedMaxLines || size.height < multiParagraph.height`.
- `MultiParagraph` is final and builds its paragraphs only from a `MultiParagraphIntrinsics`, which builds each `ParagraphIntrinsics`, and then each `Paragraph`, through `PlatformTextRegistry.requireCurrent()`.
- `PlatformTextRegistry` (`@InternalComposeUiApi`) holds one implementation for the whole process and refuses a second, different one. Compose's scene start-up registers `SkikoText`, an `internal object` of `ui-skiko`, through `registerSkikoComposeImplementation()` (called in the companion `init` of `SkikoSceneHost`, `SkikoSceneHost.kt` line 134, on the producer's path; and in Compose's `ImageComposeScene` constructor, `application`, `ComposeContainer` and `runComposeUiTest`). `PlatformParagraph` (`@InternalComposeUiApi`) is an interface another module can implement.

So no public API builds a `TextLayoutResult` that answers with the engine's numbers, or one whose other members fail loudly. Every way left bends an owner rule.

What the engine can vouch for, whatever the choice:

| `TextLayoutResult` member | From the engine |
|---|---|
| `size`, `lineCount`, `getLineEnd(i, visibleEnd = true)`, `getLineRight`, `getLineBottom`, `isLineEllipsized` (only the last line ellipsizes), `firstBaseline`, `lastBaseline` | Exact, from today's `TextMeasurement`, and proven by the replay |
| `getLineStart`, `getLineEnd(i, visibleEnd = false)`, `getLineTop`, `getLineLeft`, `getLineBaseline`, `getLineForOffset`, `getLineForVerticalPosition`, `didOverflowWidth`, `didOverflowHeight`, `hasVisualOverflow` | Exact once `TextMeasurement` also carries line starts, ends, tops, lefts and baselines from the same layout; not recorded, so not proven |
| `layoutInput`, `placeholderRects` (empty: inline content is refused) | Exact: they are the inputs |
| `getHorizontalPosition`, `getOffsetForPosition`, `getBoundingBox`, `getCursorRect`, `getWordBoundary`, `getParagraphDirection`, `getBidiRunDirection`, `getPathForRange`, and `multiParagraph` used directly (including `paint`) | Not from a `TextMeasurement`; under the fail-loudly rule each throws `UnsupportedOperationException` naming the member |

When it fires, whatever the choice: on the scene thread inside `measure`, once for each new kept measurement (a new request, or constraints that change the box), never twice for the same one, as Compose calls it for each new layout. A state it writes wakes the screen under [ADR 0028](../../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md).

Final decision (2026-12-08): the owner ruled "No reflection at all", rejecting the reflection wrapper, and accepted [ADR 0038](../../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md) to refuse `onTextLayout` for now (slice G). Probes S1 to S5 showed that a reflection-free swap of `PlatformTextRegistry` works and is cheap (167 ns median), with 0 wrong numbers, but because `PlatformTextRegistry` cannot be swapped atomically, foreign text builds failed at 1 in 13,500 to 21,000 on a loaded machine (S5) and 56% to 70% of foreign `ImageComposeScene` creations failed while swaps ran without pause (S4b). The swap design and probes S1 to S5 stay on file, and two feature requests to JetBrains are drafted for the owner to file (paragraphs without the global registry, and an atomic replace on `PlatformTextRegistry`).

## 7. Rejected alternatives

- Keep `BasicText` and wrap it in a `Layout` that forces the engine's size. Skia would still lay every text out, costing time and native memory per scene; `onTextLayout` would get Skia's lines; and the child's Skia baselines would merge with the engine's.
- Put `TextEngine` in `producer` and find the implementation with `ServiceLoader`. It avoids a public seam, but it is a service locator, and a missing jar would show up at the first text, not at creation.
- The other choices about the runtime are in ADR 0037.

## 8. Slices

Each slice is tests first with given, when, then names, one mechanism, compile and detekt on every commit, and under 1,200 changed lines. Sizes from the engineering-manager's table.

Before the amendment. These change only `producer-text-layoutlib`, which stays unpublished, and the sample server, which is not shipped, as L2b-1 and L2b-2 did. The owner approved merging A, B and B2 before the amendment.

- A, medium, about 600 lines. The public seam and the runtime from the class path in `producer-text-layoutlib`: the seam's types become `public` with `@InternalSsrComposeApi` and the module gets `api(projects.core)` (a public function cannot return an internal type, and L2b-4 calls the seam from another build); `startLayoutlibTextEngine(home)`, the lookup, the unpacker, the generated `layoutlib.properties`, the failure messages. The module is still not published. Tests: given the runtime jar on the class path and an empty home, when started, then it measures a tablet row; given two unpackers into one home at once, then one folder is used and both succeed (the unpacker is tested with a small jar the test writes, without the bridge); given no runtime on the class path, then the message names the coordinate; given a home that cannot be written, then the message names the folder and the property; given an entry with `../`, then it is refused; given a folder with no `.complete` marker, then it is not used. Build: the test class path gets the host's runtime jar, and `testEngine()` moves to the new function; `forkEvery = 1` stays.
- B, medium, about 350 lines. `TextEngine.intrinsics` and `TextIntrinsics`, with the copied rule, its header and a `NOTICE` line. Tests: for every tablet row, the max intrinsic width equals the box width laid out at an unbounded width; the min intrinsic width of "Sample home" is below its max and at least the box width of "Sample" laid out alone; laid out at its min intrinsic width, no line of a row ends inside a word.
- B2, small, about 200 lines. `TextEngine.minLinesHeightPx` in `ComposeMinLines.kt`, with its header. Tests: given every row of every recording, when `minLinesHeightPx` is asked for the row's line count, then it equals the row's recorded height (P60); given `minLines` 1, then it equals the one-line height of "HHHHHHHHHH"; given `minLines` `Int.MAX_VALUE`, then it is `Int.MAX_VALUE` and does not overflow; given `minLines` 0, then `IllegalArgumentException`.
- L2b-4, small, its own item and a merge gate. Needs A. `samples/server` starts the engine with `startLayoutlibTextEngine` from its class path on Linux in CI's `samples` job, built without the Android Gradle plugin, logs the start time, and a test asserts that "Sample home" at 36 px is 222 px wide. The sample opts in with a local `@OptIn(InternalSsrComposeApi::class)`, since ADR 0014 bars samples from opting in module-wide. ADR 0026 requires the Linux sample to start from published jars, so the L2b-4 sample test must resolve `producer-text-layoutlib` and its dependency metadata from a local publication before the gate passes; an included build alone does not satisfy it. Use `samples/toolchain-probe/publish-probe.init.gradle.kts` as the reference for local publication.

After the amendment:

- C, medium, about 700 lines. Publish and start. `producer-text-layoutlib` applies `ssrcompose.conventions.publishing`; the root `NOTICE` names each copied file in it (`LayoutlibBridge.kt` from Paparazzi; the Compose rules in `ComposeLineHeight.kt`, `ComposeLineEnd.kt`, `ComposeLines.kt`, `LineHeightStyleSpan.kt` and slices B and B2's two files); `layoutlib-resources` is dropped if the module's tests pass without it, else kept. `producer` gets `implementation(projects.producerTextLayoutlib)`; `Producer { }` starts the engine; `ProducerEnvironment.textLayout`; the build changes below. Tests first: invariants 1, 2 and 5. No text is measured differently yet.
- D, implemented. The reader reads text inputs from `ScaledTextMark` and size from the node. It refuses unmarked text as `UnscaledText` and removes `NoTextLayout`. `BasicText` still measures and handles `minLines` and `onTextLayout`. Tests cover unmarked text, a one-line text with a three-line box, and the producer source boundary for `GetTextLayoutResult`. A separate commit in D adds the four paragraph style refusals from finding 2.
- Before slice E, implemented. `TextRequest` carries the layout direction and the engine uses fixed LTR or RTL in `StaticLayout` and `BoringLayout.isBoring` (finding 4, P64).
- E, implemented. The measure policy: `EngineFonts`, `ServerTextLayout`, `FontScaleCurve.dpToSp`, the width rule, `ScaledTextScene.locale`, `ScaledBasicText`'s `Layout` with its intrinsics, `minLines`, `finalMaxLines` for the engine request, and Android's ellipsis rule for a box too low for all lines (re-measure with `maxLines = max(count, 1)` when `Ellipsis` overflows `maxHeight` and `finalMaxLines > 1`). `TextRequest.layoutDirection` has no `Ltr` default and every caller passes it explicitly. Tests cover the regression test (`SampleHomeTitleTest`), invariants 3 and 9, `IntrinsicSize.Min`, curve change, RTL `LayoutDirection`, ellipsis re-measure, `minLines`, and the Skia-pinned tests moved to Android's values and behaviour assertions (while `onTextLayout` and plain `BasicText` stay on `BasicText` and Skia until slice G).
- G, implemented ([ADR 0038](../../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md)). A text with `onTextLayout` and no `autoSize` stays on `BasicText` and adds `textLayoutCallbackMark` (without `scaledTextMark`); the reader refuses it with internal `NotSendableReason.TextLayoutCallback` before the `UnscaledText` check; a text with both `autoSize` and `onTextLayout` keeps `UnscaledText`. Tests first with the real engine:
  - Given "Sample home" in Roboto at 24 sp, density 1.5, with `onTextLayout`, in a 221 px and in a 222 px screen, when each screen is read, then it is not sendable with reason `TextLayoutCallback`, the callback fired once per layout, and its result equals a Skia reference taken in the same run.
  - Given the same text without the callback at 222 px, then it is sent, 222 by 42 px, one line (`SampleHomeTitleTest`).
  - Given a text with `autoSize` and `onTextLayout`, then the reason is `UnscaledText`.
  - Given a text with `onTextLayout` outside a producer screen, then it is plain `BasicText` with no mark.

Then L2b-5 and T129.

Build changes for the worker (no build edit was made in this design):

- `producer-text-layoutlib/build.gradle.kts`: the publishing convention (slice C); `api(projects.core)` (slice A); the generated `layoutlib.properties` from `libs.versions.layoutlib` (slice A); `testRuntimeOnly(variantOf(libs.layoutlib.runtime) { classifier(<host>) })` (slice A).
- `producer/build.gradle.kts`: `implementation(projects.producerTextLayoutlib)`; `testRuntimeOnly` of the runtime for `mac-arm` and `linux`, as for Skiko; `jvmArgs("--enable-native-access=ALL-UNNAMED")` and `systemProperty("ssrcompose.layoutlib.home", <build folder>)` on every `Test` task, including the two that run alone and `scaleTest`.
- `contract-tests/build.gradle.kts`: `jvmTest` carries `producer`, so it gets the same runtime jars, flag and property. `androidHostTest` also carries `producer`, for `PublicSignatureMarkerTest`, which loads every class under `dev.tonholo.ssrcompose.producer` without initializing it, so it now also loads `producer-text-layoutlib`'s classes. That source set excludes `layoutlib` and `layoutlib-resources`, so its Android classes come from the host test. It keeps `layoutlib-api` because the scanner needs `ILayoutLog` to load the adapter classes and the API jar contains no `android.*` classes. The seam names no marked `core` type. `androidDeviceTest` does not carry `producer` and does not change.
- `samples/server/build.gradle.kts`: `runtimeOnly` of the `linux` and `mac-arm` runtime jars, `applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")`, and the flag on its tests. Its `settings.gradle.kts` already lists `google()`.
- `.github/workflows/pull_request.yml`: nothing new; the `build` and `samples` jobs already run on Ubuntu, and the first run unpacks the runtime into the build folder.
- Root `NOTICE`: the lines named in slice C. `verifyMavenPublications` compares it byte for byte with each archive, so it changes in the same commit as the publishing.
- Docs: the producer's setup says to add `google()`, the runtime jar for the server's OS and the JVM flag.

## 9. Validation checklist

1. `producer` imports no Android or layoutlib type, and only `TextEngineRuntime.kt` names `startLayoutlibTextEngine` (invariants 1 and 2).
2. `Producer { }` fails with `IllegalStateException` when the engine cannot start, and never retries (invariant 5).
3. The runtime is found on the class path and unpacked under `ssrcompose.layoutlib.home` or `~/.ssr-compose/layoutlib`, atomically, with the `.complete` marker and the `../` guard (ADR 0037).
4. Every row of the table in "2. Interfaces and contracts" behaves as it says.
5. No sendable text is sized by Skia (invariant 3), and `ScaledBasicText` calls `BasicText` only outside a producer screen, with `autoSize`, or with `onTextLayout` (refused as `TextLayoutCallback`, or `UnscaledText` when combined with `autoSize`).
6. The regression test exists, runs with the real engine and passes on Linux CI.
7. Intrinsic widths come from `TextEngine.intrinsics`, and `minLines` above 1 raises the box and the intrinsic height to `TextEngine.minLinesHeightPx`, capped by the max height only in `measure`.
8. `EngineFonts` keys by font identity, is built once per process with the engine, and invariant 9's test passes.
9. `producer-text-layoutlib` is published as `dev.tonholo.ssrcompose:producer-text-layoutlib`, its archives carry `LICENSE` and `NOTICE`, and `NOTICE` names every copied file.
10. The document, the messages and the contract version are unchanged.
11. No slice that adds `producer`'s dependency or publishes the module merged before the amendment.
12. Under [ADR 0038](../../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md), no file in `producer` names `PlatformText`, `PlatformTextRegistry`, `PlatformParagraph` or `SkikoText`, no main file in `producer` or `producer-text-layoutlib` uses reflection, `SkikoSceneHost` is unchanged, slice G refuses `onTextLayout` with `TextLayoutCallback` before `UnscaledText`, slice E applies Android's ellipsis rule and `finalMaxLines`, the reader refuses the four dropped style fields as `UnsupportedTextStyle`, and the engine takes its paragraph direction from the layout direction.

## Merge gates

| Gate | State on 2026-12-19 |
|---|---|
| L2b-1 merged | Done |
| L2b-2 merged, replay passing on the pinned layoutlib | Done, and passing on 17.0.4 |
| L2b-4 passes | Done, #338 closed in PR #360 |
| Principle III amendment applied with the owner's go | Applied in constitution 1.4.0 on 2026-12-15 |
| Slices A, B and B2, before the amendment | Approved by the owner on 2026-12-08 |
| ADR 0037 accepted | Accepted by the owner on 2026-12-08 |
| Slices C to E | Implemented on main. The ellipsis line limit fix is PR #449, merged 2026-12-19 |
| `onTextLayout` option 1 and S1 to S5 probes | Done: P61, S1 to S5 recorded |
| ADR 0038 accepted | Done: accepted on 2026-12-08 |
| Slice G | Implemented on main (ADR 0038) |

The amendment, word for word from the [Text laid out by layoutlib (#194)](R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194) proposal, for the owner's go after L2b-4 passes. In principle III, replacing "A document MUST be producible on a plain JVM with no Android classes, stubs or emulators":

"A document MUST be produced on a server JVM. The producer MAY run layoutlib, the Android rendering library Android Studio uses for previews, inside its own process, at one pinned version, only while tests that replay layouts recorded on real devices pass for that version. The producer MUST NOT need a real device, an emulator, an Android system image or an Android SDK installation."

And in "Technology and Platform Constraints", replacing "Producer library: runs on a plain JVM server. It MUST NOT need Android.":

"Producer library: runs on a JVM server. It MUST NOT need a device, an emulator or an Android SDK installation; it may embed layoutlib as principle III allows."

The governance rules make this a MINOR change, since it widens a principle: version 1.3.0 becomes 1.4.0, with "Last Amended" set to the day it is applied and a short reason. The owner's agreement recorded in [An engine of our own on Compose foundation (#194)](R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194) quotes only the second and third sentences of the first replacement; the first sentence, "A document MUST be produced on a server JVM.", was proposed with them, so the owner's go should name the whole text.

## Decisions by the owner (2026-12-08)

1. Principle III amendment: the owner approved the exact wording above, to be applied only once L2b-4 ([#338](https://github.com/dev-tonholo/ssr-compose/issues/338)) passes.
2. Slices A, B and B2: the owner approved merging slices A, B and B2 before the amendment (B keeps `TextEngine.intrinsics`; B2 adds `minLinesHeightPx` and its tests).
3. `minLines` above 1 and `onTextLayout`: the owner decided that server-screen `ScaledBasicText` must support `minLines` above 1 (`minLines` is designed above in slices B2 and E). For `onTextLayout`, probe option 1 first (engine paragraphs through a wrapping Compose text backend, which needs reflection into the internal `SkikoText`), and fall back to option 4 (refusing `onTextLayout`) if the probe fails; slice E still waits on the probe's result.
4. Hosts: the owner confirmed that the producer starts only on Linux x86-64 and macOS arm64.
5. [ADR 0037](../../../docs/adr/0037-producer-unpacks-the-layoutlib-runtime-from-its-classpath.md): accepted by the owner on 2026-12-08.
6. `onTextLayout` refused for now (2026-12-08): the owner ruled "No reflection at all", rejecting the reflection wrapper, and accepted [ADR 0038](../../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md) (slice G). A server-screen `ScaledBasicText` with `onTextLayout` and no `autoSize` stays on `BasicText`, carries `textLayoutCallbackMark`, and is refused by the reader with internal `NotSendableReason.TextLayoutCallback` before `UnscaledText`; the callback still fires with Skia's result, and the swap is not built. Reconsider as the project progresses (for example if JetBrains adds a public way to build paragraphs without `PlatformTextRegistry`).
7. Ellipsis in a box too low (2026-12-08): slice E copies Android's ellipsis rule for a box too low for all lines.
8. Four style fields refused (2026-12-08): the reader refuses `textDirection`, `lineHeightStyle`, `lineBreak` and `hyphens` when set away from Compose's default, as `UnsupportedTextStyle`.
9. Engine paragraph direction (2026-12-08): the engine takes its paragraph direction from the layout direction, after a probe of what it changes for Arabic and Hebrew text.
10. JetBrains feature requests (2026-12-08): two feature requests to JetBrains are drafted for the owner to file (not filed by the crew).
