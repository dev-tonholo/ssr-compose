package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val SESSIONS = 20
private const val STAGE = 3
private const val HELD_AFTER_TWO_STAGES = 6
private const val HELD_BY_A_STOPPED_RUN = 2
private const val ENDING_SESSION = 22
private const val FULL_RUN_SESSIONS = 10_000

class LoadRunTest {
    private val lines = mutableListOf<String>()
    private val settings = LoadSettings(sessions = SESSIONS, stage = STAGE, screen = LoadScreen.Empty)

    @Test
    fun `given a guard that ends a run after two stages, when it ends, then both stages were reported`() = runTest {
        // Arrange
        val run = run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held -> if (held == HELD_AFTER_TWO_STAGES) throw HostEnded() else true },
        )

        // Act
        assertFailsWith<HostEnded> { withContext(context = Dispatchers.Default) { run.run() } }

        // Assert
        assertContains(iterable = lines.perSession(), element = "stage 1")
        assertContains(iterable = lines.perSession(), element = "stage 2")
    }

    @Test
    fun `given a producer that refuses the app, when the run ends, then it failed and says why`() = runTest {
        // Arrange
        val run = run(producer = Producer { catalog(version = "another") {} }, mayOpenAfter = { true })

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = lines.joinToString(), other = "CatalogVersionNotSupported")
    }

    @Test
    fun `given a full run that a guard stops short, when it ends, then it failed for SC-011`() = runTest {
        // Arrange
        val run = run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held -> held < HELD_BY_A_STOPPED_RUN },
            settings = LoadSettings(sessions = FULL_RUN_SESSIONS, stage = STAGE),
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = lines.joinToString(), other = "SC-011 not met")
    }

    @Test
    fun `given a small run that a guard stops short, when it ends, then it did not fail`() = runTest {
        // Arrange
        val run = run(producer = LoadProducer().producer, mayOpenAfter = { held -> held < HELD_BY_A_STOPPED_RUN })

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 0, actual = status)
    }

    @Test
    fun `given a session that stops being served, when the run ends, then it failed for it`() = runTest {
        // Arrange
        val producer = FakeEndingProducer(delegate = LoadProducer().producer, ending = ENDING_SESSION, end = {})
        val run = run(producer = producer, mayOpenAfter = { true })

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = lines.joinToString(), other = "session 22 ended early")
    }

    @Test
    fun `given a session that cancels itself, when the run ends, then it failed for it`() = runTest {
        // Arrange
        val producer = FakeEndingProducer(
            delegate = LoadProducer().producer,
            ending = ENDING_SESSION,
            end = { throw CancellationException("the session gave up") },
        )
        val run = run(producer = producer, mayOpenAfter = { true })

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = lines.joinToString(), other = "session 22 ended early")
    }

    @Test
    fun `given a session that ended early, when the run ends, then it is not counted as held`() = runTest {
        // Arrange
        val producer = FakeEndingProducer(delegate = LoadProducer().producer, ending = ENDING_SESSION, end = {})
        val run = run(producer = producer, mayOpenAfter = { true })

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertContains(charSequence = lines.joinToString(), other = "held 2 of $SESSIONS")
    }

    @Test
    fun `given two stages, when reported, then each gives its memory in use per session from the base`() = runTest {
        // Arrange
        val run = run(producer = LoadProducer().producer, mayOpenAfter = { held -> held < HELD_AFTER_TWO_STAGES })

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        val reported = lines.joinToString()
        assertContains(charSequence = reported, other = "stage 1: in use after a collection 3333 KB per session")
        assertContains(charSequence = reported, other = "stage 2: in use after a collection 2166 KB per session")
    }

    private fun run(
        producer: Producer,
        mayOpenAfter: (Int) -> Boolean,
        settings: LoadSettings = this.settings,
    ): LoadRun = LoadRun(
        settings = settings,
        producer = producer,
        stages = stagesReading(
            memory(heapUsedKb = 50_000),
            memory(heapUsedKb = 60_000),
            *Array(size = SESSIONS) { memory(heapUsedKb = 63_000) },
        ),
        host = Host(
            mayOpenAfter = mayOpenAfter,
            availableKb = { null },
            swappedKb = { 0 },
            residentKb = { 0 },
            heapMaxKb = Long.MAX_VALUE / 100,
        ),
        report = LoadReport(print = lines::add),
    )

    private fun List<String>.perSession(): List<String> =
        filter { "per session" in it }.map { it.removePrefix("LOAD ").substringBefore(delimiter = ":") }

    private class HostEnded : RuntimeException()
}
