# Design D: draw a change that keeps every size sooner (SC-019, app side, #346)

Mode: design. Written against `main` at `411afd4e`, for a `main` that also has T152. Compose sources read: `androidx.compose.ui:ui-android` 1.13.0, `androidx.compose.runtime:runtime-android` 1.13.0, `org.jetbrains.compose.ui:ui-desktop` 1.13.0. `SubcomposeLayout.kt` is the same file in the Android and desktop jars. The design itself ran nothing on a device or with Gradle.

Amended on 2026-12-21 against `main` at `32636dd5`, after the owner's two decisions and two runs on a phone (`.crew/epic-35-probes/RESULT.md`): the decision on arrival now comes after the effects of the measured components have started. Also read for this: `kotlinx-coroutines` 1.11.0 core and swing, and `lifecycle-runtime` 2.11.1. The change touches slice 3 only. Slices 1 and 2 are built from their briefs in `.crew/346/`. Owner decision 3 was settled the same day: two turns.

Two turns: `follow` calls `yield()` twice, one after the other. Below, "the `yield()`" means these two calls together. A break that says "remove the `yield()`" removes both, unless it names the second one.

## Summary

- Today a pending document takes three frames: one to measure, one to decide, one to draw. The draw lands in the third frame (F3).
- The design measures the document when it arrives, between frames. Two `yield()` calls then let the effects of the measured components run. It decides at once when the answer is yes. The first frame after that (F1) draws it.
- Estimated saving in the app: about 29 ms at the median, from 56 to 28 ms between apply and draw. This is arithmetic on old logs, not a run.
- The document is shown when its report is queued, not when it has left (owner, 2026-12-21).
- The app alone cannot pass SC-019. Tick to decode already takes 79 to 103 ms at the median. With this design the app needs about 33 ms from decode to draw, so tick to decode has to come down to about 67 ms.
- The patch design can go on. The sentence it needs is under question 3.

## Question 1: the three waits

### What happens today

F1 is the first frame after the document is applied. I joined the frame times and the event log of `sc019-leg4-fm` (59 updates, revision `683103dd`).

| Step | When | Why |
|---|---|---|
| Apply | 6.8 ms before F1 (median) | The network does not follow the display clock. |
| Compose and measure off screen | F1, 13.7 ms of main thread | `PendingScreen` is composed by the recomposer. |
| Decide | End of F2, 8.4 ms after its start | `MeasureCollector.kt:135` waits for a frame. On Android the code after `withFrameNanos` runs after that frame's layout and draw, because `AndroidUiDispatcher` posts it. |
| Report leaves, state is written | 3.3 ms after the decision | `SessionDocuments.kt:97` waits for the send. |
| Draw | F3 in 53 updates, F4 in 6 | 13.1 ms into that frame. |

Half of the F1 work is booked under "draw" in the frame metrics, because Compose lays out inside `dispatchDraw`. So the off-screen measure costs up to 13.7 ms, not the 6.7 ms of the animation part alone.

### The options

Estimates use the real frame times and the real draw offset of each of the 59 updates. The full 13.7 ms is charged for the off-screen work, which is an upper bound. "Left" means the document is shown after its report left (rule 3b today). "Queued" means it is shown when the report is in the queue.

| Option | Waits removed | Draw lands in | Apply to draw, median ms | Saved |
|---|---|---|---|---|
| Today | none | F3 (53), F4 (6) | 56.2 | |
| Decide as soon as it is measured, left | measure to decision | F2 (10), F3 (49) | 53.3 | 3 |
| Decide as soon as it is measured, queued | measure to decision | F2 (57), F3 (2) | 37.5 | 19 |
| Measure on arrival, left | apply to measure, measure to decision | F1 (5), F2 (54) | 36.6 | 20 |
| Measure on arrival, queued | all three, except the wait for F1 | F1 (59) | 27.7 | 29 |
| Two copies in one frame, queued | measure to decision, decision to draw | F1 (59), in a frame of about 25 ms | 34.2 | 22 |
| New document straight into the live screen | all three | F1 (59) | 20.8 | 35 |

- "Decide as soon as it is measured" gains almost nothing while the report has to leave first. The decision comes 14 ms into F1 and the send needs 3 ms and two thread hops, so it misses F2 in 49 of 59 updates.
- "Measure on arrival, queued" lands in F1 even when the measure runs past the start of F1. The arrival has already asked for a frame, and that frame starts late, when the main thread is free. This is read from `AndroidUiDispatcher`, not run. See "Unproven".
- "Show at once when nothing changed" saves nothing here. The producer marks a `Screen` pending only when a component has no report for its input (`ComponentRecords.pending`). All 60 scored updates of leg 1 asked for exactly one component, the ticker, whose value changes every tick. A `Screen` that asks nothing is not pending and is already shown at once.
- The last row has the best number and is rejected. See "Rejected alternatives".

### The choice

Measure on arrival, let the effects start, and show when the report is queued. The `yield()` took 0.3 to 1.5 ms in a debug build on a Galaxy S8. The table above does not include it.

## Question 2: when the off-screen measure can be skipped

It is not skipped. These inputs can change an app component's size with no change in the document:

- its own state: `remember`, an animation, a scroll or text field state
- app state it reads: a store, a flow, a clock, a feature flag
- late content: an image, or a font that finishes loading
- the device: density, font scale, locale, layout direction, window size, insets
- the app around it: theme, typography or any other composition local, and new `ComponentBindings`
- for a component in a slot, the space and the locals its parent gives the slot

There are two safe cases:

1. The component's input did not change. Then the producer does not mark it `measured = false`, and `ComponentOwners.ownerOf` (`ComponentOwners.kt:53`) reads its size from the live screen. This already works and stays.
2. The node's constraints are fixed in both directions and it has no slots. Then the constraints give the size. The home ticker is not such a node: it measured 312 by 49 px, the size of its text. No spec asks for this case, so it is not built.

## Question 3: the confirm rule and the acknowledgement

- Rule 14 does not change.
- Rule 3f changes in when the consumer decides. What "confirmed" means does not change.
- Rule 13 changes in one timing phrase. What `ScreenApplied` says, its order after the reports and its once-per-`Screen` rule do not change.
- Rule 3b changes in one word group: from "sent their sizes" to "queued their sizes". Slice 1 lands it.

The new text is under "Text to land".

### The sentence the patch design can quote

> The consumer still answers each `Screen` it handles with one `ScreenApplied(revision, shown)`, sent after the reports for that revision, so once the producer reads `shown = true`, the consumer holds exactly that revision, in its confirmed form if it was pending.

Three facts the patch design must also know. All three are true today and stay true.

- After `shown = false` for a document that did not match, the consumer holds that revision as it was sent, with `measured = false` where the producer wrote it (`SessionDocuments.held`).
- After `shown = false` because a problem replaced the `Screen`, the consumer holds nothing (`SessionDocuments.replaceWithProblem`). The wire does not tell these two cases apart. A patch must not be sent after `shown = false` unless its design solves this.
- After a `shown = true` that the producer cannot match, the consumer holds the confirmed form while the producer's `FrameNumbering.lastFrame` still holds the form it sent. A patch must start from the confirmed form.

## Question 4: what can go wrong

| Case | What the design does |
|---|---|
| A wrong size is shown for a frame | Only a yes is taken early. The size must be equal in whole pixels, as today. A no goes the way it goes today. |
| A component writes state while it is composed or measured (`onSizeChanged`, `onTextLayout`) | Its first size may not be its last. The write is seen, and the document waits for the next frame. |
| A component changes its size from a `LaunchedEffect` as soon as it is composed, also by collecting a flow that already has a value | Seen. The effect runs during the `yield()`, its write is seen, and the document waits for the next frame, which measures the new size. The document is not confirmed, and the next one has the right box. |
| A component changes its size after its effect waited for a frame, a delay or a network answer | Not seen. The document is shown, the component changes size inside its old box, and the correction takes a round trip. The owner accepts this (decision 2). |
| The effect hands the work to another coroutine first: `launch { }` inside it, or `collectAsStateWithLifecycle(initialValue)` on a plain `Flow` | Seen with two `yield()` calls, not with one (probe B). Work that is handed on twice is still missed. A `StateFlow` with `collectAsStateWithLifecycle()` is not affected, because its value is read while composing. |
| An effect writes inside its own `Snapshot.withMutableSnapshot` | Not seen. The write observer only hears direct writes. Rare in app code, and it ends as in the row above. |
| The live copy of such a component | It starts its own effect only after the frame that gave it the new value. For that one frame it has its old size in the new box. This is so today, and no size rule can change it. |
| Confirmed twice | A yes disposes the slot in the same call. That cancels the collector, which is still waiting for its first frame. `SessionDocuments.confirm` also checks that the revision is pending and unanswered. |
| Acknowledged too early | `ReportQueue` numbers the acknowledgement after the waiting report and sends from one loop, so the report goes first. The acknowledgement still waits for the draw and one frame. |
| The report fails to send after the show | The send ends the conversation, so the problem screen replaces the document. No `ScreenApplied` leaves. |
| Not confirmed (`shown = false`) | The off-screen tree stays, the last document stays on screen, the report and the acknowledgement go as today. |
| A newer document in the middle | The session takes the next `Screen` only after this one is answered (rule 13). A retry can still bring one. The check after the `yield()` sees that this one is not pending any more. |
| A problem, a retry or `ScreenUnavailable` | The pending flow gives null, and the off-screen tree is disposed. When it comes during the `yield()`, the running `follow` sees it and disposes the slot. After the `yield()` there is no suspension point, so nothing can come between the checks and the show. |
| A missing binding or an unreadable value | Its report runs during the `yield()`, because `rememberPlacedProblems` sends it from a `LaunchedEffect`. So the problem has normally replaced the document before `follow` goes on. |
| The live screen is a frame behind the session | The arrival check compares the document the live screen was composed with to the session's. If they differ, it waits for the frame. |
| The screen closes | The effect that follows the pending flow is cancelled. If it was in the `yield()`, that call throws `CancellationException`, `statesWrittenWhile` removes its observer and `follow` disposes the slot, each in a `finally`. A dispose after the layout is gone does nothing. |
| The app is in the background | At most one document is measured, reported and promoted. It is not drawn, so it is not acknowledged and no next one comes. |
| The first document | Same path. The work starts earlier and is done once, because the next frame takes over the tree already made. Its sizes are usually unknown, so the answer is a no and a report. |
| The off-screen tree of the last pending document is still up | `precompose` does not touch a slot in use. The document is recomposed there in the next frame, as today, and keeps the components' state. |

## 1. Boundaries

- Only `consumer` changes. `core`, `producer`, the wire format and the public API do not.
- `internal/session` owns which document is pending or shown and what is queued. It does not know that a document was measured on arrival.
- `internal/screen` owns the new off-screen host and when the measure starts.
- `internal/measure` owns whether what was measured confirms the document. It does not know about frames or the session.

## 2. Interfaces

All are internal. No version changes. Contract version 1 can still change in place (ADR 0019), and nothing on the wire changes.

`internal/session`:

```kotlin
// SessionDocuments: no longer suspends, and does not clear the queue
fun confirm(revision: Long)

// SessionDocuments, slice 3: publishes the pending document last
fun holdAside(document: PendingDocument)

// ConsumerSession
fun confirmPending(revision: Long)
val shownDocument: AppliedDocument?
```

`internal/screen/PendingMeasure.kt`, new:

```kotlin
/** Holds the pending document for the off-screen tree, and measures it there when it arrives. */
@Stable
internal class PendingMeasure(
    private val isPending: (PendingDocument) -> Boolean,
    private val onConfirmed: (Long) -> Unit,
) {
    val slots = SubcomposeLayoutState()

    /** The document the off-screen tree goes on measuring in frames, or null. */
    val held: PendingDocument?

    /** Takes the latest pending document. [shown] is the document the session shows now. */
    suspend fun follow(next: PendingDocument?, shown: AppliedDocument?)
}
```

`SsrScreen` builds it with `isPending = { document -> session.pendingDocument.value === document }` and `onConfirmed = session::confirmPending`.

`internal/screen/PendingHost.kt`, new:

```kotlin
/** Gives the pending screen a slot of its own, off screen and with no size. */
@Composable
internal fun PendingHost(
    measure: PendingMeasure,
    shown: AppliedDocument?,
    rendering: ScreenRendering,
    modifier: Modifier = Modifier,
)
```

`internal/measure`:

```kotlin
// MeasureCollector: queues the report and returns true when what is measured confirms the document,
// else changes nothing
fun confirmNow(): Boolean

// MeasuredSizes: tells whether [state] is one of the three states this class writes
fun owns(state: Any): Boolean

// StateWrites.kt, new: the distinct states written outside composition while [block] runs, at most [limit]
internal suspend fun statesWrittenWhile(limit: Int, block: suspend () -> Unit): List<Any>
```

## 3. Data flow

1. The session holds the pending document aside, as today.
2. `SsrScreen` follows `session.pendingDocument` with `collect` in one `LaunchedEffect` and calls `PendingMeasure.follow`. This replaces `collectAsState` for the pending document. It runs on the main thread, outside composition and layout.
3. `follow` checks that the live screen shows `session.shownDocument` and that the document is measurable at this density. If not, it goes to step 7.
4. It starts to watch written states. It calls `slots.precompose(...)`, then `premeasure(index = 0, constraints = Constraints())`, then `yield()`. The first two are public and stable. The measure policies record the sizes, as today. The `yield()` runs the effects the components just started, each up to its first suspension. Then it stops watching.
5. It makes the checks of "After the `yield()`", in that order. The last one is `confirmNow()`.
6. Yes: the report is queued, the session promotes the document in the same call, and the slot is disposed. The next frame draws the document. `HandledEffect` acknowledges it one frame later, as today.
7. No: `held` is set. The next frame's layout calls `subcompose` for the same slot. Compose hands over the tree made in step 4, so nothing is composed twice. The collector waits for that one frame and decides after its layout. That is one frame earlier than today, and it still sees a second pass of a component that settles late.

When step 4 throws, the exception reaches the recomposer's effect scope and the app fails, as it does today when a component throws while composing.

### After the `yield()`

`follow` checks these in this order. The first one that fails decides.

| Check | When it fails |
|---|---|
| 1. The document is still pending: `isPending(next)` | Dispose the slot, set `held` to null and return. Report nothing and confirm nothing. `collect` then hands over the newest value. |
| 2. The slot is still ours: `placeablesCount > 0` on the handle | Go to step 7. |
| 3. The live screen still shows `shown` | Go to step 7. |
| 4. No component reported a problem | Go to step 7. |
| 5. No state but our three was written | Go to step 7. |
| 6. `confirmNow()` is true | Go to step 7. |

- Check 1 comes first because every other answer is about a document that may be gone. Check 6 comes last because a yes queues the report.
- `shown` is still the right document after the `yield()`. Only `replace` and `confirm` change what the session shows, and both clear the pending document, so check 1 fails then.
- Check 3 uses the same function as step 3. It can only fail there if the live screen was recomposed during the `yield()`, so only step 3 has a test with a break.
- Check 4 fails only when the report of the problem did not clear the pending document.
- There is no suspension point from the end of the `yield()` to the show.

### The shape of `follow`

The names of private things may differ. The order may not.

```kotlin
suspend fun follow(next: PendingDocument?, shown: AppliedDocument?) {
    waiting?.dispose()
    waiting = null
    document = next
    if (next == null || !canMeasure(next = next, shown = shown)) {
        held = next
        return
    }
    var arrival: PrecomposedSlotHandle? = null
    var waits = false
    try {
        val written = statesWrittenWhile(limit = OWN_STATES + 1) {
            val slot = slots.precompose(slotId = PENDING_SLOT, content = content)
            arrival = slot
            if (slot.placeablesCount > 0) {
                slot.premeasure(index = 0, constraints = Constraints())
                repeat(times = EFFECT_TURNS) { yield() }
            }
        }
        if (isPending(next)) {
            waits = !confirms(slot = arrival, shown = shown, written = written)
            if (!waits) onConfirmed(next.revision)
        }
    } finally {
        if (!waits) arrival?.dispose()
    }
    held = if (waits) next else null
    waiting = if (waits) arrival else null
}
```

`document` is the state the content lambda reads. `held` is the state the layout reads. `confirms` is checks 2 to 6. `waiting` is a slot that no frame has taken over yet. Disposing it after a frame took it over does nothing (`disposePrecomposedSlot`).

### When something changes during the `yield()`

| What happens | Who sees it | Who disposes the slot |
|---|---|---|
| A problem, a retry, `ScreenUnavailable` or the end of the connection clears the pending document | The running `follow`, with check 1. `collect` then calls `follow(null)`. | The running `follow` |
| Another pending document, after a retry | The running `follow`, with check 1. `collect` then calls `follow` with the newest one only. | The running `follow`. The new document gets a new tree. |
| The screen closes, or `SsrScreen` gets another session | The `yield()` throws `CancellationException` | The running `follow`, in `finally`. If the layout is already gone, it disposed its slots itself. |

`SsrScreen` uses `collect`, not `collectLatest`:

- `follow` suspends for one turn of the dispatcher, so there is no long work to cancel. A `StateFlow` keeps the newest value meanwhile, so nothing is lost.
- `collectLatest` does not make check 1 needless. The `yield()` is already in the queue when the value changes, so `follow` goes on before the collector can cancel it.
- With `collect` one `follow` ends before the next begins, so one call owns the slot and the observer.

### Watching the written states

- `statesWrittenWhile` registers the observer, runs the block in `try` and removes the observer in `finally`. It reads the list only after that. A cancelled `yield()` leaves through the same `finally`, so the function itself always removes the observer, on the main thread.
- Compose calls the observer while it holds its snapshot lock, and removing it takes the same lock. So a write from another thread is safe with a plain list, and none is added after the removal. The observer only stores. It must not call our own code.
- Compare states with `===`. Never use `equals` or a hash of an app's state.
- Other coroutines and threads can write during the window. That can only cost a wait for the next frame. A write can only add to the list, and a longer list can only turn a yes into step 7, which is the way every document goes today. It never turns a no into a yes. The sizes that `confirmNow()` reads are written on the main thread only.

### Can a frame or a layout run during the `yield()`?

This is settled by reading, and the phone run agrees (0 frames in 25 runs).

- Android: no. `follow` runs from the queue of `AndroidUiDispatcher`. `performTrampolineDispatch` runs that queue until it is empty before it returns or starts the frame callbacks. The effects are in the queue before the `yield()`, so they run first, then `follow`, in the same call. No frame, layout, touch event or message of the main thread comes in between.
- That holds only while `follow` stays on the dispatcher of the `LaunchedEffect`. It must not use `withContext`.
- The desktop scene of the tests: no frame. `ImageComposeScene.render` empties the same kind of queue before it recomposes or lays out (`FrameRecomposer.performFrameDispatch`). A pointer event sent to the scene can lay it out first. No test here sends one during an arrival.
- If an app brings its own recomposer and a frame does come in between, the result is still right. The window is still open, the checks read the values of that moment, and the slot is only taken over by a layout when `held` is set. A frame can add writes or make check 3 fail, and both mean step 7.

### Which dispatcher the tests need

The `LaunchedEffect` that follows the flow and the effects of the components use the dispatcher of the scene. Android, a Compose desktop window and `createComposeRule` of `junit4.v2` post each start and each resume. `runSsrScreen` uses `Dispatchers.Main.immediate`, which does not. Three things follow, all by reading:

- `runSsrScreen` gets a parameter `context: CoroutineContext = Dispatchers.Main.immediate`, for both `runBlocking` and the scene. Every test of `MeasureOnArrivalTest` passes `Dispatchers.Main`, except test 16. That one posts, as Android does.
- With `Dispatchers.Main`, removing the `yield()` makes tests 12 and 13 fail in a way that does not depend on luck. The effect is posted, `follow` decides before it runs, and `ScreenApplied(revision = 2, shown = true)` is sent where the test expects `shown = false`. This is `jvmTest`. No device is needed.
- With the immediate one those tests would prove little. Called from the flow, `follow` runs inside the event loop of unconfined coroutines, which queues the effects it starts, so the `yield()` matters there too. Called from anywhere else, the effects run inside `precompose`, and the test would pass without the `yield()`. In step 7 the collector can also go on inside the frame before its layout, and decide on the first size.

The immediate dispatcher also shows a real fault. There `follow` runs inside `pending.update { document }` in `SessionDocuments.holdAside`, before `clearReports()` and `handledFrames.expect(...)`. The confirm would be refused and the report thrown away, and the session would wait for ever. So `holdAside` must publish the pending document as its last step. Test 16 holds that.

### Details the worker must not get wrong

- `precompose` and `subcompose` must get the same lambda object, or Compose composes the content again. `PendingMeasure` keeps one content lambda that reads the document from a state.
- Write that state before the window opens. Inside it, our own write would count as a foreign one.
- Each arrival needs a new tree. Dispose a slot that no frame took over before you call `precompose`. Otherwise Compose can keep the old content, and `confirmNow()` would answer for the old document.
- `placeablesCount == 0` after `precompose` means the slot is in use, the layout is detached or the document is unreadable. Skip the `yield()` and go to step 7.
- `SubcomposeLayout` throws when its parent asks for an intrinsic size. `PendingHost` wraps it in a `Layout` whose policy answers 0 to all four intrinsic queries.
- `Snapshot.registerGlobalWriteObserver` does not see writes made inside a composition, which is what we want. It sees writes in effects and in measure, on every thread.
- `statesWrittenWhile` stops storing at `limit`. With three own states, a limit of 4 is enough to know the answer. The three are those of the off-screen `MeasuredSizes`, not of the live one.
- Our own effects start during the `yield()` too. `collector.collect` has then queued its first flush and waits for a frame when `confirmNow()` runs. So `confirmNow()` queues the same ids itself, which is safe to do twice, and does not count on `collect` having started. On a no it changes nothing.
- `confirmNow()` does not mark the collector as decided. The slot is disposed in the same call, and that cancels `collect` before its frame comes.
- Effects of the app's components now run off screen before the show. They do today too ([consumer-api.md](../../specs/001-consumer-catalog-bridge/contracts/consumer-api.md) says so).

## 4. Constraints

| Constraint | Number or check | Trade-off |
|---|---|---|
| Latency | Apply to draw falls by at least one frame (16.7 ms) at the median on the Moto G6. The `yield()` adds the first part of the started effects, 0.3 to 1.5 ms in a debug build on a Galaxy S8 | One more node per screen, and a new way into layout |
| First screen | Not slower: slice 4, check 4 | None expected |
| Main thread | Same work as today, effects included, moved from inside F1 to before it. For 500 panels the longest frame was 1,013 ms (P63), and this design does not shorten it | No cap on the number of components. A cap would add a second rule and save no work |
| Memory | At most one off-screen tree, as today. At most 4 stored writes per document | |
| Threads | Main thread only (ADR 0040). The write observer can be called from any thread, under Compose's snapshot lock | |

The largest input is a first screen or a device change with 10,000 app components, all to measure. Step 4 then walks what F1 walks today, and the `yield()` runs the first part of 10,000 effects if each component has one. They run today too, right after F1. `isConfirmed` stops at the first component that does not match.

## 5. Invariants

| Invariant | Enforced by |
|---|---|
| A pending document is shown only when every component measures exactly its box, also after the effects it started have run up to their first suspension | Slice 3, tests 2, 3, 12 and 13 |
| A document that is not pending any more is never confirmed | Slice 3, test 14, and the check in `SessionDocuments.confirm` |
| The report for a revision leaves before its `ScreenApplied` | Slice 1, tests 1 and 2 |
| A document is confirmed at most once, with its report | Slice 3, tests 5 and 6 |
| An off-screen component is composed once per document, also when the answer is no | Slice 3, test 4 |
| At most one off-screen tree is alive, and none after a confirm, a problem or a close | Slice 3, tests 6, 7, 14 and 15 |
| `SsrScreen` still answers intrinsic queries | Slice 2, test 2 |

## 6. Risks

- Arrival while the app scrolls or animates takes up to about 15 ms between two frames and can drop one. Today the same work drops the frame it runs in.
- A component with a lazy list, a scroll or a text field writes state while it is measured. It never takes the short path. It is as fast as today, not faster. The same now holds for a component whose effect writes state at once, also when that write does not change its size.
- A slow frame before the draw can show on the display one refresh later than the draw stamp says. The same is true today.

### Unproven

| Fact | Settled by | Who waits |
|---|---|---|
| Work handed to another coroutine by an effect is not seen after one `yield()`, and is seen after two | Probe B, green on 2026-12-21 on Android 9 | Settled: two turns |
| With a real document no state but our three is written during the window, so an ordinary update takes the short path | Slice 3, test 1, on the desktop. Slice 4, check 2, on the phone | Nothing. If it is wrong, the update is as fast as in step 7 |
| On `Dispatchers.Main` the tests of the `yield()` are red without it | The red run of tests 12 and 13 | Slice 3 |
| The slot component of the contract test settles within a few documents | The contract test of slice 3 | Slice 3. If it does not settle, stop and ask, because that would be the known fault of #474 |
| The draw lands in F1 on the phone also when the measure runs past the start of F1 | Slice 4, check 2 | Closing SC-019's app part |
| The off-screen work costs at most 13.7 ms outside a frame, and T150 and T152 did not change the draw offset | Slice 4, check 3 | Nothing |

Settled by runs on 2026-12-21, on the desktop and on Android 9: `precompose` and `premeasure` outside a frame compose, run effects and measure at once, and the next layout takes the tree over without composing again (probe A). On Android 9: one `yield()` runs the bodies of the started effects up to their first suspension, with no frame in between, and their direct writes are seen.

### Probe B

Throwaway. Copy `.crew/epic-35-probes/ArrivalEffectDeviceProbe.kt` and change four things:

- Add `Launched` at the end of `enum class Case`.
- Add `Case.Launched -> launch { grown.value = true }` to the `when` in `contentOf`, with `import kotlinx.coroutines.launch`.
- Add `"Launched arrival=[20] seen=false frames=0 end=30"` at the end of the expected list.
- For the second run, call `yield()` twice in `Follower`, and expect `seen=true` in that one line.

Command: the one in `.crew/epic-35-probes/run-d-effect-device.sh`. Both runs green means yes: one turn misses such work and two turns see it, still with 0 frames. Any other line means no. `collectAsStateWithLifecycle` does the same kind of `launch` inside its effect (`repeatOnLifecycle`), so it needs no case of its own.

### Probe A

It ran on 2026-12-21 on the desktop and on Android 9, and the answer was yes on both.

Throwaway file `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/ArrivalMeasureProbe.kt`:

```kotlin
package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeLayoutState
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import kotlin.test.Test

private const val SLOT = "pending"

class ArrivalMeasureProbe {
    @Test
    fun probe() = withDesktopScene { scene ->
        val slots = SubcomposeLayoutState()
        val held = mutableStateOf(value = false)
        val grown = mutableStateOf(value = false)
        var composed = 0
        var effects = 0
        val widths = mutableListOf<Int>()
        val content: @Composable () -> Unit = {
            Layout(
                content = {
                    DisposableEffect(Unit) {
                        effects++
                        onDispose {}
                    }
                    composed++
                    Box(modifier = Modifier.size(size = if (grown.value) 30.dp else 20.dp))
                },
            ) { measurables, _ ->
                widths += measurables.map { it.measure(constraints = Constraints()).width }
                layout(width = 0, height = 0) {}
            }
        }
        scene.setContent {
            SubcomposeLayout(state = slots) {
                if (held.value) subcompose(slotId = SLOT, content = content).forEach { it.measure(Constraints()) }
                layout(width = 0, height = 0) {}
            }
        }
        scene.render().close()

        val slot = slots.precompose(slotId = SLOT, content = content)
        slot.premeasure(index = 0, constraints = Constraints())
        println("arrival composed=$composed effects=$effects widths=$widths")

        held.value = true
        scene.render().close()
        println("adopted composed=$composed effects=$effects widths=$widths")

        grown.value = true
        repeat(times = 2) { scene.render().close() }
        println("grown composed=$composed effects=$effects widths=$widths")
    }
}
```

Command: `./gradlew --no-daemon :consumer:jvmTest --tests "*ArrivalMeasureProbe" -i`

- Yes: `arrival composed=1 effects=1 widths=[20]`, then `adopted` with the same three values, then `grown composed=2 effects=1` with `widths` ending in 30.
- No: any other result.

On the phone, copy the class to `consumer/src/androidDeviceTest`, set the content with `createComposeRule`, run the `precompose` block in `runOnUiThread`, and replace each `render()` with `waitForIdle()`. Run `ANDROID_SERIAL=<serial> ./gradlew :consumer:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=dev.tonholo.ssrcompose.consumer.ArrivalMeasureProbe`. The same values mean yes. Widths are in pixels, so 20 dp is 60 on the Moto G6.

If the probe says no, drop slices 2 and 3 and build "decide as soon as it is measured, queued": the off-screen measure policy completes a `CompletableDeferred`, as `completingOnDraw` does, and the collector waits for it instead of a frame. It needs slice 1, lands in F2 and saves about 19 ms. It needs a short design update first.

## 7. Rejected alternatives

- Put the new document straight into the live screen and measure it there. It is the fastest, about 7 ms better than the choice. But when a size differs, the live components already hold the new values, their effects have run, and the old document cannot be brought back unchanged. FR-076 says the app keeps showing the last one. It would need a change to the spec.
- Compose the off-screen copy and the live screen in one frame, with the live screen inside a `SubcomposeLayout`. It lands in F1 too, but in a frame of about 25 ms, about 7 ms later than the choice. It also moves the whole live screen's composition into layout, which SC-017 already struggles with.
- Decide in the layout phase. The write from layout is seen in the next frame, so it is the same as "decide as soon as it is measured".
- Keep the off-screen copy alive between updates, to recompose instead of compose. It runs the app's effects and animations twice all the time and doubles the components in memory.
- Keep today's rule. Three frames for a document that is known to be right after the first.
- Decide on arrival without the `yield()`. It saves about 1 ms, and shows a component in its old box when its first effect changes its size. The owner turned it down.
- Follow the flow with `collectLatest` in place of check 1. The cancel comes after `follow` has already gone on.

## Owner decisions

### 1. Show the document when its report is queued, not when it has left

Decided by the owner on 2026-12-21: option B, "queued". The draw lands in F1. FR-076 keeps its words, and ADR 0039 records that "reported" means the report is queued ahead of the acknowledgement. If the connection dies in between, the user sees a correct document for a moment and then the problem screen. Option A, "left", would have saved about 20 ms instead of 29. Slice 1 builds it.

### 2. Decide on arrival

Decided by the owner on 2026-12-21: decide on arrival, after the effects the component just started have run. The accepted cost: only a component that waits for a frame or longer before it changes its size shows in its old box for one round trip, and that already happens today.

### 3. Two turns for the effects

Decided by the owner on 2026-12-21: two `yield()` calls, because that shows fewer components in an old box. One call misses a component whose effect hands the work to another coroutine first, without waiting for a frame. The common case is `collectAsStateWithLifecycle(initialValue)` on a plain `Flow` that has a value at once. Probe B showed it on a Galaxy S8 (Android 9): missed 5 of 5 times with one call, seen 5 of 5 times with two, with no frame in between. Two calls took 1.2 to 1.8 ms in a debug build, one call 0.4 to 0.7 ms. Work that is handed on twice is still missed.

It adds one test, number 17, and one constant, `EFFECT_TURNS = 2`.

## 8. Slices

Order: probe A, 1, 2, 3, 4. Slice 1 does not depend on the probe or on the others.

### Slice 1: show when the report is queued

Needs owner decision 1, option B. Alone it saves no frame in most updates. It may help the 6 of 59 that draw in F4 today.

Files to change in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`:

- `internal/session/SessionDocuments.kt`: `confirm` no longer suspends, does not wait and does not call `clearReports`. Remove `pendingQueueMark`. In `sendReports`, `isPending` becomes `{ revision -> handledFrames.unansweredRevision == revision }`, so the report of a document just promoted is not spaced by 50 ms. The limit of 20 per second stays.
- `internal/session/ConsumerSession.kt`: `confirmPending` no longer suspends.
- `internal/session/ReportQueue.kt` and `QueueProgress.kt`: `awaitSent` and `awaitSettled` lose `since` and their result. Remove what only served the result.
- `SsrScreen.kt`: `ScreenReports.onConfirmed` becomes `(Long) -> Unit`.

Tests first, in `ConsumerSessionConfirmedShowTest`:

1. `given a pending document whose report is still being sent, when confirmed, then it is shown at once`. Break: wait for the send in `confirm`.
2. `given a confirmed document shown before its report left, when handled as shown, then the report is sent before ScreenApplied`. Break: call `clearReports` in `confirm`. The report is missing.
3. `given a confirmed document whose report fails to send, when the send throws, then ConnectionEnded replaces it and no ScreenApplied is sent`. Break: send the acknowledgement before the waiting report in `sendPaced`.
4. `given a report sent less than 50 ms ago, when a document is confirmed, then its report is sent without waiting`. Break: keep the old `isPending`.

Goes stale: the tests in `ConsumerSessionConfirmedShowTest` and `ConsumerSessionPreparedConfirmationTest` that hold the send and expect no show (lines 34, 97, 159, 213, 246 and 269, 301, 328, 358). Each becomes its new-rule counterpart or goes, and the pull request lists which. Also the three result tests of `ReportQueueTest` (309, 327, 360), the KDoc of `confirm` and `confirmPending`, `measurements.md:883`, and all documents under "Text to land".

### Slice 2: the pending screen gets its own slot

Depends on probe A. No change in behaviour or timing.

Files:

- `internal/screen/PendingHost.kt` and `internal/screen/PendingMeasure.kt`, new. In this slice `follow` only sets `held`, and `PendingMeasure` has no `onConfirmed` yet. The slot's content is today's `PendingScreen`.
- `SsrScreen.kt`: `SsrScreen` follows the pending flow into a remembered `PendingMeasure` and passes `pending = measure.held`. `ScreenContent` gets a last parameter with a default, `offScreen: @Composable (AppliedDocument?, ScreenRendering) -> Unit`. The default draws `PendingScreen` in place, as today, so the tests that call `ScreenContent` without a real layout (`PendingOwnershipTest`, `PendingScreenWalkTest`, `MeasuringDocumentTest`, `MeasuredTreeTest`) do not change. `SsrScreen` passes `PendingHost`, which is composed also while nothing is pending.

Tests first, in a new `jvmTest` class `PendingHostTest`, with a desktop scene:

1. `given a pending document in the host, when a frame is drawn, then its component is measured under the document's constraints and is not on screen`. Break: do not call `subcompose` while `held` is set.
2. `given a host inside a row sized by intrinsics, when it is laid out, then it answers zero and does not throw`. Break: drop the wrapping `Layout`.
3. `given a held document, when it is no longer held, then its components are disposed`. Break: call `subcompose` always.
4. `given a held document, when a second one replaces it, then a component in both keeps its state`. Break: use the revision as the slot id.

The existing `SsrScreen` tests in `jvmTest` and `androidDeviceTest` must pass unchanged. Goes stale: nothing public.

### Slice 3: measure on arrival

Depends on slices 1 and 2. Probe A and owner decision 2 are done.

Files in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`:

- `internal/screen/PendingMeasure.kt`: `suspend fun follow(next: PendingDocument?, shown: AppliedDocument?)` does steps 3 to 7 of the data flow. The constructor gets `isPending` and `onConfirmed`.
- `SsrScreen.kt`: the `LaunchedEffect` collects `session.pendingDocument` with `collect` and calls `measure.follow(next = next, shown = session.shownDocument)`. It builds `PendingMeasure` as under "Interfaces".
- `internal/screen/PendingScreen.kt`: gives its collector and its `PlacedProblems` to the host in a `SideEffect`, through a parameter with an empty default.
- `internal/screen/PendingHost.kt`: tells `PendingMeasure` which shown document it was composed with, in a `SideEffect`. Its content reads `document`, and its layout reads `held`.
- `internal/measure/MeasureCollector.kt`: `fun confirmNow(): Boolean`. `flushOnNextFrame` is split into the wait and the flush, so both paths share the flush.
- `internal/measure/StateWrites.kt`, new: `internal suspend fun statesWrittenWhile(limit: Int, block: suspend () -> Unit): List<Any>`.
- `internal/measure/MeasuredSizes.kt`, `LiveSlotSpaces.kt` and `LiveSlotLocals.kt`: `fun owns(state: Any): Boolean`.
- `internal/session/ConsumerSession.kt`: `val shownDocument: AppliedDocument?`.
- `internal/session/SessionDocuments.kt`: `holdAside` publishes the pending document last, after `clearReports()` and `handledFrames.expect(...)`.

Test support: `runSsrScreen` in `consumer/src/jvmTest/.../testing/DesktopSsrScreen.kt` gets `context: CoroutineContext = Dispatchers.Main.immediate`.

Order of commits: `holdAside` with test 16, `statesWrittenWhile` with its unit tests, the arrival with the other tests and the texts, the contract test.

#### Tests in `MeasureOnArrivalTest`

New `jvmTest` class. Use `runSsrScreen` with `FakeConnection`, so the real session takes part. Pass `Dispatchers.Main`, except in test 16. To wait without a frame, `delay` until the connection holds the message, and do not call `render()`. Test 1 fails while nothing is built. For the others show the break.

1. `given a shown screen, when a pending document changes a value and no size, then it is shown before any frame is drawn`. Assert that `ComponentMeasured` was sent with no `render()` in between and that the next single frame draws the new value. Break: always set `held`.
2. `given a pending document one pixel wider than its component, when it arrives, then it is not shown`. Assert that the old document stays and `ScreenApplied` says `shown = false`. Break: return true from `confirmNow` without the size check.
3. `given a component that writes state when measured, when only its first size fits, then it is not shown`. Break: ignore the written states.
4. `given a document not confirmed on arrival, when the next frame is drawn, then its component composed once`. Break: dispose the slot on a no.
5. `given a document confirmed on arrival, when frames are drawn, then one report and one ScreenApplied are sent for it`. Break: return true from `confirmNow` without the flush. No report is sent.
6. `given a document confirmed on arrival, when it is shown, then no off-screen component is left`. Break: do not dispose the slot.
7. `given a held document, when the screen closes, then its components are disposed and nothing is sent`. Break: keep the slot outside the composition.
10. `given a changed component inside a slot of an unchanged parent, when no size changes, then it is shown on arrival`. Break: leave the slot states out of `owns`.
11. `given a first document, when it arrives, then nothing is drawn before a document is confirmed or sent not pending`. Break: promote without the check.
12. `given a component that grows from an effect, when its first size fits the box, then the old screen stays`. See below. Break: remove the `yield()`.
13. `given a component that collects a flow with a value, when its first size fits the box, then the old screen stays`. The same screens. The binding uses `flowOf(GROWN_DP).collectAsState(initial = FIRST_DP)`. Break: remove the `yield()`.
16. `given a scene that resumes at once, when a matching document arrives, then its report is sent and it is shown`. Uses the default `Dispatchers.Main.immediate`. Break: publish the pending document first in `holdAside`. No report is sent and the document is never shown.
17. `given a component that grows from a coroutine its effect launched, when its first size fits the box, then the old screen stays`. The same screens as test 12, with `launch { }` inside the `LaunchedEffect`. Break: remove the second `yield()`. Shorten the name if detekt asks for it.

Tests 12 and 13 in steps:

- Revision 1 is shown and has only a text. Revision 2 is pending, with a new text and a card whose box is 40 dp high, `measured = false`. The card's binding starts at 40 dp. In test 12 its `LaunchedEffect` sets 60 dp.
- Assert that the old text is still drawn, that the only `ScreenApplied` for revision 2 says `shown = false`, and that the report for revision 2 has 60 dp.
- Send revision 3, not pending, with a card box of 60 dp and a text at y = 60 dp. Draw frames until its `ScreenApplied`, then two more.
- Assert that the drawn card is 60 dp high and the text starts right below it.
- Do not assert the card's height in the first frame of revision 3. The live card starts its own effect only after that frame.
- Without the `yield()` the first group of assertions fails: revision 2 is acknowledged with `shown = true`, and its report has 40 dp.

#### Tests in `PendingMeasureTest`

New `jvmTest` class. It composes `PendingHost` in a desktop scene on `Dispatchers.Main` and calls `follow` itself, with its own `isPending` and `onConfirmed`. Keep the test's flags in plain variables. A flag in Compose state would be seen as a foreign write and hide the check under test.

8. `given a component with an unreadable value, when its box matches, then the document is not confirmed`. The binding reads a missing value and has a fixed size that fits, and `isPending` stays true. Break: skip the problem check. This was a test of the whole screen before. There the report of the problem now clears the pending document during the `yield()`, so check 1 would hide the break.
9. `given a live screen one frame behind the session, when a pending document arrives, then it waits for the frame`. Break: drop the comparison in step 3.
14. `given a document replaced while its effects run, when follow goes on, then it is not confirmed`. The component's `LaunchedEffect` makes `isPending` answer false. Assert that `onConfirmed` was not called, nothing was reported, `held` is null and the component is disposed. Break: drop check 1.
15. `given a screen closed while the effects run, when follow is cancelled, then nothing is left`. The component's `LaunchedEffect` cancels the job that runs `follow`. Assert that the component is disposed while the scene is still open, `onConfirmed` was not called and nothing was reported. Break: dispose the slot after the `try` instead of in `finally`.

Test 15 cannot see the write observer, because nothing public shows it. The reviewer checks its `finally` by reading.

#### Unit tests for `statesWrittenWhile`

- A write in the block is returned. Break: register the observer after the block.
- A write by another coroutine while the block is suspended is returned. Break: remove the observer before the block goes on.
- A write inside a mutable snapshot is not returned.
- No more than `limit` states are kept. Break: drop the limit.

#### The contract test

The owner was promised one test with a component that holds server content in a slot, through the real producer.

- Where: module `contract-tests`, `jvmTest`, class `ConfirmedShowContractTest`. That class already covers what a shown document may hold. `FirstScreenContractTest` covers first screens only.
- Name: `given a slot component that grows from an effect, when its value changes, then the content below is under it`.
- What is new there: today this module drives `ConsumerSession` by hand, and no test in it draws. This test needs `SsrScreen` in an `ImageComposeScene`. Add `internal fun <T> runProducerScreen(producer, bindings, serverSide, block)` in a new file `ProducerScreen.kt` next to `ContractSupport.kt`: `runBlocking(context = Dispatchers.Main)`, `InMemoryConnection.pair()`, `producer.serve` launched on `Dispatchers.Default`, and the scene on the same context. `runSsrScreen` cannot be used, because it lives in the tests of `consumer`. By reading, the build file already has all it needs: the Compose UI, Swing and Skiko dependencies.
- `RecordingConnection` gets `val screens: List<ProducerMessage.Screen>` and `val applied: List<ConsumerMessage.ScreenApplied>`. `Exchange` stays as it is.
- Server: a `Column` with the component `Panel`, which has a value `tick` and a slot with a server text, and a server text `Footer` below it.
- App: `Panel` draws the slot, and under it a `Spacer` whose height is remembered, starts at 0 dp, and is set to 20 dp from `LaunchedEffect(tick)` when `tick` is not the first one.
- Act: draw frames until the first screen is shown, change `tick`, and draw frames until the last screen sent is acknowledged with `shown = true` and holds the new `tick`. Use a limit of 5 seconds.
- Assert that no `Screen` with the new `tick` that was acknowledged with `shown = true` has a `Panel` box of the first height.
- Assert that in the last one `Panel` is 20 dp higher than at the start and `Footer` starts where `Panel` ends.
- Assert the same two on the drawn screen, from the semantics bounds of a test tag on `Panel` and of the text of `Footer`.
- Do not assert how many documents it took.
- Break: remove the `yield()`. The producer keeps the last size and slot space of a component when only its value changes, so the first document for the new `tick` fits the first size, and it is acknowledged with `shown = true`. The first assertion fails.
- If it does not settle in 5 seconds without the break, stop and ask. Do not turn on `LocalStateLedMeasurements` for it.

#### What goes stale

The existing contract tests pass as they are. The KDoc of `PendingScreen` and `MeasureCollector.collect`, the KDoc of `holdAside`, and all documents that "Text to land" lists for this slice.

### Slice 4: measure on the Moto G6

QA work, no product code. See question 5.

## Question 5: how the result is measured

Reuse `.crew/372-sc017-sc019/patches/03-consumer-sc017-sc019-sc020.patch`, its scripts and the `home-1000` legs over real Wi-Fi. The patch was made for `683103dd`, so it has to be moved to the new base. Both sides are built from a `main` that has T152: the commit before slice 1, and the head of slice 3.

| Point | Where | In the patch today |
|---|---|---|
| Decode start and end | `ConsumerSession.receive` | yes |
| Apply | `ConsumerSession.onScreen` | yes |
| Off-screen measure start and end | around `precompose` and `premeasure` in `PendingMeasure.follow`; on the base, in the policy of `MeasuringDocument` | new |
| Component measured | `measuredComponentPolicy`, for the off-screen sizes | new. Today's `measured` event is written when the collector decides, not when the measure runs |
| Decision, with the path: on arrival or in a frame | `confirmNow` and `collect` | decision yes, path new |
| State written | `SessionDocuments.confirm` | yes |
| First draw | `HandledEffect`, `completingOnDraw` | yes |
| Report sent, acknowledgement sent | `SessionDocuments.sendReports` | acknowledgement yes, report new |
| Frame start | the vsync column of the frame recorder (`frameMetrics true`) | yes |

Run base, head, head, base, 60 seconds each after 5 seconds of warmup, all with the frame recorder. The landing frame is the number of vsyncs from apply to the draw.

1. Every scored update is shown from one document, with no `shown = false`.
2. Landing frame: F3 on the base. F1 on the head in at least 90% of the updates.
3. Apply to draw, median: about 56 ms on the base. The head is at least 16.7 ms lower, or slice 3 has failed. The estimate is about 29 ms lower.
4. First screen, from the first apply to the first draw, on `home-1000` and `rows-1000`, five cold starts a side: the head's median is not above the base's highest run.
5. Tick to draw, median, against SC-019's 100 ms. Report it with tick to decode next to it. This design alone is not expected to pass it.

## 9. Validation checklist

1. No file outside `consumer`, the tests of `contract-tests` and the named documents changed, and no public signature changed.
2. `SessionDocuments.confirm` does not suspend, checks pending and unanswered, and does not clear the queue. `holdAside` publishes the pending document last.
3. The report for a revision is queued before `confirm` runs, on both paths.
4. `follow` is called only from the one `LaunchedEffect` that collects the pending flow with `collect`, never from composition, layout or draw. It has no `withContext`.
5. `precompose` and `subcompose` get the same content object and the same constant slot id. The document state is written before the window opens.
6. Only a yes is taken on arrival. A no keeps the tree and leaves the decision to the collector.
7. The `yield()` is inside the window, after `premeasure`. The checks after it are in the order of the table, `isPending` first and `confirmNow()` last, with no suspension point from there to the show.
8. The pending check, the problem check, the written-state check and the shown-document check are all there, each with its failing break.
9. The host answers intrinsic queries and is composed before the first document arrives.
10. The slot is disposed after a yes, a null, a close, a replaced document and a cancelled `yield()`. No arrival reuses a tree that no frame took over.
11. `statesWrittenWhile` removes the observer in `finally`, reads the list only after that, compares with `===`, and its observer only stores.
12. Tests 12, 13 and 17 run on `Dispatchers.Main`. Tests 12 and 13 have a red run without the `yield()`, and test 17 one without the second call.
13. The contract test draws `SsrScreen` against the real producer, and has a red run without the `yield()`.
14. The contract texts below landed word for word.
15. The phone report has the five checks of question 5.

## Text to land

Slice 1 lands everything about the queue: rule 3b, the first bullet of rule 3f, `consumer-api.md`, R20 invariant 8, invariant 5 of "One frame in flight", and the queue half of ADR 0039, of the paragraph above rule 1 and of `SKILL.md`. Its exact words are in `346/brief-part-1.md`.

Slice 3 lands the edits below, on top of those texts, in the same commit as the code. They already say two turns.

### `specs/001-consumer-catalog-bridge/contracts/messages.md`, "Rules", the paragraph above rule 1

Replace `Rules 3b and 3f changed on 2026-12-21 for SC-019: a confirmed document is shown once its report is queued, not once it has left.` with:

> Rules 3b, 3f and 13 changed on 2026-12-21 for SC-019 ([research.md](../research.md#measuring-a-pending-document-when-it-arrives-346)): a confirmed document is shown once its report is queued, not once it has left, and the consumer may measure and decide when the document arrives, after the effects of the measured components have started.

The sentence after it stays.

### Same file, rule 3f, first paragraph, last sentence

Replace `The consumer decides once per pending document, at the start of the frame after the one that measured it; a measurement that arrives after `ScreenApplied` with `shown = false` was sent does not show that document.` with:

> The consumer decides once per pending document. It may measure the document as soon as it arrives, without waiting for a frame. It then lets the effects those app components started run, each up to its first wait. It shows the document at once when the measurement confirms it, no app component reported a problem, and the consumer saw no app component write Compose state since the measurement began. In every other case it decides one frame later, from what that frame measured. A measurement that arrives after `ScreenApplied` with `shown = false` was sent does not show that document.

### Same file, rule 13, second bullet, first sentence

Replace `It is done with a pending `Screen` it does not show at the start of the frame after the one that measured it, once the `ComponentMeasured` for that revision, if there is one, is sent.` with:

> It is done with a pending `Screen` it does not show one frame after it first measured it, once the `ComponentMeasured` for that revision, if there is one, is sent.

### `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`, "Decision", a new paragraph after the one slice 1 added

> The device also decides sooner. It may measure a pending document as soon as it arrives, between two frames. It lets the effects of the measured components run up to their first wait, and shows the document at once when the measurement confirms it and no component was seen writing Compose state meanwhile. Before, it decided one frame after the measure. The cost: a component that changes its size later than that, for example after a frame, a delay or a network answer, shows in its old box for one round trip ([#474](https://github.com/dev-tonholo/ssr-compose/issues/474)).

The status line stays as slice 1 wrote it.

### `specs/001-consumer-catalog-bridge/research.md`, "One frame in flight and a confirmed show", invariant 1, second sentence

Replace `It is done with a pending one at the start of the frame after the one that measured it, whatever was measured.` with:

> It is done with a pending one that it does not show one frame after it first measured it, whatever was measured.

### Same file, new subsection after "T149 (#459)", heading "Measuring a pending document when it arrives (#346)"

Use the heading level of "T149 (#459)".

> A pending document took three frames on the Moto G6: one to compose and measure it off screen, one to decide and one to draw. In the 59 scored updates of the leg with the frame recorder, 53 drew in the third frame and 6 in the fourth, 56 ms after apply at the median.
>
> The consumer now composes and measures the document when it arrives, with `SubcomposeLayoutState.precompose` and `premeasure`, outside a frame. Two `yield()` calls then run the effects the components started, and the work those effects hand to another coroutine, up to their first wait. When the measurement confirms the document, the consumer queues the report and shows the document in the next frame. When it does not, the next frame takes over the same tree and the decision comes after that frame.
>
> The arrival decision is only ever a yes. It is not taken when a component was seen writing state in an effect or while it was measured, when a component has a problem, when the live screen is a frame behind the session, or when something replaced the document meanwhile.
>
> Checked on 2026-12-21 on a Galaxy S8 (Android 9), with the real dispatcher. After one `yield()` and after two no frame had passed. A state written by `LaunchedEffect { state = x }`, or by an effect that collects a flow with a value, was seen after one, in 5 of 5 runs each. A state written by a coroutine that an effect launched was missed after one and seen after two, in 5 of 5 runs each. A write after a frame or after 50 ms was not seen. The two calls took 1.2 to 1.8 ms in a debug build.
>
> Such a late change shows in the old box until the server answers. The owner accepted that. [#474](https://github.com/dev-tonholo/ssr-compose/issues/474) follows it up.
>
> Rejected: deciding without a `yield()` (a component whose first effect changes its size shows in its old box), calling it once (a component whose effect launches another coroutine first shows in its old box), putting the new document straight into the live screen (it cannot keep the last document when a size differs), composing both copies in one frame (a frame of about 25 ms), and skipping the measure when nothing changed (the producer does not send such a document as pending).
>
> Estimated from those logs before the code: 28 ms from apply to draw. The device result belongs in measurements.md.

### `.ai/skills/system-architecture/SKILL.md`, "First feature decisions", the `ScreenApplied` item

Replace `shows it once its reports for that revision are queued (rules 3b and 3f)` with `shows it once its reports for that revision are queued, on arrival when it can, after the effects its components started have run up to their first wait (rules 3b and 3f)`. Then run `python3 .ai/scripts/sync-agents.py`.

### `docs/limitations.md`, "App components that change their own size", at the end of the first paragraph

> When a server update makes a component change its size only after its effects have waited for something, such as a frame, a delay or a network answer, the update is shown with the component's old box until the server answers ([issue #474](https://github.com/dev-tonholo/ssr-compose/issues/474)).
