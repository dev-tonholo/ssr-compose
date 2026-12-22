Crew role: worker · Dispatched by: engineering-manager · Item: #346, pull request #511, repair after review

# Goal and why

The consumer measures a pending document off screen, compares the sizes with the ones the server laid out with, and shows the document when they match. #346 exists to make this faster on slow phones. A review found that a visible host now measures some documents one time more than needed. On a slow phone a full measure of 1,000 rows costs many milliseconds on the main thread. Take the extra measure away, and keep every repair for a hidden host.

# Size

Medium: one condition in one or two classes, but the timing around it is delicate and needs counts.

# Skills

`build-and-verify`, `system-architecture`.

# Facts and decisions

- Start: branch `crew/511-hidden-host-2` at `e388648e7c186373e4783dab53a0f99707e6c47c`. Its base is `fd396725221db54305ac1a9f0925ba2388641edb` (branch `perf/346/show-when-queued`). The eight commits after the base, oldest first: `eb55c386`, `a6248bd1`, `e1e60744`, `a76b646c`, `75af849b`, `6060f69c`, `11bb7d22`, `e388648e`.
- All paths below start with `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/`.
- `screen/PendingMeasure.kt`: `composeHeld` measures the held document and then calls `measureInALaterFrame`. That waits one frame and calls `host.measureAll(slot)` when a layout uses the slot (`placeablesCount == 0`) or when sizes were dropped (`droppedSizes`).
- `screen/MeasureHost.kt`: `measureAll` marks the whole off-screen tree with `invalidateMeasurementForSubtree()` and measures it.
- A visible host has already measured the held document in its layout pass by then, so the second full measure changes nothing. A hidden host (its parent is not measured) needs it.
- Counts of the review, measure passes of one component under a visible host. "Before" is the code without `measureInALaterFrame`:

| Case | Before | Now | Wanted |
|---|---|---|---|
| rejected document after a shown one | 1 | 2 | 1 |
| rejected after rejected | 1 | 2 | 1 |
| matching after rejected | 2 | 3 | 2 |
| sizes dropped, component grows | 2 | 3 | 2 |
| sizes dropped, same size, after rejected | 2 | 3 | 2 |
| matching after shown, with or without dropped sizes | 2 | 2 | 2 |

- Suggested approach, not tried: after the frame, measure again only when the off-screen tree still lacks a size. `measure/MeasuredSizes.kt` knows which components are composed (`composedIds`) and which have a size (`measuredIds`). A dropped size is missing until a measure records it again. Take another approach when this one is wrong, and say why. Do not build a new set for each check on a tree of 10,000 components if a comparison of counts is enough.
- `withFrameNanos` returns before the layout of its own frame. Know which frame's layout you rely on.
- The states that Compose reads and writes stay on the main thread. No new coroutine scope.

# Also in this task

1. `PendingMeasure.composeHeld` calls `Snapshot.sendApplyNotifications()` after dropped sizes. No test fails when that call is removed. Add a test that needs it, or remove the call and prove with 3,000 rounds of the race probe below that nothing is lost.
2. The check `held === target && document === target` in `measureInALaterFrame` has no test. Add one: the document is replaced while the later measure waits. Only the new revision is reported.
3. `SsrScreenNotMeasuredTest`, "given a host that stopped measuring, when a component writes in every frame, then its size is sent": it only checks that something was sent. Check the size.
4. The KDoc of `MeasureHost.measureAll` explains why the code works. Say only what the function does and when to call it.

# Files to change

- The two files above, `measure/MeasuredSizes.kt` if you need it.
- `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenNotMeasuredTest.kt`, or the test class that fits better.
- `specs/001-consumer-catalog-bridge/design/R20-measuring-on-arrival.md`, only the sentences that become false.

# Commits

Fold each change into the commit it belongs to (the later measure came with `a6248bd1`, the dropped sizes with `75af849b`, the arrival with `11bb7d22`), so that the branch keeps its eight commits, titles and order. A force push is blocked on this machine. So do all the folding locally and push once, at the end, to the new branch `crew/511-second-measure`. If you want to save work earlier, push it as `crew/511-second-measure-draft`, with a normal push. No commit may change more than 1,200 lines.

# Commands

- For each commit you change and each one after it: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt --continue`.
- `./gradlew :consumer:jvmTest --rerun`, 15 times on the head.
- The full check from `common.md`, once, on the head.

# Done

- A table with the counts of the six cases on your head, taken with a throwaway probe. All equal to "Wanted". Frames until `ScreenApplied` and the reports sent are the same as on the start commit.
- One test in the repository that fails when a visible host measures a rejected document twice. Show it red on the start commit.
- Each test for a hidden host still passes, and still fails when `measureInALaterFrame` is not called.
- Race probe, 3,000 rounds with a visible and 3,000 with a hidden host: a thread loops `Snapshot.withMutableSnapshot {}` without sleeps, a component grows from 40 to 60 dp from an effect, odd rounds send a document of 40, even rounds one of 60. Right documents show, no wrong one shows, no old size is the last report. Give up to 5 seconds per round, because of the limit of 20 messages per second.
- With 100 components that animate in their measure under a host that is hidden after the document arrived: the measures stop, as they do now.

# What could go stale

`grep -rn "measured again\|later frame\|second measure" specs docs .ai consumer/src/commonMain`: each hit must still be true.

# Out of scope

The wire format, the producer, the order of reports and acknowledgements, the flaky viewport tests (another run looks at them), the pull request and its comments.

# When stuck

Stop, push what you have to the draft branch and write the exact problem in the report.

# Report

`cloud-report.md` on `crew/report-511-second-measure`, as `common.md` says.
