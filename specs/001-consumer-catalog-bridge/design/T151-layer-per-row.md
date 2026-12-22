# A layer per scroll row (T151, #343)

Details of [T151](../research.md#a-layer-per-scroll-row-t151-343).

Recorded on 2026-12-20 by the system-architect on `perf/343/row-layers-and-loop`, from T150's design commit `9325deb4`, for SC-017 under [#343](https://github.com/dev-tonholo/ssr-compose/issues/343). This is a design for the owner to approve before a worker starts. It changes no wire format, public API, threshold or product behaviour, and needs no ADR. It builds on [T150](T150-stable-layout.md#stable-layout-when-nothing-moves-t150-343) and does not depend on [T152](T152-short-child-loop.md#a-short-child-loop-t152-343).

Skills used: `system-architecture`, `compose-recomposition-performance` (not installed; `recomposition-and-invalidation` and `deferring-state-reads` used in its place), `optimizing-lazy-layouts`, `slot-table-and-groups` and `rafaeltonholo-skills:design-behavior-tests`.

## Why

Cause D of the #372 diagnosis (`.crew/372-single-row-diagnosis/REPORT.md`, outside the repo). A scroll draws into its own graphics layer, because `verticalScroll` and `horizontalScroll` clip. No child of the scroll has a layer of its own. So when one text inside the scroll asks to be drawn again, the scroll's layer records all its placed children again: 122 node boxes on `single-row-1000` (61 texts and 61 ticker components), with T141 capping it at the band. Experiment E4 put `graphicsLayer {}` on every `NodeBox` and took that to 1 node box and 1 text; putting it back restored 122.

The Moto G6 arm of the same change, on top of the layout throwaway, took the median main-thread time per update from 26.8 to 21.4 ms (5.6 ms, larger than the spread between runs), with 0 of 236 frames over 33 ms. One unscored scroll run per build showed no harm: frames over 33 ms went from 62% to 47%. Memory for the layers was not measured. The arm was a throwaway, not a design.

## Options

1. A layer on each child of a scroll (recommended). `ScrolledNodes` gives each child it places one shared, parameterless `Modifier.graphicsLayer()`. A change inside a row then records that row only; the scroll's layer keeps its list of child layers and records nothing. Rows of a box that is not a scroll get no layer.
2. A layer on every `NodeBox`, that is every text and app component, as E4 did. It covers screens without a scroll too, but a row that is a decorated box with ten texts gets ten layers and its own background still lives in the scroll's layer, so a change of the row's decoration records every placed row again. Layer count grows with leaves, not with rows.
3. A layer on every node a `PlacedNodes` places, boxes included. Covers everything, but nests layers inside layers for no gain: inside a row, the row's layer already bounds the record. Most layers of all options.
4. No layer: keep the 5.6 ms. SC-017 cannot be met with it, since the median is already 5.1 ms over with all three throwaways (13.1 ms against 8 ms).

Option 1 is recommended. On today's sample workloads (`single-row-1000`, `rows-1000`, `nodes-1000`) every scroll child is a leaf, because Compose leaves `Column` and `Row` out of the semantics tree, so options 1 and 2 give the same layers there and the phone arm measured both. Option 1 adds the fewest layers on documents with decorated rows, and it keeps a row's decoration change to one row.

T141 turned down "placing far children with their own layer to make a redraw cheap" (2,001 render nodes, still one draw call per child). This is a different case: a far child is not placed, and Compose creates a layer modifier's layer only when its node is placed (`placeWithLayer`), so only the children in the band get a layer while they are placed. Whether Compose releases a layer when its node stops being placed was not read from the 1.13 sources (no sources jar on this machine), so the phone check below measures memory after a full scroll.

## The design

- `NodeDrawing.Draw` changes from `Draw(node)` to `Draw(node: DocumentNode, modifier: Modifier)`, with no default for `modifier`. The implementation passes `modifier` to `DrawnNode` (document path, `DrawnChildren`) or to `SlotHost.SlotNode` and from there to `DrawnNode` (slot path, `SlotChildren` and `MeasuredTree`). `DrawnNode` already puts its `modifier` first in every branch, so the layer wraps the node's decoration, semantics and scroll modifiers.
- `PlacedNodes` gets `childModifier: Modifier = Modifier` and passes it to every `Draw` call. `ScrolledNodes` passes one file-level constant, `ScrollRowLayer = Modifier.graphicsLayer()`. The element is the same object on every call, so no row recomposes or updates its modifier because of it.
- The layer takes the defaults: no clip, alpha 1, no shadow, `CompositingStrategy.Auto`. So no offscreen buffer is made, content a row draws outside its box still shows (owner decision 6 of T141 holds), and a placement move does not record the row again, it moves the layer.
- A scroll inside the slot of an app component also passes through `ScrolledNodes`, so its children get the layer too, although it places every child (ADR 0041). Its children are bounded by the slot.
- The root and every box that is not a scroll do not change. T150's per-revision draw of the root records the root's direct children that have no layer of their own; the scroll already has one, so with or without row layers that draw does not record any row.

Files: `NodeDrawing.kt`, `PlacedNodes.kt`, `DrawnDocument.kt`, `SlotContentBox.kt`, `SlotHost.kt` and `MeasuredTree.kt` in `consumer` internals, and the existing test drawings that implement `NodeDrawing`. No public API, `core`, producer or wire change.

## Invariants

Numbers continue after T150's 32.

33. A change inside one placed child of a scroll records that child only: no other placed child of the scroll is drawn again in that frame. Test: test 1.
34. A row's layer changes no pixel: content a row draws outside its own box still shows while the row is placed, and every row is drawn at its document box after a move and after scrolling away and back. Tests: tests 2 and 3.
35. Every shown revision completes its first draw once and is reported handled once, also when its only change is inside a row's layer. T150's invariant 31, now with layers. Tests: T150's tests 7 and 8, which keep passing unchanged.
36. A far child that was never placed has no layer. Not tested on JVM (Compose gives no public count of layers); checked by the memory limit of the phone check.

Invariants [1](R20-server-rendered-content.md#5-invariants), [10](R20-working-by-change.md#invariants-continued), [16 to 21](T141-placing-near-the-viewport.md#invariants) and [28 to 32](T150-stable-layout.md#invariants) and rules 3b, 3f, 13 and 14 do not change. The layer is a drawing detail; it moves and sizes nothing.

## Tests first, for the worker

JVM behaviour tests in `consumer/src/jvmTest`, given, when, then, with the existing harnesses (`acceptedHarness`, `deliverScreen`, the scroll tests). Draws are counted from outside, with a test app component whose binding counts its `drawBehind` calls, as the sample ticker did in the diagnosis. Pixels are read from the scene's image.

1. Given 1,000 rows in a scroll, each a text and a counting component, shown at the top, when one revision changes row 1's text at the same size, then the text shows the new value and no counting component is drawn in that frame. Break: drop `childModifier` from the `Draw` call in `PlacedNodes` (61 draws).
2. Given a scroll whose first row is a component that draws a red bar 8 dp below its own box, then the pixel 4 dp below the box is red, before and after a revision that changes another row. Break: the layer with `clip = true`, or `Modifier.clipToBounds()` in its place.
3. Given 1,000 text rows in a scroll, when it scrolls three viewports down and back, and a revision then moves row 2 down by 10 dp, then every row near the viewport is drawn at its document box (semantics bounds) and row 2's text pixels are at its new place. Break: a placement that keeps a layer's old offset, for example `placeWithLayer` called once per child and not on each placement.

Existing tests keep passing unchanged: T150's tests 7 and 8, `DrawnDocumentPlacementTest`, `DocumentScrollTest`, `ScrollUpdateRecompositionTest`, `HandledEffectTest`, the slot and pending tests, the #444 slot state and bindings tests, and T141's device tests. `ScrollAccessibilityTest` must give the same result as main on the device it is run on (#451 is a known shared failure). Run `./gradlew --no-daemon :consumer:jvmTest` while building, and `./gradlew build` and `./gradlew check --configuration-cache` before the pull request.

## Phone check that accepts it

On the Moto G6 with T150's procedure: signed `currentRelease`, speed-compiled, head and its base (main with T150, or T150's branch if not merged) built the same day with the same server build, ABBA order, every APK SHA-256 and the server revision recorded. Workloads: `single-row-1000` from `test/372/single-row-workload`, and `rows-1000` and `home-100` from `samples/scripts/run-update-matrix.sh`, plus one scripted scroll of `rows-1000` from top to bottom and back (the same `android input` swipes on both legs).

Accept when all of these hold:

- On `single-row-1000`, `AndroidOwner:draw` per update drops by at least 4 ms against the paired base, and the median main-thread time per update drops by at least 3 ms.
- On the scroll run, frames over 33 ms are no worse than the base beyond the spread between its two A legs.
- After the scroll run, total PSS from `dumpsys meminfo` is at most 4 MB above the base's after the same run.
- On every workload each revision is reported handled once (`ScreenApplied(shown = true)` count equals the shown revisions), at most one frame waits, and the screens look the same, including a row's shadow or glyph overflow.
- `rows-1000` and `home-100` medians and the first show of `rows-1000` are no worse beyond the run's A-leg spread.

Reject on any of: `AndroidOwner:draw` on `single-row-1000` down by less than 2 ms; PSS more than 8 MB above the base after the scroll run (half of SC-018's 16 MB); a scroll run worse than the A-leg spread; a missing `shown = true` acknowledgement; a visual difference; a crash or ANR. Between the accept and reject limits the result goes to the owner with the numbers. This check says nothing about whether SC-017 passes; T145 keeps it.

## Owner decisions

1. Option 1, a layer on each scroll child, over option 2's layer per text and component. Recommended: option 1, fewest layers, and a row's decoration change stays in that row.
2. The memory limits: accept at most 4 MB of PSS over the base after a full scroll of `rows-1000`, reject above 8 MB. Recommended: these numbers, since SC-018 allows 16 MB for the whole ten-minute run and the layers should not take half of it.
3. No ADR. Recommended: none. It is an internal drawing choice, no library or architecture choice, and it does not reopen T141's rejected option, which was about far children that are not placed.

## Assumed, not proven

- That Compose releases a row's layer when the row leaves the band, or keeps few enough that memory stays inside the limit. Only the phone check's memory run shows it.
- That the phone result of option 1 matches the E4 arm. On today's workloads the layers are the same; on documents with decorated rows it was not measured.
- That a layer per row does not slow the first show of a full screen, about 122 layers recorded at once. The phone check compares it.
