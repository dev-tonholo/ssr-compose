package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val RATE = 200
private const val BUSY = 4.0
private const val UNREADABLE = -1.0
private const val NOT_VALID = "machine not idle, times not valid"

class LoadRunArrivalTest {
    private val fixture = LoadRunFixture()
    private val atARate = fixture.settings.copy(rate = RATE)

    @Test
    fun `given a machine that is not idle, when a time is printed, then the line says it is not valid`() = runTest {
        // Arrange
        val run = fixture.run(settings = atARate.copy(screen = LoadScreen.Rows), loadAverage = BUSY)

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertTimesAreNotValid()
        val writes = fixture.lines.filter { "got the new value" in it }
        assertTrue(actual = writes.isNotEmpty(), message = "No write time was printed")
    }

    @Test
    fun `given a load average that cannot be read, when a time is printed, then the line says not valid`() = runTest {
        // Arrange
        val run = fixture.run(settings = atARate, loadAverage = UNREADABLE)

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertTimesAreNotValid()
    }

    @Test
    fun `given no rate, when the program runs, then its stages print no time`() = runTest {
        // Arrange
        val run = fixture.run()

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        val timed = fixture.lines.filter { "first screen at" in it || "scene thread" in it }
        assertEquals(expected = emptyList(), actual = timed.filter { "stage" in it || "new screens" in it })
    }

    @Test
    fun `given a rate, when a stage ends, then its first screens are told and judged against SC-005`() = runTest {
        // Arrange
        val run = fixture.run(settings = atARate)

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        val stage = fixture.lines.single { "stage 2: first screen at $RATE a second" in it }
        assertContains(charSequence = stage, other = "SC-005 ")
        val notChecked = fixture.lines.single { "not checked by this run" in it }
        assertTrue(actual = "SC-005" !in notChecked, message = notChecked)
    }

    @Test
    fun `given a rate, when the ramp ends, then the held sessions leave and as many arrive at once`() = runTest {
        // Arrange
        val run = fixture.run(settings = atARate)

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        val reported = fixture.lines.joinToString()
        assertContains(charSequence = reported, other = "new screens: $SESSIONS of $SESSIONS sessions arrived at once")
        assertContains(charSequence = reported, other = "held $SESSIONS of $SESSIONS sessions")
        assertEquals(expected = 0, actual = status)
    }

    @Test
    fun `given a rate and no room, when the run ends, then SC-005 is named as not checked`() = runTest {
        // Arrange
        val run = fixture.run(settings = atARate, hasRoomInWarmUp = { false })

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        val notChecked = fixture.lines.single { "not checked by this run" in it }
        assertContains(charSequence = notChecked, other = "SC-005")
    }

    private fun assertTimesAreNotValid() {
        val times = listOf("first screen at", "scene thread", "got the new value")
        val timed = fixture.lines.filter { line -> times.any { it in line } }
        assertTrue(actual = timed.isNotEmpty(), message = "No time was printed")
        assertEquals(expected = emptyList(), actual = timed.filterNot { NOT_VALID in it })
    }
}
