# 0038. Server text refuses onTextLayout for now

- Status: Accepted
- Date: 2026-12-08
- Modules: `producer`

## Context

Under L2b-3 a server-screen `ScaledBasicText` is measured by the layoutlib engine (`producer-text-layoutlib`), not by Skia ([research.md, "L2b-3, server text measured by the layoutlib engine (#194)"](../../specs/001-consumer-catalog-bridge/design/R20-text-engine-l2b-3.md#l2b-3-server-text-measured-by-the-layoutlib-engine-194)). The owner decided on 2026-12-08 that server text should support `onTextLayout` if possible without breaking the project's other rules, and asked to probe wrapping Compose's text backend by reflection (option 2 below). On 2026-12-08 the owner ruled "No reflection at all", which rejected that wrapper and barred any runtime read of Skia's internal `SkikoText` class.

In Compose Multiplatform 1.13.0 (`ui-text`, `ui-skiko`), `TextLayoutResult`, `MultiParagraph` and `MultiParagraphIntrinsics` are final classes. Every member of `TextLayoutResult` about lines, offsets and glyphs delegates to `multiParagraph`. `MultiParagraph` and `MultiParagraphIntrinsics` build their paragraphs only through `PlatformTextRegistry.requireCurrent()`, which holds one process-wide `PlatformText` backend, never hands Skia's `SkikoText` out, and cannot be replaced in one atomic step (`clear()` resets it without a lock, and `register` throws if another backend is already registered). `PlatformText` and `PlatformParagraph` are `@InternalComposeUiApi` interfaces that outside code can implement, and `registerSkikoComposeImplementation()` registers `SkikoText` (a no-op when `SkikoText` is already registered).

## Options

1. Refuse `onTextLayout` for now (slice G). A server-screen `ScaledBasicText` with `onTextLayout` (and no `autoSize`) stays on `BasicText` and adds `textLayoutCallbackMark` to its semantics. The reader refuses the screen with a new internal `NotSendableReason.TextLayoutCallback` before the `UnscaledText` check. The callback still fires with Skia's result as today, and no screen with `onTextLayout` is sent. About 120 lines with tests, deterministic, no reflection and no cross-thread race.
2. Wrap Compose's text backend by reflection. The producer reads `SkikoText.INSTANCE` through `Class.forName` and `getField`, wraps it in a `PlatformText` that delegates to Skia and returns engine paragraphs for `ScaledBasicText`, and registers the wrapper once per process. Probe P61 (research.md, "Probes") showed exact values for "Sample home" at 221 and 222 px; rejected by the owner on 2026-12-08 ("No reflection at all"), and it would also have blocked `ImageComposeScene`, Compose windows and `runComposeUiTest` after `Producer { }`.
3. Public `TextLayoutResult` over a Skia `MultiParagraph` or `copy(layoutInput, size)`. Rejected: both classes are final, so unsupported members cannot throw, `softWrap` is dropped, and pixel members stay Skia's (S1 measured Skia at 220.39453 px where the engine has 222 px).
4. Our own `PlatformText` for every text, rebuilding Skia texts from Skiko's public API. Rejected: requires copying about 2,420 lines of Compose 1.13.0 internals (`SkiaFontLoader` and `FontLoadResult` are not public), and keeps option 2's hard limit where `ImageComposeScene`, a desktop window or `runComposeUiTest` throws after install.
5. Static link to `SkikoText.INSTANCE` (a Java source file or suppressed visibility). Rejected: reads a library internal at run time (barred by the no-reflection ruling) and keeps option 2's hard limit.
6. `TextMeasurer`, foundation caches (`BasicText`, `MultiParagraphLayoutCache`), `TextLayoutResultProxy` or a second class loader. Rejected: all Compose builders go through `PlatformTextRegistry`, and a second class loader produces a different `TextLayoutResult` class than server lambdas compile against.
7. Swap our `PlatformText` backend in around one text's build without reflection. Using only `@InternalComposeUiApi` (`clear()`, `register()`, `registerSkikoComposeImplementation()`), swap in an engine backend under a process-wide lock while building one `MultiParagraph`, then restore Skia in `finally`. Probes S1 to S5 on macOS arm64 (M3 Pro, 12 CPUs, JDK 25, Compose 1.13.0, Skiko 0.156.1, layoutlib 17.0.4) measured:
   - S1: 10,000 swaps matched the engine value by value (221 by 84 and 222 by 42), and Skia stayed intact for `TextMeasurer` (220.39453) and `ImageComposeScene`.
   - S2: 1,000,000 swaps with 1, 4 and 16 foreign threads produced 0 wrong numbers across about 272,000 foreign builds and 0 guard failures; with `defaultFontRasterizationSettings` delegating under lock, 315 to 672 foreign builds failed with "No Compose UI text implementation is registered" (0.47% to 1.4%, about 7.1 to 9.9 ns exposure per swap).
   - S3: one swapped result cost 167 ns at the median (334 ns p99, 1,458 ns p99.9) and allocated 1,080 bytes (against 5,000 ns and 2,665 bytes for a hot engine measure).
   - S4 / S4b: retrying `register` up to 3 times removed scene-thread throws (0 in 69,107,881 swaps vs 24 in 63,284,522 without retry), while 56% to 70% of foreign `ImageComposeScene` creations failed while swaps ran without pause.
   - S5: paced swaps (100/s and 1,000/s) on an oversubscribed machine (36 busy threads on 12 CPUs) for 10 minutes each had 1,123 of 23,885,045 foreign builds fail at 100/s (0.0047%, 1 in 21,000; 470 ns exposure) and 1,739 of 23,434,390 fail at 1,000/s (0.0074%, 1 in 13,500; 74 ns exposure), with 0 wrong numbers.
   Rejected for now because Compose's registry cannot be swapped atomically, so Compose text builds or scene creations on other threads can fail by chance during a swap.

## Decision

Option 1: server text refuses `onTextLayout` for now. A server-screen `ScaledBasicText` with `onTextLayout` and no `autoSize` stays on `BasicText` and carries `textLayoutCallbackMark`, and the reader refuses the screen with internal `NotSendableReason.TextLayoutCallback` before the `UnscaledText` check. A text with both `autoSize` and `onTextLayout` keeps `UnscaledText`. The callback still fires with Skia's result, and no screen with `onTextLayout` is sent.

## Consequences

- Good: the refusal is deterministic, loud and names the reason, with no reflection and no cross-thread registry race.
- Good: no Skia numbers reach a device, and `SkikoSceneHost` and existing tests do not change.
- Bad: server screens using `onTextLayout` cannot be sent yet, and the callback still receives Skia's values on the refused screen.
- Follow-up: build slice G in `producer` (about 120 lines with tests).
- Follow-up: keep the swap design and probes S1 to S5 on file, and draft two feature requests to JetBrains for the owner to file (paragraphs without the global registry, and an atomic replace on `PlatformTextRegistry`).

## When to reconsider

Reconsider as the project progresses if JetBrains adds a public way to build paragraphs without `PlatformTextRegistry`, if `PlatformTextRegistry` gains an atomic replace so foreign text builds stop failing, or if the project later accepts relaxing the cross-thread guarantee to a documented thread rule using the swap behind an opt-in switch.
