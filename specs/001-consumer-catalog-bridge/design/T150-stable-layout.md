# Stable layout when nothing moves (T150, #343)

Details of [T150](../research.md#stable-layout-when-nothing-moves-t150-343).

Recorded on 2026-12-20 by the system-architect against main at `3c9e1204`, for SC-017 under [#343](https://github.com/dev-tonholo/ssr-compose/issues/343). This is a design for the owner to approve before a worker starts. It changes no wire format, public API, threshold or product behaviour, and needs no ADR. It covers the measure policy of `PlacedNodes` and the layout modifier at the screen root only. The per-row layers, the child loop and the session work are out of it; what it leaves open for them is listed at the end.

Skills used: `system-architecture`, `recomposition-and-invalidation`, `composition-phases-and-remember`, `deferring-state-reads` (installed in place of `compose-state-deferred-reads`) and `migrating-to-modifier-node`.

## Why

The #372 diagnosis (causes A and B, experiments E1 to E3, kept outside the repo) found that one text change on `single-row-1000` measures the root, its box and the scroll again: 2,000 child `measure()` calls and 122 `place()` calls to move nothing. Two things ask for it, both known from the code and from the experiments:

- Cause A. `PlacedNodes` passes `Layout` a new measure lambda on each recomposition, because it captures `nodes`, `width`, `height` and `window`. A new policy instance makes Compose measure the node again. Every ancestor of a changed node recomposes with a new child list, so every ancestor measures again. This breaks rule 2 of [Reconciling and working by change](R20-working-by-change.md#reconciling-and-working-by-change-343): "A measure policy is remembered on the node it reads."
- Cause B. `placedOnlyWithoutProblems(problems, applied)` is a new `Modifier.layout` lambda for each revision, because `applied` changes. A changed layout modifier makes Compose measure the root again.

A throwaway that fixed both took the Moto G6 median from 46.2 to 26.8 ms and the measure and layout slice from 20.1 to 0.2 ms. It is not a design: it never measures again when geometry changes, and its first root modifier completed a first-draw signal that nothing waited for, which would stall acknowledgements.

## Options

1. Two geometry states read in their own phase (recommended). `PlacedNodes` keeps one remembered policy object. In composition it compares the new children with the geometry it holds, and writes a snapshot state only when geometry changed: the sizes state, and the places state with it, when a size or the count changed, and the places state alone when only a position or the window changed. The policy reads the sizes state while it measures and the places state while it places. Compose then measures again only after a size change, places again only after a move, and does neither when nothing moved.
2. A policy remembered under a geometry key. `remember(key) { MeasurePolicy { ... } }`, where the key's `equals` compares the same geometry. It is shorter and holds no state, but any change of the key gives a new policy, so a move measures all children again as a resize does. It loses on moves, for example a producer animating an offset, which would cost the full 2,000 calls per frame.
3. Each child carries its own box as parent data. A `ParentDataModifierNode` on every drawn child holds its x, y, width and height, and one shared policy reads `measurable.parentData`. It is the Compose idiom for `Box` alignment, but a parent data change makes Compose measure the parent again, so a move measures every child as option 2 does. It also adds one modifier node per child (2,001 on `single-row-1000`) and has to pass a modifier through `NodeDrawing` and `DrawnNode`. It loses on cost, size and on moves.

Option 1 is recommended. It is the only one where a move places and measures nothing else, and it touches one function.

## The design: `PlacedNodes`

`PlacedNodes` remembers one `PlacedLayout`, an internal class in `PlacedNodes.kt` that implements `MeasurePolicy`. It holds two snapshot states of geometry, `measured` and `placed`, each an immutable value of the boxes of the children (their x, y, width and height as plain numbers, not the nodes), `width`, `height` and `window` of the last write, and since [T152](T152-short-child-loop.md#a-short-child-loop-t152-343) a third one with the child slots. Each recomposition calls `update(nodes, width, height, window)` before `Layout`, the way `rememberUpdatedState` writes in composition. Neither geometry state is read in composition, so writing them cannot recompose anything.

`update` writes:

- both states when the held value is absent, or when `width`, `height`, the number of children, or any child's `width` or `height` differ;
- only `placed` when those are the same but any child's `x` or `y` differs, or the window changed: it appeared, went away, or has a different `ScrollState` or orientation;
- nothing otherwise. When the root size and child count match, `update` first compares each child's `width` and `height` against the held boxes. If every size matches, it compares each child's `x` and `y`. Each comparison stops at its first mismatch. With unchanged geometry, both passes visit every child and read numeric fields, including for reused children.

The window's `ScrollIndex` is not compared: it is built from the children's boxes in the scroll's orientation, so it differs only when a box does, and then the new one is written with them. A new `ScrollWindow` object per recomposition, as `ScrolledNodes` builds today, therefore costs nothing, and `DrawnDocument.kt` does not change.

`measure` reads `measured` for the child constraints and the layout size. The placement block reads `placed` for each child's position and the window, and `placeNear` keeps reading the scroll offset and viewport there (ADR 0041, [invariant 18](T141-placing-near-the-viewport.md#invariants)). A read in the measure part makes a write measure again; a read in the placement block makes a write place again only. This is how Compose observes reads in layout, known from the code: the scroll offset already relies on it. The states use `neverEqualPolicy`, since `update` decides what changed. The states hold no node, so the content and subtrees of an earlier document are not kept alive by a same-size update.

Children that are reordered at the same geometry write nothing: the node is measured again because Compose does it itself, `LayoutNode.move` calls `invalidateMeasurements` (Compose UI 1.13.0). The policy relies on that and does not compare ids.

Writing the states in composition, and not in a plain field as the throwaway did, keeps a discarded composition from leaving its values behind: the write belongs to the composition's snapshot and is applied with it.

`measurePlacedNodes` keeps its signature for its existing tests. The child loop and `NodeBox` do not change.

## What measures and what only places

| Change | `PlacedNodes` that holds it | Its ancestors |
|---|---|---|
| Text changes, same size | nothing (the text measures itself, at fixed constraints) | nothing |
| A node moves | places again, measures nothing | nothing |
| A node changes size | measures and places again | nothing, unless the producer also changed their boxes |
| A child is added, removed or reordered | measures and places again (the count differs, or Compose measures a node whose children are added, removed or moved) | nothing, unless their boxes changed |
| Scroll position changes | places again only, as today (ADR 0041) | nothing |
| Near-viewport window changes with a new document | places again when a child moved, measures again when a child changed size; a new `ScrollIndex` with the same boxes does nothing | nothing |
| An app component reports a new size | nothing: the report goes to the producer (rule 14, ADR 0031), and the new box arrives in a later document as a size change | nothing |
| Pending off-screen tree | the same rules for the `PlacedNodes` inside slots it draws; `offScreenMeasuringPolicy` is already one constant; a new pending tree measures on its first composition as every new node does | nothing |
| A slot's content changes | the `PlacedNodes` inside `SlotContentBox` follows the rules above; `SlotContentBox` keeps its own policy, which measures its one child again and reports constraints when its content object changes, as today | nothing |
| A screen replaced in the same place | a root of another kind is a new group and a new `PlacedLayout`; the same kind with other sizes measures again; the same boxes measure nothing, which is right because nothing moved | nothing |

Constraint, density and layout direction changes make Compose measure again on its own, whatever the policy.

## The design: the screen root

`placedOnlyWithoutProblems` becomes a `Modifier.Node`: a `data class` element supplies `problems` and `applied` to the node, and the node implements `LayoutModifierNode` with `shouldAutoInvalidate = false`. The element's `update` method stores the new values in a snapshot-backed gate. The node measures its child with the incoming constraints, as today, and reads that gate in its placement block to place only when `problems.firstComponent(applied)` is null. Both the lookahead and normal placement passes read the gate, so a new revision places the root again in each pass and measures nothing. A problem reported later in the same revision still hides the document: `PlacedProblems` writes a snapshot map that the placement block reads, as today. The call in `ShownScreen` does not change, and `rememberPlacedProblems` already returns one object for the life of the screen.

The T150 release checkpoint measured revision 3a21616d on the Moto G6, where the update method called `invalidatePlacement()` explicitly. That checkpoint did not measure the snapshot-backed gate mechanism. See [T150 release checkpoint](../measurements.md#t150-release-checkpoint-moto-g6).

`completingOnDraw(firstDraw)` stays as it is, new for each revision, on purpose. Its element changes once per revision, which makes Compose draw the root once more and nothing else, and that draw completes the revision's `CompletableDeferred`. This is what makes every revision draw: a revision that changes only a text inside the scroll's own layer, or only a node outside the near window, would otherwise draw nothing at the root, its `HandledEffect` would wait for ever, and the producer would stop sending (ADR 0039, rule 13). Known from the code: `drawWithContent` is a draw-only node, so its update asks for a draw, not a measure. Proven on JVM by probe E12 below. `complete` runs once per deferred, and the deferred is keyed on the revision, so a draw completes no later revision early and no revision twice. A revision whose document is hidden by a problem is not placed and so not drawn, as today; its mismatch report answers it.

`HandledEffect.kt` and `SsrScreen.kt` do not change.

## Probe E12

On 2026-12-20, on the diagnosis base `af0dccb4` with the #372 throwaway patch: E1's stable policy, a root layout modifier remembered once that reads `applied` from a holder, and `completingOnDraw(firstDraw)` left per revision. The real `SsrScreen` on Compose desktop, row 1's text changed at the same size, first frame of the update:

| Counter | 10 rows | 100 rows | 1,000 rows | 4,000 rows |
|---|---|---|---|---|
| root, box and scroll measure | 0 | 0 | 0 | 0 |
| child `measure()` and `place()` calls | 0 | 0 | 0 | 0 |
| text measure | 1 | 1 | 1 | 1 |
| root first-draw record | 1 | 1 | 1 | 1 |

The second frame shows 0 for all of them. So a draw-only modifier changed per revision draws the root once and measures nothing. The probe's holder was a plain field, so the root also placed 0 times; the design places it once per revision, one `place()` call, not measured. The probe did not change geometry; the tests below prove that part. Not committed.

## Invariants

Numbers continue those of T149 (#459, [invariants 22 to 27](R20-working-by-change.md#invariants-of-t149)); if T149 is not merged first, they still follow T141's 21 with a gap.

28. A revision that moves and resizes nothing measures and places no `PlacedNodes` and does not measure the root. Test: tests 1 and 9.
29. Every geometry change reaches the screen in the frame that composes it: a moved node is at its new position, a resized node has its new size, an added, removed or reordered child is where the document puts it. Test: tests 2 to 5.
30. A move only places: the `PlacedNodes` that holds it is not measured again. Test: test 2.
31. Every shown revision completes its first draw exactly once and is reported handled exactly once, also when the change is inside a scroll or outside the near window. Test: tests 7 and 8.
32. A component with a problem keeps the document off the screen in the frame that composed it, and the next revision without a problem is placed again. Test: test 6.

Invariants [1](R20-server-rendered-content.md#5-invariants), [10](R20-working-by-change.md#invariants-continued), [16 to 21](T141-placing-near-the-viewport.md#invariants) and rules 3b, 3f and 13 do not change. Rule 14 holds: the policy places only what the document says.

## Tests first, for the worker

JVM behaviour tests in `consumer/src/jvmTest`, given, when, then, with the existing harnesses (`DrawnDocumentPlacementTest`, `ScrollUpdateRecompositionTest`, `PlacedOnlyWithoutProblemsTest`, `HandledEffectTest`, `acceptedHarness` and `deliverScreen`). Positions and sizes are read from Compose's semantics or layout coordinates, never from `PlacedLayout`'s fields.

"Measured again" is observed from outside, with a counting `Modifier.layout` that the test puts on the modifier of the `PlacedNodes`, `DrawnDocument` or `SsrScreen` it checks. A layout modifier runs whenever its node is measured or placed, whatever the reason, which is how the diagnosis counted the root (E0, E2). That counts what Compose does to the node, not how the code is written: a change that keeps the behaviour keeps the counts.

1. Given 1,000 rows in a scroll that sits in a box, when one visible row's text changes at the same size, then the box and the scroll are each measured 0 times and placed 0 times in that frame, and the changed row draws the new text while the next row's pixels stay. Break: build the policy per recomposition again (cause A), for the scroll or for the box alone.
2. Given a box of three children, when the middle one moves by 10 dp, then it is at its new position, and the box is placed once and measured 0 times. Break: drop the `placed` write (the throwaway's bug, the child stays put), or read positions in the measure part (measured once).
3. Given the same, when the middle one grows by 10 dp, then it has its new size and position. Break: compare positions only, or drop the `measured` write.
4. Given the same, when a child is added in the middle, one is removed, and two of the same size swap places and ids, then each is at its document box. No break a test can catch: a swap keeps every slot's geometry, and Compose measures a node whose children are added, removed or moved on its own.
5. Given a 1,000-row scroll, when a new document moves rows, with the content size changed (rows shifted down and back up) and with it fixed (rows rotated across the near band), then the rows near the viewport are placed at their new boxes, and the band follows the new `ScrollIndex`. When it then scrolls, the band still follows ([invariants 17 and 18](T141-placing-near-the-viewport.md#invariants) hold). Break: keep the old window after a geometry change, or in the placement-only branch.
6. Given a shown document with a component whose binding reports a problem, then the document is not placed in that frame; when the next revision drops that component, then the document is placed again in the frame that composes it, and the root was measured 0 times for it. Break: an element that does not place again when `applied` changes (stays hidden), or one that keeps the layout lambda per revision (measured once).
7. Given a shown screen, when three revisions arrive one at a time, each changing only one text inside the scroll, then `onHandled` is called once per revision with `shown = true` and never twice. The order after the first draw is `HandledEffectTest`'s. Break: make `completingOnDraw` stable, as the throwaway's first version did (the second revision never reports).
8. Given a shown 1,000-row scroll at the top, when a revision changes only row 900's text, outside the near window, then it is reported handled once. Break: the same as test 7; this one fails even when the text's own draw would complete a signal.
9. Given the 1,000 rows, when a revision changes only the `measured` flag of a component (a confirmed show), then the root is measured 0 times (one test on `DrawnDocument`) and the revision is reported handled once (one test on `ScreenContent`). Break: compare whole nodes instead of geometry.

Existing tests keep passing unchanged: `DrawnDocumentPlacementTest`, `DocumentScrollTest`, `ScrollUpdateRecompositionTest`, `PlacedOnlyWithoutProblemsTest`, `PlacedReadProblemsTest`, `HandledEffectTest`, `SsrScreenSizeTest`, the slot and pending tests, and the device tests of T141. Run `./gradlew --no-daemon :consumer:jvmTest` while building, and `./gradlew build` and `./gradlew check --configuration-cache` before the pull request.

## Files to change

- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/PlacedNodes.kt`: `PlacedLayout` and its use in `PlacedNodes`.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PlacedOnlyWithoutProblems.kt`: the element and the node, same function signature.
- New tests next to the existing ones above.

All internal. No change to `DrawnDocument.kt`, `ScrollWindow.kt`, `SsrScreen.kt`, `HandledEffect.kt`, `core`, the producer or the wire.

## Phone check that accepts it

On the Moto G6 with the build and procedure of the #372 checkpoint: signed `currentRelease`, speed-compiled, head and its base on main built the same day with the same server build, run in ABBA order, every APK SHA-256 and the server revision recorded. Workloads: `single-row-1000` from `test/372/single-row-workload` (the server screen and script are on that branch, not on main), and `rows-1000` and `home-100` from `samples/scripts/run-update-matrix.sh`.

Accept when, on `single-row-1000`, the main-thread `AndroidOwner:measureAndLayout` time per update drops from about 20 ms to under 2 ms, the median per update drops by at least 15 ms against the paired base, and on every workload each revision is reported handled once (`ScreenApplied(shown = true)` count equals the shown revisions), at most one frame waits, and the screens look the same. `rows-1000` and `home-100` must not get worse beyond the run's own spread between the two A legs.

Reject on: any revision without its `shown = true` acknowledgement or a stall in shown updates per second; `measureAndLayout` on `single-row-1000` still above 5 ms per update; a visual difference, such as a row left at its old place; a crash or ANR. This check says nothing about whether SC-017 passes; that stays with T145, with the row layers and the child loop still to come.

Result: GO on 2026-12-20, recorded in [measurements.md](../measurements.md#t150-release-checkpoint-moto-g6).

## What T149 and this design touch in common

No source file: T149 changes the reconciler, `ConsumerSession`, `PendingDocument` and `SessionDocuments`, and this design changes `PlacedNodes.kt` and `PlacedOnlyWithoutProblems.kt`. They meet at three points:

- T149's confirmed show publishes the pending revision's prepared `applied`, whose geometry equals what the pending document said. It is that revision's first show, so `completingOnDraw` is renewed and its first draw completes it, as today. With this design the show measures nothing that did not change size (test 9), and the acknowledgement path T149 checked does not change.
- Both rely on [invariant 10](R20-working-by-change.md#invariants-continued) and on T149's [invariant 27](R20-working-by-change.md#invariants-of-t149): unchanged subtrees and unchanged scrolls' `ScrollIndex` stay the held objects.
- The docs: both add a line after T145 in `tasks.md` and continue the invariant numbers, so whichever merges second resolves one line. T149's device runs measured `rows-1000` before this design; the paired run here must pair against the main that holds T149, if it is merged by then.

## Left open for the next designs

- Per-row layers (cause D) and the child loop (cause E) are not touched. A row layer would change what the root's per-revision draw re-records; today it re-records only the root's direct children that have no layer of their own.
- When `update` runs on unchanged geometry, the size and position checks above each read the full child list. A chunked child loop could hold geometry per chunk. This design leaves that decision open.
- A real size change still measures every child of that `PlacedNodes` (2,000 calls on `single-row-1000`), as today.
- The session's main-thread time outside any slice is not touched.

## Owner decisions

1. Option 1, two geometry states, over option 2's single keyed policy. Recommended: option 1, because a move then costs one placement instead of a full measure.
2. Keep `completingOnDraw` new per revision as the way every revision draws, instead of a forced draw invalidation from a node. Recommended: keep it; it is one draw of the root per revision and is already how the code works.
3. No ADR. Recommended: none, since this is no library or architecture choice and rule 2 already asks for a remembered policy.

## Assumed, not proven

- That Compose measures a node again when its children are moved by `key`. The policy relies on it and compares no ids: `LayoutNode.move` calls `invalidateMeasurements` in Compose UI 1.13.0, read from its source, not proven by a test.
- That the root's one placement per revision costs nothing measurable.
- That the phone result of option 1 matches the throwaway's, since both stop the same measure work. Only the phone check proves it.
