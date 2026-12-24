package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

private const val PASSED = 0
private const val FAILED = 1
private const val RATE = 2
private const val GAP_MILLIS = 500L
private const val ARRIVALS = 3
private const val ARRIVAL_LINE = "LOAD arrivals:"
private val plannedGaps = listOf(GAP_MILLIS, GAP_MILLIS)

class LoadRunArrivalTest {
    private val lines = mutableListOf<String>()

    @Test
    fun `given a producer that answers late, when sessions arrive at a rate, then the next one opens on time`() =
        runTest {
            // Arrange
            val opened = mutableListOf<Long>()
            val producer = FakeProducer { client ->
                opened.add(element = currentTime)
                delay(duration = 5.seconds)
                hold(client = client)
            }
            val run = loadRun(producer = producer)

            // Act
            run.run()

            // Assert
            val arrivals = opened.drop(n = 1)
            assertEquals(expected = plannedGaps, actual = arrivals.zipWithNext { one, next -> next - one })
        }

    @Test
    fun `given a session that opened late, when its time is read, then it counts from its planned time`() = runTest {
        // Arrange
        val clock = FakeClock(scheduler = testScheduler)
        val producer = FakeProducer { client ->
            if (client.number == 2) clock.held += 3.seconds
            hold(client = client)
        }
        val run = loadRun(producer = producer, clock = clock)

        // Act
        run.run()

        // Assert
        val line = arrivalLine()
        assertContains(charSequence = line, other = "median 3000 ms")
        assertContains(charSequence = line, other = "longest 3000 ms")
        assertContains(charSequence = line, other = "3 not under 1 second")
    }

    @Test
    fun `given a rate the producer cannot hold, when the run ends, then it says SC-005 is not met and still passes`() =
        runTest {
            // Arrange
            val run = loadRun(producer = slowArrivals())

            // Act
            val status = run.run()

            // Assert
            assertContains(charSequence = arrivalLine(), other = "SC-005 not met at this rate")
            assertEquals(expected = PASSED, actual = status)
        }

    @Test
    fun `given screens that come in time, when the run ends, then it says SC-005 is met`() = runTest {
        // Arrange
        val run = loadRun(producer = FakeProducer())

        // Act
        run.run()

        // Assert
        assertContains(charSequence = arrivalLine(), other = "SC-005 met at this rate")
    }

    @Test
    fun `given late screens, when the run ends, then the line says how many a second were made`() = runTest {
        // Arrange
        val run = loadRun(producer = slowArrivals())

        // Act
        run.run()

        // Assert
        assertContains(charSequence = arrivalLine(), other = "1.0 screens a second")
    }

    @Test
    fun `given no rate, when the run ends, then there is no arrival line`() = runTest {
        // Arrange
        val producer = FakeProducer()
        val run = loadRun(producer = producer, settings = settings(rate = null))

        // Act
        run.run()

        // Assert
        assertEquals(expected = 1, actual = producer.clients.size)
        assertEquals(expected = emptyList(), actual = lines.filter { it.startsWith(ARRIVAL_LINE) })
    }

    @Test
    fun `given an arrival that gets no screen, when the run ends, then it fails and names it`() = runTest {
        // Arrange
        val producer = FakeProducer { client ->
            if (client.number == 3) awaitCancellation()
            hold(client = client)
        }
        val run = loadRun(producer = producer)

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = FAILED, actual = status)
        assertContains(iterable = lines, element = "LOAD PROBLEM: session 3 got no screen within 1m")
        assertContains(iterable = lines, element = "LOAD held 4 of 4 sessions")
        assertEquals(expected = emptyList(), actual = lines.filter { it.startsWith(ARRIVAL_LINE) })
    }

    private fun slowArrivals() = FakeProducer { client ->
        if (client.number > 1) delay(duration = 2.seconds)
        hold(client = client)
    }

    private fun arrivalLine(): String = lines.single { it.startsWith(ARRIVAL_LINE) }

    private fun settings(rate: Int?) =
        LoadSettings(sessions = 1, stage = 1, screen = LoadScreen.Empty, rate = rate, arrivals = ARRIVALS)

    private fun TestScope.loadRun(
        producer: FakeProducer,
        clock: FakeClock = FakeClock(scheduler = testScheduler),
        settings: LoadSettings = settings(rate = RATE),
    ) = LoadRun(
        settings = settings,
        producer = producer,
        print = { lines.add(element = it) },
        stages = stagesReading(memory(heapUsedKb = 1_000), memory(heapUsedKb = 1_200)),
        timeSource = clock,
        write = producer::countUp,
    )
}
