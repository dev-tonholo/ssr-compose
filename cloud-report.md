CHANGES REQUESTED

Review of `crew/346-stack-review`, head `0cd96999e0133d10b84af3141823293c6366e555`, base `2ba6708bd1224b722fabf57ad7a2411b69f22e0a`. Nothing ran on a device. The code and the branch under review are unchanged.

The gate does not stay closed on any path I tried. The kept slot sent no old size. All commands pass. One medium finding blocks, in #518 (commit 6).

## Findings

### 1. Medium: some effects that wait for nothing are now shown in the old box

Where: `consumer/.../internal/screen/PendingMeasure.kt:29` and `:150` (two `yield()` calls). Texts: `design/R20-measuring-on-arrival.md:7`, `contracts/messages.md:94` (rule 3f), `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md:43`, `docs/limitations.md:121`.

Case: a component box is 40 in the document. Its effect sets the height to 60 in one of these ways, with every value ready at once: `launch { launch { h = 60 } }`, `combine(stateFlowA, stateFlowB).collect`, `flatMapLatest`, `channelFlow`, or `produceState` around `combine`. The head says yes on arrival. It draws the new document with a 60 component in the 40 box until the server answers. The base keeps the old screen and reports 60 first.

Proof, on JVM desktop with `Dispatchers.Main`, 3 runs of 3 for each row:

| Effect | Head | Base |
|---|---|---|
| `h = 60`, or one `launch` | `[r2:[3=60], r2:shown=false]` | same |
| two `launch`, `combine`, `flatMapLatest`, `channelFlow`, `produceState` with `combine` | `[r2:[3=40], r2:shown=true, r2:[3=60]]`, draws 40 then 60 | `[r2:[3=60], r2:shown=false]`, never drawn at 40 |

The head rows sent their report before any frame was drawn, so the decision was taken on arrival. I also counted `yield()` calls on a plain first in, first out event loop, as the queue of `AndroidUiDispatcher` is: effect 1, one `launch` 2, two `launch` 3, `combine` 3, `flatMapLatest` 3, `channelFlow` 4. The consumer calls it twice. So I expect the same on Android, but I did not see it there.

This is not one of the two limits the design file names. No frame, delay or network answer is involved. The sentence "Two `yield()` calls then run the effects the components started, and the work those effects hand to another coroutine, up to their first wait" is false for `launch` inside `launch`: there is no wait before the write, and it is not run.

To reproduce, bind a component like this, show one text screen, then deliver a pending screen with that component at 100 by 40 and `measured = false`:

```kotlin
var h by remember { mutableStateOf(40) }
LaunchedEffect(Unit) { combine(MutableStateFlow(20), MutableStateFlow(40)) { a, b -> a + b }.collect { h = it } }
Box(Modifier.size(width = 100.dp, height = h.dp))
```

Suggested fix, the owner's call:

- Say in the four texts that only the effect and one handoff are run, and name `combine` and `flatMapLatest`. This is the smallest change.
- Or set `EFFECT_TURNS = 3`. In a probe run this caught two `launch`, `combine`, `flatMapLatest` and `produceState` with `combine`. It did not catch three `launch` or `channelFlow`. I ran no tests with this value, and it needs a new device measurement. The texts still need the limit.

Commit 6 is 35 lines under its limit of 1,200.

### 2. Minor: no test fails when the gate is not closed for dropped sizes

Where: `PendingMeasure.kt:165`.

Removing `sizesReady.value = false` in `dropSizesOlderThan` fails no test at the head. Fault A then comes back on a path the app can reach: a hidden host, a live screen a frame behind the session, and an effect that changes only a colour. The brief's `ProbeColorTest` shows it: `visible=false behind=true writesColor=true afterRejected=false` answers `applied=[false] measured=[]` with the line removed, and sends the size and waits with it. At commit 5 two tests catch the same removal. Commit 6 moved those tests to the arrival path.

Suggested fix: one test with a hidden host, `ScreenUnavailable`, then the pending card whose effect changes a colour. It expects the size and no `shown = false`.

### 3. Minor: other new lines that no test protects

Each of these was removed alone, and every filtered test and `:contract-tests:jvmTest` stayed green:

- `PendingMeasure.kt:93`, `sizesReady.value = slot == null` replaced by `true`. This is one of the changes added on the review branch. My probes showed no difference in behaviour either.
- `PendingMeasure.kt:157`, the early return of `measureInALaterFrame`, also added. It only saves a frame.
- `PendingMeasure.kt:106`, the gate around the arrival attempt. The worker said so.
- `PendingMeasure.kt:166`, `sizes.forgetSizes()`.

### 4. Nits in texts

- `design/R20-measuring-on-arrival.md:11`: "the new size is reported for the shown document one frame later" is true for a visible host only. With a hidden host it is reported when the host is measured again.
- Same file, line 15: "The handle is disposed on null and on close". It is also disposed when an arrival confirms (`PendingMeasure.kt:116`).
- `contracts/messages.md:94`: "A size measured before the consumer saw a component write Compose state is neither used for that decision nor reported" holds for off-screen sizes only. A component already on the screen is still compared by its last layout.

## Open question, not proven

`design/R20-measuring-on-arrival.md:7` says that no decision and no report may depend on when a snapshot notification arrives. With the early return, one case seems to depend on it. Sizes are dropped, another thread takes the notification, and a layout pass runs before it is delivered. That pass does not measure the dirty nodes, `composeHeld` returns early, and the first report has no size for them. A visible host should measure them when the notification lands. A host hidden in between would not. I found no way to drive this from a test. The choice I took: not a finding.

## The points to look at first

### 1. The gate

At commit 5 (`c925b7f`):

| Closes | Opens |
|---|---|
| `follow` puts a document into a kept slot | `composeHeld` of the held document ends or is cancelled (`finally`) |
| `dropSizesOlderThan` in `composeAndMeasure` | the same `finally` |
| any of the above | `release()`: `follow(null)`, or the host leaves |
| | `follow` with no slot sets it open |

At commit 6 (`615c292`, the same main code as the head), in addition:

| Closes | Opens |
|---|---|
| start of `measureOnArrival` (`:106`) | confirmed, no longer pending, or `follow` cancelled: `release()` (`:116`) |
| | waits and dropped no size (`:116`) |
| | waits and dropped sizes: stays closed until the `finally` of `composeHeld` (`:134`) |

Replaced before the host is composed again: the old effect does not open it, the effect of the new document does. A document that cannot be measured: with no slot the gate is open. In a kept slot `composeHeld` opens it. The answer is then the end of the conversation as unreadable, which I read in the code and did not check in a probe. A density change makes a new collector that waits on the same gate, and every case was answered. A font change takes the same route. I read that and did not probe it. Probes at commits 2, 5 and the head, on `Dispatchers.Main` and `Main.immediate`, visible and hidden, with a density change, `ScreenUnavailable` before the next document and a host hidden at arrival, left no document without a report or an answer that it should have had.

### 2. The kept slot

No first report held a size of the document before it. Checked visible and hidden, on both dispatchers: a changed value, deep nesting, `BoxWithConstraints`, an effect keyed on the value, and a component with the same content that grew from outer state between the two documents.

### 3. The early return

The only drop that happens with no later measure by `composeHeld` is the open question above. Sizes dropped on arrival were recorded again for a visible host in every case I tried: deep nesting, a slot, `BoxWithConstraints`, a mutable snapshot and a write of a colour only.

### 4. The arrival decision

Finding 1. Also seen: `onPlaced`, `onGloballyPositioned` and a write from a draw block show in the old box. The base does the same, so this change does not add it.

### 5. Frames

`ProbeColorTest` at the head, visible, not behind, not after a rejected one: 4, 3, 3 frames with no colour write and 4, 4, 4 with it. This equals the table in the worker's report. I did not run `485b2bce`, so the other rows are not compared.

### 6. Commits 7 and 8

`return flushPendingOnStart` as the first line of `isConfirmed()` fails `ConfirmedShowContractTest`, "content below is under it", and 16 consumer tests. Removing `written.all(sizes.owns)` fails the same contract test. It fails on the assertion that no draw of the new value has the old height. `HiddenHostDeviceTest` was compiled and not run, so no break of it was tried.

### 7. Texts

Finding 1, finding 4 and the open question. No text says that the Moto G6 was measured. `research.md` and the ADR are otherwise true for what I ran. The sentence about which components are decided one frame later is true in a probe for a slot, `BoxWithConstraints`, a vector painter, an infinite transition, a scroll and a lazy list. I did not check the measured numbers from the Moto G6 and the Galaxy S8.

## The checks of the brief

1. Item brief: the stack, the two repairs, the exact texts and the limits are there. Changed lines, added plus removed, on this branch: 666, 1,000, 1,165 and 440, against limits of 700, 1,200, 1,200 and 500. Nothing out of scope changed that I saw.
2. Callers and readers: covered by points 1 to 4.
3. Proof: each finding above was run. The open question is marked.
4. New tests: breaks on the head with `--tests '*MeasureOnArrival*' --tests '*PendingHost*' --tests '*PendingMeasure*' --tests '*NotMeasured*' --tests '*StateWrites*' :contract-tests:jvmTest --continue`. These failed, exit 1: `isConfirmed()` returns the flag, `release()` back at the top of `follow`, no `awaitSizes()` in `collect`, `EFFECT_TURNS = 1`, writes ignored, the old publish order in `holdAside`, no apply observer, no `sendApplyNotifications()`. These stayed green, exit 0: the five in findings 2 and 3. I did not break each new test one by one.
5. Each commit alone: see below.
6. Rules: one line commit messages with no trailer, owner as author and committer, no `!!`, no `java.util.concurrent`, no `@Suppress`, no line over 120, no comments in tests but the three section markers.
7. Documents: findings 1 and 4.

## Commands

| Command | Where | Exit |
|---|---|---|
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt` | `c811f18`, `1c6a468`, `e662fb3`, `da47771`, `c925b7f`, `615c292`, `dad5d66` | 0 each |
| the same plus `:consumer:compileAndroidDeviceTest` | `0cd9699` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `0cd9699` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `python3 .ai/scripts/check-links.py` | `0cd9699` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `0cd9699` | 0 |

## Noticed, not a finding

- On `Dispatchers.Main.immediate`, commit 5 alone can confirm a hidden document with the old size after an effect grows a component. The head does not in the same probe. This dispatcher resumes a frame wait before the recomposition of that frame. The worker's report notes it. Effects in an Android app are not resumed that way.
- On `Dispatchers.Main.immediate`, with a hidden host and `ScreenUnavailable` in between, the report of the last document is sometimes sent twice with the same sizes.
- The device test and the Moto G6 run are not done.
