Crew role: worker · Dispatched by: engineering-manager · Item: #422 (a late notice must stay in the step that received it)

# Goal and why

`StaleReadTracker` in the producer notes the states that are written while a scene step is open, and announces them again when the step ends. Since the last commit of this branch, a notice that arrives on another thread and is slow can end up in the next step. That step then announces the state again for nothing, and every scene that reads the state does one more layout or recomposition. A review bot found this on the open pull request. Keep each notice in the step that was open when it arrived.

# Size

Small in lines, careful in thought: two threads and one shared object for all scenes.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you change a rule of the tracker.

# Base

Branch `fix/422/lost-write-in-layout`, commit `651426f3`, two commits on `main` at `32636dd5`: `5224a84c` (the fix) and `651426f3` (the change to a state flow). Your branch: `crew/422-step-identity`, made from that head. End with the same two commits and messages. Fold your change into the second one (`git commit --amend`), because that commit brought the fault in. The first commit does not change.

# Facts

- File: `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/StaleReadTracker.kt`. `written` is one `MutableStateFlow<PersistentSet<StateObject>?>` for the whole life of the tracker. `openStep` sets it to an empty set, `closeStep` sets it to null.
- The fault: `onApply` runs on another thread and calls `written.update { ... }`. It can read the set of step 1 and pause. Step 1 closes and step 2 opens. `update` compares by equality, so an empty set of step 1 equals an empty set of step 2 and the write lands in step 2. When the sets differ, `update` reads again and adds the write to step 2 too.
- `requireRead` and `stepThread` are two more `@Volatile` fields that belong to the same step, and they are set one after the other.
- Dropping such a late notice is safe. The tracker registers its observer before any other observer of Compose (`specs/001-consumer-catalog-bridge/research.md`, search "one per process"), and one apply calls its observers in that order. So while the tracker's observer is paused, Compose's own observers have not run for that write either. They run after it, when the reads of step 1 are recorded, and they invalidate the screen themselves. Check this once in the source of the Compose runtime that the build uses, and say in the report where you saw it.

# What to change

One small private class for an open step. It holds what belongs to one step: whether a read is required, its thread, and its written states in a `MutableStateFlow`. The tracker holds the open step in one `@Volatile` field, or null when none is open. `onApply` reads that field once, and works only with the step it got. `closeStep` takes the step out of the field first and then reads its states. A notice that comes later changes a step that nobody reads any more.

Keep the rest as it is: a composition step announces only the states it read after the notice, a layout step announces all, and a layout step leaves out notices from its own thread. No `java.util.concurrent` in the main source, no lock.

# Tests first

In `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/StaleReadTrackerTest.kt` there is a test with a delayed notice: "given an apply resuming after step close, when the step has closed, then nothing stays held and next step does not touch it". Add one beside it, in the same style: the notice starts in a first layout step and pauses, that step closes, a second layout step opens, the notice goes on and ends while the second step is open, the second step closes. The state is not announced by the second step. It must fail on `651426f3`. Keep the red output.

Share the delayed change set between the two tests instead of writing it twice.

Breaks to show: go back to one shared flow (the new test fails), and close the step without taking it out of the field (say which test fails).

# Commands

- `./gradlew :producer:test --tests '*StaleReadTrackerTest' --tests '*SceneThreadTest'`, and the new test 50 times in a row, because it has two threads
- `./gradlew :producer:check :contract-tests:check`
- The full check of the common rules, once, on the last commit

# What could go stale

`research.md` tells how the tracker holds its states: search "written set" and "persistent set held". Correct each sentence that is no longer true, in the same commit. If the branch `docs/split-research` exists, do not touch it.

# Out of scope

`SkikoSceneHost.kt`, `SnapshotNotifier.kt`, the other files with `java.util.concurrent` (issue #472), screen code that calls `Snapshot.sendApplyNotifications()` itself.

# When stuck

If the order of the observers is not as the facts say, stop before you change the code and report what you found: then a late notice may be worth keeping.
