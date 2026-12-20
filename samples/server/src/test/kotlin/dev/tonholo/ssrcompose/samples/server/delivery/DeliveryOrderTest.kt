package dev.tonholo.ssrcompose.samples.server.delivery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val EXPECTED_FULL_PROGRESS = 100
private const val EXPECTED_NO_PROGRESS = 0
private const val EXPECTED_NO_WAIT = 0
private const val FIRST_TICK = 0
private val EXPECTED_STATUSES = listOf(
    DeliveryStatus.Preparing,
    DeliveryStatus.PickedUp,
    DeliveryStatus.OnTheWay,
    DeliveryStatus.Delivered,
)

class DeliveryOrderTest {
    @Test
    fun `given a new order, when it starts, then the courier is preparing with the full wait ahead`() {
        // Act
        val state = deliveryAt(tick = FIRST_TICK)

        // Assert
        assertEquals(expected = DeliveryStatus.Preparing, actual = state.status)
        assertEquals(expected = EXPECTED_NO_PROGRESS, actual = state.progress)
        assertTrue(actual = state.etaMinutes > 0)
    }

    @Test
    fun `given one full order, when every tick is read, then the statuses come in order and each shows up`() {
        // Arrange
        val ticks = 0 until ORDER_CYCLE_TICKS

        // Act
        val statuses = ticks.map { tick -> deliveryAt(tick = tick).status }

        // Assert
        assertEquals(expected = EXPECTED_STATUSES, actual = statuses.distinct())
        assertEquals(expected = statuses.sortedBy { it.ordinal }, actual = statuses)
    }

    @Test
    fun `given one order, when ticks advance, then the eta never goes up and progress never goes down`() {
        // Arrange
        val states = (0 until ORDER_CYCLE_TICKS).map { tick -> deliveryAt(tick = tick) }

        // Act
        val pairs = states.zipWithNext()

        // Assert
        assertTrue(actual = states.last().etaMinutes < states.first().etaMinutes)
        assertTrue(actual = states.last().progress > states.first().progress)
        assertTrue(actual = pairs.all { (before, after) -> after.etaMinutes <= before.etaMinutes })
        assertTrue(actual = pairs.all { (before, after) -> after.progress >= before.progress })
        assertTrue(actual = states.all { it.progress in 0..EXPECTED_FULL_PROGRESS })
    }

    @Test
    fun `given the order is delivered, when it is read, then the route is complete and nothing is left to wait for`() {
        // Arrange
        val delivered = (0 until ORDER_CYCLE_TICKS).map { deliveryAt(tick = it) }
            .filter { it.status == DeliveryStatus.Delivered }

        // Act
        val states = delivered.toSet()

        // Assert
        assertTrue(actual = states.isNotEmpty())
        assertTrue(actual = states.all { it.progress == EXPECTED_FULL_PROGRESS && it.etaMinutes == EXPECTED_NO_WAIT })
    }

    @Test
    fun `given the order has been delivered for a while, when the next tick comes, then a new order starts`() {
        // Arrange
        val firstOrder = deliveryAt(tick = FIRST_TICK)
        val lastTickOfFirstOrder = deliveryAt(tick = ORDER_CYCLE_TICKS - 1)

        // Act
        val nextOrder = deliveryAt(tick = ORDER_CYCLE_TICKS)

        // Assert
        assertNotEquals(illegal = lastTickOfFirstOrder, actual = nextOrder)
        assertEquals(expected = firstOrder, actual = nextOrder)
    }

    @Test
    fun `given every status, when the sentences are read, then each status says something different`() {
        // Arrange
        val states = (0 until ORDER_CYCLE_TICKS).map { deliveryAt(tick = it) }

        // Act
        val sentences = states.groupBy({ it.status }, { it.sentence }).mapValues { it.value.distinct() }

        // Assert
        assertTrue(actual = sentences.values.all { it.size == 1 })
        assertEquals(expected = EXPECTED_STATUSES.size, actual = sentences.values.flatten().distinct().size)
    }
}
