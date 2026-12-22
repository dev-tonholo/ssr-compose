package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val SESSIONS = 20
private const val STAGE = 3
private const val HELD_AFTER_TWO_STAGES = 6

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
        assertContains(charSequence = lines.joinToString(), other = "refused")
    }

    private fun run(producer: Producer, mayOpenAfter: (Int) -> Boolean): LoadRun = LoadRun(
        settings = settings,
        producer = producer,
        stages = stagesReading(
            memory(heapUsedKb = 50_000),
            memory(heapUsedKb = 60_000),
            memory(heapUsedKb = 63_000),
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
