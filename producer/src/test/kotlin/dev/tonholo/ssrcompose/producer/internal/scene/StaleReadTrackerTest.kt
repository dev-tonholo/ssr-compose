package dev.tonholo.ssrcompose.producer.internal.scene

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking

class StaleReadTrackerTest {
    @Test
    fun `given a state written during a step and read after, when the step closes, then the state is touched once`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var announcements = 0
        val tracker = StaleReadTracker()
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }

        try {
            // Act
            tracker.trackStep {
                writeInMutableSnapshot { state.value = UPDATED_VALUE }
                state.value
            }

            // Assert
            assertEquals(expected = EXPECTED_WRITE_PLUS_TOUCH, actual = announcements)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a state written during a step and not read, when the step closes, then the state is not touched`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var announcements = 0
        val tracker = StaleReadTracker()
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }

        try {
            // Act
            tracker.trackStep {
                writeInMutableSnapshot { state.value = UPDATED_VALUE }
            }

            // Assert
            assertEquals(expected = EXPECTED_WRITE_ONLY, actual = announcements)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a state written outside a step and read in a step, when the step closes, then the state is not touched`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var announcements = 0
        val tracker = StaleReadTracker()
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }

        try {
            writeInMutableSnapshot { state.value = UPDATED_VALUE }
            announcements = 0

            // Act
            tracker.trackStep {
                state.value
            }

            // Assert
            assertEquals(expected = EXPECTED_NO_ANNOUNCEMENTS, actual = announcements)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a state read before it is written during a step, when the step closes, then the state is not touched`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var announcements = 0
        val tracker = StaleReadTracker()
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }

        try {
            // Act
            tracker.trackStep {
                state.value
                writeInMutableSnapshot { state.value = UPDATED_VALUE }
            }

            // Assert
            assertEquals(expected = EXPECTED_WRITE_ONLY, actual = announcements)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a stale read touched at step close, when the touch applies, then the global write observer does not fire`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var globalWrites = 0
        var nextStepAnnouncements = 0
        val tracker = StaleReadTracker()
        val writeHandle = Snapshot.registerGlobalWriteObserver { written ->
            if (written === state) globalWrites++
        }
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) nextStepAnnouncements++
        }

        try {
            // Act
            tracker.trackStep {
                writeInMutableSnapshot { state.value = UPDATED_VALUE }
                globalWrites = 0
                state.value
            }
            nextStepAnnouncements = 0
            tracker.trackStep {
                state.value
            }

            // Assert
            assertEquals(expected = EXPECTED_NO_ANNOUNCEMENTS, actual = globalWrites)
            assertEquals(expected = EXPECTED_NO_ANNOUNCEMENTS, actual = nextStepAnnouncements)
        } finally {
            applyHandle.dispose()
            writeHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a concurrent write before touch apply, when the touch conflicts, then the conflict is ignored`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        val conflictingWriterValue = "$UPDATED_VALUE-$CONFLICT_VALUE_START"
        var announcements = 0
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }
        val tracker = StaleReadTracker(
            takeMutableSnapshot = {
                val snapshot = Snapshot.takeMutableSnapshot()
                writeInMutableSnapshot { state.value = conflictingWriterValue }
                snapshot
            },
        )

        try {
            // Act
            tracker.trackStep {
                writeInMutableSnapshot { state.value = UPDATED_VALUE }
                state.value
            }
            val announcementsAfterConflict = announcements
            tracker.trackStep {
                state.value
            }

            // Assert
            assertEquals(expected = conflictingWriterValue, actual = state.value)
            assertEquals(expected = EXPECTED_CONFLICT_ANNOUNCEMENTS, actual = announcementsAfterConflict)
            assertEquals(expected = EXPECTED_CONFLICT_ANNOUNCEMENTS, actual = announcements)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a state written on another thread during a layout step, when the step closes, then the state is touched`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var announcements = 0
        val tracker = StaleReadTracker()
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }

        try {
            // Act
            tracker.trackLayoutStep {
                thread { writeInMutableSnapshot { state.value = UPDATED_VALUE } }.join()
            }

            // Assert
            assertEquals(expected = EXPECTED_WRITE_PLUS_TOUCH, actual = announcements)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a state written on the step thread during a layout step, when the step closes, then the state is not touched`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var announcements = 0
        val tracker = StaleReadTracker()
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }

        try {
            // Act
            tracker.trackLayoutStep {
                writeInMutableSnapshot { state.value = UPDATED_VALUE }
            }

            // Assert
            assertEquals(expected = EXPECTED_WRITE_ONLY, actual = announcements)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given an apply resuming after step close, when the step has closed, then nothing stays held and next step does not touch it`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        lateinit var capturedApplyObserver: (Set<Any>, Snapshot) -> Unit
        val tracker = StaleReadTracker(
            registerApplyObserver = { observer ->
                capturedApplyObserver = observer
                ObserverHandle {}
            },
        )
        val delayedChanges = DelayedChanges(change = state)
        var nextStepAnnouncements = 0
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) nextStepAnnouncements++
        }

        try {
            // Act
            var applyThread: Thread? = null
            tracker.trackStep {
                applyThread = thread {
                    capturedApplyObserver(delayedChanges, Snapshot.current)
                }
                delayedChanges.awaitStart()
            }
            delayedChanges.resume()
            applyThread?.join()
            val heldAfterClose = tracker.heldWriteCount
            nextStepAnnouncements = 0
            tracker.trackStep {
                state.value
            }

            // Assert
            assertEquals(expected = EXPECTED_NO_ANNOUNCEMENTS, actual = heldAfterClose)
            assertEquals(expected = EXPECTED_NO_ANNOUNCEMENTS, actual = nextStepAnnouncements)
        } finally {
            delayedChanges.resume()
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given an apply resuming in a later step, when that step closes, then it does not touch the state`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        lateinit var capturedApplyObserver: (Set<Any>, Snapshot) -> Unit
        val tracker = StaleReadTracker(
            registerApplyObserver = { observer ->
                capturedApplyObserver = observer
                ObserverHandle {}
            },
        )
        val delayedChanges = DelayedChanges(change = state)
        var announcements = 0
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }

        try {
            // Act
            var applyThread: Thread? = null
            tracker.trackLayoutStep {
                applyThread = thread {
                    capturedApplyObserver(delayedChanges, Snapshot.current)
                }
                delayedChanges.awaitStart()
            }
            tracker.trackLayoutStep {
                delayedChanges.resume()
                applyThread?.join()
            }

            // Assert
            assertEquals(expected = EXPECTED_NO_ANNOUNCEMENTS, actual = announcements)
        } finally {
            delayedChanges.resume()
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a step with no foreign write, when the step closes, then heldWriteCount is zero and nothing is touched`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var announcements = 0
        val tracker = StaleReadTracker()
        val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
            if (state in changed) announcements++
        }

        try {
            // Act
            tracker.trackStep {
                state.value
            }

            // Assert
            assertEquals(expected = EXPECTED_NO_ANNOUNCEMENTS, actual = tracker.heldWriteCount)
            assertEquals(expected = EXPECTED_NO_ANNOUNCEMENTS, actual = announcements)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given one notice with several states in a layout step, when it closes, then one notice names them all`() {
        // Arrange
        val states = List(SEVERAL_STATES) { mutableStateOf(INITIAL_VALUE) }
        val notices = mutableListOf<Set<Any>>()
        val tracker = StaleReadTracker()
        val applyHandle = recordNotices(states = states, notices = notices)

        try {
            // Act
            tracker.trackLayoutStep {
                thread { writeInMutableSnapshot { states.forEach { it.value = UPDATED_VALUE } } }.join()
            }

            // Assert
            assertEquals(expected = listOf<Set<Any>>(states.toSet(), states.toSet()), actual = notices)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given several written states read in a step, when it closes, then one notice names the states read`() {
        // Arrange
        val states = List(SEVERAL_STATES) { mutableStateOf(INITIAL_VALUE) }
        val read = states.drop(1)
        val notices = mutableListOf<Set<Any>>()
        val tracker = StaleReadTracker()
        val applyHandle = recordNotices(states = states, notices = notices)

        try {
            // Act
            tracker.trackStep {
                writeInMutableSnapshot { states.forEach { it.value = UPDATED_VALUE } }
                read.forEach { it.value }
            }

            // Assert
            assertEquals(expected = listOf<Set<Any>>(states.toSet(), read.toSet()), actual = notices)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given one state written again before the apply, when the step closes, then the others are announced`() {
        // Arrange
        val states = List(SEVERAL_STATES) { mutableStateOf(INITIAL_VALUE) }
        val conflicting = states.first()
        val others = states.drop(1)
        val notices = mutableListOf<Set<Any>>()
        val tracker = StaleReadTracker(
            takeMutableSnapshot = {
                Snapshot.takeMutableSnapshot().also {
                    thread { writeInMutableSnapshot { conflicting.value = CONFLICTING_VALUE } }.join()
                }
            },
        )
        val applyHandle = recordNotices(states = states, notices = notices)

        try {
            // Act
            tracker.trackLayoutStep {
                thread { writeInMutableSnapshot { states.forEach { it.value = UPDATED_VALUE } } }.join()
            }

            // Assert
            assertEquals(
                expected = others.map { EXPECTED_WRITE_PLUS_TOUCH },
                actual = others.map { state -> notices.count { state in it } },
            )
            assertEquals(expected = CONFLICTING_VALUE, actual = conflicting.value)
        } finally {
            applyHandle.dispose()
            tracker.close()
        }
    }

    @Test
    fun `given a step with nothing to announce, when it closes, then no snapshot is taken`() {
        // Arrange
        val state = mutableStateOf(INITIAL_VALUE)
        var snapshotsTaken = 0
        val tracker = StaleReadTracker(
            takeMutableSnapshot = {
                snapshotsTaken++
                Snapshot.takeMutableSnapshot()
            },
        )

        try {
            // Act
            tracker.trackStep { state.value }
            tracker.trackLayoutStep { state.value }

            // Assert
            assertEquals(expected = EXPECTED_NO_SNAPSHOTS, actual = snapshotsTaken)
        } finally {
            tracker.close()
        }
    }

    private fun recordNotices(states: List<Any>, notices: MutableList<Set<Any>>): ObserverHandle =
        Snapshot.registerApplyObserver { changed, _ ->
            val named = states.filter { it in changed }.toSet()
            if (named.isNotEmpty()) notices += named
        }

    private fun writeInMutableSnapshot(block: () -> Unit) {
        val snapshot = Snapshot.takeMutableSnapshot()
        try {
            snapshot.enter(block)
            snapshot.apply().check()
        } finally {
            snapshot.dispose()
        }
    }

    private class DelayedChanges(private val change: Any) : AbstractSet<Any>() {
        private val started = CompletableDeferred<Unit>()
        private val released = CountDownLatch(1)

        override val size: Int get() = 1

        override fun iterator(): Iterator<Any> {
            started.complete(Unit)
            released.await()
            return setOf(change).iterator()
        }

        fun awaitStart() = runBlocking { started.await() }

        fun resume() = released.countDown()
    }

    private companion object {
        const val INITIAL_VALUE = "initial"
        const val UPDATED_VALUE = "updated"
        const val CONFLICT_VALUE_START = 1
        const val CONFLICTING_VALUE = "conflicting"
        const val SEVERAL_STATES = 4
        const val EXPECTED_NO_SNAPSHOTS = 0
        const val EXPECTED_NO_ANNOUNCEMENTS = 0
        const val EXPECTED_WRITE_ONLY = 1
        const val EXPECTED_WRITE_PLUS_TOUCH = 2
        const val EXPECTED_CONFLICT_ANNOUNCEMENTS = 2
    }
}
