package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val REVISION = 1L
private const val FRAMES_TO_ACKNOWLEDGE = 4
private val WAIT_LIMIT = 5.seconds
private val POLL_INTERVAL = 10.milliseconds

class ConsumerSessionMainThreadTest {
    @Test
    fun `given separate contexts, when a session receives a screen, then it reconciles before main publishes`() =
        runTest {
            // Arrange
            val main = Executors.newSingleThreadExecutor { task -> Thread(task) }.asCoroutineDispatcher()
            val mainThread = withContext(context = main) { Thread.currentThread() }
            val threads = ConcurrentLinkedQueue<Thread>()
            val decoding = Executors.newSingleThreadExecutor { task -> Thread(task) }.asCoroutineDispatcher()
            val decodingThread = withContext(context = decoding) { Thread.currentThread() }
            val documentReads = ConcurrentLinkedQueue<Thread>()
            val connection = FakeConnection().apply { beforeSend = { threads += Thread.currentThread() } }
            val queueClock = object : TimeSource {
                override fun markNow(): TimeMark {
                    threads += Thread.currentThread()
                    return TimeSource.Monotonic.markNow()
                }
            }
            val session = ConsumerSession(
                screen = SCREEN,
                catalogVersion = CATALOG_VERSION,
                app = APP,
                deviceValues = FakeDeviceValues(initial = DEVICE),
                screenSpace = FakeScreenSpace(initial = SPACE),
                openConnection = {
                    threads += Thread.currentThread()
                    connection
                },
                codec = FakeDocumentReadCodec(documentReads = documentReads),
                decodingContext = decoding,
                fonts = { null },
                mainContext = main,
                clock = queueClock,
            )

            try {
                withContext(context = Dispatchers.Default) {
                    val observingState = launch(context = Dispatchers.Unconfined) {
                        session.state.drop(count = 1).collect { threads += Thread.currentThread() }
                    }
                    val running = launch { session.run() }

                    // Act
                    connection.deliver(message = ACCEPTED)
                    connection.deliver(message = ProducerMessage.Screen(
                        screen = SCREEN,
                        revision = REVISION,
                        pending = false,
                        content = DOCUMENT,
                    ))
                    withTimeout(timeout = WAIT_LIMIT) { session.state.first { it is SessionState.Showing } }
                    withContext(context = main) {
                        session.reportMeasurements(
                            revision = REVISION,
                            components = listOf(Measurement(id = COMPONENT_ID, width = 1f, height = 1f)),
                        )
                        session.reportHandled(revision = REVISION, shown = true)
                    }
                    withTimeout(timeout = WAIT_LIMIT) {
                        while (connection.sent.size < FRAMES_TO_ACKNOWLEDGE) delay(POLL_INTERVAL)
                    }
                    running.cancelAndJoin()
                    observingState.cancelAndJoin()
                }

                // Assert
                assertEquals(expected = setOf(mainThread), actual = threads.toSet())
                assertEquals(expected = setOf(decodingThread), actual = documentReads.toSet())
            } finally {
                decoding.close()
                main.close()
            }
        }

    @Test
    fun `given a pending screen, when main confirms it, then only the decoding thread reads the document`() = runTest {
        // Arrange
        val main = Executors.newSingleThreadExecutor { task -> Thread(task) }.asCoroutineDispatcher()
        val decoding = Executors.newSingleThreadExecutor { task -> Thread(task) }.asCoroutineDispatcher()
        val decodingThread = withContext(context = decoding) { Thread.currentThread() }
        val documentReads = ConcurrentLinkedQueue<Thread>()
        val connection = FakeConnection()
        val session = ConsumerSession(
            screen = SCREEN,
            catalogVersion = CATALOG_VERSION,
            app = APP,
            deviceValues = FakeDeviceValues(initial = DEVICE),
            screenSpace = FakeScreenSpace(initial = SPACE),
            openConnection = { connection },
            codec = FakeDocumentReadCodec(documentReads = documentReads),
            decodingContext = decoding,
            fonts = { null },
            mainContext = main,
        )
        val asked = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)

        try {
            withContext(context = Dispatchers.Default) {
                val running = launch { session.run() }

                // Act
                connection.deliver(message = ACCEPTED)
                connection.deliver(
                    message = ProducerMessage.Screen(
                        screen = SCREEN,
                        revision = REVISION,
                        pending = true,
                        content = documentOf(asked),
                    ),
                )
                withTimeout(timeout = WAIT_LIMIT) { session.pendingDocument.first { it != null } }
                withContext(context = main) {
                    session.reportMeasurements(
                        revision = REVISION,
                        components = listOf(Measurement(id = COMPONENT_ID, width = 1f, height = 1f)),
                    )
                    session.confirmPending(revision = REVISION)
                }
                running.cancelAndJoin()
            }

            // Assert
            assertEquals(expected = setOf(decodingThread), actual = documentReads.toSet())
            assertEquals(expected = REVISION, actual = (session.state.value as SessionState.Showing).revision)
        } finally {
            decoding.close()
            main.close()
        }
    }
}

private class FakeDocumentReadCodec(
    private val documentReads: ConcurrentLinkedQueue<Thread>,
    private val codec: MessageCodec = MessageCodec.json(),
) : MessageCodec by codec {
    override fun decodeProducerMessage(frame: ByteArray): ProducerMessage {
        val message = codec.decodeProducerMessage(frame = frame)
        if (message !is ProducerMessage.Screen) return message
        val root = message.content.root
        val children = FakeDocumentChildren(nodes = root.children, documentReads = documentReads)
        val decoded = message.copy(content = ScreenDocument(root = root.copy(children = children)))
        documentReads.clear()
        return decoded
    }
}

private class FakeDocumentChildren(
    private val nodes: List<DocumentNode>,
    private val documentReads: ConcurrentLinkedQueue<Thread>,
) : AbstractList<DocumentNode>() {
    override val size: Int get() = nodes.size

    override fun get(index: Int): DocumentNode {
        documentReads += Thread.currentThread()
        return nodes[index]
    }
}
