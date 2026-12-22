package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val ENDING_SESSION = 22
private const val AFTER_THE_VERDICT = "not checked by this run"
private const val ONE_IS_ENDING = "PROBLEM: 1 of the sessions held was ending"
private const val FIRST_COUNTED_SESSION = 21
private const val LAST_LINE_OF_A_STAGE = "budget"

class LoadRunEndingSessionTest {
    private val fixture = LoadRunFixture()

    @Test
    fun `given a session that stops being served, when the run ends, then it failed for it`() = runTest {
        // Arrange
        val producer = FakeEndingProducer(delegate = LoadProducer().producer, ending = ENDING_SESSION, end = {})
        val run = fixture.run(producer = producer)

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = "session 22 ended early")
    }

    @Test
    fun `given a session that cancels itself, when the run ends, then it failed for it`() = runTest {
        // Arrange
        val producer = FakeEndingProducer(
            delegate = LoadProducer().producer,
            ending = ENDING_SESSION,
            end = { throw CancellationException("the session gave up") },
        )
        val run = fixture.run(producer = producer)

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = "session 22 ended early")
    }

    @Test
    fun `given a session that ended early, when the run ends, then it is not counted as held`() = runTest {
        // Arrange
        val producer = FakeEndingProducer(delegate = LoadProducer().producer, ending = ENDING_SESSION, end = {})
        val run = fixture.run(producer = producer)

        // Act
        withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertContains(charSequence = fixture.lines.joinToString(), other = "held 2 of $SESSIONS")
    }

    @Test
    fun `given a session still ending after the last stage, when the run ends, then it failed for it`() = runTest {
        // Arrange
        val producer = SlowlyEndingProducer(delegate = LoadProducer().producer, ending = ENDING_SESSION)
        val run = fixture.run(
            producer = producer,
            mayOpenAfter = { held -> held < STAGE },
            onLine = { line ->
                if (LAST_LINE_OF_A_STAGE in line) producer.startEnding()
                if (AFTER_THE_VERDICT in line) producer.release()
            },
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = ONE_IS_ENDING)
    }

    @Test
    fun `given a stage whose only session is ending, when the run ends, then it failed for it`() = runTest {
        // Arrange
        val producer = SlowlyEndingProducer(
            delegate = LoadProducer().producer,
            ending = FIRST_COUNTED_SESSION,
            endsAtItsScreen = true,
        )
        val run = fixture.run(
            producer = producer,
            settings = fixture.settings.copy(sessions = 1, stage = 1),
            onLine = { line -> if (AFTER_THE_VERDICT in line) producer.release() },
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = ONE_IS_ENDING)
    }

    @Test
    fun `given a session cancelled in the last reading of the host, when the run ends, then it failed`() = runTest {
        // Arrange
        val producer = SlowlyEndingProducer(delegate = LoadProducer().producer, ending = FIRST_COUNTED_SESSION)
        var isStageReported = false
        val run = fixture.run(
            producer = producer,
            settings = fixture.settings.copy(sessions = STAGE),
            swappedKb = {
                if (isStageReported) producer.startEnding()
                0
            },
            onLine = { line ->
                if (LAST_LINE_OF_A_STAGE in line) isStageReported = true
                if (AFTER_THE_VERDICT in line) producer.release()
            },
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = ONE_IS_ENDING)
    }
}
