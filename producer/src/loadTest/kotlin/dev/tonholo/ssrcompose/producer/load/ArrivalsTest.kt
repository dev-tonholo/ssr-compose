package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val COUNT = 3
private const val RATE = 20
private const val SILENT_SESSION = 2

class ArrivalsTest {
    private val problems = Problems()

    @Test
    fun `given a producer slower than arrivals, when sessions arrive, then each wait counts from its due time`() =
        runTest {
            // Arrange
            val clock = FakeClock(scheduler = testScheduler)
            val held = held(producer = FakeSlowProducer(clock = clock, busy = 100.milliseconds), clock = clock)

            // Act
            val arrivals = held.arrive(count = COUNT)

            // Assert
            assertEquals(
                expected = listOf(100.milliseconds, 200.milliseconds, 250.milliseconds),
                actual = arrivals.waits,
            )
            held.closeAll()
        }

    @Test
    fun `given a rate, when a stage starts, then its first session is due at once, not after the last stage`() =
        runTest {
            // Arrange
            val clock = FakeClock(scheduler = testScheduler)
            val held = held(producer = FakeSlowProducer(clock = clock, pause = 10.milliseconds), clock = clock)
            held.arrive(count = COUNT)
            delay(duration = 10.seconds)
            val started = clock.markNow()

            // Act
            val second = held.arrive(count = COUNT)

            // Assert
            assertEquals(expected = List(size = COUNT) { 10.milliseconds }, actual = second.waits)
            assertEquals(expected = 110.milliseconds, actual = started.elapsedNow())
            held.closeAll()
        }

    @Test
    fun `given one session that never answers, when sessions arrive, then the stage ends and says one is missing`() =
        runTest {
            // Arrange
            val clock = FakeClock(scheduler = testScheduler)
            val producer = FakeSlowProducer(clock = clock, silent = setOf(SILENT_SESSION))
            val held = held(producer = producer, clock = clock)

            // Act
            held.arrive(count = COUNT)

            // Assert
            assertContains(charSequence = problems.first.orEmpty(), other = "1 of 3 sessions did not answer")
            held.closeAll()
        }

    @Test
    fun `given sessions that arrive faster than they are served, when counted, then the most waiting is given`() =
        runTest {
            // Arrange
            val clock = FakeClock(scheduler = testScheduler)
            val held = held(producer = FakeSlowProducer(clock = clock, pause = 120.milliseconds), clock = clock)

            // Act
            val arrivals = held.arrive(count = COUNT)

            // Assert
            assertEquals(expected = COUNT, actual = arrivals.mostWaiting)
            held.closeAll()
        }

    @Test
    fun `given each session answered before the next is due, when counted, then one waited at most`() = runTest {
        // Arrange
        val clock = FakeClock(scheduler = testScheduler)
        val held = held(producer = FakeSlowProducer(clock = clock, pause = 10.milliseconds), clock = clock)

        // Act
        val arrivals = held.arrive(count = COUNT)

        // Assert
        assertEquals(expected = 1, actual = arrivals.mostWaiting)
        held.closeAll()
    }

    @Test
    fun `given a refusal after two sessions, when more are to arrive, then only two are opened`() = runTest {
        // Arrange
        val clock = FakeClock(scheduler = testScheduler)
        val held = held(producer = FakeSlowProducer(clock = clock), clock = clock)

        // Act
        val arrivals = held.openAtRate(
            count = COUNT,
            rate = RATE,
            screen = LoadScreen.Empty,
            mayOpenAfter = { count -> count < 2 },
        )

        // Assert
        assertEquals(expected = 2, actual = arrivals.opened)
        held.closeAll()
    }

    @Test
    fun `given sessions that arrive at once, when served after a pause, then each waits that pause`() = runTest {
        // Arrange
        val clock = FakeClock(scheduler = testScheduler)
        val held = held(producer = FakeSlowProducer(clock = clock, pause = 30.milliseconds), clock = clock)
        val started = clock.markNow()

        // Act
        val arrivals = held.openAtOnce(count = COUNT, screen = LoadScreen.Empty, mayOpenAfter = { true })

        // Assert
        assertEquals(expected = List(size = COUNT) { 30.milliseconds }, actual = arrivals.waits)
        assertEquals(expected = 30.milliseconds, actual = started.elapsedNow())
        held.closeAll()
    }

    private fun TestScope.held(producer: FakeSlowProducer, clock: FakeClock) = HeldSessions(
        producer = producer,
        scope = backgroundScope,
        problems = problems,
        timeSource = clock,
    )

    private suspend fun HeldSessions.arrive(count: Int): Arrivals =
        openAtRate(count = count, rate = RATE, screen = LoadScreen.Empty, mayOpenAfter = { true })
}
