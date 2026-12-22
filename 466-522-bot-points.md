Crew role: worker · Dispatched by: engineering-manager · Item: pull requests #522 and #466, two points of a review bot

# Goal and why

`consumer` draws the near rows of a scroll in layers from a pool, at most 480 per scroll. Two pull requests carry this work and wait for a review bot. It left one point on the code and one on the tests. A host that only asks for the baseline of a screen must not fill the pool, and the tests must not hide a stale drawing.

# Size

Small, under 150 changed lines, most of them tests. The care is in point 2: a wrong repair makes every row draw again at each update.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you change what `ScrollWindow.kt` promises. In place of the Compose skills, which the machine does not have: never write state while composing or placing, and read fast-changing state as late as possible.

# Base

Branch `perf/343/row-layers`, commit `2a328b3a` (`git fetch origin perf/343/row-layers`), five commits on `9aaa610a`: `a479d2c0` test(consumer): keep row overflow and place after a move, `14058aa5` perf(consumer): find the near rows of a scroll by position in any order, `8425fa17` perf(consumer): draw scroll rows in layers from a pool, `c36f23da` docs(spec): design pooled layers for scroll rows, `2a328b3a` docs(spec): record the pooled row layers on the Moto G6. The first two are pull request #522, the other three #466. Your branch: `crew/466-522-bot-points`.

Each repair is a commit made with `git commit --fixup=<sha of the commit it repairs>`, and is not folded.

# Point 1: stable inputs in the two tests of `RowLayersTest`, repairs `a479d2c0`

File: `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/RowLayersTest.kt`.

As `a479d2c0` leaves the file, both tests build `counting(...)` (an `AppComponents`) and `ScreenReports()` inside `setContent`. When `shown` changes, both are built again, so the row that did not change can compose and draw again for that reason alone. A stale drawing would then stay hidden.

- Build both once per test, in Arrange, and pass the same objects for both revisions.
- In the test of the moved row, remove the separate `ScrollIndexes` and its `update` call. `ShownScreen` owns the holder that placement reads.
- Keep the pixel assertions as they are.
- Later commits change this file too. Put the repair in a form that folds into `a479d2c0` without a conflict, and look at the tests that `8425fa17` adds to the file: if one builds these inputs inside `setContent`, repair it as well, as a fixup of `8425fa17`.

Proof: on `a479d2c0` with the repair, both tests pass. Then break the drawing so that a changed document does not reach the screen for the row that moved, show that the test of the moved row fails, and undo the break with the reverse edit.

# Point 2: a baseline query must not fill the pool, repairs `8425fa17`

File: `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ScrollWindow.kt`, function `placeNear`.

A host can ask a measured screen for `FirstBaseline` without placing it. Compose then runs the placement of the children to work out the alignment lines. In that pass `isLookingAhead` is false, so `placeNear` takes layers from the pool, up to 480, for a scroll that nobody has drawn.

What the Compose sources say (androidx `ui` 1.13.0-alpha03, check the version this build uses, the sources jar is on Maven Central):

- `Placeable.PlacementScope.coordinates` is null in the alignment pass and only there (`layout/Placeable.kt`, `LookaheadCapablePlacementScope`).
- When it is null, reading it marks the layout, and Compose places that layout again later (`node/MeasurePassDelegate.kt`, the `requestLayout()` after `outerCoordinator.isPlacingForAlignment`).
- When it is not null, reading only the property marks nothing. The mark comes when a value of the coordinates is read. So a comparison with null does not make a moving host place its rows again.

What is wanted:

- In the alignment pass `placeNear` never takes a layer, never gives one back and never starts a pass of the pool.
- A row that already holds a layer keeps it in that pass. If such a row is placed without its layer and then with it again, Compose may record it again, and saving that work is the reason for the pool. Find out with the third test below. If plain placement turns out to cost nothing there, take plain placement for all rows, because it is simpler, and say so in the report.
- The lookahead pass keeps today's behaviour.
- One sentence in the KDoc of `placeNear` and one in `specs/001-consumer-catalog-bridge/design/T151-pooled-row-layers.md`, beside what it says of the lookahead pass. The sentence in the design file repairs `c36f23da`.

Tests first, in `RowLayerPoolTest.kt`, with the helpers that are there (`showCounted`, `LayerCounts`, `PlacedInLookaheadOnly` shows how a parent is passed in):

1. Given a host that asks a screen for its first baseline and does not place it, when shown, then no layer is made. Record that the query ran and what it returned, so that the test cannot pass because nothing happened. The screen needs texts in a scroll. Red before the repair.
2. Given a host that asks for the first baseline and then places the screen, when shown and scrolled, then the near rows have layers, as many as without the query, and the rows are drawn. This guards against a repair after which the rows stay without layers.
3. Given that same host and a shown scroll, when another row changes, then the rows that did not change are not drawn again. The test `given near rows, when a row is inserted above them, then the rows that stay near are not drawn again` shows how draws are counted.

If test 3 cannot be written so that it can fail, say why, and give what you measured in its place.

# Commands

- `./gradlew :consumer:check :contract-tests:jvmTest --configuration-cache --continue`, on each of the first three commits with its repairs folded in, in a throwaway worktree (`GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 9aaa610a`)
- on the last commit of your branch the full check of the common rules, once
- `python3 .ai/scripts/check-links.py`
- `git range-diff 9aaa610a..2a328b3a 9aaa610a..<folded head>`

# Done

Tests 1 and any other new test that protects new behaviour were red first, each test has a break that turns it red, the three folded code commits pass, and the report gives the changed lines of #522 (`9aaa610a..<second commit>`) and of #466 (`<second commit>..<head>`).

# What could go stale

The KDoc of `ScrollWindow.layers` and of `RowLayers`, the design file `T151-pooled-row-layers.md`, and the test counts in it: `git grep -n -i "lookahead" -- consumer/src/commonMain specs/001-consumer-catalog-bridge/design/T151-pooled-row-layers.md`.

# Out of scope

The search in `ScrollIndex.kt`, the size of the pool, a run on a phone. The bot also asked for a phone run of #522. It is done elsewhere.

# When stuck

If the query cannot be made to run the placement of the scroll on the desktop, stop after test 1 and report what the pass did, with the source lines.

# Report

`crew/report-466-522-bot-points`. For each point: the commits, the red output, the break and the assertion that failed.
