# Run report: 346-stack-repair

## Result

Both faults are repaired and the stack is cut into four groups. `crew/346-stack-repair` starts at `fd396725`. Its last code commit is `de3de608`. Every group is under its limit and every commit passes its commands alone. Nothing ran on a device.

## Groups

| Group | Pull request | Commits | Changed lines, added plus removed | Limit |
|---|---|---|---|---|
| 1 | #511 | `d33721a` refactor(consumer): give the pending screen a slot of its own; `cae5aba` refactor(consumer): publish a pending document after the session is ready for it | 666 | 700 |
| 2 | #517 | `5178d61` refactor(consumer): record the states written while a block runs; `c75b983` fix(consumer): measure a held document also without a measure pass; `b9bbe32` fix(consumer): drop the sizes of a held document measured before a state write | 1,001 | 1,200 |
| 3 | #518 | `7caeb41` perf(consumer): measure and decide on a pending document when it arrives | 1,162 | 1,200 |
| 4 | #519 | `ffc02b3` test(contract-tests): draw a slot component that grows from an effect; `de3de60` test(consumer): measure a held document on a device while its parent is hidden | 395 | 500 |

`git diff --shortstat` per group:

- group 1: 8 files changed, 648 insertions(+), 18 deletions(-)
- group 2: 14 files changed, 978 insertions(+), 23 deletions(-)
- group 3: 15 files changed, 963 insertions(+), 199 deletions(-)
- group 4: 5 files changed, 385 insertions(+), 10 deletions(-)

## Probe table

From both probe files at the last commit of each group. "Waits" means the hidden host sends the size and no `ScreenApplied`.

| Case | Group 1 | Group 2 | Group 3 | Group 4 |
|---|---|---|---|---|
| 1. Hidden, size matches | `shown=false`, no size | size 40, waits | size 40, waits | size 40, waits |
| 2. Hidden, an effect changes the colour | `shown=false`, no size | size 40, waits | size 40, waits | size 40, waits |
| 3. Hidden, the card grows to 60 | `shown=false`, no size | 60, then `shown=false` | 60, then `shown=false` | 60, then `shown=false` |
| 4. Hidden, three revisions, effect starts | 1 | 1 | 1 | 1 |
| 5. Visible, cases 1 and 2 | `shown=true` | `shown=true` | `shown=true` | `shown=true` |
| 6. Visible, live component grows | `shown=false` with 60 | `shown=false` with 60 | `shown=true`, then 60 | `shown=true`, then 60 |

Frames for case 5 (visible, not behind, three runs each):

| Probe | `485b2bce` | Group 1 | Group 2 | Groups 3 and 4 |
|---|---|---|---|---|
| no colour write | 4,3,3 | 5,5,5 | 6,5,5 | 4,3,3 |
| colour write | 4,4,4 | 5,5,5 | 5,5,5 | 4,4,4 |

The other visible rows of the probe (live screen behind, after a rejected document) give the same counts in groups 3 and 4 as on `485b2bce`.

## The gate and each path that opens it

Lines are in `screen/PendingMeasure.kt` at `de3de608`.

| Path | Opened by |
|---|---|
| Early return of `composeHeld` because nothing is held (line 124) | `release()`, line 173, ran when `follow(null)` set it |
| `composeHeld` ends, also when a layout already measured the held document (line 156) | the `finally`, line 133 |
| `composeHeld` cancelled for the document still held | the `finally`, line 133 |
| `composeHeld` cancelled because a new document replaced it | stays closed, then the `finally` of the new document's `composeHeld`, line 133 |
| A layout takes the slot over | line 156, then line 133 |
| `follow(null)` | line 90 calls `release()`, line 173 |
| The host leaves | `release()` from the `DisposableEffect` of `PendingHost`, line 173 |
| Arrival confirms, or the document is no longer pending, or `follow` is cancelled | line 115 calls `release()`, line 173 |
| Arrival waits and dropped no size | line 115 |
| Arrival waits and dropped sizes | stays closed until `composeHeld` measures again, line 133 |

The gate closes at line 105 (arrival) and line 164 (sizes dropped).

## Choices that go beyond the brief

1. `measureInALaterFrame` returns at once when a layout already measured the held document (line 156). Without it a visible host whose card writes its colour took 5 frames in group 3 instead of the 4 of `485b2bce`, because the gate waited one more frame for sizes that were already there.
2. To keep group 1 under 700 lines, the test "given a held document, when the shown one takes its component" and the `context` parameter of `runSsrScreen` stay in group 2, where they were. The hidden host test with a rejected document also comes with group 2, where it can check the size. Group 1 has one new test for the hidden host.
3. The test "given a later measure that waits, when the document is replaced" assumed that a replaced document gets a new slot and is decided on arrival. It now draws three more frames and reads the confirmation from `ScreenReports`.
4. `PendingMeasure` passed the detekt limit of functions per class in group 3. `OffScreenTree`, `isMeasurableAt` and `confirms` are now private top-level declarations, and `awaitSizes` is a function value.
5. New test, not asked for: "given a rejected document and a gone host, when a matching one replaces it, then it is not rejected".

## Texts changed

`research.md`, R20:

- old: `Why: a pending document took three frames on the Moto G6, 56 ms from apply to draw at the median, and this path takes one.`
- new: `Why: before this change, a pending document took three frames on the Moto G6, 56 ms from apply to draw at the median. This path is expected to take one frame. The run on the Moto G6 follows.`

`contracts/messages.md`, rule 3f, second bullet. The sentence became false with the gate, so it is removed:

- old: `The consumer sends what it measured and then ScreenApplied with shown = false. When it dropped the sizes and has not measured again, ScreenApplied leaves first, and the producer still applies the report that follows.`
- new: `The consumer sends what it measured and then ScreenApplied with shown = false.`

`design/R20-measuring-on-arrival.md`:

- added the two sentences of the brief after the list of what the arrival decision reads
- old: `When a layout already uses the slot or when it dropped sizes, it waits one frame.` new: `When the slot already exists or when it dropped sizes, it waits one frame.`
- added: `No report leaves between dropping sizes and that measure.`
- old: `PendingMeasure owns the handle and disposes it on null, on a replaced document and on close.` new: `PendingMeasure owns the handle. A document that replaces another goes into the same slot, so its components keep their state. The handle is disposed on null and on close.`

Rules 3b and 3f and ADR 0039 are not changed for case 6. Rule 3f asks for a measurement "taken for exactly what the document shows" and already says that a write the consumer did not see in time can leave an old size. No sentence there denies case 6.

## Tests

The new tests of this run were written with or after the code, not before it. Their red output comes from the breaks below, which were run again on `de3de608` with these filters: `MeasureOnArrival`, `PendingHost`, `PendingMeasure`, `NotMeasured`, `StateWrites`. Every run exited 1. The tests taken from the old commits came with their code.

### release() back at the top of follow (exit 1)

- `given a gone host, when documents replace each other, then each is measured and state is kept`: `expected:<[1, 1, 0]> but was:<[3, 3, 2]>`

### composeHeld does nothing (exit 1)

- `given a component that collects a flow with a value, when its first size fits, then the old screen stays`: `expected:<[ScreenApplied(revision=2, shown=false)]> but was:<[]>`
- `given a component that writes state when measured, when only its first size fits, then it is not shown`: `expected:<[ScreenApplied(revision=2, shown=false)]> but was:<[]>`
- `given a component that grows from a launched coroutine, when first size fits, then the old screen stays`: `expected:<[ScreenApplied(revision=2, shown=false)]> but was:<[]>`
- `given a component that grows from an effect, when its first size fits, then the old screen stays`: `expected:<[ScreenApplied(revision=2, shown=false)]> but was:<[]>`
- `given a live screen a frame behind, when an unmeasured component grows, then its new size is sent`: `expected:<[Measurement(id=3, width=100.0, height=60.0, slots={})]> but was:<[]>`
- `given a host that stopped measuring, when a document replaces one, then it is measured too`: `expected:<[Measurement(id=4, width=100.0, height=41.0, slots={})]> but was:<[Measurement(id=3, width=100.0, height=41.0, slots={})]>`
- `given a gone host, when an effect changes only a colour, then its size is sent and it shows later`: `expected:<[Measurement(id=3, width=100.0, height=40.0, slots={})]> but was:<[]>`
- `given a slot a layout uses, when the host stops and a document arrives, then it is measured`: `assertTrue(actual = reported)`
- `given a gone host, when documents replace each other, then each is measured and state is kept`: `expected:<[2, 3, 4]> but was:<[2]>`
- `given a host that stopped measuring, when a component writes in every frame, then its size is sent`: `expected:<Measurement(id=3, width=100.0, height=41.0, slots={})> but was:<null>`
- `given a host that stopped measuring, when a component grows from an effect, then its new size is sent`: `expected:<ScreenApplied(revision=2, shown=false)> but was:<ScreenApplied(revision=1, shown=true)>`
- `given a gone host, when a component grows as it is laid out, then the first size sent is the new one`: `java.util.NoSuchElementException: Collection contains no element matching the predicate.`
- `given a live screen a frame behind, when a rejected document arrives unmeasured, then it is answered`: `assertTrue(actual = answered)`
- `given a rejected document and a gone host, when a matching one replaces it, then it is not rejected`: `expected:<[ScreenApplied(revision=3, shown=true)]> but was:<[ScreenApplied(revision=3, shown=false)]>`
- `given a held document and no measure pass, when the host takes another one, then it is disposed`: `expected:<1> but was:<0>`
- `given a later measure that waits, when the document is replaced, then the new one is measured once`: `expected:<1> but was:<0>`

### gate taken out of collect (exit 1)

- `given a gone host, when an effect changes only a colour, then its size is sent and it shows later`: `assertFalse(actual = answeredWhileGone)`
- `given a gone host, when a component grows as it is laid out, then the first size sent is the new one`: `expected:<[Measurement(id=3, width=100.0, height=60.0, slots={})]> but was:<null>`

### no release when the host leaves (exit 1)

- `given a held document and no measure pass, when the host takes another one, then it is disposed`: `expected:<1> but was:<0>`

### host no longer passes the shown document (exit 1)

- `given a document held for a frame, when a later one arrives, then that one is measured on arrival`: `assertTrue(actual = reported)`
- `given a document confirmed on arrival, when it is shown, then no off-screen component is left`: `expected:<1> but was:<0>`
- `given a shown screen, when a value changes and no size, then it is shown before any frame is drawn`: `assertTrue(actual = reported)`
- `given a changed component in a slot of an unchanged parent, when no size changes, then it shows on arrival`: `assertTrue(actual = reported)`
- `given a held document, when the shown one takes its component, then it leaves the off-screen tree`: `expected:<1> but was:<0>`

### kept slot is not measured again (exit 1)

- `given a host that stopped measuring, when a document replaces one, then it is measured too`: `expected:<[Measurement(id=4, width=100.0, height=41.0, slots={})]> but was:<[Measurement(id=3, width=100.0, height=41.0, slots={})]>`
- `given a slot a layout uses, when the host stops and a document arrives, then it is measured`: `assertTrue(actual = reported)`
- `given a gone host, when documents replace each other, then each is measured and state is kept`: `expected:<[2, 3, 4]> but was:<[2]>`
- `given a rejected document and a gone host, when a matching one replaces it, then it is not rejected`: `expected:<[ScreenApplied(revision=3, shown=true)]> but was:<[ScreenApplied(revision=3, shown=false)]>`
- `given a later measure that waits, when the document is replaced, then the new one is measured once`: `expected:<1> but was:<0>`

### layout pass is ignored in the later measure (exit 1)

- `given a visible host, when a rejected document follows a rejected one, then it is measured once`: `expected:<1> but was:<2>`

### arrival does not drop old sizes (exit 1)

- `given a host that stopped measuring, when a component grows from an effect, then its new size is sent`: `expected:<ScreenApplied(revision=2, shown=false)> but was:<ScreenApplied(revision=2, shown=true)>`
- `given a gone host, when a component grows as it is laid out, then the first size sent is the new one`: `expected:<[Measurement(id=3, width=100.0, height=60.0, slots={})]> but was:<[Measurement(id=3, width=100.0, height=40.0, slots={})]>`
- `given a later measure that waits, when the document is replaced, then the new one is measured once`: `expected:<[2]> but was:<[1, 2]>`

### new slot is not premeasured (exit 1)

- `given a document held for a frame, when a later one arrives, then that one is measured on arrival`: `assertTrue(actual = reported)`
- `given a document confirmed on arrival, when it is shown, then no off-screen component is left`: `expected:<1> but was:<0>`
- `given a shown screen, when a value changes and no size, then it is shown before any frame is drawn`: `assertTrue(actual = reported)`
- `given a scene that resumes at once, when a matching document arrives, then it is reported and shown`: `assertTrue(actual = newShown)`
- `given a component that writes state when measured, when only its first size fits, then it is not shown`: `expected:<[ScreenApplied(revision=2, shown=false)]> but was:<[ScreenApplied(revision=2, shown=true)]>`
- `given a changed component in a slot of an unchanged parent, when no size changes, then it shows on arrival`: `assertTrue(actual = reported)`
- `given a host that stopped measuring, when a rejected document arrives, then it is answered`: `expected:<[Measurement(id=3, width=100.0, height=41.0, slots={})]> but was:<[]>`
- `given a gone host, when documents replace each other, then each is measured and state is kept`: `expected:<[2, 3, 4]> but was:<[3, 4]>`
- `given a gone host, when a component grows as it is laid out, then the first size sent is the new one`: `expected:<[Measurement(id=3, width=100.0, height=60.0, slots={})]> but was:<null>`
- `given a live screen a frame behind, when a rejected document arrives unmeasured, then it is answered`: `expected:<[Measurement(id=3, width=100.0, height=41.0, slots={})]> but was:<[]>`
- `given a host that stopped measuring, when a matching document arrives, then it shows once measured`: `assertFalse(actual = answeredWhileGone)`

## Commands

| Command | Where | Exit |
|---|---|---|
| `./gradlew :consumer:jvmTest --rerun :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest` | each of `d33721a`, `cae5aba`, `5178d61`, `c75b983`, `b9bbe32`, `7caeb41`, `ffc02b3` | 0 |
| the same plus `:consumer:compileAndroidDeviceTest` | `de3de60` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `de3de60` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `python3 .ai/scripts/check-links.py` | `de3de60` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `de3de60` | 0 |
| `./gradlew :consumer:jvmTest --rerun --tests '*Probe*' -i` | end of each group | 0 |
| `ConfirmedShowContractTest` in 20 separate JVMs, three at a time, started with `JUnitCore` on the Gradle test classpath | `de3de60` | 20 of 20 passed, 0 failures |

## Skipped

- Everything that needs a device. `HiddenHostDeviceTest` is compiled and was not run. The Moto G6 run was not done.
- A test for decision 5, a frame between the two `yield()` calls. Removing only the line that closes the gate around the arrival attempt fails no test. I found no way to drive that order from a test without a hook in the production code.

## Noticed and not changed

- The gate does not cover the later measure of a kept slot, as the brief words it. That path relies on `composeHeld` starting its frame wait before the collector reads. It holds in the tests on `Dispatchers.Main` and `Main.immediate`. `c75b983` alone relies on the same order, and has no gate.
- With `Dispatchers.Main.immediate`, the frame callback of the later measure runs before the recomposition of that frame. A card that grows as it is laid out then sends 40 first. The two tests for cases 2 and 3 therefore run on `Dispatchers.Main`, as the older growth tests do. This was seen in group 2.
- At `b9bbe32`, removing `sizes.forgetSizes()`, the read of `measureRound`, or the `owns` filter fails no test. The gate now makes the collector wait for the later measure, which records the sizes again.
- The extra frame of choice 1 also exists in groups 1 and 2 against `485b2bce`, because the arrival path is not there yet.
- The draft branches `crew/346-stack-repair-draft-1` to `-7` are still on the remote. Nothing needs them.
- The report branch was pushed once, at the end, and not after each part.

## Open questions

1. Should the gate also close while a kept slot is measured again? I kept it open, as decision 1 says.
2. Is the early return of choice 1 right on Android? I took it because the probes give the same frames as `485b2bce` on desktop. The frame order on a device was not checked.
3. Group 3 has 38 lines left under its limit. A review repair there may need the cut to change.
