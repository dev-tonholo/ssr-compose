# A short child loop (T152, #343)

Details of [T152](../research.md#a-short-child-loop-t152-343).

Recorded on 2026-12-20 by the system-architect on `perf/343/row-layers-and-loop`, from T150's design commit `9325deb4`, for SC-017 under [#343](https://github.com/dev-tonholo/ssr-compose/issues/343). This is a design for the owner to approve before a worker starts. It changes no wire format, public API, threshold or product behaviour, and needs no ADR. It builds on T150's `PlacedLayout` and `update`, in the same file, so it starts after T150 merges.

Skills used: `system-architecture`, `recomposition-and-invalidation`, `deferring-state-reads`, `optimizing-lazy-layouts`, `slot-table-and-groups` and `rafaeltonholo-skills:design-behavior-tests`.

## Why

Cause E of the #372 diagnosis. Every `PlacedNodes` whose child list is a new list recomposes and runs `nodes.fastForEach { node -> key(node.id) { drawing.Draw(node = node) } }` over all its children. Each step opens a key group and skips `Draw`, since the node is the held object (invariant 10). On `single-row-1000` that is 2,001 steps to change one text, and it grows with the rows (8,001 at 4,000 rows) while the change stays at one row. This breaks rule 3 of [Reconciling and working by change](R20-working-by-change.md#reconciling-and-working-by-change-343), "every main-thread step that runs once per document touches only changed, left, asked and unsettled ids", for composition.

Experiment E9 composed the children in chunks of 64 that skip as a whole and took the loop to 65 steps. The Moto G6 arm took the median from 21.4 to 13.1 ms (8.3 ms). The throwaway's chunks were keyed by position, so an insert or a removal in the middle shifts every later child into another chunk's group, and Compose cannot move a group to another parent: those rows would lose their remembered state. It is not a design.

## Options

1. A state per child, and the loop only when the ids change (recommended). `PlacedNodes` keeps, next to T150's geometry, one `ChildSlot` per child holding a snapshot state of its node. When the ids are the same, `update` writes the new node into each slot whose node is not the same object, and the loop does not run: it lives in its own skippable composable whose inputs did not change. Each child's own scope reads its slot and recomposes alone. When an id is added, removed or moved, the loop runs as today, keyed by id. A one-row update composes one row per level and walks no groups for the others.
2. Chunks anchored on node ids. Chunk groups keyed by the id of their first child, with membership kept as children come and go. A child that moves to another chunk still changes its parent group and loses its state, unless membership stays by id and composition order differs from document order, which then needs a separate order for measuring, `zIndex` for drawing and pointer input, and a check of accessibility order. Still about n/64 + 64 steps per update. More code, more risk, less gain than option 1.
3. Chunks by position, as E9. Loses the state of rows after an insert or removal in the middle. Rejected on correctness.
4. Compose only the children near the viewport, as a lazy layout does. Rejected by ADR 0041 (option 3): it disposes far app components and would make the library decide how apps keep state.
5. Leave the loop and wait for `ScreenPatch` (T143, T144). A patch still gives the scroll a new child list, so the loop still runs; and those tasks are gated on SC-020.

Option 1 is recommended. Children never leave their parent group, so state keeping is exactly today's, and the work per update is the changed rows only.

## The design

`PlacedLayout` (T150) also holds the children's slots:

- `slots`: a snapshot state of an immutable list of `ChildSlot`, one per child, in document order. `ChildSlot` is an internal class with the child's `id` and `node`, a snapshot state of `DocumentNode` with `referentialEqualityPolicy`.
- T150 currently makes two numeric passes over the children in `update`: sizes first, then positions when sizes match (see [T150](T150-stable-layout.md#stable-layout-when-nothing-moves-t150-343)). Those passes stay, for every child. `update(nodes, width, height, window)` compares the new children with the held slots in a walk of its own, `updateSlots`, which checks the ids by position and then each node by reference:
  - Same count and the same id at every position: for each position whose node is not the same object as the slot's, write the slot's `node`. Write `slots` nothing.
  - Otherwise: build a new slot list in document order, reusing the held slot of every id that stays (and writing its `node` when it changed), with a new slot for each new id, and write `slots`.
- The children are drawn by a new private composable `PlacedChildren(layout: PlacedLayout, drawing: NodeDrawing)`, called as the `Layout` content. It reads `layout.slots` itself: `Layout` is inline, so a read at the call would belong to `PlacedNodes` and compose it a second time for every add, remove or move. It runs `layout.slots.fastForEach { slot -> key(slot.id) { PlacedChild(slot, drawing) } }`. It runs again only when the slot list or `drawing` changes, so not for an update that changes no id.
- `PlacedChild(slot, drawing)` reads `slot.node` and calls `drawing.Draw(node)`. Its scope is the only one that reads that slot, so a write recomposes this child only.

The writes happen in composition, before `Layout` runs its content, like T150's geometry writes. Each written state is read by a scope later in the same composition, the slot list by `PlacedChildren` and each slot by its `PlacedChild`, so Compose recomposes those scopes in the same pass: the runtime records an invalidation of a scope that lies after the composer's current position as an imminent one (`tryImminentInvalidation` in the composer of runtime 1.13.0), and a skipped group still recomposes the invalidated scopes inside it. Test 2 proves it: the changed row must show in the same frame, before the revision is reported handled. Writing in composition, as T150 does, means the next `update` compares with what is held.

The measurables stay in document order, because the slot list is in document order and is rebuilt when an id moves, so `measurePlacedNodes` still pairs measurable `i` with child `i`. T150's geometry rules do not change.

What this design left O(n) per update of a list: `update`'s walks. `updateSlots` compared each child with its slot by reference, about 2,000 checks on `single-row-1000`, with no groups or composition, and T150's two numeric passes over sizes and positions ran next to it. Driving `update` from the reconciler's changed ids instead would make `PlacedNodes` know the reconciler's output; this design does not. Since 2026-12-23 one walk compares the new list with the last one by reference and looks only into the nodes that differ (#343). The same day the reconciler began to hand over the positions that changed, after a trace on the Moto G6 showed 0.87 ms per update in that walk (0.06 ms after). `PlacedLayout` still compares every child when the list was not made from the one it holds.

What runs per change:

| Change | Loop steps in that `PlacedNodes` | Child scopes recomposed |
|---|---|---|
| One child's content changes, same id | 0 | that child |
| Several children change, same ids | 0 | those children |
| A child is added, removed or reordered | all children, keyed by id | changed and new children |
| `drawing` changes (fonts, bindings, scroll indexes) | all children | all children, as today |
| Nothing changes | 0 (the `PlacedNodes` itself is not recomposed) | none |

Files: `PlacedNodes.kt` and new tests. All internal; no change to `DrawnDocument.kt`, `core`, the producer or the wire.

## Invariants

Numbers 33 to 36 are kept for T151, layers for scroll rows.

37. An update that adds, removes and moves no child of a `PlacedNodes` calls `Draw` only for the children whose node changed: none for the others. Test: tests 1 and 6.
38. A changed child shows its new content in the frame that composes the revision, before that revision is reported handled. Test: tests 2 and 7.
39. A child keeps its remembered state across updates, inserts, removals and moves inside its parent, as today. Test: test 3 and the #444 slot state test.
40. Each child is drawn by the current `drawing`; a new `drawing` reaches every child in the frame that composes it. Test: test 4 and the #444 bindings test.
41. The children are composed, measured and placed in document order, at their document boxes, after any change of ids. Test: test 3 and T150's test 4.

Invariants [1](R20-server-rendered-content.md#5-invariants), [10](R20-working-by-change.md#invariants-continued), [16 to 21](T141-placing-near-the-viewport.md#invariants) and [28 to 32](T150-stable-layout.md#invariants) and rules 3b, 3f, 13 and 14 do not change. Every child is still composed and measured (ADR 0041, FR-076), so every app component is still measured and reported.

## Tests first, for the worker

JVM behaviour tests in `consumer/src/jvmTest`, given, when, then. `Draw` calls are counted from outside with a test `NodeDrawing` whose `Draw` is `@NonSkippableComposable` and counts each call, so a count is the number of times `PlacedNodes` asked for a child, whatever the code inside looks like.

1. Given a `PlacedNodes` of 1,000 children with the counting drawing, when the list is replaced by one where child 1 is a new object with the same id and box, then `Draw` is called once, and child 1 shows its new text. Break: run the loop in `PlacedNodes`'s own scope, as before T152 (1,000 calls).
2. Given a shown 1,000-row screen, when a revision changes row 1's text, then the text does not read the new value before, and does by the time `onHandled` reports the revision. Break: write the slots in a `SideEffect` (the row recomposes a frame later and the acknowledgement claims a frame that did not show it).
3. Given 1,000 rows, each with a component whose binding remembers a counter that the test writes to, when revisions insert a row at position 3, then remove the row at 5, then swap the rows at 7 and 8, then the first rows are at their document boxes, in document order, and every row that stayed keeps its counter. Break: a new slot list that does not reuse slots by id and a loop keyed by position (state moves to the wrong row), or no write of `slots` (the new row is missing).
4. Given a `PlacedNodes` of 1,000 texts, when the `NodeDrawing` changes and no node does, then every child is drawn by the new one. Break: hold `drawing` in the remembered layout instead of passing it to `PlacedChildren` (the loop is skipped and the old drawing stays).
5. Given rows that are boxes of two texts, when one text changes, then `Draw` is called only for its box and for the text, and the text shows. Break: compare ids only and not the node object (the box row is not written and its text stays old).
6. Given a `PlacedNodes` of 1,000 children, when an equal new list arrives, then none is drawn again. Break: run the loop in `PlacedNodes`'s own scope (1,000 calls).
7. Given a shown screen, when a revision inserts a row and changes another, then both show when it is handled. The screen has 1,000 rows and the change to the other row is its text. Break: keep a slot by id without writing its new node while the slot list is rebuilt (the changed row keeps its old text).

Existing tests keep passing unchanged: T150's tests 1 to 9, `FarComponentMeasuredTest`, `ShownStateTest`, the #444 slot state and bindings tests, `DrawnDocumentPlacementTest`, `ScrollUpdateRecompositionTest`, the slot and pending tests. Run `./gradlew --no-daemon :consumer:jvmTest` while building, and `./gradlew build` and `./gradlew check --configuration-cache` before the pull request.

## Phone check that accepts it

On the Moto G6: signed `currentRelease`, speed-compiled, head and its base (main with T150) built the same day with the same server build, run in ABBA order, every APK SHA-256 and the server revision recorded. The A-leg spread is the highest base run minus the lowest. Workloads: `single-row-1000` from `test/372/single-row-workload`, `rows-1000` and `home-100` from `samples/scripts/run-update-matrix.sh`, and the scroll run: one scripted scroll of `rows-1000` from top to bottom and back, 80 swipes down and 80 up, with the same `android input` swipes on both legs and a window that holds both directions.

Accept when all of these hold:

- On `single-row-1000`, `Compose:recompose` per update drops by at least 5 ms against the paired base, and the median main-thread time per update drops by at least 5 ms.
- On every workload each revision is reported handled once, at most one frame waits, and the screens look the same, with the changed row's new text in the frame of its acknowledgement (trace: the text measure lies in the frame before `ScreenApplied(shown = true)` is sent).
- `rows-1000`, `home-100` and the scroll run are no worse than the base beyond the A-leg spread.

Reject on any of: `Compose:recompose` on `single-row-1000` down by less than 3 ms; any acknowledged revision whose new text appears in a later frame; an app component that loses its state; a missing acknowledgement; a visual difference; a crash or ANR.

No sample workload adds or removes a row per update. That path runs today's loop plus the slot list rebuild, and its cost is checked by test 3's behaviour only. If the owner wants it timed, T145's matrix needs a workload that inserts one row per update.

With T150, a layer per scroll row and T152 together the throwaways reached a median of 13.1 ms and p95 of 14.6 ms, against SC-017's 8 and 16 ms. About 6.2 ms per update lies outside every trace slice and none of the three designs touches it. So these three are not expected to pass SC-017's median alone. T145 keeps SC-017, and the next step after them is to find the outside-slice time.

## Owner decisions

1. Option 1, a state per child, over option 2's chunks anchored on ids. Recommended: option 1, no change to how state is kept, and a one-row update walks no other row.
2. Keep `update`'s reference walk over the children instead of driving the slots from the reconciler's changed ids. Recommended: keep it; it is microseconds of reference checks and keeps `PlacedNodes` free of the reconciler's output. Revisit only if the phone trace shows it. Revisited on 2026-12-23, when the trace showed it (#343).
3. Do not time the insert and remove path on the phone for this task. Recommended: agree, since today's loop runs there unchanged; add an insert workload to T145 only if the owner wants it.
4. No ADR. Recommended: none. It is internal, no library or architecture choice, and it keeps every child in its parent's group, so the state rule (open question #183) does not change. Option 2 would have needed one.

## Assumed, not proven

- That a slot written in composition recomposes its child in the same pass on Compose 1.13, Android and desktop. Known from the runtime's code; test 2 proves it on desktop and the phone check on Android.
- That 2,000 reference checks in `update` cost well under 1 ms on the Moto G6.
- That the phone result of option 1 is at least the E9 arm's, since it walks fewer groups (none, against 65).
- That the extra memory is small: one slot and one state object per child, about 150 KB for 2,001 children, not measured.
