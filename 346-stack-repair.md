Crew role: worker · Dispatched by: engineering-manager · Item: #346, stack #511, #517, #518, #519, repair after bot comments

# Goal and why

Four stacked pull requests change how the app measures a pending document. A review bot found two real faults and says that #511 is not right without #517. Repair both faults, and cut the stack again so that each pull request is right alone. The user of the app gains this: a hidden screen no longer makes the server send a document twice, and a component on a hidden screen no longer loses its state at each revision.

# Size and reason

Medium. The code change is small, about 40 lines. The care is in the coroutine order and in the cut: each commit must build and pass its tests alone.

# Skills

`build-and-verify` before the first Gradle command. `system-architecture` before you touch the confirm rule or its texts.

# Base

Fetch `test/346/slot-component-growth`. Its head is `9ec60287` and it holds every commit named here. Make your branch `crew/346-stack-repair` from `fd396725`. That commit belongs to another pull request: do not change it or anything below it. Force pushes are blocked, so arrange the commits locally and push your branch once they are in their final form. While you work, push to `crew/346-stack-repair-draft-1`, `-2` and so on, a new name each time.

The commits of today, after `fd396725`:

| Commit | Subject | Pull request |
|---|---|---|
| `d2832c2a` | refactor(consumer): give the pending screen a slot of its own | #511 |
| `d00b59ae` | fix(consumer): measure a held document also without a measure pass | #511 |
| `3b4b4f1b` | refactor(consumer): publish a pending document after the session is ready for it | #511 |
| `2df0996a` | test(consumer): measure a held document on a device while its parent is hidden | #511 |
| `224c07e3` | refactor(consumer): record the states written while a block runs | #517 |
| `a2ff7776` | fix(consumer): drop the sizes of a held document measured before a state write | #517 |
| `633a58ea` | test(consumer): grow a component on a device while its parent is hidden | #517 |
| `485b2bce` | perf(consumer): measure and decide on a pending document when it arrives | #518 |
| `9ec60287` | test(contract-tests): draw a slot component that grows from an effect | #519 |

# Facts, each one measured

"Hidden host" means that the parent of `SsrScreen` skips measuring it. "Visible" is the normal case. Two throwaway tests show the faults. They are in the briefs branch: `git show origin/crew/cloud-briefs:346/probes/ProbeColorTest.kt` and `ProbeRestTest.kt`. Copy them to `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/`, run them with `./gradlew :consumer:jvmTest --tests '*Probe*' -i`, and read the lines that start with `PROBE`. Never commit them.

| Case | `fd396725` (before the stack) | `d2832c2a` | `2df0996a` | `633a58ea` | `485b2bce` |
|---|---|---|---|---|---|
| 1. Hidden, size matches, no state write | `shown=false`, no size | no answer | size 40, waits | size 40, waits | size 40, waits |
| 2. Hidden, size matches, an effect changes only the colour | `shown=false`, no size | no answer | size 40, waits | `shown=false`, no size | `shown=false`, no size |
| 3. Hidden, `onSizeChanged` grows the card from 40 to 60 | `shown=false`, no size | no answer | sends the old 40 | `shown=false`, then 60 | `shown=false`, then 60 |
| 4. Hidden, three revisions with the same component id, starts of its `LaunchedEffect(Unit)` | 1 | 0 | 3 | 3 | 3 |
| 5. Visible, cases 1 and 2 | `shown=true` | `shown=true` | `shown=true` | `shown=true` | `shown=true` |
| 6. Visible, a live component grows from 40 to 60 after its last layout, then a revision arrives that changes only another component | `shown=false` with 60 | same | same | same | `shown=true`, then 60 for the shown document |

"Waits" is right: a hidden screen has nothing drawn, so the revision is confirmed and shown when the host is measured again.

Files, all under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/`: `screen/PendingMeasure.kt`, `screen/PendingHost.kt`, `screen/PendingScreen.kt`, `screen/MeasureHost.kt`, `measure/MeasureCollector.kt`, `measure/StateWrites.kt`.

## Fault A: the first report does not wait for the second measure

Case 2 and case 3. `forgetSizesBefore` clears the sizes and `measureInALaterFrame` measures again one frame later. `MeasureCollector.collect` already waits for that same frame, because its `LaunchedEffect` started while the slot was composed. It can run first, find no size, and answer `shown=false`. That answer is final for the revision.

## Fault B: a hidden slot is thrown away at each revision

Case 4. `PendingMeasure.follow` calls `release()` for every new document. While no layout uses the slot, `dispose()` on its handle drops the whole composition. A visible host is safe, because the layout owns the slot by then.

# Decisions

1. Fault A: `PendingMeasure` says when the first sizes are ready to be read, and `collect` waits for it after its first `withFrameNanos` and before the first `flushNow`. The gate is closed while the arrival attempt of `follow` runs (#518), and from the moment sizes are dropped until they were measured again. It is open in every other case, so the normal path keeps the same frame count. Use a `MutableStateFlow<Boolean>` and `first { it }`, not Compose state: `statesWrittenWhile` would record a Compose state as a write of the component.
2. The gate must open on every path: an early return, a cancelled `follow`, a new document, a layout that takes the slot over. Write each path down in the report with the line that opens it.
3. Fault B: `follow` releases the slot only when the next document is null, or when the host leaves. If another document replaces the held one and the handle is still there, keep the handle, give the slot the new document and measure it again in a later frame through the path that a used slot takes today. Skip the arrival attempt in that case: `precompose` with the same content object does not compose again.
4. Case 6 stays as it is. The live component overflows its old box in both versions, and the server sends the same number of documents. It is a limit, and you write it into the design text (see "Exact text").
5. A frame cannot run between the two `yield()` calls on Android: `AndroidUiDispatcher.doFrame` empties its queue before it calls the frame callbacks, and a coroutine that yields goes back into that same queue. So the bot's race in `follow` cannot happen with Compose's own dispatcher. The gate of decision 1 closes it for any other dispatcher. Test it only if you can do so with a frame clock and a dispatcher of the test, without a new hook in the production code. If not, say so.

# The new cut

| Group | Pull request | Commits, in this order | Limit, added plus removed lines |
|---|---|---|---|
| 1 | #511 | `d2832c2a` changed as below, then `3b4b4f1b` | 700 |
| 2 | #517 | `224c07e3`, `d00b59ae` without what moved to group 1, `a2ff7776` with fault A repaired | 1,200 |
| 3 | #518 | `485b2bce` with the gate around the arrival attempt, and the texts | 1,200 |
| 4 | #519 | `9ec60287`, then one commit for the device test made of `2df0996a` and `633a58ea` | 500 |

Group 1 must behave as `fd396725` does for a hidden host. So it composes the held document with `precompose` when no layout does, without measuring it, and it keeps the slot over a replaced document. Cases 1 to 3 then answer `shown=false`, and case 4 gives 1 start. If group 2 goes over its limit, move `224c07e3` to the end of group 1.

Keep the subjects of the commits where they are still true. The subject of the device test commit: `test(consumer): measure a held document on a device while its parent is hidden`.

# Exact text

- `specs/001-consumer-catalog-bridge/research.md`, in R20, the sentence that says a matching document takes one frame on the Moto G6: say that one frame is expected, that three frames were measured before this change, and that the run on the Moto G6 follows. Do not claim a measured result.
- `specs/001-consumer-catalog-bridge/design/R20-measuring-on-arrival.md`, at the place that lists what the decision reads, two sentences: `A component that is already on the screen is compared by the size of its last layout. If it changed after that layout, the revision can be confirmed first, and the new size is reported for the shown document one frame later.`
- Read rules 3b and 3f in `contracts/messages.md` and ADR 0039. If a sentence there denies case 6, correct it with the fewest words and give the old and the new sentence in the report.

# Tests

Write each one first and keep the red output. Use the helpers of `SsrScreenNotMeasuredTest.kt` (`GoneHost`, `deliverPendingCard`, `awaitApplied`, `settle`).

1. Case 2 in group 2: the hidden host sends the size 40 and no `shown=false`. Then the host is measured again, and the revision is answered with `shown=true`.
2. Case 3 in group 2: the first size sent is 60, and no `shown=false` leaves before it.
3. Case 4 in group 1: the effect starts once over three revisions, and a remembered value is still there at the third.
4. Case 4 in group 2: each of the three revisions is measured.
5. In group 3, cases 2, 3 and 4 again with the arrival path in place. If the tests of group 2 already run through it, show that with a break instead of a copy.

The break for each: take the gate out (1, 2), and put `release()` back at the top of `follow` (3, 4).

# Commands

- While you work: `./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*' --tests '*PendingHost*' --tests '*NotMeasured*' --tests '*StateWrites*'`
- On each commit: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest`. On the device test commit also `:consumer:compileAndroidDeviceTest`.
- At the end of each group: both probe files, and the table above filled in again with your numbers.
- On the last commit, `ConfirmedShowContractTest` in 20 separate JVMs, three at a time, with the count of failures, and the full check of the common rules.
- `git diff --shortstat` for each group.

# Done

- Case 1 to 5 as the decisions say at the end of each group, with the output.
- Each commit passes its commands alone, with exit codes.
- Case 5 takes no more frames than in `485b2bce`: the probes print `frames=`.
- Every group is under its limit.
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` exit with 0.

# What could go stale

`git grep -n "composeHeld\|forgetSizes\|droppedSizes\|one frame on the\|release()" -- consumer specs docs .ai`. Every hit must be true after your change.

# Out of scope

The report queue, `fd396725`, a repair of case 6, components with slots on the arrival path, the public API, `tasks.md`, `measurements.md`, and the assertions of `ConfirmedShowContractTest`, which another run changes at the same time.

# When stuck

If group 1 cannot keep the slot without code of group 2, or the gate adds a frame to case 5, stop there, push what works, and write in the report what is missing and which cut you would take.

# Report

The list of the common rules, and: the four groups with commits, changed lines and the probe table; each path that opens the gate; the old and new texts. Report branch: `crew/report-346-stack-repair`.
