# Text measured on the device (#194)

Details of [R20, text measured on the device](../research.md#text-measured-on-the-device-194).

Since 2026-11-27 this design is fallback D of [Text laid out by layoutlib (#194)](R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194) and of [ADR 0026](../../../docs/adr/0026-producer-measures-text-with-layoutlib.md), which was accepted with option L2b. Its ellipsis fix holds in every option. Nothing in it past slice M0 was approved; do not build it unless the owner chooses D.

Proposed on 2026-11-26. After probe P21 the owner chose that the device reports text sizes back to the producer ([ADR 0025](../../../docs/adr/0025-device-measures-server-text.md), which holds the options table). On 2026-11-26, after reading that table, the owner answered "Yes both": yes to option (a), text waits for the device, and yes to running slice M0 on the tablet now. That approves building slice M0 only. Slices A0 and M0b to M6 are not approved yet, and neither are the `textPendingLimit` fallback, the refusal of `onTextLayout` and of `minLines` above 1, whole pixels on the wire for text, and the removal of PR #212's recorder and recorded file. This section is the design. The wire shape below goes into [contracts/messages.md](../contracts/messages.md) and [data-model.md](../data-model.md) only after approval (slice A0), so it is written in one place until then.

## Evidence

- P23 to P25 ran the producer side with a fake device: Skia laying the same text out with its font size changed by 3%, 0.5% or -0.5%, so its sizes differ from the producer's own by up to a few pixels, as P21's real ones do (about 1 px per line). After the producer applied the fake device's answers, every text of 13 layouts sat at exactly the box and position the fake device gives it when it lays the layout out on its own: 39 runs of 39 (P25). Every layout settled in 1 or 2 round trips.
- Compose's text rules, read in the 1.12.1 sources: the width a paragraph is laid out at is `maxWidth` when `minWidth == maxWidth`, else the ceiled max intrinsic width kept between `minWidth` and `maxWidth` (`LayoutUtils.kt`, `finalMaxWidth`, lines 38 to 66). `maxHeight` reaches the paragraph (`finalConstraints`, line 34), but on Android it changes the lines only when the overflow is `Ellipsis`, the text is taller than `maxHeight` and `maxLines` is above 1 (`AndroidParagraph.android.kt` line 286); otherwise it only clips the box, and foundation itself lays out again only when `maxHeight` is below the paragraph's height (`ParagraphLayoutCache.kt` line 340).
- A pixel size the device reports survives the document's dp and the device's way back, `Dp.roundToPx()` (`roundToInt`): 0 misses for every pixel from 0 to 1,000,000 at densities 1, 1.5, 2.625, 2.975, 3.5 and 10. `ceil` and `floor` miss up to 80,099 of them (P25).
- Unproven: that on a device, `TextMeasurer` gives the same size and baselines as `BasicText` under the same constraints, and that `BasicText` drawn in a fixed box of that size draws the same lines. On desktop Skia they matched in every case of P23 and P25. Slice M0 proves it on a device before any other slice.

## Boundaries

- `core` owns the wire: a `measure` request on a pending `Text` node and the `TextMeasured` message, with their checks.
- `producer` owns every decision: which constraints each text is measured with (its Compose layout asks them), what is asked, when a document is pending, what is remembered, and where every node goes. The device's numbers enter only through the measure policy of `ScaledBasicText`.
- `consumer` measures what it is asked, with the same text style it draws with, and reports numbers. It never places, orders or sizes a node on its own.
- `compiler-plugin` is unchanged. Its rewrite is what puts every server `BasicText` through `ScaledBasicText`.

## What the device measures and reports for one text

The producer asks for a text by width queries. A query is `TextWidthQuery(minWidth: Int, maxWidth: Int?, maxHeight: Int?)` in pixels at the session's density; null is unbounded. `maxHeight` is set only for a text whose overflow is `Ellipsis`, since for `Clip` it does not change the lines; for `Clip` the producer asks with no height and clips the answer itself. `minHeight` is never asked: the producer applies it. A `Text` node of a pending document carries `measure: TextMeasureRequest(widths: List<TextWidthQuery>)`, 1 to 8 queries, only while the producer lacks an answer for it.

For each text with a `measure`, the device lays the text out with `TextMeasurer.measure`, with the node's text, the style built by the same function it draws with, the node's `maxLines` and `overflow`, `softWrap = true`, the screen's layout direction, its own `Density` and font resolver, and reports one `TextMeasurement`:

- `id`, the node's id in that revision;
- `minIntrinsicWidth` and `maxIntrinsicWidth`, the paragraph's intrinsic widths ceiled to whole pixels;
- `height`, `firstBaseline` and `lastBaseline` of the layout with no bounds, the baselines rounded as Compose rounds them for alignment lines;
- `widths`: for each query, `TextWidthMeasurement(query, width, height, firstBaseline, lastBaseline)` under `Constraints(query.minWidth, query.maxWidth ?: Infinity, 0, query.maxHeight ?: Infinity)`.

All numbers are whole pixels. That is a deliberate break from the rest of the wire, which is in dp: Compose measures text in whole pixels on both sides, the producer's queries are pixel constraints, and a dp number turned back into pixels could miss a query by one. The document still carries every box in dp, which round-trips exactly (Evidence).

On the producer, for a query with constraints `c`, in this order:

1. When the text's `maxIntrinsicWidth` `M` is known, `c.maxWidth >= M`, and the query has no `maxHeight` or `maxHeight >= height`, the answer is known without asking: the width is `c.maxWidth` when `c.minWidth == c.maxWidth`, else `max(M, c.minWidth)`, and the height and baselines are the unbounded ones. The text does not wrap at such a width, so this is Compose's own rule (Evidence). It keeps a short label in a row from being asked again each time its row moves.
2. Else an answer for the exact query is used.
3. Else the producer lays the text out with its own Skia measurement for now, records the query, and the document is pending.

The box is the answer's width, and its height kept between `c.minHeight` and `c.maxHeight`; the alignment lines `FirstBaseline` and `LastBaseline` are the answer's baselines. The child `BasicText` is then measured with `Constraints.fixed` at that box, so the reader reads the box from its semantics as today. Intrinsic queries: `maxIntrinsicWidth` and `minIntrinsicWidth` return the device's values once known; `minIntrinsicHeight(w)` and `maxIntrinsicHeight(w)` are the height of the query `TextWidthQuery(0, w, null)`.

What this covers, each in P25 unless marked:

| Case | How |
|---|---|
| Wrapping | A width query at the width the layout gives; the device breaks the lines |
| `maxLines` and `Ellipsis` | Sent on the node, applied by the device's measurement |
| `Ellipsis` cut by a bounded height | `maxHeight` in the query |
| `Clip` in a bounded height | Asked unbounded, clipped by the producer |
| Intrinsic width, `IntrinsicSize.Min` and `Max` | `minIntrinsicWidth` and `maxIntrinsicWidth` |
| Intrinsic height | A width query with no height |
| Weighted rows and columns | The weighted width is a fixed-width query |
| A minimum width above the text's own | Rule 1, `max(M, minWidth)` |
| First and last baseline alignment | The answer's baselines as the box's alignment lines |
| Centred, end and justified text | The device draws the alignment inside the box it measured |
| Two equal texts at different widths | One text key, two queries |
| Text in slot content | Asked once the slot's space is reported; answered in the next round with the component sizes (not probed) |
| Text in a switcher variant the device does not show | Measured: measuring needs no drawing, unlike an app component (not probed) |

What cannot work, and how each is refused, by the reader, with `onScreenNotSendable`:

- `minLines` above 1. `TextMeasurer` has no `minLines`, and foundation applies it outside the paragraph. The mark carries `minLines`; the reader refuses with `UnsupportedTextStyle`.
- `onTextLayout`. The callback gets the producer's own `TextLayoutResult`, whose lines may differ from the device's, so server code that decides on line counts would decide wrongly. The mark records that a callback was given; the reader refuses with the new reason `TextLayoutCallback`.
- A text the layout measures in more than 8 different ways in one revision: the new reason `TextMeasureLimit`. P23 to P25 never asked more than 3.
- More than 10,000 texts that need answers in one revision: `TextMeasureLimit`, like the 10,000 app components of rule 3.
- Already refused and unchanged: several styles and inline content, sizes and line heights in em (#222), `autoSize`, `softWrap = false`, and text not rewritten by the plugin (`UnscaledText`).
- Lost without a report, as now: text drawn by server code with `drawText` and its own `TextMeasurer`.

## The flow and its cost

1. The producer composes and lays the screen out. Every text resolves its queries from the session's store; a text with an unanswered query gets `measure` in the document, and the `Screen` is `pending`.
2. The consumer never shows a pending document (rule 3b). It measures each requested text and sends one `TextMeasured(revision, texts)`, at the same cadence as `ComponentMeasured`, at most 20 per second with changes merged. A pending document with both app components and texts is answered by one `ComponentMeasured` and one `TextMeasured` in the same round.
3. The producer checks the message, writes the answers into the store, and the texts lay out again with no recomposition. A new revision is sent, pending while any query is still unanswered.

Where asked queries live. Compose skips a text's measure when its constraints did not change, so the producer cannot learn a text's queries from the latest pass alone. The store keeps, per text key, the set of queries asked and not yet answered, across passes. A query leaves that set when it is answered, when the store is dropped, or when no text of the latest revision has its key. The reader writes into a node's `measure` the unanswered queries of its key. A query a later pass no longer needs can still be asked once; it is answered in the same round as the others and costs no extra round. The first valid answer for a key is kept; a later answer for the same key is ignored, so the store only grows.

Round trips, from P25: one before a screen with text is first shown; two when a wrapping text's width depends on a sibling's measured width (4 of 13 layouts: a row of labels before a wrapping text, a row of label and value, a row with `IntrinsicSize.Min` height, and the text that changes by state). On an update, a text whose key and query are already in the store needs no round trip; a new string or a new width needs one, or two in the same layouts, while the last shown screen stays. A screen that waits for app components gets its text answers in the same rounds; a wrapping text whose width depends on a component's reported size needs one more (not probed). Text in slot content adds at most one round per level of slot nesting beyond the component rounds.

Answers are facts about a text, not about a revision. So, unlike `ComponentMeasured`, a `TextMeasured` for an older revision is kept: the producer keeps, for its last 8 revisions, each text node's id with its text key and the queries it asked, and stores every valid answer under the text key. This is what lets a text that changes faster than a round trip settle once it stops.

What stops a loop. Answers only add to the store, and the layout is a fixed function of the store, so a loop ends when a layout asks nothing new. `measuringRounds` (4) bounds the rounds that come after every app component has a size and every text an unbounded measurement. Past it, and when the screen has been pending only for text answers longer than `textPendingLimit` (a new `ProducerLimits` value, 1 second by default), the producer sends the latest revision not pending, with its own Skia sizes for the queries still unanswered, and calls `onLayoutNotSettled(screen)`. The `textPendingLimit` clock starts when the screen goes from shown, or from opened, to pending for text, and stops only when a revision is sent not pending; new pending revisions in between do not restart it, so a text that changes faster than the limit still trips it. The clock is injected, like the watchdog's, so tests use a manual one. A text the producer measured itself can then be clipped by a line or leave space; nothing else moves. App components keep their own rule: a screen is never shown with an app component that has no size.

What is remembered. Per session, a store of answers in snapshot state, so a batch of answers lays the texts out again with no recomposition. One snapshot map wakes every text that reads it, which costs one layout pass per round, the pass the round needs anyway; per-key state is not needed (P23 to P25 used one map).

- The text key: the node's `text`, its `style` without `color` (family, size, weight, italic, line height, alignment), `maxLines` and `overflow`, as the document carries them. The mark computes it in composition, so the measure policy and the reader use the same key.
- A width answer's key: the text key and the query as asked.
- Dropped all at once when the session's font version, density, font scale, layout direction or language changes (`DeviceChanged`, `FontVersionChanged`), since each can change how the device lays text out. A viewport change drops nothing, since queries name their widths.
- One entry is one text's unbounded measurement or one width answer. An entry that a text of the latest revision uses is never evicted; there are at most 10,000 texts with 9 entries each in one revision (the caps below), about 12,500 entries for a 5,000-text screen, about 1.9 MB at about 150 bytes each. The other entries are bounded by `textSizeEntries` (a new `ProducerLimits` value, 4,096 by default) per session and evicted oldest first.
- Never shared between sessions (rule 5 of the security rules), since two devices can lay the same text out differently.

## Upper bounds

- Thousands of texts. P24's screen of 200 rows (400 texts) settled in 2 rounds with about 2.5 device measurements per text (400 unbounded and 600 width measurements at 3% off). A screen of 5,000 texts asks about 12,500 measurements; at about 60 bytes per text and 100 bytes per width answer in JSON, its `TextMeasured` is about 1 MB. Per message: at most 10,000 texts, 8 widths per text and 20,000 width answers, about 2.6 MB at most. The device's time per measurement is unproven; slice M0 records it on the device and R20 gets the number for 10,000 texts.
- A text that changes many times a second. Each new string is a new key and one device measurement. Faster than a round trip, the screen stays pending for text until `textPendingLimit`, then shows the producer's own size for that text, reported. `TextMeasured` shares the 30 per second limit of `ComponentMeasured` and `ViewportChanged`, merged and never dropped.
- 10,000 open sessions on one scene thread (ADR 0021). Each round re-lays out the screen once: P17 measured 2.3 ms per frame of a 50-row screen against 20 ms per new screen, so each round adds about one frame of work, unmeasured with text answers. The store holds, for a 50-row screen, about 250 entries of about 150 bytes, about 37 KB, about 370 MB for 10,000 sessions, against P7's 297 KB of heap per scene; at its cap, 4,096 entries, about 600 KB per session. These are estimates; T129 measures new screens per second with text rounds and the store's heap.

## While sizes are missing, and when the device is wrong

- Before the first answer the user sees the loading state; on an update, the last shown screen. A device that never answers sees the screen after `textPendingLimit` with the producer's own text sizes, reported with `onLayoutNotSettled`, unless app components also wait.
- `TextMeasured` is untrusted input (rule 7 of the security rules), checked before it sizes anything. The whole message is refused and reported, laying nothing out, when: a number is negative or above 100,000 dp in pixels at the session's density; `minIntrinsicWidth` is above `maxIntrinsicWidth`; a baseline is negative or `firstBaseline` is above `lastBaseline`; `lastBaseline` is above its `height` in the unbounded measurement or in an answer whose query has no `maxHeight` (with a `maxHeight` the height is clipped and the baselines are not: P26, an `Ellipsis` text in a 20 px box, height 20, first baseline 38.7), or above the unbounded `height` in an answer whose query has one; a width answer is below its query's `minWidth` or above its `maxWidth`; an id or a query appears twice; or a cap of the previous section is passed. An entry for an id that is not a text of one of the last 8 revisions, or a query that id was not asked, is ignored and reported. None of these ends the session.
- A device that lies within those checks only moves its own screen's boxes: the store is per session (rule 5), capped, and the producer still chooses every constraint and position.
- Rule 3 of the security rules: the consumer checks a document's `measure` requests while decoding it (1 to 8 queries, whole pixels, `maxWidth` not below `minWidth`, `maxHeight` only on an `Ellipsis` text); a broken request makes the message unreadable, never a crash.
- Rule 8: neither side logs a text, a query or an answer at a level that ships.
- Rule 4: contract version 1 is not released ([ADR 0019](../../../docs/adr/0019-contract-version-1-carries-the-document.md)), so the wire changes in place.

## Principle I

- The device reports only these numbers per text: `minIntrinsicWidth`, `maxIntrinsicWidth`, and for the unbounded layout and each query the producer asked, `width`, `height`, `firstBaseline` and `lastBaseline`, all measured from the text's own top-left corner. No position, no order, no constraint of its own choosing, nothing about any other node.
- The producer chooses every constraint, by its own Compose layout, and places every node; the consumer still places each node at the box it was sent (rule 14 of the architecture rules). The device's answers are inputs to one text's size, like an app component's size in ADR 0016.
- A screen with no app component still renders, one round trip later. The zero-catalog path is unchanged: text is server content.
- Nothing makes the catalog the only content: no catalog, component or bridge is involved.

## Requirements

The spec's numbers still hold for a typical screen, unproven for a large one. SC-005 (first screen in under 1 second on a local network) gains one or two round trips of a few milliseconds each on a local network, plus the device's time to measure, unproven until M0, and one layout pass per round. SC-006 (an updated screen in under 300 ms after a tap) gains nothing when the update's texts are remembered, and one or two round trips when it shows new strings. A screen with thousands of new texts could miss both; M0 gives the device's time and T129 the producer's. SC-011 (10,000 sessions) adds the store's heap, estimated under "Upper bounds" and measured by T129. No requirement is known to fail.

## What happens to merged and planned work

| Work | Keep, change or remove | Why |
|---|---|---|
| The font scale curve in the handshake (merged, T121) | Keep | No longer needed for correctness. It keeps the producer's first layout close: with it, 44 of P21's 60 heights matched the device exactly, so fewer widths need a second round. |
| T124's consumer test comparing `FontScaleCurve.spToDp` with the device's `Density.toDp` (planned) | Remove from T124 | It guarded correctness under ADR 0023; a mismatch now costs rounds, not wrong text. |
| `ScaledBasicText` (merged) | Change | Becomes the hook: it wraps `BasicText` in the measure policy above; its mark gains the text key, `minLines` and whether `onTextLayout` was given. Its per-text density stays for the first layout. |
| The plugin's rewrite (merged, T130) and its order check | Keep, unchanged | It is what puts every server text through the hook. |
| ADR 0023 | Amended by ADR 0025 | Its "When the device draws what the producer measured" no longer carries correctness. |
| The reader's `UnscaledText` and its size check (merged) | Keep | Only a rewritten text can take the device's sizes; the size check keeps the first layout honest. |
| The em refusals (merged, #222) | Keep | The document carries sp only. #222 gets simpler: once the document carries em, the device measures it. |
| Bundled Roboto (ADR 0020) and font bundles (ADR 0017, T128 part A merged, part B planned) | Keep | The device draws with those files, and the producer's first layout uses the same ones. |
| PR #212's device half in `contract-tests` (merged) | Change | Its case list and font loader serve slice M0. Its recorder, file format, recorded file and their host tests lose their only reader and are removed (slice M0b). |
| T123 | Remove | Replaced by slices M0, M2 and M6 below. |
| T124 | Change | Drop the curve test; draw text with the style function the measurement uses; draw each box with `Dp.roundToPx()`, which `Modifier.size` uses. |
| T125 | Keep | Slice M4 extends its pending documents, rounds and limits to text. |
| T128 | Keep | As above. |
| T129 | Change | The load test adds text rounds and the store's heap; its contract test runs with text answers. |
| `measuringRounds` and `measurementsPerSecond` | Keep, extended | They also cover text. |

Merged work that becomes unused: the recorder, file format and recorded file of PR #212, and the font scale curve's role in correctness (the curve itself stays used).

## What replaces the text gate

The proof that text draws right is three links, each a test:

1. On the device, slice M0: for each case and each constraint, `TextMeasurer` gives the size and baselines `BasicText` gives under the same constraints, and `BasicText` drawn in a fixed box of that size has the same line count and line ends. The device's measurement is its drawing.
2. On the producer, slice M2: with a fake device, after settling, every text's box and position equal the fake device's own layout, P25 as a test. The producer uses the answers exactly.
3. Across the wire, slice M6: with the real producer and consumer sessions and a fake measurement, a shown document's text boxes are the reported answers, and no shown document holds an unanswered text.

## The text gate and ADR 0024

The gate design ([Text gate (T123)](T123-text-gate.md#text-gate-t123)) is dropped and ADR 0024 is rejected; neither was accepted or pushed. The P21 and P22 records and the gate's [Results](T123-text-gate.md#results) stay.

## Slices

Each is tests first, one mechanism, compile and detekt on every commit, the tests the change affects plus the new ones while building, and the full suite once before the push. Sizes from the table in `.ai/agents/engineering-manager.md`.

- M0, medium, needs a device and the owner's device permission. In `contract-tests/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/contracttests/textgate/`, `TextMeasureMatchesDrawDeviceTest` with its own case list, `TextMeasureCases`, built from the existing `TextGateFont` and `TextGateSample` so `TextGateCases` and the recorded file stay as they are until M0b: 12, 16 and 24 sp, font scales 1, 1.04 and 1.3 through `LocalDensity`, no line height and a line height of 1.5 times the size, `maxLines = 2` with `Ellipsis`, and an `Ellipsis` text in a 40 dp and in a 20 dp tall box; constraints unbounded, 0 to 200 dp, fixed 200 dp, and a minimum width above the text's own. It checks link 1 above, and rule 1: at a width at or above the max intrinsic width, the device gives the unbounded height and baselines, and the width rule 1 gives. It also writes the time per `TextMeasurer.measure` to the test output. On the device the owner names, with `ANDROID_SERIAL` set. If it fails, stop and report to the owner: the design rests on it.
- M0b, small. Remove the recorder, the file format, the recorded file and their host tests from `contract-tests`, and rename the package `textgate` to `textmeasure`.
- A0, trivial, the system-architect. Write the approved wire shape into `contracts/messages.md` and `data-model.md`, and `textPendingLimit`, `textSizeEntries` and the new use of `onLayoutNotSettled` into `contracts/producer-api.md`. If M0's time per measurement is above 0.1 ms, so that 10,000 texts take over 1 second on the main thread, A0 also revisits the thread M5 measures on.
- M1, medium. In `core`, package `dev.tonholo.ssrcompose.core.document`: `TextWidthQuery`, `TextMeasureRequest`, `TextMeasurement`, `TextWidthMeasurement`, with their checks in `core.document.internal`, and `measure` on `DocumentNode.Text`; in `core.message`, `ConsumerMessage.TextMeasured` with its caps. Codec tests decode and round trip each, one failing decode per check.
- M2, complex. In `producer`, package `dev.tonholo.ssrcompose.producer.internal.text`: `TextKey`, `TextSizeStore` (snapshot state, the cap and the eviction, dropped on a context change) and the measure policy in `ScaledText`, provided per screen like `LocalScaledTextScene`; the mark gains the key, `minLines` and the callback flag. Tests with a fake answer table: an answer becomes the box and baselines; rule 1; a `Clip` query has no height and an `Ellipsis` one does; intrinsics; an unanswered query is recorded; and P25's ground truth test at 3% and 0.5% off. Complex because it changes how every server text is measured.
- M3, medium. In `producer/internal/reader`: `measure` on each text with unanswered queries, the document pending for text, each revision's id-to-key map, and the refusals `TextLayoutCallback`, `TextMeasureLimit` and `UnsupportedTextStyle` for `minLines`.
- M4, complex, after T125. In the producer's session, where T125 handles `ComponentMeasured`: `TextMeasured` checked as above, stored for the last 8 revisions, merged under the shared limit, the store dropped on a context change, `measuringRounds` counting text, `textPendingLimit` and `textSizeEntries` in `ProducerLimits`. Complex: untrusted input and the scene thread.
- M5, medium, after T124 and T125. In `consumer`, package `dev.tonholo.ssrcompose.consumer.internal.measure`: answer each pending document's requests with `TextMeasurer` and the style function T124 draws with, on the main thread inside the composition of the pending document, where T125 measures app components, behind an internal `TextSizer` interface with a fake for host tests, and send `TextMeasured` with `ComponentMeasured`'s cadence. Host tests: exactly the asked queries and the unbounded measurement are answered; a pending document is not shown; a broken request is unreadable.
- M6, medium. In `contract-tests/src/androidHostTest`: the real producer and consumer sessions over `InMemoryConnection` with a fake `TextSizer`, link 3 above, for [R20's examples 1 to 3](R20-server-rendered-content.md#2-interfaces-and-contracts) and a row of label and wrapping value.
- C0 and C1, medium each: the compat seam and the layout-only scene, as [An engine of our own on Compose foundation (#194)](R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194), [The compat seam and the layout-only scene](R20-text-engine-on-foundation.md#the-compat-seam-and-the-layout-only-scene) says. D keeps the desktop scene, so it needs both: without C1 every live screen holds a 10.1 MB raster surface.
- T129 then measures the load with text rounds.

Order: M0 first, approved on 2026-11-26; the rest waits for the owner's approval; M0b, A0, M1; M2 and M3 after M1, beside T124 and T125; M4 after T125 and M3; M5 after T124, T125 and M1; M6 after M4 and M5; C0, then C1, at any point before T129.

## Validation checklist

1. M0 passed on the device the owner named, and its time per measurement is recorded here.
2. Every text query is in whole pixels; `maxHeight` is asked only for `Ellipsis`; `minHeight` is never asked.
3. Rule 1 answers a width at or above `maxIntrinsicWidth` without asking, and only when the height fits.
4. A box is the answer's width and its height kept in the constraints; its alignment lines are the answer's baselines; the child `BasicText` is measured at that fixed box.
5. The text key is computed once, in composition, and read by both the measure policy and the reader.
6. A document is pending while any text has `measure`; the consumer never shows it.
7. `TextMeasured` for any of the last 8 revisions is stored by text key; an unknown id or query is ignored and reported.
8. Every check of "When the device is wrong" refuses the whole message without laying anything out, each with a test.
9. The store is per session; entries the latest revision uses are never evicted, the others are capped by `textSizeEntries`; it is dropped on a font version, density, font scale, direction or language change; asked queries persist across passes until answered, dropped or unused; a second answer for a key is ignored.
10. `measuringRounds` and `textPendingLimit` end every loop, send the latest revision with the producer's own sizes for unanswered queries, and call `onLayoutNotSettled`; the `textPendingLimit` clock starts when the screen first goes pending for text, is not restarted by later pending revisions, and is injected.
11. `minLines` above 1, `onTextLayout` and over 8 queries or 10,000 texts are refused with their reasons.
12. The consumer measures with the same style function it draws with, and draws boxes with `roundToPx`.
13. M2's ground truth test and M6's contract test pass.
14. No log at a shipping level holds a text, a query or an answer.
15. Principle I: the device sends no position and no constraint of its own; the producer places every node; a screen with no app component renders.
16. T123 is gone from `tasks.md`, and no file builds the dropped gate.
17. Only `SkikoSceneHost` opts in to `@InternalComposeUiApi`, it passes the `SceneHost` conformance suite, and no live screen holds a raster surface (C0, C1).
18. The file copied from `ImageComposeScene` keeps its "Copyright 2022 The Android Open Source Project" Apache 2.0 header word for word with a line saying it was modified, and the `producer` jar carries `META-INF/LICENSE` and `META-INF/NOTICE`, the `NOTICE` naming the copied file (C1).
