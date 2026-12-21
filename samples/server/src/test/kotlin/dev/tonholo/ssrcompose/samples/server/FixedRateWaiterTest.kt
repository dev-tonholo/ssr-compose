package dev.tonholo.ssrcompose.samples.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

private val PERIOD = 16.milliseconds
private val SHORT_WORK = 5.milliseconds
private val LONG_WORK = 40.milliseconds
private val IDLE_BEFORE_FIRST_WAIT = 5.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class FixedRateWaiterTest {
    @Test
    fun `given work after each wait, when waiting again, then changes keep the period`() = runTest {
        // Arrange
        val waiter = FixedRateWaiter(clock = testTimeSource)
        val changes = mutableListOf<Long>()

        // Act
        repeat(times = 3) {
            waiter.await(period = PERIOD)
            changes += currentTime
            delay(duration = SHORT_WORK)
        }

        // Assert
        assertEquals(expected = listOf(16L, 32L, 48L), actual = changes)
    }

    @Test
    fun `given work longer than the period, when waiting again, then the missed changes are dropped`() = runTest {
        // Arrange
        val waiter = FixedRateWaiter(clock = testTimeSource)
        val changes = mutableListOf<Long>()
        val work = ArrayDeque(elements = listOf(LONG_WORK))

        // Act
        repeat(times = 3) {
            waiter.await(period = PERIOD)
            changes += currentTime
            delay(duration = work.removeFirstOrNull() ?: Duration.ZERO)
        }

        // Assert
        assertEquals(expected = listOf(16L, 64L, 80L), actual = changes)
    }

    @Test
    fun `given work that ends on a multiple, when waiting again, then that multiple is dropped`() = runTest {
        // Arrange
        val waiter = FixedRateWaiter(clock = testTimeSource)
        val changes = mutableListOf<Long>()

        // Act
        repeat(times = 3) {
            waiter.await(period = PERIOD)
            changes += currentTime
            delay(duration = PERIOD)
        }

        // Assert
        assertEquals(expected = listOf(16L, 48L, 80L), actual = changes)
    }

    @Test
    fun `given time passed before the first wait, when waiting, then it takes one full period`() = runTest {
        // Arrange
        val waiter = FixedRateWaiter(clock = testTimeSource)
        delay(duration = IDLE_BEFORE_FIRST_WAIT)

        // Act
        waiter.await(period = PERIOD)

        // Assert
        assertEquals(expected = 21L, actual = currentTime)
    }
}
