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
    fun `given a global write on the step thread during a layout step notified from another thread, when the step closes, then the state is not touched`() {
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
                state.value = UPDATED_VALUE
                thread { Snapshot.sendApplyNotifications() }.join()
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
        val inOnApply = CompletableDeferred<Unit>()
        val releaseOnApply = CountDownLatch(1)
        val delayedChanges = object : AbstractSet<Any>() {
            private val delegate = setOf(state)
            override val size: Int get() = delegate.size
            override fun iterator(): Iterator<Any> {
                inOnApply.complete(Unit)
                releaseOnApply.await()
                return delegate.iterator()
            }
        }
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
                runBlocking { inOnApply.await() }
            }
            releaseOnApply.countDown()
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
            releaseOnApply.countDown()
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

    private fun writeInMutableSnapshot(block: () -> Unit) {
        val snapshot = Snapshot.takeMutableSnapshot()
        try {
            snapshot.enter(block)
            snapshot.apply().check()
        } finally {
            snapshot.dispose()
        }
    }

    private companion object {
        const val INITIAL_VALUE = "initial"
        const val UPDATED_VALUE = "updated"
        const val CONFLICT_VALUE_START = 1
        const val EXPECTED_NO_ANNOUNCEMENTS = 0
        const val EXPECTED_WRITE_ONLY = 1
        const val EXPECTED_WRITE_PLUS_TOUCH = 2
        const val EXPECTED_CONFLICT_ANNOUNCEMENTS = 2
    }
}
