package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val THE_HOLD_STARTS = "with nothing to do"
private const val WRITES = 3

class LoadRunHeldTest {
    private val fixture = LoadRunFixture()
    private val withRows = fixture.settings.copy(screen = LoadScreen.Rows, hold = 1.seconds)

    @Test
    fun `given idle sessions, when they are held, then no frame is counted`() = runTest {
        // Arrange
        val run = fixture.run(settings = withRows)

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertContains(charSequence = fixture.lines.joinToString(), other = "hold: 0 frames sent")
        assertEquals(expected = 0, actual = status)
    }

    @Test
    fun `given a frame during the hold, when the hold ends, then the run fails`() = runTest {
        // Arrange
        val load = LoadProducer()
        val run = fixture.run(
            load = load,
            settings = withRows,
            onLine = { line -> if (THE_HOLD_STARTS in line) load.countUp() },
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertContains(charSequence = fixture.lines.joinToString(), other = "frames were sent during the hold")
        assertEquals(expected = 1, actual = status)
    }

    @Test
    fun `given the rows screen, when the run ends, then three writes reached every session held`() = runTest {
        // Arrange
        val run = fixture.run(settings = withRows)

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        val reached = fixture.lines.filter { "$SESSIONS of $SESSIONS sessions got the new value" in it }
        assertEquals(expected = WRITES, actual = reached.size)
        assertEquals(expected = 0, actual = status)
    }

    @Test
    fun `given no room in the warm up, when the run ends, then nothing was held or written`() = runTest {
        // Arrange
        val run = fixture.run(settings = withRows, hasRoomInWarmUp = { false })

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        val timed = fixture.lines.filter { "hold:" in it || "write " in it }
        assertEquals(expected = emptyList(), actual = timed)
    }
}
