package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val RATE = 10
private const val SESSIONS = 100
private val STEP = 10.milliseconds
private val SPAN = 10.seconds

class ArrivalsTest {
    @Test
    fun `given waits that all differ, when they are summed up, then each percentile is its own wait`() {
        // Arrange
        val waits = List(size = SESSIONS) { index -> STEP * (index + 1) }.shuffled()

        // Act
        val summary = Arrivals(rate = RATE, waits = waits, span = SPAN).summary()

        // Assert
        assertContains(charSequence = summary, other = "median 500 ms, 95th 950 ms, 99th 990 ms, longest 1000 ms")
    }

    @Test
    fun `given a first screen after exactly a second, when it is summed up, then SC-005 is not met`() {
        // Arrange
        val waits = listOf(STEP, 1.seconds)

        // Act
        val summary = Arrivals(rate = RATE, waits = waits, span = SPAN).summary()

        // Assert
        assertContains(charSequence = summary, other = "1 not under 1 second")
        assertContains(charSequence = summary, other = "SC-005 not met")
    }
}
