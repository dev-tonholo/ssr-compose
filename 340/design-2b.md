# A-3: what size the app reports while a screen is open (#340, slice 2b)

Design at `411afd4e`. Nothing was run. "Read" means I read the source. "Unproven" means a run has to settle it, and the last section says how. `<consumer>` is `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer`.

## The answer

The room is what the parent's constraints say in the real layout pass. It is never the size the screen ends up with. While a document shows, the same reading applies as while loading:

- a bounded side is the maximum the parent gives
- an unbounded side is the window's side
- a side is capped at 100,000 dp
- a side of 0 means there is no room now, and nothing is sent
- a lookahead pass, an intrinsic query and a problem record nothing

One kind of parent can still feed the document's size back: one that asks for the screen's intrinsic size. So while a document shows, the screen answers intrinsic queries with the window's side and leaves the document out. After that, nothing the parent asks before it sets the constraints depends on the document.

The app sends a new room once it has stayed the same for 100 ms, and only if it differs from the last one it told the server.

## Can the document feed back?

The server's root box always fills the viewport (`ScreenScene.setContent`, `data-model.md:213`). So the shown document is as big as the last viewport the server applied. The test for each parent is: can the maximum it gives depend on the screen's own size?

| Parent | Room reported | Can the document change it? |
|---|---|---|
| Fixed size | that size | No |
| Bounded maximum, wrap content | the maximum, also when the document is smaller | No. The screen's size is an output here |
| Unbounded side (inside a scroll) | the window's side | No |
| Intrinsic size (`IntrinsicSize.Min` or `Max`) | the window's side, cut to what the parent allows | Yes today. `IntrinsicHeightNode` measures the screen at a fixed height equal to its answer, cut by the incoming maximum. The screen can shrink, but then its answer is the small document, so it never grows back. Answering with the window's side stops it |
| Weight in a row or column | its share | No. Compose measures weighted children last, from what the others left. With `fill = false` the share is the maximum, so the rule still holds |
| No weight in a row or column | what the children before it left | No |
| Lookahead pass | nothing. The real pass that follows reports | No |
| Collapsed to 0 and back | nothing at 0, then the size it comes back to | No. The same size as before sends nothing |
| Keyboard opens and closes | one report after each move, if the app pads for the keyboard | No. An unbounded side does not change, because the window does not |

I know of three cases the rule does not cover:

- An app copies the screen's size into its own state and sets the parent from it.
- A server screen drops a focused field when it gets small, which closes the keyboard.
- An Android `View` parent with `wrap_content` measures its `ComposeView` twice, the second time at the size the first gave. `AndroidComposeView.onMeasure` measures the content each time, so the screen can shrink and not grow back until a retry. I read this and did not try it. Compose parents cannot do it: a second `measure()` in one pass throws (`LayoutNodeLayoutDelegate.kt:402`). The way out for the app is a parent with a set size or `match_parent`.

The 100 ms wait and the one frame in flight (rule 14) keep the first two slow.

## What the app shows in between

The old document stays, and it stays live: taps and scrolling work. It keeps its place at the top start corner.

- If the room grew, the app's own background shows beside or below it.
- If the room shrank, it is not cut. It draws past the edge, as it does on `main` today when the room shrinks. With a keyboard that part is behind the keyboard. A later sibling draws over it.

A document laid out for the old room that arrives after the change is shown as usual. The next one corrects it. Scroll positions stay, because node ids stay.

## Pacing

- Each new room restarts a 100 ms wait. When it ends, that room becomes the one waiting to be sent. A keyboard or a pane animation gives one message, not up to 20.
- A room of 0 also stops the wait. Without this, a pane that closes would send its last few dp, and a screen a few dp wide can make a document too large to send, which closes the screen.
- The comparison with the last value told happens when the message leaves. So A, B, A sends nothing, and the last value is never lost.
- A waiting room is not tied to a revision. A new document, a confirm or a problem drops waiting reports but keeps the room.
- It counts in the same window of 20 messages a second as `ComponentMeasured`. A room goes before reports and skips their 50 ms spacing. There are at most 10 a second, so reports keep at least half. Without this order, a component that reports on every frame could hold a room back forever.
- `ScreenApplied` never waits for a room, and neither does the confirm of a pending document. The room stays out of `QueueProgress`.

## Retry, reconnect, font change

- Retry in the same session: `OpenScreen` carries the loading room, as in slice 1. It becomes the last value told and clears a waiting one. A newer room is held until `OpenScreen` has left, so it cannot overtake it.
- A room already waiting when a retry starts may leave before `OpenScreen`. The server drops it, or resizes a screen that is about to be replaced. The `OpenScreen` corrects both.
- Reconnect: nothing is sent between the end of one conversation and the next `OpenScreen`.
- A problem: a room change is not recorded. When a document replaces the problem, it is measured and the room follows.
- A room that changes after `OpenScreen` but before the first document is sent too.
- Font version or font scale: the room is in dp and does not depend on fonts. Something is sent only if the app's own layout changes the room.
- Density: the same pixels are other dp, so a new room is sent. The server ignores `DeviceChanged` until T097, so text keeps the old density's rounding, but the document fills the room.

## 1. Boundaries

Only `consumer` changes. `ScreenSpaceModifier` reads constraints and knows no session. `MeasuredScreenSpace` holds the room. `ViewportReports` decides what is due and knows no layout. `ReportQueue` owns the pace. `producer` and `core` do not change. The producer stays the only side that arranges anything (architecture rule 14).

## 2. Interfaces and contracts

No public API, message format or contract version changes. `ViewportChanged` is already in version 1. A producer without slice 2a ignores it, and the app then behaves as today. The text of its row in `messages.md` changes to say when it is sent, which is part of owner decision 2.

## 3. Data flow

1. A real layout pass calls `record`. It writes `room`, which is snapshot state that no composition or layout reads.
2. `ViewportReports.follow` waits 100 ms and marks the room as waiting.
3. `ReportQueue.sendPaced` sends `ViewportChanged` when the window has a place.
4. The server lays out again, and the `Screen` that follows goes through the normal path, with a pending round if a component's constraints changed.

If a send fails, the conversation ends as for any other message.

## 4. Constraints

| What | Limit | Trade-off |
|---|---|---|
| Messages | at most 10 rooms a second, inside the shared 20 | less traffic for 100 ms more delay on a single change |
| Work per layout pass | one `Viewport` and one restarted wait, at 60 to 120 passes a second | nothing grows with the document |
| Memory | two `Viewport` values per session | none |
| Intrinsic query while a document shows | does not walk the document (up to 10,000 components) | cheaper than today |

Security: the app sends only a size it measured, and the server already checks it (rule 5a). Nothing is logged.

## 5. Invariants

| Always true | Held by |
|---|---|
| The room never depends on the document | slice 1 tests 1 and 2, slice 2 test 1 |
| No `ViewportChanged` before the first `OpenScreen` of a conversation, and none overtakes an `OpenScreen` | slice 2 tests 8 and 9 |
| The last room is sent, or equals the last one told | slice 2 tests 2, 3 and 7 |
| At most 20 paced messages in a second | slice 2 test 6 |
| `OpenScreen` carries what it carries today | the existing `SsrScreenViewport*` tests, unchanged except where slice 1 says so |

## 6. Risks

- A person can hold a divider at a few dp for more than 100 ms. The server lays out at that size, and if the document passes the limits it closes the screen and its state is lost. Opening at that size does the same today. R2 should know. I add no minimum size, because no number is right for every app.
- A room that changes on every frame without end never sends. The old document stays.
- The plan's "about 480 ms" per update is out of date. #444 is closed, and an update of `rows-1000` on the Moto G6 now has a median near 100 ms of main thread time (`.crew/343-t150-g6/QA-REPORT.md`). A resize was not measured. A width change should cost more, because every row is measured again.
- A width change can move many components at once. One report holds them all, up to 10,000, as today.
- R3 shares `ConsumerSession.kt` and `ReportQueue.kt` with the switcher (S8), fonts (F7) and maybe SC-019. Land one at a time.

## 7. Rejected

- Report the size the screen ends up with. That is the loop.
- Send at once and then every 50 ms. The first value of a keyboard animation is a few pixels, so the device pays for a layout nobody sees.
- Send during a long drag every 500 ms. It needs a second limit, and it brings back the few-dp sizes of a slow collapse.
- Use the lookahead target. The screen may never get that size.
- Wait for the next `Screen` before sending again. An older producer never answers, so the app would stop sending.
- Cut the old document. `clipToBounds` puts one more layer around the document and cuts shadows that draw outside today. If device check 4 looks wrong, add it to the `Box` in `ScreenContent`. That is one line.
- No ADR: this chooses no library and no boundary. The plan holds it.

## 8. Slices

### Slice 1: intrinsic answers without the document

Goal: a parent that sizes the screen by intrinsic size gives it the full room while a document shows. Depends on owner decision 1. About 150 lines.

Files: `<consumer>/internal/device/ShownContent.kt` (new), `ScreenSpaceModifier.kt` and `ScreenSpace.kt` in the same folder, `<consumer>/SsrScreen.kt`, and the tests below.

```kotlin
internal enum class ShownContent { Loading, Document, Problem }
internal fun Modifier.recordingSpace(space: MeasuredScreenSpace, windowSize: IntSize, content: ShownContent): Modifier
fun record(width: Float, height: Float, content: ShownContent)
```

`content` replaces the `loading` flag. `Connecting` is `Loading`, `Showing` is `Document`, `Problem` is `Problem`. An intrinsic query answers:

- `Loading`: as today, the larger of the child and the window's side
- `Document`: the window's side, without asking the child
- `Problem`: the child, as today

`record` still returns early unless the content is `Loading`.

Tests first, in `SsrScreenViewportIntrinsicParentsTest`:

1. `given a minimum height screen that shrank, when its parent grows back, then it has the full height`. Break: answer with the child for `Document`.
2. `given a minimum height screen in a scroll, when the window gets shorter, then the screen is as tall as the window`. Break: answer with the larger of the child and the window.

Goes stale: the document case of `given a minimum height screen, when a document or a problem shows, then the screen is as tall as it` in `SsrScreenViewportSidesTest` now expects the room (`ROOT_SIDE_DP`). Rename it and keep its problem case. `SsrScreenViewportLoadingMeasureTest` passes `Problem` where it passed `loading = false`. The KDoc of `recordingSpace`, `plan.md:240` and the last bullet of "Viewport" in `docs/limitations.md` change.

### Slice 2: follow the room and send it

Goal: the app sends `ViewportChanged` as described above. Depends on slice 1, and on R2 for the contract test and the device checks. About 600 lines.

Files: `<consumer>/internal/session/ViewportReports.kt` (new), `ReportQueue.kt`, `ReportPacer.kt`, `SessionDocuments.kt` and `ConsumerSession.kt` in the same folder, `<consumer>/internal/device/ScreenSpace.kt`, both sample manifests, tests and docs.

```kotlin
internal interface ScreenSpace {
    /** Snapshot state: the room of the latest real layout while loading or showing a document, null at 0. */
    val room: Viewport? get() = current
}

@MainThread
internal class ViewportReports(private val onDue: () -> Unit) {
    val isDue: Boolean
    suspend fun follow(space: ScreenSpace)
    suspend fun opening(viewport: Viewport, send: suspend () -> Unit)
    fun take(): ConsumerMessage.ViewportChanged
}
```

- `record` returns for `Problem`. For `Loading` and `Document` it writes `room`, or null when a side is 0. Only `Loading` goes on to write `current` and `answered`, exactly as today.
- `follow` is `snapshotFlow { space.room }.collectLatest { }`. A null room does nothing. Any other waits `ROOM_SETTLE_TIME` (100 ms), becomes the waiting room and calls `onDue`.
- `opening` sets the last value told to `viewport`, clears the waiting room, holds back newer ones, runs `send`, stops holding and calls `onDue`. It sets the value before `send`, so a room that settles during a slow send is kept.
- `isDue` is true when nothing is held, a room is waiting and it differs from the last value told. `take` makes it the last value told.
- `ReportQueue` has `val viewport = ViewportReports(onDue = { changed.trySend(element = Unit) })`, and `SessionDocuments` exposes it. `clear`, `clearKeepingAcknowledgement` and `dropWaiting` do not touch it.
- `ConsumerSession.openScreen` sends inside `documents.viewport.opening(viewport) { }`. `onAccepted` also launches `documents.viewport.follow(space = screenSpace)`, after `openScreen`.
- `ReportPacer.remaining` takes `isSpaced` in place of `isPending`, with the opposite meaning.

The loop of `sendPaced` becomes:

```kotlin
while (waiting.isEmpty() && acknowledgement == null && !viewport.isDue) changed.receive()
when {
    isAcknowledgementDue() -> sendAcknowledgement(send = send)
    waiting.isNotEmpty() && !isCurrent(revision) -> dropWaiting()
    viewport.isDue -> whenAllowed(isSpaced = false) { send(viewport.take()) }
    else -> whenAllowed(isSpaced = !isPending(revision)) { sendReport(send = send) }
}
```

`whenAllowed` holds the wait and the `pacer.sent()` that `sendReport` has now. Put `takeReport` inside `sendReport`. `ReportQueue`, `SessionDocuments` and `Conversation` each have 11 functions, so add none to them (see "Unproven").

Both sample activities get `android:windowSoftInputMode="adjustResize"`. Compose asks for it in the KDoc of its insets (`WindowInsets.android.kt:153`, foundation-layout 1.13.0).

Tests first. 1 to 4 go in a new `SsrScreenLiveRoomTest` (jvmTest, `runControlledScene`, read from the wire), 5 to 7 in `ReportQueueTest`, 8 and 9 in a new `ConsumerSessionViewportTest` (commonTest, `Harness`), 10 in a new `ResizeContractTest` in `contract-tests/src/jvmTest`.

`drawAndRun` and `awaitControlled` never move virtual time, so the 100 ms would never pass. In tests 1 to 4, after each step call `testScheduler.advanceTimeBy(delayTimeMillis = 150)` and then `drawAndRun`. In 8 and 9 use the harness's `advance(milliseconds = 150)`. In test 2 move 16 ms per step, and 150 ms after the last one. Each test that expects nothing to be sent (1, 3 and 7) ends with one more room that must be sent, and asserts the whole list of viewports. Otherwise it would pass with sending broken.

| # | Test | Break that must fail it |
|---|---|---|
| 1 | `given a document smaller than its room, when it shows, then its size is never sent` | record the placed size |
| 2 | `given an open screen, when its room changes over many frames, then only the last room is sent` | send without waiting |
| 3 | `given an open screen, when its pane closes in small steps, stays at 0 and opens to the same size, then nothing is sent` | keep the wait running at 0 |
| 4 | `given a problem, when a document replaces it in a new room, then that room is sent` | leave `Document` out of `record` |
| 5 | `given a waiting viewport, when the reports are cleared, then it still goes out` | clear it with the reports |
| 6 | `given 20 messages in the last second, when a viewport and a report wait, then the viewport takes the next place and the report the one after` | send the viewport without the pacer; and, apart, put it after reports |
| 7 | `given a waiting viewport, when it returns to the last one told, then nothing goes out` | compare when it is queued |
| 8 | `given a retry, when the room changed, then the open carries it and no viewport follows` | do not set the value told in `opening` |
| 9 | `given an open that is slow to leave, when a newer room settles, then it follows the open` | drop the hold |
| 10 | `given a counter on an open screen, when its room shrinks, then the next document has the new size and the same count` | do not launch `follow` |

`FakeScreenSpace` gets its own `room` state and `Harness` a `changeRoom`, so the tests that change `current` keep their meaning. Test 10 needs a room that changes: in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ContractSupport.kt`, make `FakeScreenSpace` internal with a `room` in snapshot state, and give `withSession` the parameter `screenSpace: ScreenSpace = FakeScreenSpace()`. The test handles the first document with `reportHandled` before it waits for the next.

Goes stale: `plan.md:241` and `:248`, `contracts/messages.md:14`, "Viewport" and the ignored messages line in `docs/limitations.md`, the KDoc of `ConsumerSession`, `ReportQueue` and `MeasuredScreenSpace`.

### Device checks on the Moto G6, before slice 2 merges

Use a release build and the wire relay that slice 1 used. `BenchmarkActivity` opens the screen named in its `screen` extra. Give it a long `stillSeconds`, because it scrolls on its own afterwards. `rows-panel-0` has a text field at row 3 for the keyboard. `rows-1000` has no field, so checks 3, 6 and 8 need a throwaway activity that changes the padding around `SsrScreen`. It is not committed.

1. Open and close the keyboard five times. Each move sends one `ViewportChanged`, and closing brings back the first size. Record how many sizes the layout saw per move.
2. The focused field is visible once the new document shows, and it keeps focus and text.
3. Time from the last room change to the first draw of the new document on `rows-1000`: median and worst of 10, for a height change and for a width change. Record main thread time and dropped frames.
4. Record the screen for one open and one close. The old document stays in place, with no blank frame, and nothing odd shows past the edge.
5. Scroll to row 50, open the keyboard, close it. The scroll is where it was.
6. Change the room in the middle of a ticking screen (`rows-1000`). The ticks go on, and every `Screen` is acknowledged.
7. Retry after a server restart with the keyboard open. One `OpenScreen` has the small room, and closing the keyboard sends one `ViewportChanged`.
8. Close and open a pane to the same size. Nothing is sent.
9. Close the keyboard while a document is pending. The last document has the full size.

## 9. Validation checklist

1. `room` comes only from constraints and the window, in the real pass.
2. `Document` intrinsic answers do not call the child.
3. `current`, `answered` and `OpenScreen` behave as before for `Loading`.
4. `room` is null at 0, and a null room cancels the wait.
5. No composition reads `room` or `current`.
6. Clearing reports keeps the waiting viewport, and `QueueProgress` never counts it.
7. The value told is set before `OpenScreen` is sent, and newer rooms are held until it left.
8. One pacer covers both messages, and acknowledgements pass it.
9. Each test was seen red, and each break fails its test.
10. The nine device checks have results, and `limitations.md` changed in the same pull request.

## Owner decisions

### 1. Intrinsic answers while a document shows

Slice 1's approved text says the queries pass through once a document shows. This design changes that sentence for documents only.

- A, recommended: answer with the window's side. The screen can grow back. With our server nothing looks different otherwise, because the document already fills the room.
- B: keep it. A screen in such a parent shrinks with the keyboard and stays small until a retry. That is worse than `main`, where it keeps its first size.
- C: keep it, and report nothing for a side the parent asked about. Such a screen never resizes, as today.

If the answer is B, drop slice 1 but keep `ShownContent`. If C, the worker needs one more rule from me.

### 2. Wait until the size is steady

The approved plan expects up to 20 viewports a second during a keyboard animation, and `messages.md` says a viewport is sent when the space changes. A changes both texts.

- A, recommended: send 100 ms after the last change. One layout per keyboard move. While a person drags a divider, the screen follows only when they pause.
- B: send every 50 ms. The screen follows the drag on a fast device, and a slow one does layouts nobody sees. Slice 2 then drops the wait and its tests 2 and 3, the room gets the 50 ms spacing of reports, and a pane that closes sends its last few dp. The contract row stays as it is.

## Unproven

- That an intrinsic parent keeps the screen small after it grows back. I read it in Compose's source. The probe below settles it. Slice 1 waits for it.
- That 100 ms suits the Moto G6. I chose it: six frames at 60 Hz. Device check 1 settles it. If one move sends two, raise the constant.
- That Android 9 gives the keyboard as steps and not one jump. Device check 1 counts them. The rule works either way.
- What a resize costs on the device. Device check 3.
- That detekt allows at most 11 functions in a class here. It is the default as I remember it, and the config does not set it. `./gradlew :consumer:detekt` on slice 2 settles it.
- That a live server screen resizes with its state kept and measured components. R1 and test 10.

The probe, not compiled: `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/IntrinsicRoomProbeTest.kt`

```kotlin
package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.TestScope

class IntrinsicRoomProbeTest {
    @Test
    fun `given a minimum height screen that shrank, when its parent grows back, then it has the full height`() {
        val screen = ViewportScreenUnderTest()
        var paneHeight by mutableStateOf(value = 300.dp)
        var screenHeight = -1
        runControlledScene(
            content = {
                Box(modifier = Modifier.width(width = 300.dp).height(height = paneHeight)) {
                    screen.Content(
                        modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min)
                            .onSizeChanged { screenHeight = it.height },
                    )
                }
            },
        ) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            show(scene = scene, screen = screen, revision = 1L, height = 300f)
            paneHeight = 200.dp
            drawAndRun(scene = scene)
            show(scene = scene, screen = screen, revision = 2L, height = 200f)
            paneHeight = 300.dp
            drawAndRun(scene = scene)
        }
        assertEquals(expected = 300, actual = screenHeight)
    }
}

private suspend fun TestScope.show(
    scene: ImageComposeScene,
    screen: ViewportScreenUnderTest,
    revision: Long,
    height: Float,
) {
    val document = ScreenDocument(root = SHORT_DOCUMENT.root.copy(height = height))
    screen.connection.deliver(
        message = ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = false, content = document),
    )
    screen.deliverIgnoredFrame()
    check(awaitControlled(scene = scene) { screen.connection.taken >= screen.connection.delivered })
    drawAndRun(scene = scene)
}
```

Command: `./gradlew :consumer:jvmTest --tests "*IntrinsicRoomProbeTest"`

- It fails with "expected 300, actual 200": yes, the screen stays small. Build slice 1, and this becomes its test 1.
- It passes: no, it grows back by itself. Skip the change of intrinsic answers, keep `ShownContent`, and tell me.

## Text to land

### `specs/001-consumer-catalog-bridge/plan.md`, "Viewport on first open and on resize (#340)"

In the "Loading size" bullet, replace "Once a document or a problem shows, the queries pass through." with:

> While a document shows, each query answers with the window's side and leaves the document out, so the room the parent gives never depends on the document. While a problem shows, the queries pass through.

In the "Unchanged" bullet, delete "A change after the screen opens is not sent in this slice, and", and start the next sentence with "`Introduce` and `DeviceChanged` keep the window size."

Replace the 2b bullet with:

> - 2b, consumer: while a document shows, the room is read from the parent's constraints as it is while loading, never from the size of the screen. A side of 0 is no room, and a problem, a lookahead pass and an intrinsic query record nothing. After `OpenScreen`, a room that stayed the same for 100 ms is sent as `ViewportChanged`, unless it equals the last viewport sent. It shares the 20 messages per second limit with `ComponentMeasured` and goes before waiting reports. A new document or a problem does not drop a waiting viewport, and an `OpenScreen` replaces it. Until the new document arrives, the old one stays at the top start corner and is not cut. 2b is measured on the Moto G6 before it ships.

### `specs/001-consumer-catalog-bridge/contracts/messages.md`, "Consumer to producer", the `ViewportChanged` row

> when the space the app gives the open screen has changed and then stayed the same for a moment, keeping the latest viewport; never for a space with an empty side; with `ComponentMeasured`, at most 20 messages per second in all

### `docs/limitations.md`, "Viewport"

Replace the opening paragraph and the first bullet with:

> `OpenScreen` carries the space `SsrScreen` gets after its own `modifier`, with the window's side for a side that is not bounded, and each side capped at 100,000 dp. When that space changes later, the app tells the server once the size has been steady for 100 ms, and the server lays the screen out again with its state kept ([issue #340](https://github.com/dev-tonholo/ssr-compose/issues/340)):
>
> - Until the new layout arrives, the old one stays in place. In a smaller space it draws past the edge, so clip the parent if that shows. While a person drags a divider, the screen follows when they pause.
> - An Android `View` parent with `wrap_content` can keep the screen small after it shrank once. Give the `ComposeView` a set size or `match_parent`.
> - A space only a few dp wide can make a document too large to send. The screen then becomes unavailable, and its state is lost.
> - Rotation is not supported yet: the server keeps the orientation it got when the app connected.

In the last bullet of that list, replace "Once the screen shows a document or a problem, its intrinsic size is that of what it shows." with:

> While it shows a document, it reports the window's size as its intrinsic size. While it shows a problem, its intrinsic size is that of the problem.

In "Measuring rounds, rate limits, and ignored messages", remove `ViewportChanged` from the ignored messages when slice 2a lands.
