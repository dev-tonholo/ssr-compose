package dev.tonholo.ssrcompose.producer.internal.measuring

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FIRST = 1L
private const val SECOND = 2L
private const val THIRD = 3L
private const val UNKNOWN = 99L
private const val THREE_FRAMES = 3

class SendWindowTest {
    @Test
    fun `given a new window, when asked, then it has room`() {
        // Arrange
        val window = SendWindow()

        // Act
        val hasRoom = window.hasRoom

        // Assert
        assertTrue(actual = hasRoom)
    }

    @Test
    fun `given a frame sent, when asked, then the window has no room`() {
        // Arrange
        val window = SendWindow()

        // Act
        window.sent(revision = FIRST)

        // Assert
        assertFalse(actual = window.hasRoom)
    }

    @Test
    fun `given a frame sent, when that revision is acknowledged, then the window has room`() {
        // Arrange
        val window = SendWindow()
        window.sent(revision = FIRST)

        // Act
        window.applied(revision = FIRST)

        // Assert
        assertTrue(actual = window.hasRoom)
    }

    @Test
    fun `given a frame sent, when another revision is acknowledged, then the window stays closed`() {
        // Arrange
        val window = SendWindow()
        window.sent(revision = FIRST)

        // Act
        window.applied(revision = UNKNOWN)

        // Assert
        assertFalse(actual = window.hasRoom)
    }

    @Test
    fun `given a frame acknowledged, when it is acknowledged again, then the next frame stays unacknowledged`() {
        // Arrange
        val window = SendWindow()
        window.sent(revision = FIRST)
        window.applied(revision = FIRST)
        window.sent(revision = SECOND)

        // Act
        window.applied(revision = FIRST)

        // Assert
        assertFalse(actual = window.hasRoom)
    }

    @Test
    fun `given three frames out, when the second is acknowledged, then the first is acknowledged with it`() {
        // Arrange
        val window = SendWindow(framesInFlight = THREE_FRAMES)
        window.sent(revision = FIRST)
        window.sent(revision = SECOND)
        window.sent(revision = THIRD)

        // Act
        window.applied(revision = SECOND)
        window.sent(revision = THIRD + 1)
        val roomWithOneStillOut = window.hasRoom
        window.applied(revision = THIRD)

        // Assert
        assertTrue(actual = roomWithOneStillOut)
        assertTrue(actual = window.hasRoom)
    }
}
