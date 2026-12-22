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
    fun `given a kept tick drawn before the reset, when drawn again, then it is not counted and has no latency`() {
        // Arrange
        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now)
        ticks.onDrawn(count = FIRST_TICK)
        ticks.reset()

        // Act
        ticks.onDrawn(count = FIRST_TICK)

        // Assert
        val figures = ticks.figures(offset = sameClock)
        assertEquals(expected = 0, actual = figures.shown)
        assertEquals(expected = emptyList(), actual = figures.latenciesMillis)
    }

    @Test
    fun `given a counted tick drawn before the reset, when drawn again, then it is not counted and has no latency`() {
        // Arrange
        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now, keepsEach = false)
        ticks.onDrawn(count = FIRST_TICK)
        ticks.reset()

        // Act
        ticks.onDrawn(count = FIRST_TICK)

        // Assert
        val figures = ticks.figures(offset = sameClock)
        assertEquals(expected = 0, actual = figures.shown)
        assertNull(actual = figures.latenciesMillis)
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
    fun `given a memory only run, when the server clock steps back, then the ticks after it are counted`() {
        // Arrange
        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now, keepsEach = false)
        ticks.onDrawn(count = SECOND_TICK)

        // Act
        ticks.onDrawn(count = FIRST_TICK)
        ticks.onDrawn(count = FIRST_TICK + 1)

        // Assert
        assertEquals(expected = 3, actual = ticks.figures(offset = sameClock).shown)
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

    @Test
    fun `given ticks at even times, when reading the longest gap, then it is the time between two of them`() {
        // Arrange
        val draws = listOf(tick(atMillis = 1_000), tick(atMillis = 2_000), tick(atMillis = 3_000))

        // Act
        val gaps = longestGaps(draws = draws, endMillis = 4_000)

        // Assert
        assertEquals(expected = listOf(1_000.0, 1_000.0), actual = gaps)
    }

    @Test
    fun `given a late first tick, when reading the longest gap, then it counts from the start of the phase`() {
        // Arrange
        val draws = listOf(tick(atMillis = 9_000))

        // Act
        val gaps = longestGaps(draws = draws, endMillis = 10_000)

        // Assert
        assertEquals(expected = listOf(9_000.0, 9_000.0), actual = gaps)
    }

    @Test
    fun `given a long wait between two ticks, when reading the longest gap, then it is that wait`() {
        // Arrange
        val draws = listOf(tick(atMillis = 1_000), tick(atMillis = 13_000), tick(atMillis = 14_000))

        // Act
        val gaps = longestGaps(draws = draws, endMillis = 15_000)

        // Assert
        assertEquals(expected = listOf(12_000.0, 12_000.0), actual = gaps)
    }

    @Test
    fun `given ticks that stop, when reading the longest gap, then it lasts to the end of the phase`() {
        // Arrange
        val draws = listOf(tick(atMillis = 1_000), tick(atMillis = 2_000))

        // Act
        val gaps = longestGaps(draws = draws, endMillis = 20_000)

        // Assert
        assertEquals(expected = listOf(18_000.0, 18_000.0), actual = gaps)
    }

    @Test
    fun `given only fixed counts, when reading the longest gap, then there is none`() {
        // Arrange
        val draws = listOf(Draw(atMillis = 1_000, count = ROW_INDEX), Draw(atMillis = 2_000, count = ROW_INDEX))

        // Act
        val gaps = longestGaps(draws = draws, endMillis = 30_000)

        // Assert
        assertEquals(expected = listOf<Double?>(null, null), actual = gaps)
    }

    @Test
    fun `given no tick in the phase, when reading the longest gap, then it is the whole phase`() {
        // Arrange
        val before = listOf(tick(atMillis = 1_000))

        // Act
        val gaps = longestGaps(before = before, startMillis = 60_000, draws = emptyList(), endMillis = 90_000)

        // Assert
        assertEquals(expected = listOf(30_000.0, 30_000.0), actual = gaps)
    }

    @Test
    fun `given fixed counts and a tick drawn again, when reading the longest gap, then they are no change`() {
        // Arrange
        val draws = listOf(
            tick(atMillis = 1_000),
            Draw(atMillis = 5_000, count = ROW_INDEX),
            Draw(atMillis = 6_000, count = FIRST_TICK + 1_000),
        )

        // Act
        val gaps = longestGaps(draws = draws, endMillis = 9_000)

        // Assert
        assertEquals(expected = listOf(8_000.0, 8_000.0), actual = gaps)
    }

    @Test
    fun `given a phase long after the last tick, when reading the longest gap, then it counts from the start`() {
        // Arrange
        val before = listOf(tick(atMillis = 1_000))
        val draws = listOf(Draw(atMillis = 65_000, count = FIRST_TICK + 1_000), tick(atMillis = 68_000))

        // Act
        val gaps = longestGaps(before = before, startMillis = 60_000, draws = draws, endMillis = 69_000)

        // Assert
        assertEquals(expected = listOf(8_000.0, 8_000.0), actual = gaps)
    }

    private fun longestGaps(
        draws: List<Draw>,
        endMillis: Long,
        before: List<Draw> = emptyList(),
        startMillis: Long = 0,
    ) = listOf(true, false).map { keepsEach ->
        val clock = FakeNanoClock()
        val ticks = TickLatencies(nanoTime = clock::now, keepsEach = keepsEach)
        val draw = { each: Draw ->
            clock.setMillis(value = each.atMillis)
            ticks.onDrawn(count = each.count)
        }
        before.forEach(draw)
        clock.setMillis(value = startMillis)
        ticks.reset()
        draws.forEach(draw)
        clock.setMillis(value = endMillis)
        ticks.figures(offset = sameClock).longestGapMillis
    }
}

private class Draw(val atMillis: Long, val count: Long)

private fun tick(atMillis: Long) = Draw(atMillis = atMillis, count = FIRST_TICK + atMillis)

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
