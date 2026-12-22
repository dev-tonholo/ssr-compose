package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NANOS_PER_MILLI = 1_000_000L
private const val FIRST_TICK = 1_700_000_000_000L
private const val SECOND_TICK = FIRST_TICK + 1_000L
private const val ROW_INDEX = 7L
private const val TOLERANCE_MILLIS = 0.01
private const val MANY_TICKS = 36_000
private const val DRAWS_PER_TICK = 2

class TickLatenciesTest {
    private val sameClock = ClockOffset(millis = 0.0)

    @Test
    fun `given a tick drawn twice, when reading latencies, then only the first draw counts`() {
        // Arrange
        val clock = FakeNanoClock()
        val ticks = TickLatencies(nanoTime = clock::now)

        // Act
        clock.setMillis(value = FIRST_TICK + 30)
        ticks.onDrawn(count = FIRST_TICK)
        clock.setMillis(value = FIRST_TICK + 90)
        ticks.onDrawn(count = FIRST_TICK)

        // Assert
        assertLatencies(expected = listOf(30.0), actual = ticks.latenciesMillis(offset = sameClock))
    }

    @Test
    fun `given two different ticks drawn, when reading latencies, then each has its own and both are shown`() {
        // Arrange
        val clock = FakeNanoClock()
        val ticks = TickLatencies(nanoTime = clock::now)

        // Act
        clock.setMillis(value = FIRST_TICK + 40)
        ticks.onDrawn(count = FIRST_TICK)
        clock.setMillis(value = SECOND_TICK + 60)
        ticks.onDrawn(count = SECOND_TICK)

        // Assert
        assertLatencies(expected = listOf(40.0, 60.0), actual = ticks.latenciesMillis(offset = sameClock))
    }

    @Test
    fun `given a row index drawn, when reading latencies, then it is not a tick but it tells the screen is drawn`() {
        // Arrange
        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now)
        assertFalse(actual = ticks.hasDrawn)

        // Act
        ticks.onDrawn(count = ROW_INDEX)

        // Assert
        assertTrue(actual = ticks.hasDrawn)
        assertEquals(expected = emptyList(), actual = ticks.latenciesMillis(offset = sameClock))
    }

    @Test
    fun `given a device clock behind the server, when reading latencies, then the offset is added`() {
        // Arrange
        val clock = FakeNanoClock()
        val ticks = TickLatencies(nanoTime = clock::now)
        clock.setMillis(value = FIRST_TICK - 5_000 + 50)

        // Act
        ticks.onDrawn(count = FIRST_TICK)

        // Assert
        assertLatencies(
            expected = listOf(50.0),
            actual = ticks.latenciesMillis(offset = ClockOffset(millis = 5_000.0)),
        )
    }

    @Test
    fun `given the draws so far, when reset, then nothing is left`() {
        // Arrange
        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now)
        ticks.onDrawn(count = FIRST_TICK)

        // Act
        ticks.reset()

        // Assert
        assertEquals(expected = emptyList(), actual = ticks.latenciesMillis(offset = sameClock))
    }

    @Test
    fun `given a memory only run, when many ticks are drawn, then none is kept and each is counted once`() {
        // Arrange
        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now, keepsEach = false)

        // Act
        repeat(times = MANY_TICKS) { tick ->
            repeat(times = DRAWS_PER_TICK) { ticks.onDrawn(count = FIRST_TICK + tick) }
        }

        // Assert
        val figures = ticks.figures(offset = sameClock)
        assertTrue(actual = ticks.hasDrawn)
        assertEquals(expected = 0, actual = ticks.keptCount)
        assertEquals(expected = MANY_TICKS, actual = figures.shown)
        assertNull(actual = figures.latenciesMillis)
    }

    @Test
    fun `given counted ticks, when reset, then only later ticks are counted`() {
        // Arrange
        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now, keepsEach = false)
        ticks.onDrawn(count = FIRST_TICK)

        // Act
        ticks.reset()
        ticks.onDrawn(count = FIRST_TICK)
        ticks.onDrawn(count = SECOND_TICK)

        // Assert
        assertEquals(expected = 1, actual = ticks.figures(offset = sameClock).shown)
    }
}

private fun assertLatencies(expected: List<Double>, actual: List<Double>) {
    assertEquals(expected = expected.size, actual = actual.size)
    expected.zip(actual).forEach { [want, got] -> assertEquals(expected = want, actual = got, absoluteTolerance = TOLERANCE_MILLIS) }
}

private class FakeNanoClock {
    private var nanos = 0L

    fun now() = nanos

    fun setMillis(value: Long) {
        nanos = value * NANOS_PER_MILLI
    }
}
