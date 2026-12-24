@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val REVISION = 1L
private const val FRAMES_TO_ACKNOWLEDGE = 4
private val WAIT_LIMIT = 5.seconds
private val POLL_INTERVAL = 10.milliseconds
private const val FOREIGN_CANCELLATION = "The transport cancelled its read"

class ConsumerSessionMainThreadTest {
    @Test
    fun `given separate contexts, when a session receives a screen, then it reconciles before main publishes`() =
        runTest {
            SeparateThreads().use { separate ->
                // Arrange
                val mainThread = separate.mainThread()
                val decodingThread = separate.decodingThread()
                val threads = ConcurrentLinkedQueue<Thread>()
                val documentReads = ConcurrentLinkedQueue<Thread>()
                val sends = ConcurrentLinkedQueue<Thread>()
                val connection = FakeConnection().apply { beforeSend = { sends += Thread.currentThread() } }
                val queueClock = object : TimeSource {
                    override fun markNow(): TimeMark {
                        threads += Thread.currentThread()
                        return TimeSource.Monotonic.markNow()
                    }
                }
                val session = separate.session(
                    codec = FakeDocumentReadCodec(documentReads = documentReads),
                    clock = queueClock,
                    openConnection = {
                        threads += Thread.currentThread()
                        connection
                    },
                )

                withContext(context = Dispatchers.Default) {
                    val observingState = launch(context = Dispatchers.Unconfined) {
                        session.state.drop(count = 1).collect { threads += Thread.currentThread() }
                    }
                    val running = launch { session.run() }

                    // Act
                    connection.deliver(message = ACCEPTED)
                    connection.deliver(message = screenOf(content = DOCUMENT))
                    withTimeout(timeout = WAIT_LIMIT) { session.state.first { it is SessionState.Showing } }
                    withContext(context = separate.main) {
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
                assertEquals(expected = setOf(decodingThread), actual = sends.toSet())
            }
        }

    @Test
    fun `given a pending screen, when main confirms it, then only the decoding thread reads the document`() = runTest {
        SeparateThreads().use { separate ->
            // Arrange
            val decodingThread = separate.decodingThread()
            val documentReads = ConcurrentLinkedQueue<Thread>()
            val connection = FakeConnection()
            val session = separate.session(
                codec = FakeDocumentReadCodec(documentReads = documentReads),
                openConnection = { connection },
            )
            val asked = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)

            withContext(context = Dispatchers.Default) {
                val running = launch { session.run() }

                // Act
                connection.deliver(message = ACCEPTED)
                connection.deliver(message = screenOf(content = documentOf(asked), pending = true))
                withTimeout(timeout = WAIT_LIMIT) { session.pendingDocument.first { it != null } }
                withContext(context = separate.main) {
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
        }
    }

    @Test
    fun `given separate contexts, when frames arrive, then they are collected and decoded off the main thread`() =
        runTest {
            SeparateThreads().use { separate ->
                // Arrange
                val decodingThread = separate.decodingThread()
                val collections = ConcurrentLinkedQueue<Thread>()
                val decodes = ConcurrentLinkedQueue<Thread>()
                val frames = FakeConnection()
                val connection = object : Connection by frames {
                    override val incoming = frames.incoming.onEach { collections += Thread.currentThread() }
                }
                val session = separate.session(
                    codec = FakeHookedCodec(beforeDecode = { decodes += Thread.currentThread() }),
                    openConnection = { connection },
                )

                withContext(context = Dispatchers.Default) {
                    val running = launch { session.run() }

                    // Act
                    frames.deliver(message = ACCEPTED)
                    frames.deliver(message = screenOf(content = DOCUMENT))
                    withTimeout(timeout = WAIT_LIMIT) { session.state.first { it is SessionState.Showing } }
                    running.cancelAndJoin()
                }

                // Assert
                assertEquals(expected = listOf(decodingThread, decodingThread), actual = collections.toList())
                assertEquals(expected = listOf(decodingThread, decodingThread), actual = decodes.toList())
            }
        }

    @Test
    fun `given separate contexts, when cancelled while waiting for a frame, then it closes without a problem`() =
        runTest {
            // Arrange
            val harness = separateContextsHarness()
            val running = harness.start()
            runCurrent()
            harness.accept()

            // Act
            running.cancel()
            runCurrent()

            // Assert
            assertTrue(actual = running.isCompleted)
            assertTrue(actual = harness.connection.closed)
            assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
        }

    @Test
    fun `given separate contexts, when cancelled while a frame is decoded, then it closes without a problem`() =
        runTest {
            // Arrange
            var beforeDecode = {}
            val harness = separateContextsHarness(codec = FakeHookedCodec(beforeDecode = { beforeDecode() }))
            val running = harness.start()
            runCurrent()
            harness.accept()
            beforeDecode = { running.cancel() }

            // Act
            harness.deliverScreen()

            // Assert
            assertTrue(actual = running.isCompleted)
            assertTrue(actual = harness.connection.closed)
            assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
        }

    @Test
    fun `given separate contexts, when the connection ends in a cancellation, then the connection ended`() = runTest {
        // Arrange
        val harness = separateContextsHarness()
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.connection.endWith(cause = CancellationException(FOREIGN_CANCELLATION))
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given an acknowledgement on its way, when it has left, then the main thread is not woken`() = runTest {
        // Arrange
        val main = HeldDispatcher()
        val harness = Harness(scope = this, mainContext = main)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(revision = REVISION)
        val released = CompletableDeferred<Unit>()
        harness.connection.beforeSend = { released.await() }
        harness.handle(revision = REVISION, shown = true)
        main.hold()

        // Act
        released.complete(value = Unit)
        runCurrent()

        // Assert
        val sent = harness.connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()
        assertEquals(expected = listOf(ConsumerMessage.ScreenApplied(revision = REVISION, shown = true)), actual = sent)
        assertFalse(actual = main.releaseNext())
    }
}

private fun TestScope.separateContextsHarness(codec: MessageCodec = CODEC) = Harness(
    scope = this,
    decodingContext = StandardTestDispatcher(scheduler = testScheduler),
    mainContext = StandardTestDispatcher(scheduler = testScheduler),
    codec = codec,
)

private fun screenOf(content: ScreenDocument, pending: Boolean = false) = ProducerMessage.Screen(
    screen = SCREEN,
    revision = REVISION,
    pending = pending,
    content = content,
)

/** A main and a decoding context of one thread each. */
private class SeparateThreads : AutoCloseable {
    val main = Executors.newSingleThreadExecutor { task -> Thread(task) }.asCoroutineDispatcher()
    private val decoding = Executors.newSingleThreadExecutor { task -> Thread(task) }.asCoroutineDispatcher()

    suspend fun mainThread(): Thread = withContext(context = main) { Thread.currentThread() }

    suspend fun decodingThread(): Thread = withContext(context = decoding) { Thread.currentThread() }

    fun session(
        codec: MessageCodec,
        openConnection: suspend () -> Connection,
        clock: TimeSource = TimeSource.Monotonic,
    ) = ConsumerSession(
        screen = SCREEN,
        catalogVersion = CATALOG_VERSION,
        app = APP,
        deviceValues = FakeDeviceValues(initial = DEVICE),
        screenSpace = FakeScreenSpace(initial = SPACE),
        openConnection = openConnection,
        codec = codec,
        decodingContext = decoding,
        fonts = { null },
        mainContext = main,
        clock = clock,
    )

    override fun close() {
        decoding.close()
        main.close()
    }
}

private class FakeHookedCodec(
    private val beforeDecode: () -> Unit,
    private val codec: MessageCodec = CODEC,
) : MessageCodec by codec {
    override fun decodeProducerMessage(frame: ByteArray): ProducerMessage {
        beforeDecode()
        return codec.decodeProducerMessage(frame = frame)
    }
}

private class FakeDocumentReadCodec(
    private val documentReads: ConcurrentLinkedQueue<Thread>,
    private val codec: MessageCodec = CODEC,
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
