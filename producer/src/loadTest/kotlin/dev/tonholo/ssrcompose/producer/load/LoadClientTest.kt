package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.test.runTest

private const val NUMBER = 3
private const val OTHER_NUMBER = 4
private const val ROWS = 50
private const val COUNTER = "Count 0"
private const val UNUSED_ID = 9_999

class LoadClientTest {
    private val listener = FakeClientListener()
    private val codec = MessageCodec.json()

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
    fun `given a value text of another session, when the client gets it, then it reports that text`() = runTest {
        // Arrange
        val screen = screenOfItsOwn().withTexts { node ->
            listOf(if (node.text == "Value 28") node.copy(text = "Value 35") else node)
        }

        // Act
        val problem = problemWith(screen = screen)

        // Assert
        assertContains(charSequence = problem, other = "'Value 35'")
    }

    @Test
    fun `given a screen without its counter, when the client gets it, then it reports a problem`() = runTest {
        // Arrange
        val screen = screenOfItsOwn().withTexts { node -> if (node.text == COUNTER) emptyList() else listOf(node) }

        // Act
        val problem = problemWith(screen = screen)

        // Assert
        assertContains(charSequence = problem, other = "99 texts")
    }

    @Test
    fun `given a screen with two counters, when the client gets it, then it reports a problem`() = runTest {
        // Arrange
        val screen = screenOfItsOwn().withTexts { node ->
            if (node.text == COUNTER) listOf(node, node.copy(id = UNUSED_ID)) else listOf(node)
        }

        // Act
        val problem = problemWith(screen = screen)

        // Assert
        assertContains(charSequence = problem, other = "101 texts")
    }

    @Test
    fun `given an empty screen that shows a counter, when the client gets it, then it reports that text`() = runTest {
        // Arrange
        val screen = screenOfItsOwn().withTexts { node -> if (node.text == COUNTER) listOf(node) else emptyList() }

        // Act
        val problem = problemWith(screen = screen, opened = LoadScreen.Empty)

        // Assert
        assertContains(charSequence = problem, other = "'$COUNTER'")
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

    @Test
    fun `given a screen a client answers, when the fake apps' time is read, then the answer is in it`() = runTest {
        // Arrange
        val screen = codec.encode(message = screenOfItsOwn())
        val clientWork = ClientWork()
        val client = LoadClient(
            number = NUMBER,
            screen = LoadScreen.Rows,
            listener = FakeClientListener(),
            clientWork = clientWork,
        )

        // Act
        client.send(frame = screen)

        // Assert
        assertTrue(actual = clientWork.spent > Duration.ZERO)
    }

    private suspend fun screenOfItsOwn(): ProducerMessage.Screen {
        val client = LoadClient(number = NUMBER, screen = LoadScreen.Rows, listener = listener)
        val recording = RecordingClient(client = client)
        val frame = served(producer = LoadProducer().producer, client = client, connection = recording) {
            recording.frames.receive()
            recording.frames.receive()
        }
        return assertIs<ProducerMessage.Screen>(codec.decodeProducerMessage(frame = frame))
    }

    private suspend fun problemWith(screen: ProducerMessage.Screen, opened: LoadScreen = LoadScreen.Rows): String {
        val problems = FakeClientListener()
        val client = LoadClient(number = NUMBER, screen = opened, listener = problems)
        client.send(frame = codec.encode(message = screen))
        return problems.nextProblem()
    }
}

private fun ProducerMessage.Screen.withTexts(
    change: (DocumentNode.Text) -> List<DocumentNode.Text>,
): ProducerMessage.Screen {
    val root = assertIs<DocumentNode.Box>(content.root.withTexts(change = change).single())
    return copy(content = ScreenDocument(root = root))
}

private fun DocumentNode.withTexts(change: (DocumentNode.Text) -> List<DocumentNode.Text>): List<DocumentNode> =
    when (this) {
        is DocumentNode.Text -> change(this)
        is DocumentNode.Box -> listOf(copy(children = children.flatMap { it.withTexts(change = change) }))
        is DocumentNode.Scroll -> listOf(copy(children = children.flatMap { it.withTexts(change = change) }))
        is DocumentNode.Switcher, is DocumentNode.Component -> listOf(this)
    }
