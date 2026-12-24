package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private const val MAX_TWO_TAPS = 2
private val FIRST_TAP = ActionId(value = "a")
private val SECOND_TAP = ActionId(value = "b")
private val THIRD_TAP = ActionId(value = "c")
private val INITIAL = liveSetup()
private val NARROW = INITIAL.copy(widthPx = 100)
private val WIDE = INITIAL.copy(widthPx = 200)

class ScreenInputQueueTest {
    @Test
    fun `given setups with no tap between them, when taken, then only the newest is there`() {
        // Arrange
        val queue = ScreenInputQueue(initial = INITIAL)

        // Act
        queue.offerSetup(setup = NARROW)
        queue.offerSetup(setup = WIDE)

        // Assert
        assertEquals(expected = listOf<ScreenInput>(ScreenInput.Resize(setup = WIDE)), actual = queue.takeAll())
    }

    @Test
    fun `given setups around taps, when taken, then each stays in its place`() {
        // Arrange
        val queue = ScreenInputQueue(initial = INITIAL)

        // Act
        queue.offerSetup(setup = NARROW)
        queue.offerTap(action = FIRST_TAP)
        queue.offerSetup(setup = WIDE)
        queue.offerTap(action = SECOND_TAP)

        // Assert
        assertEquals(
            expected = listOf(
                ScreenInput.Resize(setup = NARROW),
                ScreenInput.Tap(action = FIRST_TAP),
                ScreenInput.Resize(setup = WIDE),
                ScreenInput.Tap(action = SECOND_TAP),
            ),
            actual = queue.takeAll(),
        )
    }

    @Test
    fun `given as many taps as fit, when one more and a setup arrive, then the tap is dropped and the setup kept`() {
        // Arrange
        val queue = ScreenInputQueue(initial = INITIAL, maxTaps = MAX_TWO_TAPS)
        queue.offerTap(action = FIRST_TAP)
        queue.offerTap(action = SECOND_TAP)

        // Act
        val queued = queue.offerTap(action = THIRD_TAP)
        queue.offerSetup(setup = WIDE)

        // Assert
        assertFalse(actual = queued)
        assertEquals(
            expected = listOf(
                ScreenInput.Tap(action = FIRST_TAP),
                ScreenInput.Tap(action = SECOND_TAP),
                ScreenInput.Resize(setup = WIDE),
            ),
            actual = queue.takeAll(),
        )
    }

    @Test
    fun `given a waiting tap and setup, when the newest setup is taken, then only the tap waits`() {
        // Arrange
        val queue = ScreenInputQueue(initial = INITIAL)
        queue.offerSetup(setup = WIDE)
        queue.offerTap(action = FIRST_TAP)

        // Act
        val newest = queue.takeNewestSetup()

        // Assert
        assertEquals(expected = WIDE, actual = newest)
        assertEquals(expected = listOf<ScreenInput>(ScreenInput.Tap(action = FIRST_TAP)), actual = queue.takeAll())
    }
}
