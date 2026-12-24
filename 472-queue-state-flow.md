Crew role: worker · Dispatched by: engineering-manager · Item: #472, `MeasuringEventQueue`

# Goal and why

The project rule says to use coroutines for concurrency. `MeasuringEventQueue` still uses `synchronized`. Replace its lock with a `MutableStateFlow`. Behaviour does not change.

# Size and reason

Medium. One class, but it is concurrent code with compaction.

# Skills

`build-and-verify`. `system-architecture` if you think an invariant is at risk.

# Facts and decisions

Base `main` at `fb75ea90`. Branch `refactor/472/measuring-event-queue`.

All in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/`.

`measuring/MeasuringEventQueue.kt`:

- Line 36 to 41: `class MeasuringEventQueue(maxMeasurements = 300_000, maxSlotSpaces = 300_000, maxEvents = 64, maxFoldedRevisions = 1_000)`.
- Line 48 to 54 state: `lock`, `events: ArrayDeque<MeasuringEvent>`, `latestApplied: MeasuringEvent.Applied?`, `wake = Channel<Unit>(Channel.CONFLATED)`, `measurementsCount`, `slotSpacesCount`.
- `offer(event)`: `ContextChanged` clears all events and both counts and adds itself. `Reported` is added, raises both counts, and compacts when `measurements > maxMeasurements || slots > maxSlotSpaces || events.size > maxEvents`. `FoldedRevisions` is only added. `Applied` replaces `latestApplied`. After the change of state, `wake.trySend(Unit)`.
- `takeAll()`: first `wake.tryReceive()`, then returns the events followed by `latestApplied`, and clears everything.
- `onWake`, `queuedMeasurements`, `queuedEventCount` keep their signatures. `LiveScreen.kt:96`, `:98`, `:136`, `:146`, `:156`, `:268`, `:273` call the class.

Rules that stay (issue #472): `offer` cannot suspend, because Compose callbacks call it, so no `Mutex`. The order of events and the limits stay the same.

Design to use: one private immutable state class (`events`, `latestApplied`, `measurementsCount`, `slotSpacesCount`) in one `MutableStateFlow`. `offer` uses `update`. `takeAll` uses `getAndUpdate` with the empty state. `update` can run its function more than once, so `offer`'s reduction and the whole of `compact` must be pure: they build a new state and change nothing they were given. `kotlinx-collections-immutable` is already a dependency of `producer`. The event list holds at most about `maxEvents` entries, so copying it is cheap. Compacting is not cheap: it walks up to 300,000 measurements. When two threads offer at the same time, `update` may run it again. Say in the report how long one compaction takes at the limits, and how often it runs twice in your test with many threads. If a retry costs more than 5 ms, stop and report it before you commit.

`java.util.TreeSet` stays. It is not `java.util.concurrent`.

# Files to change

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueue.kt`
- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueueTest.kt` (two new tests, no change to the others)

# Tests

The 12 tests of `MeasuringEventQueueTest` and `LiveScreenReportQueueTest` pass unchanged. Add:

| Test | Break that must make it fail |
|---|---|
| `given many threads offering at once, when drained, then every report is there once` | replace `update` with `state.value = reduce(state.value, event)` |
| `given reports offered while the queue is drained, when all drains are joined, then none is lost or doubled` | make `takeAll` read `state.value` and then set the empty state in a second step |

Use coroutines on `Dispatchers.Default`, not threads. Give the queue a `maxEvents` and `maxMeasurements` above the number of reports, so nothing compacts. Run each break 50 times once and report how often the test fails.

# Exact text or example

Offer `Applied(1)`, then `Reported(1, [A])`, then `takeAll()` gives `[Reported, Applied]`. This must still hold.

# Commands

- `./gradlew :producer:test --tests '*MeasuringEventQueueTest' --tests '*LiveScreenReportQueueTest'`
- `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest`
- the full check of the common rules on the last commit

# Done

`git grep -n "synchronized" -- producer/src/main` finds only `internal/scene/SceneLock.kt`. All tests pass. Red output of each break is in the report. Also report the time of 100,000 `offer` calls of one measurement each, before and after, from throwaway code, 5 runs each.

One commit: `refactor(producer): keep the measuring queue in a state flow`.

# What could go stale

The class KDoc says "Thread-safe queue". It stays true. Check `git grep -n "synchronized\|MeasuringEventQueue" -- docs specs .ai` and report any sentence that became false. `contract-tests` has one flaky test, `ConfirmedShowContractTest`, "given a home tick with unchanged size", seen on the untouched base. Rerun it alone and report it.

# Out of scope

`SceneLock.kt` (an owner question), `LiveScreen.kt` (held by #486), `tasks.md`. #384 (the switcher) is open and may add an event to this queue: this goes first.

# When stuck

If an existing test fails and the only way is to change what it checks, stop and report the test, the old order and the new order.

# Report

Verdict, commit, changed paths, commands with exit codes, red output, timings, skipped checks.
