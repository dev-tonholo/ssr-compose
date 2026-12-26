package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val SESSIONS = 5
private const val STAGE = 2
private const val PASSED = 0
private const val FAILED = 1
private const val STAGE_LINE = "per session"
private const val HELD_LINE = "LOAD held "
private val openedAfterEachStage = listOf(STAGE, 2 * STAGE, SESSIONS)

class LoadRunTest {
    private val lines = mutableListOf<String>()

    @Test
    fun `given sessions that all get a screen in time, when run, then it passes with a line per stage`() = runTest {
        // Arrange
        val producer = FakeProducer { client ->
            delay(duration = 59.seconds)
            hold(client = client)
        }
        val servedAtEachStage = mutableListOf<Int>()
        val run = loadRun(producer = producer) { line ->
            if (STAGE_LINE in line) servedAtEachStage.add(element = producer.clients.size)
        }

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = PASSED, actual = status)
        assertEquals(expected = openedAfterEachStage, actual = servedAtEachStage)
        val firstStage = lines.first()
        assertContains(charSequence = firstStage, other = "LOAD 2 sessions: heap used 1200 KB")
        assertContains(charSequence = firstStage, other = "per session live heap 100 KB")
        assertContains(iterable = lines, element = "LOAD held 5 of 5 sessions")
        assertContains(charSequence = lines.last(), other = "LOAD load average ")
    }

    @Test
    fun `given a session that ends early, when run, then it fails, names it and opens no more`() = runTest {
        // Arrange
        val producer = FakeProducer { client ->
            check(value = client.number != 2) { "the session broke" }
            hold(client = client)
        }
        val run = loadRun(producer = producer)

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = FAILED, actual = status)
        assertEquals(expected = 2, actual = producer.clients.size)
        assertContains(
            iterable = lines,
            element = "LOAD PROBLEM: session 2 ended early: java.lang.IllegalStateException: the session broke",
        )
    }

    @Test
    fun `given a session still ending at the count, when run, then it fails without counting it`() = runTest {
        // Arrange
        val released = CompletableDeferred<Unit>()
        val producer = FakeProducer { client ->
            if (client.number != 2) hold(client = client)
            show(client = client)
            currentCoroutineContext().job.cancel()
            withContext(context = NonCancellable) { released.await() }
        }
        val run = loadRun(producer = producer) { line ->
            if (line.startsWith(HELD_LINE)) released.complete(value = Unit)
        }

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = FAILED, actual = status)
        assertContains(iterable = lines, element = "LOAD held 4 of 5 sessions")
        assertEquals(expected = emptyList(), actual = lines.filter { "PROBLEM" in it })
    }

    @Test
    fun `given a session with no screen in time, when run, then it fails, names it and opens no more`() = runTest {
        // Arrange
        val producer = FakeProducer { client ->
            if (client.number == 2) delay(duration = 61.seconds)
            hold(client = client)
        }
        val run = loadRun(producer = producer)

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = FAILED, actual = status)
        assertEquals(expected = 2, actual = producer.clients.size)
        assertContains(iterable = lines, element = "LOAD PROBLEM: session 2 got no screen within 1m")
    }

    @Test
    fun `given an event of the producer, when run, then it fails, names it and opens no more`() = runTest {
        // Arrange
        val event = ProducerEvent.LayoutNotSettled(screen = "rows")
        val producer = FakeProducer { client ->
            if (client.number == 2) events.emit(value = event)
            hold(client = client)
        }
        val run = loadRun(producer = producer)

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = FAILED, actual = status)
        assertEquals(expected = 2, actual = producer.clients.size)
        assertContains(iterable = lines, element = "LOAD PROBLEM: the producer reported $event")
    }

    @Test
    fun `given a held scene thread, when run, then it opens every session, notes it and passes`() = runTest {
        // Arrange
        val event = ProducerEvent.SceneThreadHeld(screen = "rows", heldFor = 2.seconds)
        val producer = FakeProducer { client ->
            if (client.number == 2) events.emit(value = event)
            hold(client = client)
        }
        val run = loadRun(producer = producer)

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = PASSED, actual = status)
        assertContains(iterable = lines, element = "LOAD held 5 of 5 sessions")
        assertContains(iterable = lines, element = "LOAD NOTE: the producer reported $event")
    }

    @Test
    fun `given sessions that stay open, when the run ends, then every client is closed`() = runTest {
        // Arrange
        val producer = FakeProducer()
        val run = loadRun(producer = producer)

        // Act
        run.run()

        // Assert
        assertEquals(expected = SESSIONS, actual = producer.clients.size)
        assertEquals(expected = 0, actual = producer.clients.count { !it.isClosed() })
    }

    @Test
    fun `given answer shown, when run, then each stage writes once and skips arrivals and write cost`() = runTest {
        // Arrange
        val producer = FakeProducer { client -> showCounts(client = client) }
        val run = LoadRun(
            settings = LoadSettings(
                sessions = SESSIONS,
                stage = STAGE,
                screen = LoadScreen.Rows,
                rate = 10,
                answer = UpdateAnswer.Shown,
            ),
            producer = producer,
            write = producer::countUp,
            print = { line -> lines.add(element = line) },
            stages = stagesReading(
                memory(heapUsedKb = 1_000),
                memory(heapUsedKb = 1_200),
                memory(heapUsedKb = 1_400),
                memory(heapUsedKb = 1_500),
            ),
        )

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = PASSED, actual = status)
        assertEquals(expected = openedAfterEachStage.size, actual = producer.count.value)
        assertEquals(expected = emptyList(), actual = lines.filter { "state write" in it })
        assertEquals(expected = emptyList(), actual = lines.filter { "arrivals" in it })
        assertContains(iterable = lines, element = "LOAD held 5 of 5 sessions")
    }

    @Test
    fun `given answer waiting, when run, then earlier sessions receive no second update`() = runTest {
        // Arrange
        val producer = FakeProducer { client ->
            showRows(client = client, count = count.value)
            count.collect { value ->
                if (value > 0) showRows(client = client, count = value)
            }
        }
        val run = LoadRun(
            settings = LoadSettings(
                sessions = SESSIONS,
                stage = STAGE,
                screen = LoadScreen.Rows,
                answer = UpdateAnswer.Waiting,
            ),
            producer = producer,
            write = producer::countUp,
            print = { line -> lines.add(element = line) },
            stages = stagesReading(
                memory(heapUsedKb = 1_000),
                memory(heapUsedKb = 1_200),
                memory(heapUsedKb = 1_400),
                memory(heapUsedKb = 1_500),
            ),
        )

        // Act
        val status = run.run()

        // Assert
        assertEquals(expected = PASSED, actual = status)
        assertEquals(expected = openedAfterEachStage.size, actual = producer.count.value)
        assertContains(iterable = lines, element = "LOAD held 5 of 5 sessions")
    }

    private fun loadRun(producer: FakeProducer, onLine: (String) -> Unit = {}) = LoadRun(
        settings = LoadSettings(sessions = SESSIONS, stage = STAGE, screen = LoadScreen.Empty),
        producer = producer,
        write = producer::countUp,
        print = { line ->
            lines.add(element = line)
            onLine(line)
        },
        stages = stagesReading(
            memory(heapUsedKb = 1_000),
            memory(heapUsedKb = 1_200),
            memory(heapUsedKb = 1_400),
            memory(heapUsedKb = 1_500),
        ),
    )

    private suspend fun Connection.isClosed(): Boolean =
        withTimeoutOrNull(timeout = 1.seconds) { incoming.collect() } != null
}
