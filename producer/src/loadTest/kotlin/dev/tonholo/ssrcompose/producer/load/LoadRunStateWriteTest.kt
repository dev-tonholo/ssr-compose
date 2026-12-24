package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

private const val SESSIONS = 4
private const val PASSED = 0
private const val FAILED = 1
private const val UNHEARD = 3
private const val WARM_UPS = 5
private const val WRITE_LINE = "LOAD state write"
private val gapBetweenSessions = 10.milliseconds

class LoadRunStateWriteTest {
    private val lines = mutableListOf<String>()

    @Test
    fun `given sessions that get a write one after another, when the run ends, then the line says when`() = runTest {
        // Arrange
        val producer = FakeProducer { client ->
            showCounts(client = client) { delay(duration = gapBetweenSessions * client.number) }
        }
        val run = loadRun(producer = producer)

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = PASSED, actual = status)
        val line = writeLine()
        assertContains(charSequence = line, other = "first session after 10.0 ms")
        assertContains(charSequence = line, other = "half after 20.0 ms")
        assertContains(charSequence = line, other = "last after 40.0 ms")
        assertContains(charSequence = line, other = "10.00 ms for each session")
        assertContains(charSequence = line, other = "100 frames a second")
    }

    @Test
    fun `given warm-up writes, when the cost is read, then they are not in it`() = runTest {
        // Arrange
        val clock = FakeClock(scheduler = testScheduler)
        val producer = FakeProducer { client -> showCounts(client = client) }
        var writes = 0
        val run = loadRun(producer = producer, clock = clock) {
            clock.held += if (writes++ < WARM_UPS) 1.seconds else gapBetweenSessions
            producer.countUp()
        }

        // Act
        run.run()

        // Assert
        assertContains(charSequence = writeLine(), other = "400 frames a second")
    }

    @Test
    fun `given a state write, when one session never gets it, then the run fails and names it`() = runTest {
        // Arrange
        val producer = FakeProducer { client ->
            if (client.number == UNHEARD) {
                showRows(client = client, count = 0)
                count.first { false }
            }
            showCounts(client = client)
        }
        val run = loadRun(producer = producer)

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = FAILED, actual = status)
        assertContains(iterable = lines, element = "LOAD PROBLEM: session 3 got no new count within 1m")
        assertEquals(expected = emptyList(), actual = lines.filter { it.startsWith(WRITE_LINE) })
    }

    @Test
    fun `given a session that breaks at a write, when the run ends, then it did not wait out the limit`() = runTest {
        // Arrange
        val producer = FakeProducer { client ->
            showRows(client = client, count = 0)
            count.first { it > 0 }
            check(value = client.number != UNHEARD) { "the session broke" }
            showCounts(client = client)
        }
        val run = loadRun(producer = producer)

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = FAILED, actual = status)
        assertEquals(expected = true, actual = currentTime < 1.minutes.inWholeMilliseconds)
        assertEquals(expected = 1, actual = producer.count.value)
    }

    @Test
    fun `given the empty screen, when the run ends, then it writes nothing and says why`() = runTest {
        // Arrange
        val producer = FakeProducer()
        val run = loadRun(producer = producer, screen = LoadScreen.Empty)

        // Act
        run.run()

        // Assert
        assertEquals(expected = 0, actual = producer.count.value)
        assertContains(iterable = lines, element = "LOAD state write skipped: the empty screen has no counter")
    }

    private fun writeLine(): String = lines.single { it.startsWith(WRITE_LINE) }

    private fun TestScope.loadRun(
        producer: FakeProducer,
        clock: FakeClock = FakeClock(scheduler = testScheduler),
        screen: LoadScreen = LoadScreen.Rows,
        write: () -> Int = producer::countUp,
    ) = LoadRun(
        settings = LoadSettings(sessions = SESSIONS, stage = SESSIONS, screen = screen),
        producer = producer,
        print = { lines.add(element = it) },
        stages = stagesReading(memory(heapUsedKb = 1_000), memory(heapUsedKb = 1_200)),
        timeSource = clock,
        write = write,
    )
}
