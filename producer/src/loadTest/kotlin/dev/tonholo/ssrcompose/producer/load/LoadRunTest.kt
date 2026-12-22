package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val HELD_AFTER_TWO_STAGES = 6
private const val HELD_BY_A_STOPPED_RUN = 2
private const val FULL_RUN_SESSIONS = 10_000
private const val LAST_LINE_OF_A_STAGE = "budget"
private const val THE_RAMP_STOPPED = "the ramp stopped for swap"
private const val SWAPPED_KB = 5L
private const val LARGE_STAGE = 1_000
private const val SMALL_HEAP_KB = 100_000L

class LoadRunTest {
    private val fixture = LoadRunFixture()

    @Test
    fun `given a guard that ends a run after two stages, when it ends, then both stages were reported`() = runTest {
        // Arrange
        val run = fixture.run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held -> if (held == HELD_AFTER_TWO_STAGES) throw HostEnded() else true },
        )

        // Act
        assertFailsWith<HostEnded> { withContext(context = Dispatchers.Default) { run.run() } }

        // Assert
        assertContains(iterable = fixture.lines.perSession(), element = "stage 1")
        assertContains(iterable = fixture.lines.perSession(), element = "stage 2")
    }

    @Test
    fun `given a producer that refuses the app, when the run ends, then it failed and says why`() = runTest {
        // Arrange
        val run = fixture.run(producer = Producer { catalog(version = "another") {} })

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = "CatalogVersionNotSupported")
    }

    @Test
    fun `given a full run that a guard stops short, when it ends, then it failed for SC-011`() = runTest {
        // Arrange
        val run = fixture.run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held -> held < HELD_BY_A_STOPPED_RUN },
            settings = LoadSettings(sessions = FULL_RUN_SESSIONS, stage = STAGE),
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = "SC-011 not met")
    }

    @Test
    fun `given a small run that a guard stops short, when it ends, then it did not fail`() = runTest {
        // Arrange
        val run = fixture.run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held -> held < HELD_BY_A_STOPPED_RUN },
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 0, actual = status)
    }

    @Test
    fun `given swap that starts after the last stage, when the run ends, then the verdict names it`() = runTest {
        // Arrange
        var swappedKb = 0L
        val run = fixture.run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held -> held < HELD_BY_A_STOPPED_RUN },
            settings = LoadSettings(sessions = FULL_RUN_SESSIONS, stage = STAGE),
            onLine = { line ->
                if (LAST_LINE_OF_A_STAGE in line) swappedKb = SWAPPED_KB
            },
            swappedKb = { swappedKb },
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = "the process had memory in swap")
    }

    @Test
    fun `given swap that only the check before a stage sees, when the run ends, then the verdict names it`() = runTest {
        // Arrange
        var swappedKb = 0L
        val run = fixture.run(
            producer = LoadProducer().producer,
            settings = LoadSettings(sessions = FULL_RUN_SESSIONS, stage = STAGE),
            onLine = { line ->
                if (LAST_LINE_OF_A_STAGE in line) swappedKb = SWAPPED_KB
                if (THE_RAMP_STOPPED in line) swappedKb = 0L
            },
            swappedKb = { swappedKb },
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = "the process had memory in swap")
    }

    @Test
    fun `given swap that is gone after a stage saw it, when the ramp goes on, then no session is opened`() = runTest {
        // Arrange
        var swappedKb = 0L
        val run = fixture.run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held ->
                if (held == STAGE - 1) swappedKb = SWAPPED_KB
                true
            },
            onLine = { line -> if (LAST_LINE_OF_A_STAGE in line) swappedKb = 0L },
            swappedKb = { swappedKb },
        )

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertContains(
            charSequence = fixture.lines.joinToString(),
            other = "held $STAGE of $SESSIONS sessions with the empty screen; the ramp stopped for swap",
        )
    }

    @Test
    fun `given swap that cannot be read, when a full run ends, then the verdict says so`() = runTest {
        // Arrange
        val run = fixture.run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held -> held < HELD_BY_A_STOPPED_RUN },
            settings = LoadSettings(sessions = FULL_RUN_SESSIONS, stage = STAGE),
            swappedKb = { null },
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = "its swap could not be read")
    }

    @Test
    fun `given a stage too large for the heap, when the run starts, then a small first stage finds it`() = runTest {
        // Arrange
        val run = fixture.run(
            producer = LoadProducer().producer,
            settings = fixture.settings.copy(sessions = LARGE_STAGE, stage = LARGE_STAGE),
            heapMaxKb = SMALL_HEAP_KB,
        )

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertContains(
            charSequence = fixture.lines.joinToString(),
            other = "held 100 of $LARGE_STAGE sessions with the empty screen; the ramp stopped for heap",
        )
    }

    @Test
    fun `given two stages, when reported, then each gives its memory in use per session from the base`() = runTest {
        // Arrange
        val run = fixture.run(
            producer = LoadProducer().producer,
            mayOpenAfter = { held -> held < HELD_AFTER_TWO_STAGES },
        )

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        val reported = fixture.lines.joinToString()
        assertContains(charSequence = reported, other = "stage 1: in use after a collection 3333 KB per session")
        assertContains(charSequence = reported, other = "stage 2: in use after a collection 2166 KB per session")
    }

    private fun List<String>.perSession(): List<String> =
        filter { "per session" in it }.map { it.removePrefix("LOAD ").substringBefore(delimiter = ":") }

    private class HostEnded : RuntimeException()
}
