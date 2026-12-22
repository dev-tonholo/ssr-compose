CHANGES REQUESTED

# Validation: #346 slice 3, measure on arrival

Head `6d4a512a`, base `0dbfce46`. The structure follows the design. One fault has to be repaired before the merge: a size measured before a component wrote state can still decide, and can still be reported, in the frame after the arrival. It shows a card in its old box when the host is not measured, and in a rare order also when it is. The repair is small, is written out below, and was tested.

Paths start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/` unless they say otherwise.

## Rulings

### 1. Old sizes after a no: repair

After a no on arrival, the collector decides one frame later from the sizes that `premeasure` recorded. If no layout of the host ran in between, those sizes are from before the write that caused the no. This breaks invariant 1.

- Host not measured: reproduced every time. A card of 40 whose effect sets 60 is reported with 40 and promoted. `main` answers `shown = false`. The same happens for a document that arrives while the live screen is a frame behind (`composeHeld`).
- Host measured: `6d4a512` makes the bad order rarer and does not close it. On the head the contract test failed in 2 of 90 cold runs under load, at line 157, with a document in the old box.

What to change: a size taken before a seen write is dropped, so it can neither confirm nor be reported. The components record again in the next layout that reaches them. The patch is in "Patch A", its test in "Patch B".

- `MeasuredSizes.forgetSizes` clears the sizes and raises a round that `componentMeasured` reads.
- `PendingMeasure.follow` calls it on a no, when a state that is not ours was written and no layout took the slot over.
- `PendingMeasure.composeHeld` measures inside the same window as `follow`, with the two turns, and then does the same.

Proof: the two tests of patch B are red on the head and on `cc88eff`, and green with patch A and on `main` (`32636dd5`). The contract test passed in 90 of 90 cold runs with patch A.

### 2. A changed component that draws a slot is not faster: accept for this slice, correct the text, own item next

See question 2. More components are affected than the worker found.

### 3. `6d4a512`, the notification after a no: accept, correct the design text

Keep it. It is for speed, not for safety. See question 3. Its commit can be folded into `f58bac5`.

### 4. What the write observer hears: accept the code, correct the design text and one KDoc

The design says that the observer does not see writes made inside a composition. For an off-screen composition that is wrong. `SubcomposeLayout` composes inside `Snapshot.withoutReadObservation`, and the snapshot that this makes passes writes on to the global observers (`TransparentObserverMutableSnapshot`, read in runtime 1.13.0, and seen in stack traces). The code is right, because hearing more only costs a frame. The KDoc in `internal/measure/StateWrites.kt:5` is not true.

- KDoc: `The distinct states written while [block] runs, at most [limit] of them. It also hears the writes of an off-screen composition.`
- Design, "Details the worker must not get wrong", new text: `Snapshot.registerGlobalWriteObserver hears writes in effects, in measure and in the composition of a slot, on every thread. It does not hear writes made inside an app's own mutable snapshot. So a component that only writes while it is composed for the first time waits for the next frame too.`

### 5. The problem check has no failing break: accept, correct the checklist

See question 4.

### 6. The slot states in `owns` have no failing break: accept for now

They are needed as soon as the slot item of question 2 is built. With that change, leaving them out turns the arrival of a slot component into a no (run once).

### 7. The contract test stays green without the `yield()`: accept for now

Tests 12, 13 and 17 hold the turns. With the slot change of question 2 the contract test fails without the turns in 10 of 10 runs. So checklist point 13 becomes a yes with that item, and that item must show the red run.

### 8. `composeHeld` and `release` in `PendingHost`: accept, correct the design text

New text for "Data flow", after step 7: `PendingHost also composes and measures a held document from a LaunchedEffect, so a document is answered while the host gets no measure pass. It uses the same window and the same rule for old sizes as an arrival. PendingMeasure owns the handle and disposes it on null, on a replaced document and on close.`

### 9. A matching document for a host that is not measured: accept, correct the item brief

It is confirmed and reported at once, and `ScreenApplied` leaves after the draw. `main` answers `shown = false`. The new way is right: the size is a real measurement, and the document waits for its draw like any document that is not pending. The producer sends nothing more until the host draws again.

### 10. Smaller differences: accept

- `MeasuredSizes.owns` as a property, and `flushNow` shared by both paths. No effect on behaviour.
- A rejected report that can leave twice with the same values. The producer ignores an equal report (rule 3f).
- A later document that is recomposed in a slot in use, while the host is not measured, is answered without a report. `main` does the same. By reading.
- `messages.md:84` is a dated account and says at its end what changed.
- Going on after the red base was right. The failing test, "given a home tick with unchanged size", is the known race of the test itself. It failed in my first run too, and in 29 of 90 cold runs of each version under load. `main` has a commit for it (`51f0fcb`), so a rebase should end it.

## Checklist

| Point | Answer | Proof |
|---|---|---|
| 1. Files and public API | yes | `git diff --name-only 0dbfce46..6d4a512a`: `consumer`, tests of `contract-tests`, named documents. No public declaration changed. |
| 2. `confirm` and `holdAside` | yes | `internal/session/SessionDocuments.kt:96`, `:98`, `:90` to `:92` |
| 3. Report queued before `confirm`, both paths | yes | `internal/measure/MeasureCollector.kt:88` and `:89`; `:101` and `internal/screen/PendingMeasure.kt:94` |
| 4. `follow` from one `LaunchedEffect` with `collect` | yes | `SsrScreen.kt:139` to `:141` |
| 5. Same content and slot id, document written first | yes | `internal/screen/PendingMeasure.kt:51`, `:76`, `:85`, `:109`; `internal/screen/PendingHost.kt:39` |
| 6. Only a yes on arrival, a no keeps the tree | yes, but the collector then decides on old sizes (ruling 1) | `internal/screen/PendingMeasure.kt:92` to `:102` |
| 7. The turns in the window, order of the checks | yes | `internal/screen/PendingMeasure.kt:88`, `:89`, `:92`, `:136` to `:141` |
| 8. Four checks, each with a failing break | no | All four are there: `internal/screen/PendingMeasure.kt:92`, `:138`, `:139`, `:140`. The problem check has no failing break. Accepted in ruling 5. |
| 9. Intrinsic queries, composed before the first document | yes | `internal/screen/PendingHost.kt:61` to `:71`, `SsrScreen.kt:125`, `:199` |
| 10. Slot disposed in every case | yes | `internal/screen/PendingMeasure.kt:75`, `:98`, `:115`; `internal/screen/PendingHost.kt:50` |
| 11. `statesWrittenWhile` | yes | `internal/measure/StateWrites.kt:8`, `:9`, `:13`, `:16` |
| 12. Tests 12, 13 and 17 on `Dispatchers.Main` with red runs | yes | `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/MeasureOnArrivalTest.kt:307`, `:316`, `:324`, `:434`. The red runs are the worker's; I did not repeat them. |
| 13. Contract test with a red run without the turns | no | `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt:126`. Green in 10 of 10 runs without them. Accepted in ruling 7. |
| 14. Texts word for word | yes | A script found each paragraph of the design in the landed files. |

## Invariants

| Invariant | Held by | Test that fails without it |
|---|---|---|
| 1. Shown only when every component measures its box, also after its started effects | Arrival: `internal/screen/PendingMeasure.kt:136` to `:141`. After a frame: does not hold, ruling 1 | Tests 2, 3, 12, 13, 17. For the frame path, patch B |
| 2. A document no longer pending is never confirmed | `internal/screen/PendingMeasure.kt:92`, `internal/session/SessionDocuments.kt:97` | Test 14 |
| 3. The report leaves before `ScreenApplied` | `internal/session/ReportQueue.kt:93`; slice 1 repairs the case of a problem | Slice 1, tests 1 and 2 |
| 4. Confirmed at most once, with its report | `internal/session/SessionDocuments.kt:98`, `internal/measure/MeasureCollector.kt:98` | Tests 5 and 6 |
| 5. Composed once per document, also after a no | `internal/screen/PendingMeasure.kt:98`, `:102` | Test 4 |
| 6. At most one off-screen tree, none after a confirm, a problem or a close | `internal/screen/PendingMeasure.kt:75`, `:98`, `:115` | Tests 6, 7, 14, 15 |
| 7. Intrinsic queries are answered | `internal/screen/PendingHost.kt:61` | Slice 2, test 2 |

How invariant 1 is noticed: the user sees a component over its neighbour, or with a gap below, when the app shows the screen again. It lasts one round trip. For a component with a slot it can stay (#474). A server developer sees a `ComponentMeasured` with the first size, and later one with the real size.

## Answers

### Question 1

Not in that form, because the consumer cannot know at the arrival that the host is not measured. An idle host gets no measure pass either. The wrong decision is also not made on arrival. The arrival says no, and the older path then reads the sizes of the arrival.

So the older path must not see them. That is patch A. With it the answers are those of `main` when the arrival said no: `shown = false`, no report, and one report with the real size once the host is measured again.

Two other ways were tried and do not work:

- Call `premeasure` again before the decision. Compose does not remeasure a changed child of a slot that is not placed, so the size stays 40.
- Let a frame decision say yes only when a layout took the slot over. The document is then not shown, but the old size is still reported, and the producer sends the next document with the old box. This happened in 1 of 40 cold runs, and in 1 of 90 with a trace.

Add to rule 3f in `messages.md`, after "from what that frame measured": `A size measured before a component was seen writing Compose state is neither used for that decision nor reported. The component is measured again first.`

### Question 2

SC-019 as it is written is not limited. Its 100 ms are for the small home screen, where only the ticker changes, and the ticker is a text. A text component took the arrival path in my probe. The panel of that screen has a slot but does not change. The rule "one document, no round trip" holds for all of these components too.

The gain is smaller than the design says for many other components. One changed component that does not take the path holds back its whole document. It is then decided after one frame, which the design counts as one frame earlier than before.

| Changed component uses | Shown on arrival | What writes |
|---|---|---|
| text, `clickable`, `animateFloatAsState` at rest | yes | |
| a slot it draws | no | `ComponentSlots.contents`, and Compose's state behind `currentCompositionLocalContext` |
| `BoxWithConstraints` or another `SubcomposeLayout` | no | the same Compose state |
| `rememberVectorPainter`, so most icons | no | the painter's size and viewport |
| `rememberInfiniteTransition` with an animation | no | the transition |
| `verticalScroll`, `LazyColumn` | no | their state while measured, as the design says |

Screens: on the sample's delivery screen both components that change are affected. `DeliverySteps` uses `BoxWithConstraints`, and `CourierMap` uses infinite transitions and vector painters. `OrderCard` has a slot but does not change. After a change of device or fonts every component is measured, so one such component is enough. The sample screens are by reading, the table is from runs.

The slot part has a small and safe change. I built it as a throwaway: 16 lines added and 8 removed in 4 files, plus one argument in `PendingScreen`.

- `ComponentSlots` keeps one state per slot name, created with its content. Creating a state is not a write.
- `SlotHost` gets `keepsSlotLocals`. The off-screen tree answers false, and `slotComposable` then does not ask for the locals. Only the locals of the shown tree are ever read (`MeasuringDocument.kt:110`).

With it and patch A a slot component is shown on arrival, all tests pass, and the contract test passed 40 of 40 cold runs. Make it its own item, right after this slice. It touches the live slots, the second pull request has no room for it, and it needs its own test.

The other rows need a design. The states belong to Compose or to the app, so they cannot be told apart from a write that matters. Make that a second item, and decide on it after the phone run of slice 4.

Add to `design/R20-measuring-on-arrival.md`: `Many components write state while they are composed or measured for the first time: one that draws a slot, uses a SubcomposeLayout such as BoxWithConstraints, a vector painter, an infinite transition, a scroll or a lazy list. A document that changes such a component is decided one frame later.`

### Question 3

Yes, two rules. Add them to "Details the worker must not get wrong":

> After a no, `follow` writes `held` and then sends the snapshot notifications itself. The next layout then normally takes the tree over in the next frame. This is only for speed.
>
> No decision and no report may depend on when a notification arrives. Another thread that applies a snapshot can take it and deliver it late. A size from before a seen write is dropped, and only a later layout can record it again.

The trace of a failing run shows the case. `follow` ended inside a frame and had sent the notifications. The slot was recomposed at its new size, the host was not laid out in that frame, and the collector decided. That the producer's thread in the same process took the notification is my inference. Without the line of `6d4a512`, patch A alone also passed 90 of 90 cold runs. Keep the line, because it can save a frame. Its test does not protect a safety rule.

### Question 4

Keep both. In the table "After the `yield()`" they are check 4, no problem reported, and check 5, no state written.

The overlap exists only because Compose passes on writes of an off-screen composition. That is not documented and can change with an update. The problem check depends on our own state only. Without it, such a change could show a component that cannot be drawn. It costs one read of an empty map.

I repeated the break: without the problem check every test stays green. New text for checklist point 8: `The pending check, the written-state check and the shown-document check each have a failing break. The problem check is a second line of defence: its break fails only together with the written-state check.`

### Question 5

The cut is right, with one correction: ruling 1 has to be in the first pull request too. `cc88eff` alone fails both tests of patch B, because `composeHeld` is already there.

| Pull request | Commits | Changed lines with the repair |
|---|---|---|
| 1. Measure a held document without a measure pass | `4b2d786`, `f6b9374`, `cc88eff`, and the rule for `composeHeld` with patch B | about 740 |
| 2. Measure and decide on arrival | `f58bac5` with `2ee9fcd` and `6d4a512` folded in, and the rule for `follow` | about 1,170, plus the text corrections |
| 3. The contract test | `f0c11d0` | 210 |

- For the first one, `owns` in its three files and a callback with the off-screen sizes move forward from the second. I built this version. Its detekt, consumer tests and contract tests pass.
- The second is close to the limit of 1,200. If the text corrections pass it, move the short text about the write observer to the first.
- The third must come after the second. Before `6d4a512` and patch A its test is not stable.
- Slice 2 must not reach `main` long before the first one. Alone it leaves a document without an answer when the host is not measured.

### Question 6

This slice does not break it, and needs one thing from it: the group has to be closed in `SessionDocuments.confirm`, not when the acknowledgement is queued. Both paths queue the report and call `confirm` in one go, with no suspension point between, so at that moment the queue holds exactly the sizes that confirmed the document. Later the live screen can already add new sizes, and this slice makes that more likely, because the document is drawn a frame or two earlier.

Three things for the brief of slice 1, all by reading:

- `holdAside` must still clear the queue before it publishes the document (`internal/session/SessionDocuments.kt:90` to `:92`). Else an old size gets into the group. Both branches change its KDoc, so expect a conflict there.
- `queuedGenerations` has one entry per component. With two groups the same component can wait twice. The first send removes the entry. The second then crashes on the `checkNotNull` of this base (`:156`), or marks nothing on `perf/346/show-when-queued`. Keep the generation in the group.
- An empty group must be allowed, and the acknowledgement then waits for nothing.

After a no nothing is confirmed, so there is no group. The acknowledgement with `shown = false` goes after the reports that wait, and a size measured again after patch A goes later as its own report. That is right.

## What I ran

Every probe was undone. The delivery is unchanged.

| Command or check | Result |
|---|---|
| `./gradlew :consumer:jvmTest` with the filters of the item brief, and `:contract-tests:jvmTest`, on the head | exit 1, only the home tick test of ruling 10 |
| `SsrScreenNotMeasuredTest` with patch B on the head | exit 1, both new tests: expected `ScreenApplied(revision=2, shown=false)`, was `ScreenApplied(revision=1, shown=true)` |
| `./gradlew :consumer:detekt :consumer:jvmTest :consumer:testAndroidHostTest :contract-tests:jvmTest --parallel --continue` on the head with patches A and B | exit 0 |
| The same on `cc88eff` with the rule for `composeHeld` and patch B | exit 0 |
| The three test tasks on the head with the rule and the slot change | exit 0 |
| `:consumer:jvmTest` on `cc88eff` with patch B only | exit 1, both new tests |
| `SsrScreenNotMeasuredTest` of the head with patch B on `32636dd5` | exit 1. The two new tests pass. The four older ones fail, because `main` sends no report while the host is not measured |
| Break of the problem check | exit 0, so nothing fails |
| Break of the slot states in `owns`, on the head | exit 0, so nothing fails |
| `python3 .ai/scripts/check-links.py`, `python3 .ai/scripts/sync-agents.py --check` | 0, 0 |

Cold runs of `ConfirmedShowContractTest`, one JVM each, several at a time to load the machine. The count is of failures of the slot test:

| Version | Failures |
|---|---|
| Head without the line of `6d4a512`, 3 at a time | 3 of 40 |
| Head, 5 at a time | 2 of 90 |
| Head with patch A, 5 at a time | 0 of 90 |
| Head with patch A, without the line of `6d4a512`, 5 at a time | 0 of 90 |
| Patch A and the slot change, 4 at a time | 0 of 40 |
| Patch A without the two turns, 4 at a time | 0 of 10 |
| Patch A and the slot change, without the two turns, 4 at a time | 10 of 10 |

60 rounds in one warm JVM never failed, so a loop in one process does not show this fault.

Only read: the Compose sources (runtime and ui 1.13.0), slice 1 on `perf/346/show-when-queued`, and the sample screens. Not run: the full build, device tests, the phone (point 15), and most of the worker's breaks.

## Noticed

- The limit of 11 functions per class made `forgetSizes` a property, like `owns`. If a third one comes, the record of the sizes should become a class of its own.

## Open questions

- Owner or engineering-manager: is the slot item wanted right after this slice? I took yes as the recommendation, because it also makes the contract test hold the two turns.
- Engineering-manager: the items for `SubcomposeLayout`, icons and transitions. I recommend to wait for the phone run.

## Patch A, on `6d4a512a`

```diff
diff --git a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredSizes.kt b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredSizes.kt
index cfdb731..4daeeca 100644
--- a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredSizes.kt
+++ b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredSizes.kt
@@ -2,6 +2,7 @@ package dev.tonholo.ssrcompose.consumer.internal.measure
 
 import androidx.compose.runtime.Composable
 import androidx.compose.runtime.State
+import androidx.compose.runtime.mutableIntStateOf
 import androidx.compose.runtime.mutableStateMapOf
 import androidx.compose.runtime.remember
 import androidx.compose.runtime.rememberUpdatedState
@@ -20,6 +21,7 @@ internal class MeasuredSizes(
     private val stateLed: State<StateLedMeasurementState?>? = null,
 ) : SlotSpaceReporter {
     private val sizes = HashMap<Int, ComponentSize>()
+    private val measureRound = mutableIntStateOf(value = 0)
     private val slotSpaces = LiveSlotSpaces()
     val slotLocals = LiveSlotLocals()
     private val composedCounts = mutableStateMapOf<Int, Int>()
@@ -34,6 +36,12 @@ internal class MeasuredSizes(
         state === composedCounts || slotSpaces.owns(state) || slotLocals.owns(state)
     }
 
+    /** Drops every size, and has the next layout that reaches the components record them again. */
+    val forgetSizes: () -> Unit = {
+        sizes.clear()
+        measureRound.intValue++
+    }
+
     /** The ids that currently have a recorded size in this tree. */
     val measuredIds: Set<Int>
         get() = sizes.keys.toSet()
@@ -81,8 +89,9 @@ internal class MeasuredSizes(
     fun localsOf(componentId: Int, slot: String, matches: (Constraints) -> Boolean) =
         slotSpaces.copyOf(componentId = componentId, slot = slot, matches = matches)?.let(slotLocals::get)
 
-    /** Records that [node] measured [size] in pixels at [density]. */
+    /** Records that [node] measured [size] in pixels at [density]. The measure block that calls it reads the round. */
     fun componentMeasured(node: DocumentNode.Component, size: IntSize, density: Float) {
+        measureRound.intValue
         sizes[node.id] = ComponentSize(
             node = node,
             size = size,
diff --git a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt
index 2ffc596..287aa64 100644
--- a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt
+++ b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt
@@ -81,17 +81,10 @@ internal class PendingMeasure(
         var arrival: PrecomposedSlotHandle? = null
         var waits = false
         try {
-            val written = statesWrittenWhile(limit = OWN_STATES + 1) {
-                val slot = slots.precompose(slotId = PENDING_SLOT, content = content)
-                arrival = slot
-                if (slot.placeablesCount > 0) {
-                    slot.premeasure(index = 0, constraints = Constraints())
-                    repeat(times = EFFECT_TURNS) { yield() }
-                }
-            }
+            val written = measureOnce(onSlot = { slot -> arrival = slot })
             if (isPending(next)) {
                 waits = !confirms(next = next, slot = arrival, shown = shown, written = written)
-                if (!waits) onConfirmed(next.revision)
+                if (!waits) onConfirmed(next.revision) else forgetSizesBefore(written = written, slot = arrival)
             }
         } finally {
             offScreen = null
@@ -104,11 +97,27 @@ internal class PendingMeasure(
     }
 
     /** Composes and measures the held document now, so that it does not wait for a measure pass of the host. */
-    fun composeHeld() {
+    suspend fun composeHeld() {
         if (held == null || held !== document || waiting != null) return
-        val handle = slots.precompose(slotId = PENDING_SLOT, content = content)
-        waiting = handle
-        if (handle.placeablesCount > 0) handle.premeasure(index = 0, constraints = Constraints())
+        val written = measureOnce(onSlot = { slot -> waiting = slot })
+        forgetSizesBefore(written = written, slot = waiting)
+        offScreen = null
+    }
+
+    private suspend fun measureOnce(onSlot: (PrecomposedSlotHandle) -> Unit): List<Any> =
+        statesWrittenWhile(limit = OWN_STATES + 1) {
+            val slot = slots.precompose(slotId = PENDING_SLOT, content = content)
+            onSlot(slot)
+            if (slot.placeablesCount > 0) {
+                slot.premeasure(index = 0, constraints = Constraints())
+                repeat(times = EFFECT_TURNS) { yield() }
+            }
+        }
+
+    /** A size from before a component wrote state may be old, and only a layout of the host can measure it again. */
+    private fun forgetSizesBefore(written: List<Any>, slot: PrecomposedSlotHandle?) {
+        val sizes = offScreen?.sizes ?: return
+        if (slot != null && slot.placeablesCount > 0 && !written.all(sizes.owns)) sizes.forgetSizes()
     }
 
     /** Disposes a slot that no layout took over. */
```

## Patch B, the test

```diff
diff --git a/consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenNotMeasuredTest.kt b/consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenNotMeasuredTest.kt
index 1cee115..8975920 100644
--- a/consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenNotMeasuredTest.kt
+++ b/consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenNotMeasuredTest.kt
@@ -4,8 +4,10 @@ import androidx.compose.foundation.layout.Box
 import androidx.compose.foundation.layout.size
 import androidx.compose.foundation.text.BasicText
 import androidx.compose.runtime.Composable
+import androidx.compose.runtime.LaunchedEffect
 import androidx.compose.runtime.getValue
 import androidx.compose.runtime.mutableStateOf
+import androidx.compose.runtime.remember
 import androidx.compose.runtime.setValue
 import androidx.compose.ui.ImageComposeScene
 import androidx.compose.ui.Modifier
@@ -32,6 +34,7 @@ import kotlin.test.assertFalse
 import kotlin.test.assertTrue
 import kotlin.time.Duration.Companion.milliseconds
 import kotlin.time.Duration.Companion.seconds
+import kotlinx.coroutines.Dispatchers
 import kotlinx.coroutines.delay
 import kotlinx.coroutines.withTimeout
 
@@ -47,6 +50,7 @@ private const val OLD_TEXT = "Old screen"
 private const val WIDTH_DP = 100f
 private const val HEIGHT_DP = 40f
 private const val DIFFERENT_HEIGHT_DP = 41f
+private const val GROWN_HEIGHT_DP = 60f
 private val TAKE_TIMEOUT = 5.seconds
 private val POLL_INTERVAL = 16.milliseconds
 
@@ -180,6 +184,70 @@ class SsrScreenNotMeasuredTest {
         )
     }
 
+    @Test
+    fun `given a host that stopped measuring, when a component grows from an effect, then its old size is not used`() {
+        assertOldSizeIsNotUsed(beforeArrival = {})
+    }
+
+    @Test
+    fun `given a live screen a frame behind, when an unmeasured component grows, then its old size is not used`() {
+        assertOldSizeIsNotUsed(
+            beforeArrival = { connection ->
+                connection.deliver(
+                    message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
+                )
+            },
+        )
+    }
+
+    private fun assertOldSizeIsNotUsed(beforeArrival: (FakeConnection) -> Unit) {
+        // Arrange
+        val connection = FakeConnection()
+        val host = GoneHost()
+        deliverShownText(connection = connection)
+        val bindings = ComponentBindings {
+            bind(CARD) {
+                var height by remember { mutableStateOf(value = HEIGHT_DP) }
+                LaunchedEffect(Unit) { height = GROWN_HEIGHT_DP }
+                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp))
+            }
+        }
+
+        // Act
+        var reportedWhileGone = emptyList<Measurement>()
+        runSsrScreen(
+            connection = connection,
+            bindings = bindings,
+            context = Dispatchers.Main,
+            host = host::Host,
+        ) { scene ->
+            scene.awaitShownAndAnswered(connection = connection)
+            host.measures = false
+            scene.render().close()
+            beforeArrival(connection)
+            deliverPendingCard(connection = connection)
+            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
+            reportedWhileGone = connection.measured()
+            host.measures = true
+            scene.renderUntil { connection.measured().isNotEmpty() }
+        }
+
+        // Assert
+        assertEquals(
+            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = false),
+            actual = connection.applied().last(),
+        )
+        assertEquals(expected = emptyList(), actual = reportedWhileGone)
+        assertEquals(
+            expected = listOf(Measurement(id = CARD_ID, width = WIDTH_DP, height = GROWN_HEIGHT_DP)),
+            actual = connection.measured(),
+        )
+    }
+
+    private fun FakeConnection.measured() = messagesAfterIntroduction()
+        .filterIsInstance<ConsumerMessage.ComponentMeasured>()
+        .flatMap { report -> report.components }
+
     private fun deliverShownText(connection: FakeConnection) {
         connection.deliver(message = ACCEPTED)
         connection.deliver(
```

## The slot change of question 2, as it was tried

Throwaway code, without its own test and not checked with detekt. `PendingScreen` also passes `keepsSlotLocals = false` to `rememberMeasuredTree`.

```diff
diff --git a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ComponentSlots.kt b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ComponentSlots.kt
index 56e98e7..46e73bc 100644
--- a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ComponentSlots.kt
+++ b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ComponentSlots.kt
@@ -2,7 +2,8 @@ package dev.tonholo.ssrcompose.consumer.internal.document
 
 import androidx.compose.runtime.Composable
 import androidx.compose.runtime.getValue
-import androidx.compose.runtime.mutableStateMapOf
+import androidx.compose.runtime.MutableState
+import androidx.compose.runtime.referentialEqualityPolicy
 import androidx.compose.runtime.mutableStateOf
 import androidx.compose.runtime.setValue
 import androidx.compose.runtime.snapshots.Snapshot
@@ -16,13 +17,14 @@ private val composedCopies = AtomicLong(value = 0L)
 
 /** The slots of component [componentId], as its binding's scope reaches them. */
 internal class ComponentSlots(val componentId: Int, host: SlotHost) {
-    private val contents = mutableStateMapOf<String, SlotContent>()
+    private val contents = HashMap<String, MutableState<SlotContent?>>()
     private val composables = HashMap<String, @Composable () -> Unit>()
 
     var host: SlotHost by mutableStateOf(value = host)
         private set
 
-    fun contentOf(name: String): SlotContent? = contents[name]
+    fun contentOf(name: String): SlotContent? =
+        contents.getOrPut(key = name) { mutableStateOf(value = null, policy = referentialEqualityPolicy()) }.value
 
     /** The composable of the slot [name], the same one for as long as the slot is given. */
     fun composableOf(name: String): @Composable () -> Unit =
@@ -36,10 +38,10 @@ internal class ComponentSlots(val componentId: Int, host: SlotHost) {
     /** Sets the latest contents and host, without subscribing the caller to them. */
     fun update(next: Map<String, SlotContent>, host: SlotHost) {
         Snapshot.withoutReadObservation {
-            contents.keys.retainAll { name -> name in next }
+            contents.forEach { [name, content] -> if (name !in next) content.value = null }
             composables.keys.retainAll { name -> name in next }
             next.forEach { [name, content] ->
-                if (contents[name] !== content) contents[name] = content
+                contents.getOrPut(key = name) { mutableStateOf(value = content, policy = referentialEqualityPolicy()) }.value = content
             }
             this.host = host
         }
diff --git a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/SlotContentBox.kt b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/SlotContentBox.kt
index ef30df2..eae2420 100644
--- a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/SlotContentBox.kt
+++ b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/SlotContentBox.kt
@@ -92,8 +92,10 @@ internal fun slotComposable(name: String, slots: ComponentSlots): @Composable ()
     DisposableEffect(host, copy) {
         onDispose { host.slotGone(copy = copy) }
     }
-    val context = currentCompositionLocalContext
-    SideEffect { host.slotLocalsChanged(copy = copy, context = context) }
+    if (host.keepsSlotLocals) {
+        val context = currentCompositionLocalContext
+        SideEffect { host.slotLocalsChanged(copy = copy, context = context) }
+    }
     SlotContentBox(
         content = slots.contentOf(name = name),
         onMeasured = { constraints -> host.slotMeasured(copy = copy, constraints = constraints) },
diff --git a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/SlotHost.kt b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/SlotHost.kt
index df7ecd6..176d5c2 100644
--- a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/SlotHost.kt
+++ b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/SlotHost.kt
@@ -6,6 +6,8 @@ import dev.tonholo.ssrcompose.core.document.DocumentNode
 
 /** What the slots of one document tree report their spaces to and draw their nodes with. */
 internal interface SlotHost : SlotSpaceReporter {
+    val keepsSlotLocals: Boolean get() = true
+
     /** [copy] was composed under [context]. */
     fun slotLocalsChanged(copy: SlotCopy, context: CompositionLocalContext)
 
diff --git a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredTree.kt b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredTree.kt
index 93e0450..f311e08 100644
--- a/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredTree.kt
+++ b/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredTree.kt
@@ -23,6 +23,7 @@ internal class MeasuredTree(
     private val problems: PlacedProblems,
     private val sizes: MeasuredSizes,
     private val owns: (Int) -> Boolean,
+    override val keepsSlotLocals: Boolean = true,
 ) : SlotHost, SlotSpaceReporter by sizes {
     @Composable
     fun Component(node: DocumentNode.Component, modifier: Modifier = Modifier) {
@@ -52,6 +53,7 @@ internal fun rememberMeasuredTree(
     problems: PlacedProblems,
     sizes: MeasuredSizes,
     owns: (Int) -> Boolean = { true },
+    keepsSlotLocals: Boolean = true,
 ): MeasuredTree = remember(components, problems, sizes, owns) {
-    MeasuredTree(components = components, problems = problems, sizes = sizes, owns = owns)
+    MeasuredTree(components = components, problems = problems, sizes = sizes, owns = owns, keepsSlotLocals = keepsSlotLocals)
 }
```
