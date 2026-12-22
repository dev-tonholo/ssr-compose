package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

private const val NUMBER = 3
private const val OTHER_NUMBER = 4
private const val ROWS = 50

class LoadClientTest {
    private val listener = FakeClientListener()

    @Test
    fun `given the rows screen, when a client connects, then it shows the rows of its own number`() = runTest {
        // Arrange
        val load = LoadProducer()
        val client = LoadClient(number = NUMBER, screen = LoadScreen.Rows, listener = listener)

        served(producer = load.producer, client = client) {
            // Act
            val shown = listener.nextScreen()

            // Assert
            assertEquals(
                expected = List(size = ROWS) { row -> "Row $row of screen 3" },
                actual = shown.texts.filter { it.startsWith("Row ") },
            )
        }
    }

    @Test
    fun `given a shown screen, when a state it reads changes, then the client gets a second screen`() = runTest {
        // Arrange
        val load = LoadProducer()
        val client = LoadClient(number = NUMBER, screen = LoadScreen.Rows, listener = listener)

        served(producer = load.producer, client = client) {
            listener.nextScreen()

            // Act
            load.countUp()
            val second = listener.nextScreen()

            // Assert
            assertContains(iterable = second.texts, element = "Count 1")
        }
    }

    @Test
    fun `given a screen with another session's number, when the client gets it, then it reports a problem`() = runTest {
        // Arrange
        val load = LoadProducer()
        val first = LoadClient(number = NUMBER, screen = LoadScreen.Rows, listener = listener)
        val recording = RecordingClient(client = first)
        val otherListener = FakeClientListener()
        val other = LoadClient(number = OTHER_NUMBER, screen = LoadScreen.Rows, listener = otherListener)
        val screenOfFirst = served(producer = load.producer, client = first, connection = recording) {
            recording.frames.receive()
            recording.frames.receive()
        }

        // Act
        other.send(frame = screenOfFirst)

        // Assert
        assertContains(charSequence = otherListener.nextProblem(), other = "Row 0 of screen 3")
    }

    @Test
    fun `given a screen the producer lacks, when a client opens it, then the run reports a problem`() = runTest {
        // Arrange
        val producer = Producer { catalog(version = LOAD_CATALOG) { screen(name = "another") {} } }
        val client = LoadClient(number = NUMBER, screen = LoadScreen.Rows, listener = listener)

        served(producer = producer, client = client) {
            // Act
            val problem = listener.nextProblem()

            // Assert
            assertContains(charSequence = problem, other = "'rows' is unavailable")
        }
    }
}
