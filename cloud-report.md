# Run report: which state writes should delay a new screen (#346)

- Branch: `crew/346-read-tracking`, from `3b7c275`. Last code commit: `5ee4925`.
- Compose Multiplatform 1.13.0, Kotlin 2.5.0, JVM only. No phone.
- The base commit is no longer on `test/346/slot-component-growth`, which was rebased after the brief was written. I fetched the commit by its hash and used exactly that one.

## Recommendation

Do not count writes by what the held tree read. It lets an old size confirm a document in a case today's rule catches: an app state that reaches the component through a composition local or a parameter. The app's composition reads that state, not the held tree, and no public API links the two. So every write from another part of the app must go on counting, and the bot's chat list or ticker still costs one frame when it writes in that short window. There is one safe and small gain. A state that the held tree creates and writes inside its own first composition, without having read it before, cannot make a size old. Dropping only those writes shows components with `BoxWithConstraints`, another plain `SubcomposeLayout` or a vector painter on arrival, one frame earlier, every time. The prototype does this with 65 added and 11 removed lines of main code. In the 18 cases I compared, only `BoxWithConstraints` and the vector painter behaved differently from today. I recommend that change, if the owner accepts the one API question below.

## The question for the owner

The rule needs `currentComposer.composition` and `ControlledComposition.observesAnyOf`. Both are public and need no opt-in and no `@Suppress`. But the getter of `Composer.composition` has the annotation `@TestOnly` (`Composer.kt`). I found no other public way to ask a composition what it read. I used it in the prototype. If that is not acceptable, keep today's rule and use the sentence under "If the owner keeps today's rule".

## Answers

File names are from the 1.13.0 source jars. `HeldTreeReadsTest` is new.

### 1. Does an outer read observer hear the composition and the measure pass?

It hears the measure pass, also inside a nested `SubcomposeLayout`. It does not hear any composition of a slot.

- Measure: `OwnerSnapshotObserver.observeMeasureSnapshotReads` calls `SnapshotStateObserver.observeReads`, which ends in `Snapshot.observeInternal`. That merges the observer with the one outside (`mergedReadObserver` in `Snapshot.kt`).
- Composition: `LayoutNodeSubcompositionsState.subcompose` in `SubcomposeLayout.kt` runs in `Snapshot.withoutReadObservation`, which sets the read observer to null before `Recomposer.composing` takes its snapshot. `precompose` goes the same way.
- Test: `given an outer observer, when a slot is composed and measured, then it hears only the measure pass`.
- The slot's own composition can be asked with `observesAnyOf`, but only right after `precompose`. After the first `yield()` the recomposer can record the change, and `CompositionImpl.addPendingInvalidationsLocked` (`Composition.kt`) then removes the invalid scopes from what it observes. I saw the answer go from true to false there.
- Compositions nested in the slot cannot be asked with stable API. The experimental `Snapshot.observeSnapshots` (`SnapshotObserver.kt`) did hear them in a throwaway probe, with `Snapshot.observe` around it as well.

### 2. `derivedStateOf`

A cached value does not hide the states below it. `DerivedSnapshotState.currentRecord` (`DerivedState.kt`) repeats the reads of its dependencies to the observer when the cached value is valid. `computedStateOf` (`ComputedState.kt`) has no cache and always runs. `observesAnyOf` also knows both kinds, through `indirectStates`. Test: `given derived states, when a cached value is read, then the states below it are still heard`.

### 3. Other reads

| Read in | Outer observer | `observesAnyOf` of the slot |
|---|---|---|
| `LaunchedEffect`, `snapshotFlow` | no | no |
| Composition below a `SubcomposeLayout` | no | no |
| Measure below a `SubcomposeLayout` | yes | no |
| A local that holds a `State`, read while composed | no | yes |
| A local whose value the app computed from a state | no | no |
| `onSizeChanged`, `onGloballyPositioned` | no | no |
| `Snapshot.withoutReadObservation` | no | no |

`NodeCoordinator.onMeasured` runs `onSizeChanged` without read observation. I did not check whether `onGloballyPositioned` runs at all for a tree that was never placed. The local whose value the app computed is the case that kills the idea. Tests: the first, third and fourth of `HeldTreeReadsTest`, and `given a size from a local, when the app changes it during an arrival, then the old screen stays`.

### 4. A state written first and read later

The order cannot be trusted across threads. A composition reads in a snapshot taken before it starts. Another thread can write, the consumer hears the write, and the composition then still reads the old value. Test: `given a write by another thread, when a composition reads after it was heard, then it reads the old value`. A mutable snapshot that is applied later is heard only when it is applied, and an announcement can also come late from another thread.

The recommended rule does not compare times. It drops a state only when the composition's own snapshot created and wrote it. `overwritableRecord` and `writableRecord` (`Snapshot.kt`) call `recordModified` only when the record is older than the snapshot. So `MutableSnapshot.apply` announces each older state the composition wrote, on the same thread and before `precompose` returns, and that announcement counts.

### 5. Nodes that change without a state write

This is a gap today and it does not get wider. A modifier node that grows and calls `invalidateMeasurement()` writes no state, so nothing is heard and the old size confirms the document on arrival. Test: `given a node that asks for a new measure with no state, when it then grows, then its old size is confirmed`. It passes on the base code and on the prototype. I did not test inserting or removing nodes without a state. From the source it is the same: no write, so neither rule hears it.

### 6. Cost

Time of `PendingMeasure.follow` for one arrival, median in microseconds, with the 90th percentile in brackets. The three ways took turns in one session, and the first half of the runs was dropped. 200 samples each for 200 components, 1,000 each for 1.

| Content | Components | Today | Recommended | All reads tracked |
|---|---|---|---|---|
| Column, 5 boxes, text | 1 | 279 (391) | 286 (394) | 307 (419) |
| Column, 5 boxes, text | 200 | 9,219 (23,845) | 9,210 (13,731) | 10,330 (26,795) |
| `BoxWithConstraints` | 1 | 79 (143) | 95 (166) | 100 (171) |
| `BoxWithConstraints` | 200 | 2,815 (3,656) | 4,187 (5,507) | 4,395 (6,042) |

In the last two rows today's rule does not confirm, so its time leaves out the work of the confirm and the report. Those rows are not a pure cost of the observer. "All reads tracked" is `Snapshot.observe` plus the experimental `observeSnapshots`, added to the recommended rule. The 90th percentiles for 200 components are noisy. The harness was not committed.

### 7. Which components are shown on arrival

| Component | Today | Recommended |
|---|---|---|
| Fixed box, text, clickable | arrival | arrival |
| `BoxWithConstraints`, plain `SubcomposeLayout` | next frame | arrival |
| Vector painter | next frame | arrival |
| `BoxWithConstraints` with a vector painter inside | next frame | next frame |
| Infinite transition | next frame | next frame |
| Scroll, `LazyColumn`, `LazyRow` | next frame | next frame |
| Text fields, `animateContentSize`, `onSizeChanged` into a state | next frame | next frame |

Plain `SubcomposeLayout` was only probed for what it writes, which is the same single state as `BoxWithConstraints`. The other rows were run through `PendingMeasure` with both rules. Scroll, lazy lists and text fields write while they are measured. Those writes happen in the global snapshot, so nothing proves that the app holds no reader of them. An app often holds a scroll state itself.

## Which writes count

| Write | Counts | Why |
|---|---|---|
| By the held tree in its first composition, to a state it created there and had not read | no | nothing older can depend on it |
| The same, but its composition had read the state | yes | the size may come from the old value |
| By the held tree in its first composition, to a state from before | yes | the app may size the component by it |
| By a `SideEffect` or another effect | yes | written in the global snapshot |
| By the held tree while it is measured | yes, except the library's own three states | a nested composition may have read it |
| A later write to a state that was dropped | yes | the tree may have read it by then |
| By any other part of the app, on any thread | yes | it can reach the tree by a local or a parameter |

## Other ways compared

- Count only what the held tree read, the idea in the brief. I ran a version of it that asks the slot's composition, on the first prototype. Six tests failed. Three failed because the app's composition was the reader. Two failed because that version cannot see measure reads, or loses the observation after a `yield()`. One failed only because its component writes a state that nobody reads, which is harmless. A full version with the experimental API would fix the group of two and never the group of three.
- The same, plus a check of the host's composition. I built this first. It confirmed an old size when the state was read further out, above a `BoxWithConstraints` around the screen. The runtime gives no public way to climb further. The last commit replaces it.
- Ask the held tree if something in it was invalidated. `Composition.hasInvalidations` is public, but it covers one composition, and writes reach it only once the recomposer recorded them. I found no public way to ask a layout node if a measure is pending. `CompositionObserver` (`CompositionObserver.kt`) is experimental and replaces an observer that a tool set on the same composition.
- Keep today's rule. It is safe and needs no change. It costs one frame for each `BoxWithConstraints` or vector painter in a changed component.

## Cases where an old size could still pass

I know of no case where the recommended rule confirms and today's rule refuses. Two reads are not visible to the check:

- A read inside `Snapshot.withoutReadObservation`, followed by a write in the same composition. For a state the app holds, both rules gave the same result. For a state the component creates there, I reason that today's rule only waits a frame and then confirms the same size, because nothing composes it again. Not run.
- A second composition that runs inside the first one, reads a state just created there, and the state is then written in the same pass. Not run, and I know of no component that does this and sizes itself by it.

A simple fallback for both is today's rule, so nothing else is lost if one of them is ever seen.

## Slices of the smallest change

1. Guard tests. `MeasureOnArrivalTest`, `PendingMeasureTest`. About 170 lines. They pass on today's code.
2. The rule. `StateWrites.kt` gets `StateWrites.composing` (50 lines added, 7 removed), `PendingMeasure.kt` uses it in `measureNewSlot` (15 added, 4 removed), `consumer/build.gradle.kts` gets `kotlinx-collections-immutable` (1 line, which `main` already has). Tests: 76 lines in `StateWritesTest` and the arrival test in `MeasureOnArrivalTest`.
3. The words. Rule 3f, `R20-measuring-on-arrival.md`. About 10 lines.

`HeldTreeReadsTest` (232 lines) checks Compose, not our code. Keep it only if the owner wants a check for Compose upgrades. For a real pull request, fold the last two commits into one.

### Overlap with `crew/346-stack-bots`

The prototype does not change the body of `composeHeld` or `dropSizesOlderThan`. It changes line 147 in `composeAndMeasure`, which `composeHeld` calls, and line 116 in `measureOnArrival`. Both now pass the `StateWrites` to `measureNewSlot`. `dropSizesOlderThan` gets a shorter list, so it also keeps the sizes of a held document in the new case. A trial merge with that branch conflicts in `PendingMeasure.kt` and `PendingMeasureTest.kt`.

## New wording for rule 3f

Replace "and the consumer saw no app component write Compose state since the measurement began" with:

> and the consumer saw no write of Compose state since it began to compose the document. A write by another part of the app counts too, because that state can reach a component through a parameter or a composition local. One write does not count: a component's first composition writes a state that it created itself and had not read before.

Replace "A size measured off screen before the consumer saw a component write Compose state is neither used for that decision nor reported." with:

> A size measured off screen before the consumer saw a write that counts is neither used for that decision nor reported.

## New wording for `R20-measuring-on-arrival.md`

In "The arrival decision is only ever a yes", replace "It is not taken when a component was seen writing state in an effect or while it was measured" with "It is not taken when a write that counts was seen", and replace "So a component that only writes while it is composed for the first time waits for the next frame too." with:

> A state that a component creates and writes in its first composition does not count, unless that composition had read it before the write. No size can be older than that write. The consumer knows such a state because the composition's snapshot does not announce it when it is applied, and it asks the slot's composition right after `precompose` whether it read the state. Every other write counts, also one from another part of the app. The app can turn that state into a parameter or a composition local, and then only the app's composition has read it, so tracking what the off-screen tree reads would miss it.

Replace the paragraph "Many components write state while they are composed or measured for the first time" with:

> Many components write state while they are measured for the first time: a scroll, a lazy list, a text field. An infinite transition writes a state in its first composition that the snapshot announces. A document that changes such a component is decided one frame later. A `BoxWithConstraints` or a vector painter writes only states that its own first composition created, so it can be shown on arrival. One inside a `BoxWithConstraints` is composed during the measure pass, so its writes count.

### If the owner keeps today's rule

> A write by another part of the app counts as well, because that state can reach a component through a parameter or a composition local that only the app's composition read. A document that arrives while the app writes state is shown one frame later.

## Commits

- `test(consumer): show which reads of a held tree can be heard`
- `test(consumer): guard the writes that must delay a pending document`
- `perf(consumer): ignore first composition writes that nothing had read`
- `fix(consumer): count a composition write to a state it did not create`

## Commands

| Command | On | Exit code |
|---|---|---|
| `./gradlew :consumer:jvmTest --tests '*PendingMeasure*' --tests '*MeasureOnArrival*' --tests '*StateWrites*' --configuration-cache --continue` | base code, with a throwaway probe next to it | 0 |
| The same with `--tests '*HeldTreeReads*'` and `:consumer:detekt` | each of the first three commits | 0 |
| The same | `5ee4925` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `5ee4925` | 1 |
| `python3 .ai/scripts/check-links.py` | `a41375b`, no document changed since | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `a41375b`, no agent file changed since | 0 |

The full check failed only in `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", the one failure the common rules allow for a root user. Android compile, Android host tests and the contract tests passed. Some tasks were up to date from the runs before it on the same commit.

It took several tries. Maven Central answered 429 for one jar. Gradle then kept that failure in the configuration cache and repeated it after the jar was there. I deleted the generated folder `.gradle/configuration-cache` and ran the check again.

## Red output of the new tests

- `given components that write state while composed, when none had read it, then they are shown on arrival`, on the base code: `assertTrue(actual = reported)`, was false.
- `given an app state that waits for a frame, when a component writes it again, then it is not confirmed`, on the first prototype: expected `[]` but was `[1]`.
- `given an app state read in an outer composition, when a component writes it, then it is not confirmed`, on the first prototype: expected `[]` but was `[1]`.
- `given states from before a composition, when it writes them, then they are returned`, on the first form of the final rule: the state written in the global snapshot was missing.
- The other guard tests describe what today's rule already does, so they were green from the start. The breaks below show that they can fail. `HeldTreeReadsTest` and the test of answer 5 describe Compose and an existing gap. There is no code of ours to break for them.

## Breaks

Each was undone with the reverse edit. Runs are on the final code.

| Break | Test that failed | Assertion |
|---|---|---|
| The slot's composition is not asked | `given a component that reads a state and then writes it` | expected `[]`, was `[1]` |
| Writes in the global snapshot are dropped | `given states from before a composition` | the second state was missing |
| Announced states are dropped | `given states from before a composition`, `given an app state read in an outer composition` | the first state was missing; expected `[]`, was `[1]` |
| The dropped states stay dropped | `given a state a composition creates and writes, when written again later` | expected the state, was `[]` |
| Every write is dropped | seven tests, with `given another thread, when it writes during a composition` | expected the state, was `[]` |
| Nothing is dropped | `given components that write state while composed`, `given a state a composition creates and writes, when it did not read it` | `reported` was false; one state too many |

These guards failed only for breaks of the first prototype: `given a size from a local`, `given a component that writes a state of the app`, `given an app state that waits for a frame` and `given a state written while composed, when an effect writes it again`. On the final code an apply notification also reports those writes, so one break alone does not turn them red.

## Skipped

- Everything on a phone or an emulator.
- `functionalTest`, as the common rules say.

## Not known without a phone

- How many milliseconds the window takes on a slow phone, and so how often a write from the app falls into it.
- What the rule costs there, and if the frame it saves can be seen.
- If the Android apply notifications change which of the listed components wait. They can only add waits, never a yes.

## Noticed and not changed

- A component that reads a state and then writes it in the same composition is confirmed one frame later with its old size. That happens on the base code too. The later measure does not track writes there.
- A write by the app just before a document arrives, when the app has not composed it yet, is not seen by either rule. The document is then measured with the old local. This is from reading the code, not from a test.

## Open questions

- May the library call a getter that is marked `@TestOnly`? I took yes for the prototype.
- The brief says to stop if the commit is not there. It was not on the branch, but the host still had it. I used it.
