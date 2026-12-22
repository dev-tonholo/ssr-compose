Crew role: worker · Dispatched by: engineering-manager · Item: #422 (announce the states of one step in one notice)

# Goal and why

When a layout ends, `StaleReadTracker` announces again every state that another thread's notice named while the layout ran. It does so one state at a time, and each one is a snapshot of its own and one notice to every observer in the process. The library's own `SnapshotNotifier` can deliver a whole batch of states that the layout itself wrote, for example 1,000 size callbacks. Then one notice turns into 1,000 more, on the one thread that all screens share. A review bot found this on the open pull request #480. Announce the states of a step together.

# Size

Small in lines, careful in thought: one private function, its failure path, and its tests.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you change a rule of the tracker.

# Base

Branch `fix/422/lost-write-in-layout`, commit `f50dc13b`, two commits on `main` at `32636dd5`. Your branch: `crew/422-touch-batch`, made from that head. Add one new commit: `perf(producer): announce the states of a step again in one notice`. The two commits below it do not change.

# Facts

- File: `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/StaleReadTracker.kt`. `closeStep` runs `toTouch.forEach { state -> touch(state = state) }`. `touch` takes a mutable snapshot, calls `state.firstStateRecord.writable(state) {}` in it, applies it and disposes it.
- A composition step announces the states in `staleReads`. A layout step announces all states in the step's written set.
- `apply()` of a snapshot fails as a whole when another thread wrote one of its states since the snapshot was taken and the two values cannot be merged. Today a failed apply is ignored: the other thread's write has its own notice, and Compose keeps that one, because the reads are recorded by then. In a batch, one such state would lose the announcement of all the others.
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/SnapshotNotifier.kt` sends the notices from another thread, so the check for "the step's own thread" in `onApply` does not leave these states out.
- The number of states has no small limit: a screen can hold thousands of nodes with a size callback.

# What to change

1. `closeStep` announces all its states in one mutable snapshot. Nothing is taken or applied when there is nothing to announce.
2. When that apply fails, announce each state by itself, as today, so only the state in conflict is left to its own notice. Check in the source of the Compose runtime that the build uses what a failed `apply()` leaves behind, and dispose each snapshot in every case.
3. Both kinds of step use the same function. If you find a reason against it, say so in the report.

# Tests first

In `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/StaleReadTrackerTest.kt`, in the style that is there:

- a layout step that gets one notice with several states: when it closes, one notice follows, and it names all of them. It must fail on `f50dc13b`. Keep the red output.
- the same for a composition step that read several of the states
- a batch in which another thread writes one of the states between the snapshot and its apply: the others are still announced. `takeMutableSnapshot` is a constructor parameter, so a test can do that write at the right moment.
- a step with nothing to announce takes no snapshot, if no test holds that yet

The two tests of `SceneThreadTest` that this pull request added stay green: a state written by both threads shows its last value, and a screen with lists, a size callback and a measure block that write states stops rendering.

Breaks to show: no fall back after a failed batch, and one snapshot for each state again.

# Measure, not committed

A scene with 1,000 boxes, each with `onSizeChanged` that writes a state of its own, and a layout that gets a notice with all of them from another thread. Before and after the change: the number of notices an apply observer sees after the layout, the time of `closeStep`, and the number of renders until the screen rests. Do it with 10,000 boxes too.

# Commands

- `./gradlew :producer:test --tests '*StaleReadTrackerTest' --tests '*SceneThreadTest'`
- `./gradlew :producer:check :contract-tests:check`
- The full check of the common rules, once, on the last commit

# What could go stale

`specs/001-consumer-catalog-bridge/research.md`: point 3 of the tracker's design ("For each stale read it takes ..."), point 4 ("If `apply()` fails ...") and the section "Cost per frame" ("one mutable snapshot, one record copy and one apply", "one extra apply notification per such state"). Correct each sentence that is no longer true, in the same commit. The numbers of the 100 screen run stay, because they were measured: say which version they belong to if they no longer describe the code.

# Out of scope

`SnapshotNotifier.kt`, `SkikoSceneHost.kt`, leaving a layout's own writes out again (that was the bug of #422), issue #472, screen code that calls `Snapshot.sendApplyNotifications()` itself.

# When stuck

If one snapshot for many states changes what a screen shows, or how often it renders, stop and report the case with its numbers.
