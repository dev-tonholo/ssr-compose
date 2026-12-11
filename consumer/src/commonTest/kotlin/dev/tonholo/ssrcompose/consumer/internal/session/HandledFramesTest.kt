@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val EXPECTED_REVISION = 3L
private const val OTHER_REVISION = 4L

class HandledFramesTest {
    @Test
    fun `given an expected revision, when it is handled as shown, then the wait returns true`() = runTest {
        // Arrange
        val frames = HandledFrames()
        frames.expect(revision = EXPECTED_REVISION)
        val waiting = async { frames.await(revision = EXPECTED_REVISION) }
        runCurrent()

        // Act
        frames.handled(revision = EXPECTED_REVISION, shown = true)
        runCurrent()

        // Assert
        assertEquals(expected = true, actual = waiting.await())
    }

    @Test
    fun `given an expected revision, when it is handled as not shown, then the wait returns false`() = runTest {
        // Arrange
        val frames = HandledFrames()
        frames.expect(revision = EXPECTED_REVISION)
        val waiting = async { frames.await(revision = EXPECTED_REVISION) }
        runCurrent()

        // Act
        frames.handled(revision = EXPECTED_REVISION, shown = false)
        runCurrent()

        // Assert
        assertEquals(expected = false, actual = waiting.await())
    }

    @Test
    fun `given a revision handled before the wait starts, when it waits, then it returns at once`() = runTest {
        // Arrange
        val frames = HandledFrames()
        frames.expect(revision = EXPECTED_REVISION)
        frames.handled(revision = EXPECTED_REVISION, shown = true)

        // Act
        val waiting = async { frames.await(revision = EXPECTED_REVISION) }
        runCurrent()

        // Assert
        assertEquals(expected = true, actual = waiting.await())
    }

    @Test
    fun `given an expected revision, when another revision is handled, then the wait goes on`() = runTest {
        // Arrange
        val frames = HandledFrames()
        frames.expect(revision = EXPECTED_REVISION)
        val waiting = async { frames.await(revision = EXPECTED_REVISION) }
        runCurrent()

        // Act
        frames.handled(revision = OTHER_REVISION, shown = true)
        runCurrent()

        // Assert
        assertFalse(actual = waiting.isCompleted)
        waiting.cancel()
    }

    @Test
    fun `given an expected revision, when it is handled twice, then the first answer stands`() = runTest {
        // Arrange
        val frames = HandledFrames()
        frames.expect(revision = EXPECTED_REVISION)
        val waiting = async { frames.await(revision = EXPECTED_REVISION) }
        runCurrent()

        // Act
        frames.handled(revision = EXPECTED_REVISION, shown = false)
        frames.handled(revision = EXPECTED_REVISION, shown = true)
        runCurrent()

        // Assert
        assertEquals(expected = false, actual = waiting.await())
    }

    @Test
    fun `given an expected revision, when it is abandoned, then the wait returns null`() = runTest {
        // Arrange
        val frames = HandledFrames()
        frames.expect(revision = EXPECTED_REVISION)
        val waiting = async { frames.await(revision = EXPECTED_REVISION) }
        runCurrent()

        // Act
        frames.abandon()
        runCurrent()

        // Assert
        assertNull(actual = waiting.await())
    }

    @Test
    fun `given an expected revision, when another one is expected, then the first wait returns null`() = runTest {
        // Arrange
        val frames = HandledFrames()
        frames.expect(revision = EXPECTED_REVISION)
        val firstWait = async { frames.await(revision = EXPECTED_REVISION) }
        runCurrent()

        // Act
        frames.expect(revision = OTHER_REVISION)
        runCurrent()

        // Assert
        assertNull(actual = firstWait.await())
    }

    @Test
    fun `given a revision that is not expected, when it waits, then it returns null at once`() = runTest {
        // Arrange
        val frames = HandledFrames()

        // Act
        val waiting = async { frames.await(revision = EXPECTED_REVISION) }
        runCurrent()

        // Assert
        assertTrue(actual = waiting.isCompleted)
        assertNull(actual = waiting.await())
    }

    @Test
    fun `given a waiter that expects again on resume, when the frame is abandoned, then the new one stays`() =
        runTest {
            // Arrange
            val frames = HandledFrames()
            frames.expect(revision = EXPECTED_REVISION)
            val waiter = async(context = UnconfinedTestDispatcher(scheduler = testScheduler)) {
                frames.await(revision = EXPECTED_REVISION)
                frames.expect(revision = OTHER_REVISION)
                frames.await(revision = OTHER_REVISION)
            }

            // Act
            frames.abandon()
            frames.handled(revision = OTHER_REVISION, shown = true)
            runCurrent()

            // Assert
            assertEquals(expected = true, actual = waiter.await())
        }
}
