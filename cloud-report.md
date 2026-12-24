CHANGES REQUESTED

# Review of 384-consumer-draw (head 496bd2f4, base 21caefdd)

Nobody looked at it on a device or emulator. Paths are under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`. Nothing reaches a user yet, because no app provides choices.

## Findings

### 1. Major: a raised ancestor covers later nodes that the variant does not reach

`SwitcherRaising.kt:83-89`. Case: the root holds a vertical scroll (100 x 100, a switcher in its first row) and after it a button at y 70 over the list. The switcher shows a variant of 40 dp, so it ends at y 40. The scroll is an ancestor, so the whole list is placed above the button. The button can no longer be tapped, and the list draws over it, until the variant is collapsed. A list with a floating button is a common screen.

Proof (probe): a tap at (50, 80) gives `[button]` before the switch and `[row4]` after it.

The worker followed the brief's words ("that switcher and each of its ancestors"). The fault is in that rule, so the engineering-manager should decide. Suggested fix: at each level, raise the node only when the part of the variant outside its box meets the box of a later sibling. For a scroll, take its viewport as the limit of that part.

### 2. Medium: the "holds a switcher" walk runs on the main thread for every new document

`SwitcherRaising.kt:34-37`. With choices provided and no switcher, `rememberSwitcherRaising` walks every node in composition for each new document. The review point says a screen with no switcher must cost what it costs today, and SC-017 has about 0.2 ms left.

Proof (throwaway test, the same expression as the source): 1,000 rows of 8 nodes (8,001 nodes), warm JIT, 500 runs: median 0.249 ms, p95 0.504 ms. This desktop number is already above the margin. A slow phone will be slower; I did not measure one. A whole-scene timing of a one-row update was too noisy to show the difference (36 to 37 ms with and without choices).

Where to make the flag off the main thread: `collectPreOrder` in `DocumentReconciler.kt` already visits every node, and its `is DocumentNode.Switcher` branch can set it. Carry it in `AppliedDocument` (also copy it in `asConfirmed`) and hand it to `DrawnDocument` from `ShownScreen`. The brief keeps the reconciler out of scope and keeps the signature of `DrawnDocument`, so the scope has to be widened. The same place can record the switchers and their ancestors, which would also shorten the second walk (`raisedIds`, median 0.213 ms for 8,001 nodes, run on the main thread while placing on screens with a switcher).

### Minor

3. A tap places every node with the modifier again, not only the changed ones (`SwitcherRaising.kt:48-55`, `98-103`). Counted with a temporary counter in the placement block, after one tap: 1,000 rows with one overflowing switcher gave 1,003 placements; 1,000 rows each with a switcher gave 3,001 placements for 2 changed answers; a switcher that does not overflow gave 2. No node recomposes, and the brief asked for one set. A new document that changes the set costs the same. Fix: one state per raised id, written only when its answer changes.

4. Gaining or losing the first switcher composes the whole screen again (`DrawnDocument.kt:28-29`). Count of `DrawnNode` bodies on 1,000 rows: one row changes 3, gains the first switcher 8,002, one row changes with a switcher 3, loses it 8,001. So an update that changes one row can cost the whole screen. The other cause of a whole recomposition is a new `SwitcherChoices` instance. The second local read in every `DrawnNode` is a static read that subscribes nothing; I did not measure it alone.

5. No test guards a switcher in a slot. With the walk changed to skip component slots, all 12 tests pass, and my slot probe (through `ScreenContent`) then gives `[after]` instead of the variant. At head the probe passes. Add the slot test back.

6. No test guards the reset in `keepOnly` (`SwitcherChoices.kt:29-31`), but a case exists. Drop the choice of a switcher that is still drawn. With the reset the screen shows `A` again. Without it the screen keeps `B`, and all 12 tests pass. A test can tap, call `keepOnly(emptySet())`, render and read the text.

7. In a scroll with a window, the overflow disappears once the switcher's own row leaves the near band (`ScrollWindow.kt`, `NearBand`). Scroll of 100 dp, row 0 holds a switcher with a 400 dp variant: at offset 110 a tap in the viewport reaches the variant, at offset 130 it reaches `row9`, although the variant should still cover the viewport. It needs a variant taller than about one viewport. This is not the content-end clipping that the brief accepts.

8. `SwitcherRaising.kt:38` writes state during composition (`it.root = document.root`), which the common rules forbid. I found no wrong output from it. A `SideEffect` would do it.

### Nits

9. The root is rightly not raised: nothing in the document comes after it. The stated reason does not hold for `SsrScreen`, though. There the root sits inside the `Box` of `ScreenContent`, so its `zIndex` cannot pass app content placed after `SsrScreen`. With the root raised on purpose, such content still got its tap. It only matters when `DrawnDocument` has app siblings, as in the test.

10. The test "the node after the switcher stays where it was" reads the footer's own y, and no break of the code makes it fail, as the worker says.

11. After the screen loses its last switcher, the remembered `SwitcherRaising` still holds the old root, so one old tree stays in memory.

## Review points that found no fault

- Slot, scroll with a `ScrollIndex` (through `ScreenContent`) and nested switcher: all three probes took the tap on the variant at head.
- A variant that goes away and comes back: texts were `[C]`, `[A]`, `[C]`. This matches the brief and ADR 0018. A click cannot name a missing variant, since `ScreenDocument` refuses it.

## Checks

1. Brief: every row of the Done table has a test. The cut slot and nested tests are not rows of it. Only the five named files changed.
2. Callers and readers: followed `DrawnNode` from `ShownScreen`, the slots and `MeasuredTree`; findings 1, 4 and 7 come from this. Slot locals carry `LocalSwitcherRaising` into the off-screen tree; I found no fault from it and did not test it further.
3. Proofs: throwaway tests and a temporary counter, all removed. The work tree matched 496bd2f4 afterwards.
4. Breaks, each on `DrawnSwitcherTest` and each undone. A test failed for: ignore `Click.Local`, no `LocalSwitched` call, raise the switcher only, never lower, no range check, one shared state, `keepOnly` keeps all, raise the root, walk `selected`, height check only, keep the first "holds a switcher" answer. Nothing failed for: no `keepOnly` reset, no slot walk.
5. One commit, so the head checks cover it.
6. Rules: author and committer match the owner, one line message, no trailer. No `!!`, wildcard import or `java.util.concurrent` in the difference. Finding 8 is the one breach seen.
7. Documents: `messages.md` lines 18 and 61 stay true, T127 is not ticked, and a search of `specs/`, `docs/` and `.ai/` showed nothing made wrong.

## Commands

Gradle ran with `LANG=C.UTF-8` and an init script outside the repository that uses the Google mirror of Maven Central, after a first run failed to resolve plugins (exit 1).

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :consumer:compileAndroidDeviceTest` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache", the known failure as root |
| `python3 .ai/scripts/check-links.py` | 0 (292 links, 0 broken) |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Skipped

Anything that needs a device, and timing on a slow phone.
