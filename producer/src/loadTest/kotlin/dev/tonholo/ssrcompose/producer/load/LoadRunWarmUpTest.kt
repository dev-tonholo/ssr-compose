package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val ROOM_IN_THE_WARM_UP = 5
private const val FULL_RUN_SESSIONS = 10_000
private const val HELD_NONE = "held 0 of $FULL_RUN_SESSIONS sessions with the rows screen; " +
    "the ramp stopped for the memory of the machine"

class LoadRunWarmUpTest {
    private val fixture = LoadRunFixture()
    private val fullRun = fixture.settings.copy(sessions = FULL_RUN_SESSIONS, screen = LoadScreen.Rows)

    @Test
    fun `given no room from the start, when the run ends, then no session was served and it failed`() = runTest {
        // Arrange
        val producer = FakeCountingProducer(delegate = LoadProducer().producer)
        val run = fixture.run(
            producer = producer,
            mayOpenAfter = { false },
            hasRoomInWarmUp = { false },
            settings = fullRun,
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = 0, actual = producer.served.value)
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = HELD_NONE)
    }

    @Test
    fun `given room that ends in the warm up, when the run ends, then no later session was served`() = runTest {
        // Arrange
        val producer = FakeCountingProducer(delegate = LoadProducer().producer)
        val run = fixture.run(
            producer = producer,
            mayOpenAfter = { held -> held < ROOM_IN_THE_WARM_UP },
            hasRoomInWarmUp = { held -> held < ROOM_IN_THE_WARM_UP },
            settings = fullRun,
        )

        // Act
        val status = withContext(context = Dispatchers.Default) { run.run() }

        // Assert
        assertEquals(expected = ROOM_IN_THE_WARM_UP, actual = producer.served.value)
        assertEquals(expected = 1, actual = status)
        assertContains(charSequence = fixture.lines.joinToString(), other = HELD_NONE)
    }
}
