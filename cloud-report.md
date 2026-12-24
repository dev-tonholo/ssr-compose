# Run report: 472 queue state flow

## Verdict

Stopped before the commit, as the brief asks. A retry of `update` that redoes a compaction costs far more than 5 ms. It can also starve the caller of `offer`.

There is no code commit. The branch `refactor/472/measuring-event-queue` was not pushed. Its last commit is the base, `fb75ea90`. The draft change is at the end of this file as a patch. It passes the tests and detekt.

## The finding

One `offer` that compacts at the limits (300,000 queued measurements, then one more), 20 timed runs after 10 warm-up runs, on the draft:

| Queue content | min | median | max |
|---|---|---|---|
| 1 big report | 37.7 ms | 89.3 ms | 163.4 ms |
| 63 reports | 37.2 ms | 83.4 ms | 108.8 ms |

The old code gives about the same (medians 82.2 ms and 90.3 ms), because compaction did not change.

`update` redoes its function whenever the state changed in the meantime. So I timed one compacting `offer` while another caller offered `Applied` in a loop for 3 s:

| Other caller offers every | The compacting `offer` returned after |
|---|---|
| 1 ms | 3.10 s |
| 10 ms | 3.10 s |
| 100 ms | 0.18 s |

With a pause shorter than one compaction, the compacting call did not return until the stream stopped. With the old lock it waits for no one, or for one short offer. So the design changes behaviour under contention, and the goal says behaviour does not change.

A `takeAll` in the middle also makes the compaction run again, but that second run is on the empty state and is cheap.

## Question for the owner

How should #472 treat `MeasuringEventQueue`? I took the choice that changes less: nothing is committed and the lock stays.

1. Keep the lock and record the exception to the rule. This is my recommendation.
2. Accept the draft and its starvation risk. How often real callers offer during a compaction was not measured.
3. Ask for a new design where compaction does not run inside `update`. It has to keep the queue bounded while the scene thread is held. I have no such design that I tested.

## Draft: what was run

| Command | Exit code |
|---|---|
| `./gradlew :producer:test --tests '*MeasuringEventQueueTest' --tests '*LiveScreenReportQueueTest' --tests '*ThrowawayTest'` | 0 |
| `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest --continue`, first try | 1 |
| the same, after moving `collectRevisions` out of the class | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The first try failed on detekt `TooManyFunctions` (12 functions, at most 11).

`git grep -n "synchronized" -- producer/src/main` on the draft found only `internal/scene/SceneLock.kt`.

Every Gradle run that finished used `-I <init script outside the repository>`. Maven Central rate limited this machine (HTTP 429 and 404 with `retry-after`), so the script pointed Gradle at Google's Maven Central mirror. No file in the repository changed for this. The Gradle runs before that failed on dependency resolution with exit code 1.

## Tests

The two new tests pass on the old code (0 failures in 50 runs each), since this is a refactor. So there is no red run before the change. The red output comes from the breaks. Each break was run 50 times and then undone by restoring the file.

| Break | many threads test | drain test |
|---|---|---|
| `state.value = state.value.adding(event)` in `offer` | 50/50 failed | 50/50 failed |
| `takeAll` reads `state.value`, then sets the empty state | 0/50 failed | 49/50 failed |

Both failing tests failed on this assertion:

```
assertEquals(expected = (0 until CONCURRENT_REPORTS).toList(), actual = drainedIds.sorted())
```

With the second break the many threads test is expected to pass, because nothing drains while it offers.

In the many threads test (8 offerers, 4,000 offers, no compaction), `update` ran its function again between 2,029 and 8,586 times per run, median 4,999, over 50 runs. That is more than one retry per offer. These retries are cheap because nothing compacts.

## Timing of 100,000 offers

One measurement each, 1,000 component ids in turn, one revision, never drained, ms per run:

| Code | Runs |
|---|---|
| before | 206, 191, 238, 224, 244 |
| draft | 305, 268, 290, 249, 231 |

The two series ran in different JVMs (the second with `--no-daemon` and other test classes), so read small differences with care.

## Skipped and noticed

- The full check was not run, since there is no code commit.
- No device steps. None apply.
- No sentence in `docs`, `specs` or `.ai` about this class became false.
- The remote default head was two commits ahead of `fb75ea90` when this run started. I used the base the brief names.

## Draft patch

```diff
diff --git a/producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueue.kt b/producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueue.kt
index 5d52f85..1d05fd6 100644
--- a/producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueue.kt
+++ b/producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueue.kt
@@ -3,6 +3,9 @@ package dev.tonholo.ssrcompose.producer.internal.measuring
 import dev.tonholo.ssrcompose.core.document.Measurement
 import java.util.TreeSet
 import kotlinx.coroutines.channels.Channel
+import kotlinx.coroutines.flow.MutableStateFlow
+import kotlinx.coroutines.flow.getAndUpdate
+import kotlinx.coroutines.flow.update
 import kotlinx.coroutines.selects.SelectClause1
 
 private const val MAX_QUEUED_MEASUREMENTS = 300_000
@@ -30,77 +33,89 @@ internal class MeasuringEventQueue(
         var extraCalls: Int,
     )
 
-    private val lock = Any()
-    private val events = ArrayDeque<MeasuringEvent>()
-    private var latestApplied: MeasuringEvent.Applied? = null
+    private class QueueState(
+        val events: List<MeasuringEvent> = emptyList(),
+        val latestApplied: MeasuringEvent.Applied? = null,
+        val measurementsCount: Int = 0,
+        val slotSpacesCount: Int = 0,
+    )
+
+    private val state = MutableStateFlow(value = QueueState())
     private val wake = Channel<Unit>(capacity = Channel.CONFLATED)
-    private var measurementsCount: Int = 0
-    private var slotSpacesCount: Int = 0
 
     /** Select clause that fires when new events may be waiting. */
     val onWake: SelectClause1<Unit> get() = wake.onReceive
 
     /** Number of measurements currently queued. */
-    val queuedMeasurements: Int get() = synchronized(lock) { measurementsCount }
+    val queuedMeasurements: Int get() = state.value.measurementsCount
 
     /** Number of events currently queued. */
-    val queuedEventCount: Int get() = synchronized(lock) { events.size }
+    val queuedEventCount: Int get() = state.value.events.size
 
     /** Adds [event] and wakes the scene thread, collapsing context changes or compacting if over bound. */
     fun offer(event: MeasuringEvent) {
-        synchronized(lock) {
-            when (event) {
-                MeasuringEvent.ContextChanged -> {
-                    events.clear()
-                    measurementsCount = 0
-                    slotSpacesCount = 0
-                    events.addLast(event)
-                }
-                is MeasuringEvent.Reported -> {
-                    events.addLast(event)
-                    measurementsCount += event.components.size
-                    slotSpacesCount += event.slotSpaces()
-                    if (isOverBound()) compact()
-                }
-                is MeasuringEvent.FoldedRevisions -> events.addLast(event)
-                is MeasuringEvent.Applied -> latestApplied = event
-            }
-        }
+        state.update { current -> current.adding(event = event) }
         wake.trySend(Unit)
     }
 
     /** Drains all waiting events in order and clears the payload counts. */
     fun takeAll(): List<MeasuringEvent> {
         wake.tryReceive()
-        return synchronized(lock) {
-            if (events.isEmpty() && latestApplied == null) return emptyList()
-            val drained = events.toList() + listOfNotNull(latestApplied)
-            events.clear()
-            latestApplied = null
-            measurementsCount = 0
-            slotSpacesCount = 0
-            drained
-        }
+        val taken = state.getAndUpdate { QueueState() }
+        return taken.events + listOfNotNull(taken.latestApplied)
     }
 
-    private fun isOverBound(): Boolean =
+    private fun QueueState.adding(event: MeasuringEvent): QueueState = when (event) {
+        MeasuringEvent.ContextChanged -> QueueState(events = listOf(event), latestApplied = latestApplied)
+        is MeasuringEvent.Reported -> addingReport(report = event)
+        is MeasuringEvent.FoldedRevisions -> QueueState(
+            events = events + event,
+            latestApplied = latestApplied,
+            measurementsCount = measurementsCount,
+            slotSpacesCount = slotSpacesCount,
+        )
+        is MeasuringEvent.Applied -> QueueState(
+            events = events,
+            latestApplied = event,
+            measurementsCount = measurementsCount,
+            slotSpacesCount = slotSpacesCount,
+        )
+    }
+
+    private fun QueueState.addingReport(report: MeasuringEvent.Reported): QueueState {
+        val added = QueueState(
+            events = events + report,
+            latestApplied = latestApplied,
+            measurementsCount = measurementsCount + report.components.size,
+            slotSpacesCount = slotSpacesCount + report.slotSpaces(),
+        )
+        return if (added.isOverBound()) added.compacted() else added
+    }
+
+    private fun QueueState.isOverBound(): Boolean =
         measurementsCount > maxMeasurements || slotSpacesCount > maxSlotSpaces || events.size > maxEvents
 
-    private fun compact() {
+    private fun QueueState.compacted(): QueueState {
         val lastContextIndex = events.indexOfLast { event -> event is MeasuringEvent.ContextChanged }
         val start = if (lastContextIndex >= 0) lastContextIndex + 1 else 0
-        val revisions = collectRevisions(fromIndex = start)
-        val coalesced = coalesceReported(fromIndex = start)
+        val revisions = collectRevisions(events = events, fromIndex = start)
+        val coalesced = coalesceReported(events = events, fromIndex = start)
         coalesced.forEach { report -> revisions.remove(element = report.revision) }
         val contextSlots = if (lastContextIndex >= 0) 1 else 0
         val maxGroups = (maxEvents - contextSlots - 1).coerceAtLeast(minimumValue = 1)
         val boundedGroups = mergeOverflowGroups(coalesced = coalesced, revisions = revisions, maxGroups = maxGroups)
         capRevisions(revisions = revisions)
-        events.clear()
-        if (lastContextIndex >= 0) events.addLast(MeasuringEvent.ContextChanged)
-        if (revisions.isNotEmpty()) events.addLast(MeasuringEvent.FoldedRevisions(revisions = revisions.toList()))
-        boundedGroups.forEach { report -> events.addLast(report) }
-        recountPayload()
+        val compacted = buildList {
+            if (lastContextIndex >= 0) add(MeasuringEvent.ContextChanged)
+            if (revisions.isNotEmpty()) add(MeasuringEvent.FoldedRevisions(revisions = revisions.toList()))
+            addAll(boundedGroups)
+        }
+        return QueueState(
+            events = compacted,
+            latestApplied = latestApplied,
+            measurementsCount = boundedGroups.sumOf { report -> report.components.size },
+            slotSpacesCount = boundedGroups.sumOf { report -> report.slotSpaces() },
+        )
     }
 
     private fun mergeOverflowGroups(
@@ -130,27 +145,13 @@ internal class MeasuringEventQueue(
         return listOf(merged) + coalesced.subList(fromIndex = mergeCount, toIndex = coalesced.size)
     }
 
-    private fun collectRevisions(fromIndex: Int): TreeSet<Long> {
-        val revisions = TreeSet<Long>()
-        for (index in fromIndex until events.size) {
-            when (val event = events[index]) {
-                is MeasuringEvent.Reported -> revisions.add(element = event.revision)
-                is MeasuringEvent.FoldedRevisions -> revisions.addAll(elements = event.revisions)
-                is MeasuringEvent.Applied,
-                MeasuringEvent.ContextChanged,
-                -> Unit
-            }
-        }
-        return revisions
-    }
-
     private fun capRevisions(revisions: TreeSet<Long>) {
         while (revisions.size > maxFoldedRevisions) {
             revisions.pollFirst()
         }
     }
 
-    private fun coalesceReported(fromIndex: Int): List<MeasuringEvent.Reported> {
+    private fun coalesceReported(events: List<MeasuringEvent>, fromIndex: Int): List<MeasuringEvent.Reported> {
         val latestById = LinkedHashMap<Int, CoalescedEntry>()
         for (index in fromIndex until events.size) {
             val report = events[index] as? MeasuringEvent.Reported ?: continue
@@ -206,20 +207,21 @@ internal class MeasuringEventQueue(
             )
         }
     }
-
-    private fun recountPayload() {
-        var measurements = 0
-        var slots = 0
-        for (event in events) {
-            if (event is MeasuringEvent.Reported) {
-                measurements += event.components.size
-                slots += event.slotSpaces()
-            }
-        }
-        measurementsCount = measurements
-        slotSpacesCount = slots
-    }
 }
 
 private fun MeasuringEvent.Reported.slotSpaces(): Int =
     components.sumOf { measurement -> measurement.slots.size }
+
+private fun collectRevisions(events: List<MeasuringEvent>, fromIndex: Int): TreeSet<Long> {
+    val revisions = TreeSet<Long>()
+    for (index in fromIndex until events.size) {
+        when (val event = events[index]) {
+            is MeasuringEvent.Reported -> revisions.add(element = event.revision)
+            is MeasuringEvent.FoldedRevisions -> revisions.addAll(elements = event.revisions)
+            is MeasuringEvent.Applied,
+            MeasuringEvent.ContextChanged,
+            -> Unit
+        }
+    }
+    return revisions
+}
diff --git a/producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueueTest.kt b/producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueueTest.kt
index 2e617df..3496046 100644
--- a/producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueueTest.kt
+++ b/producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueueTest.kt
@@ -9,6 +9,10 @@ import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
 import kotlin.test.Test
 import kotlin.test.assertEquals
 import kotlin.test.assertNull
+import kotlinx.coroutines.Dispatchers
+import kotlinx.coroutines.launch
+import kotlinx.coroutines.test.runTest
+import kotlinx.coroutines.withContext
 
 private const val COMPONENT_A = 1
 private const val COMPONENT_B = 2
@@ -28,6 +32,10 @@ private const val DISTINCT_REPORTS_OVER_CAP = 65
 private const val EVENT_CAP = 64
 private const val INITIAL_CONTEXT = 0L
 private const val DENSITY_ONE = 1f
+private const val OFFERERS = 8
+private const val REPORTS_PER_OFFERER = 500
+private const val CONCURRENT_REPORTS = OFFERERS * REPORTS_PER_OFFERER
+private const val ABOVE_CONCURRENT_REPORTS = CONCURRENT_REPORTS + 1
 
 class MeasuringEventQueueTest {
     @Test
@@ -367,4 +375,59 @@ class MeasuringEventQueueTest {
             actual = drained,
         )
     }
+
+    @Test
+    fun `given many threads offering at once, when drained, then every report is there once`() = runTest {
+        // Arrange
+        val queue = queueThatNeverCompacts()
+
+        // Act
+        withContext(context = Dispatchers.Default) {
+            repeat(times = OFFERERS) { offerer -> launch { queue.offerReports(offerer = offerer) } }
+        }
+        val drainedIds = queue.takeAll().reportedIds()
+
+        // Assert
+        assertEquals(expected = (0 until CONCURRENT_REPORTS).toList(), actual = drainedIds.sorted())
+    }
+
+    @Test
+    fun `given reports offered while the queue is drained, when all drains are joined, then none is lost or doubled`() =
+        runTest {
+            // Arrange
+            val queue = queueThatNeverCompacts()
+            val drainedIds = mutableListOf<Int>()
+
+            // Act
+            withContext(context = Dispatchers.Default) {
+                val offering = List(size = OFFERERS) { offerer -> launch { queue.offerReports(offerer = offerer) } }
+                while (offering.any { job -> job.isActive }) {
+                    drainedIds += queue.takeAll().reportedIds()
+                }
+            }
+            drainedIds += queue.takeAll().reportedIds()
+
+            // Assert
+            assertEquals(expected = (0 until CONCURRENT_REPORTS).toList(), actual = drainedIds.sorted())
+        }
+
+    private fun queueThatNeverCompacts(): MeasuringEventQueue = MeasuringEventQueue(
+        maxMeasurements = ABOVE_CONCURRENT_REPORTS,
+        maxEvents = ABOVE_CONCURRENT_REPORTS,
+    )
+
+    private fun MeasuringEventQueue.offerReports(offerer: Int) {
+        repeat(times = REPORTS_PER_OFFERER) { index ->
+            val id = offerer * REPORTS_PER_OFFERER + index
+            offer(
+                event = MeasuringEvent.Reported(
+                    revision = REV_1,
+                    components = listOf(Measurement(id = id, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
+                ),
+            )
+        }
+    }
+
+    private fun List<MeasuringEvent>.reportedIds(): List<Int> = filterIsInstance<MeasuringEvent.Reported>()
+        .flatMap { report -> report.components.map { component -> component.id } }
 }
```
