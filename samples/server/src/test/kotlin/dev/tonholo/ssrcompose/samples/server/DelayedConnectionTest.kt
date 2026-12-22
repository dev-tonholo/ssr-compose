package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val LINK_DELAY = 150.milliseconds
private val SEND_GAP = 100.milliseconds
private val SLOW_SEND = 50.milliseconds
private val BEFORE_ARRIVAL = 60.milliseconds
private const val LARGE_FRAME_BYTES = 9 * 1_024 * 1_024
private const val HALF_LIMIT_BYTES = 8 * 1_024 * 1_024
private const val OVER_LIMIT_BYTES = 17 * 1_024 * 1_024
private const val FRAMES_HELD_PER_DIRECTION = 1_024

private fun frameOf(marker: Int, size: Int) = ByteArray(size = size).also { it[0] = marker.toByte() }

class DelayedConnectionTest {
    @Test
    fun `given two messages sent together, when the delay passes, then both arrive at once and in order`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        val arrivals = recordArrivals(incoming = far.incoming)

        // Act
        connection.send(frame = byteArrayOf(1))
        connection.send(frame = byteArrayOf(2))
        advanceUntilIdle()
        connection.close()

        // Assert
        assertEquals(expected = listOf(1 to 150L, 2 to 150L), actual = arrivals)
    }

    @Test
    fun `given a message sent later, when the delay passes, then it is late by one delay`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        val arrivals = recordArrivals(incoming = far.incoming)

        // Act
        connection.send(frame = byteArrayOf(1))
        delay(SEND_GAP)
        connection.send(frame = byteArrayOf(2))
        advanceUntilIdle()
        connection.close()

        // Assert
        assertEquals(expected = listOf(1 to 150L, 2 to 250L), actual = arrivals)
    }

    @Test
    fun `given a slow first send, when the next message is due, then it still arrives second`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val connection = delayed(connection = FakeSlowFirstSendConnection(delegate = near, firstSend = SLOW_SEND))
        val arrivals = recordArrivals(incoming = far.incoming)

        // Act
        connection.send(frame = byteArrayOf(1))
        connection.send(frame = byteArrayOf(2))
        advanceUntilIdle()
        connection.close()

        // Assert
        assertEquals(expected = listOf(1 to 200L, 2 to 200L), actual = arrivals)
    }

    @Test
    fun `given messages from the other side, when received, then each is late by the delay and in order`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        val arrivals = recordArrivals(incoming = connection.incoming)

        // Act
        far.send(frame = byteArrayOf(1))
        far.send(frame = byteArrayOf(2))
        delay(SEND_GAP)
        far.send(frame = byteArrayOf(3))
        far.close()
        advanceUntilIdle()
        connection.close()

        // Assert
        assertEquals(expected = listOf(1 to 150L, 2 to 150L, 3 to 250L), actual = arrivals)
    }

    @Test
    fun `given messages still waiting, when closed, then only what was sent still goes out`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        val sent = recordArrivals(incoming = far.incoming)
        val received = recordArrivals(incoming = connection.incoming)
        connection.send(frame = byteArrayOf(1))
        far.send(frame = byteArrayOf(2))
        advanceTimeBy(BEFORE_ARRIVAL)

        // Act
        connection.close()
        advanceUntilIdle()

        // Assert
        assertEquals(expected = listOf(1 to 150L), actual = sent)
        assertEquals(expected = emptyList(), actual = received)
    }

    @Test
    fun `given a message sent right before close, when the delay passes, then it arrives before the close`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val delegate = FakeRecordingConnection(delegate = near, now = { currentTime })
        val connection = delayed(connection = delegate)

        // Act
        connection.send(frame = byteArrayOf(1))
        connection.close()
        advanceUntilIdle()

        // Assert
        assertEquals(expected = listOf("sent 1 at 150", "closed at 150"), actual = delegate.log)
    }

    @Test
    fun `given a closed connection, when a message is sent, then it is refused`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        connection.send(frame = byteArrayOf(1))
        connection.close()

        // Act
        val failure = assertFailsWith<ClosedSendChannelException> { connection.send(frame = byteArrayOf(2)) }

        // Assert
        assertNotNull(failure)
    }

    @Test
    fun `given a session that fails after a send, when it ends, then the message still goes out`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val delegate = FakeRecordingConnection(delegate = near, now = { currentTime })

        // Act
        assertFailsWith<IllegalStateException> {
            serve(connection = delegate) { connection ->
                connection.send(frame = byteArrayOf(1))
                error("the session failed")
            }
        }

        // Assert
        assertEquals(expected = listOf("sent 1 at 150", "closed at 150"), actual = delegate.log)
    }

    @Test
    fun `given messages still waiting, when the session is cancelled, then it ends and closes the delegate`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val delegate = FakeRecordingConnection(delegate = near, now = { currentTime })
        val session = launch {
            serve(connection = delegate) { connection -> connection.send(frame = byteArrayOf(1)) }
        }
        advanceTimeBy(BEFORE_ARRIVAL)

        // Act
        session.cancel()
        advanceUntilIdle()

        // Assert
        assertTrue(actual = session.isCompleted)
        assertEquals(expected = listOf("closed at 60"), actual = delegate.log)
    }

    @Test
    fun `given a delegate that fails while messages wait, when the session ends, then it does not hang`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val delegate = FakeFailingSendConnection(delegate = near, failure = ClosedSendChannelException(message = null))

        // Act
        serve(connection = delegate) { connection ->
            connection.send(frame = byteArrayOf(1))
            delay(SEND_GAP)
            connection.send(frame = byteArrayOf(2))
        }

        // Assert
        assertTrue(actual = delegate.isClosed)
        assertEquals(expected = LINK_DELAY.inWholeMilliseconds, actual = currentTime)
    }

    @Test
    fun `given a cancelled scope, when a connection is wrapped in it, then the delegate is closed`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val delegate = FakeRecordingConnection(delegate = near, now = { currentTime })
        val scope = CoroutineScope(context = coroutineContext + Job())
        scope.cancel()

        // Act
        scope.delayedBy(connection = delegate, delay = LINK_DELAY, time = NetworkTime(clock = testScheduler.timeSource))
        advanceUntilIdle()

        // Assert
        assertEquals(expected = listOf("closed at 0"), actual = delegate.log)
    }

    @Test
    fun `given a closed delegate, when a message is due, then incoming ends and the delegate is closed`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val delegate = FakeFailingSendConnection(delegate = near, failure = ClosedSendChannelException(message = null))
        val connection = delayed(connection = delegate)
        val received = launch { connection.incoming.collect {} }

        // Act
        connection.send(frame = byteArrayOf(1))
        advanceUntilIdle()

        // Assert
        assertTrue(actual = received.isCompleted)
        assertTrue(actual = delegate.isClosed)
    }

    @Test
    fun `given a cancelled send, when a message is due, then incoming ends and the delegate is closed`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val delegate = FakeFailingSendConnection(delegate = near, failure = CancellationException())
        val connection = delayed(connection = delegate)
        val received = launch { connection.incoming.collect {} }

        // Act
        connection.send(frame = byteArrayOf(1))
        advanceUntilIdle()

        // Assert
        assertTrue(actual = received.isCompleted)
        assertTrue(actual = delegate.isClosed)
    }

    @Test
    fun `given two large frames, when sent together, then the second waits for its turn`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        val arrivals = recordArrivals(incoming = far.incoming)
        connection.send(frame = frameOf(marker = 1, size = LARGE_FRAME_BYTES))

        // Act
        val second = launch { connection.send(frame = frameOf(marker = 2, size = LARGE_FRAME_BYTES)) }
        advanceTimeBy(BEFORE_ARRIVAL)
        val waited = !second.isCompleted
        advanceUntilIdle()
        connection.close()

        // Assert
        assertTrue(actual = waited)
        assertEquals(expected = listOf(1 to 150L, 2 to 150L), actual = arrivals)
    }

    @Test
    fun `given large frames from the other side, when unread, then only one waits and one is held back`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val delegate = FakeCountingConnection(delegate = near)
        val connection = delayed(connection = delegate)
        repeat(times = 3) { index -> far.send(frame = frameOf(marker = index, size = LARGE_FRAME_BYTES)) }
        far.close()
        val arrivals = recordArrivals(incoming = connection.incoming)

        // Act
        advanceTimeBy(BEFORE_ARRIVAL)
        val readBeforeDue = delegate.framesRead
        advanceUntilIdle()
        connection.close()

        // Assert
        assertEquals(expected = 2, actual = readBeforeDue)
        assertEquals(expected = listOf(0, 1, 2), actual = arrivals.map { it.first })
    }

    @Test
    fun `given two frames that fill the limit exactly, when sent, then neither waits`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val connection = delayed(connection = near)

        // Act
        repeat(times = 2) { connection.send(frame = frameOf(marker = it, size = HALF_LIMIT_BYTES)) }
        val sentAt = currentTime
        connection.close()

        // Assert
        assertEquals(expected = 0L, actual = sentAt)
    }

    @Test
    fun `given a frame above the limit, when sent, then it passes alone`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        val arrivals = recordArrivals(incoming = far.incoming)

        // Act
        connection.send(frame = frameOf(marker = 1, size = OVER_LIMIT_BYTES))
        val sentAt = currentTime
        connection.send(frame = frameOf(marker = 2, size = 1))
        val nextSentAt = currentTime
        advanceUntilIdle()
        connection.close()

        // Assert
        assertEquals(expected = 0L, actual = sentAt)
        assertEquals(expected = LINK_DELAY.inWholeMilliseconds, actual = nextSentAt)
        assertEquals(expected = listOf(1, 2), actual = arrivals.map { it.first })
    }

    @Test
    fun `given a send waiting for room, when closed, then it is refused and the first frame goes out`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        val arrivals = recordArrivals(incoming = far.incoming)
        connection.send(frame = frameOf(marker = 1, size = LARGE_FRAME_BYTES))
        var refused = false
        launch {
            assertFailsWith<ClosedSendChannelException> {
                connection.send(frame = frameOf(marker = 2, size = LARGE_FRAME_BYTES))
            }
            refused = true
        }
        advanceTimeBy(BEFORE_ARRIVAL)

        // Act
        connection.close()
        advanceUntilIdle()

        // Assert
        assertTrue(actual = refused)
        assertEquals(expected = listOf(1 to 150L), actual = arrivals)
    }

    @Test
    fun `given a send waiting for room, when the real connection fails, then it is refused`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val delegate = FakeFailingSendConnection(delegate = near, failure = ClosedSendChannelException(message = null))
        val connection = delayed(connection = delegate)
        connection.send(frame = frameOf(marker = 1, size = LARGE_FRAME_BYTES))
        var refused = false

        // Act
        launch {
            assertFailsWith<ClosedSendChannelException> {
                connection.send(frame = frameOf(marker = 2, size = LARGE_FRAME_BYTES))
            }
            refused = true
        }
        advanceUntilIdle()

        // Assert
        assertTrue(actual = refused)
    }

    @Test
    fun `given as many small messages as fit, when closed, then a waiting send is refused and the others go out`() =
        runTest {
            // Arrange
            val (near, far) = InMemoryConnection.pair()
            val connection = delayed(connection = near)
            val arrivals = recordArrivals(incoming = far.incoming)
            repeat(times = FRAMES_HELD_PER_DIRECTION) { connection.send(frame = byteArrayOf(1)) }
            var refused = false
            launch {
                assertFailsWith<ClosedSendChannelException> { connection.send(frame = byteArrayOf(2)) }
                refused = true
            }
            advanceTimeBy(BEFORE_ARRIVAL)

            // Act
            connection.close()
            advanceUntilIdle()

            // Assert
            assertTrue(actual = refused)
            assertEquals(expected = List(size = FRAMES_HELD_PER_DIRECTION) { 1 to 150L }, actual = arrivals)
        }

    @Test
    fun `given as many small messages as fit, when the real connection fails, then a waiting send is refused`() =
        runTest {
            // Arrange
            val (near, _) = InMemoryConnection.pair()
            val delegate =
                FakeFailingSendConnection(delegate = near, failure = ClosedSendChannelException(message = null))
            val connection = delayed(connection = delegate)
            repeat(times = FRAMES_HELD_PER_DIRECTION) { connection.send(frame = byteArrayOf(1)) }
            var refused = false

            // Act
            launch {
                assertFailsWith<ClosedSendChannelException> { connection.send(frame = byteArrayOf(2)) }
                refused = true
            }
            advanceUntilIdle()

            // Assert
            assertTrue(actual = refused)
        }

    @Test
    fun `given a cancelled waiting send, when the others are out, then a frame above the limit passes`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()
        val connection = delayed(connection = near)
        repeat(times = FRAMES_HELD_PER_DIRECTION) { connection.send(frame = byteArrayOf(1)) }
        val blocked = launch { connection.send(frame = byteArrayOf(2)) }
        runCurrent()
        blocked.cancel()
        advanceUntilIdle()

        // Act
        val large = launch { connection.send(frame = frameOf(marker = 3, size = OVER_LIMIT_BYTES)) }
        runCurrent()

        // Assert
        assertTrue(actual = large.isCompleted)
        connection.close()
    }

    @Test
    fun `given a reader that stopped, when a message still waits to go out, then the delegate is read on`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val delegate = FakeCountingConnection(delegate = near)
        val connection = delayed(connection = delegate)
        far.send(frame = byteArrayOf(1))
        connection.incoming.first()
        connection.send(frame = byteArrayOf(2))

        // Act
        connection.close()
        far.send(frame = byteArrayOf(3))
        advanceTimeBy(BEFORE_ARRIVAL)
        val readWhileWaiting = delegate.framesRead
        advanceUntilIdle()

        // Assert
        assertEquals(expected = 2, actual = readWhileWaiting)
    }

    @Test
    fun `given unread large frames, when closed with a message still to go out, then every frame is read`() = runTest {
        // Arrange
        val (near, far) = InMemoryConnection.pair()
        val delegate = FakeCountingConnection(delegate = near)
        val connection = delayed(connection = delegate)
        repeat(times = 3) { index -> far.send(frame = frameOf(marker = index, size = LARGE_FRAME_BYTES)) }
        connection.send(frame = byteArrayOf(1))
        runCurrent()

        // Act
        connection.close()
        advanceTimeBy(BEFORE_ARRIVAL)
        val readWhileWaiting = delegate.framesRead
        advanceUntilIdle()

        // Assert
        assertEquals(expected = 3, actual = readWhileWaiting)
    }

    @Test
    fun `given no delay, when a connection is wrapped, then it is the connection itself`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()

        // Act
        val connection = delayedBy(connection = near, delay = Duration.ZERO)

        // Assert
        assertSame(expected = near, actual = connection)
    }

    private fun TestScope.delayed(connection: Connection): Connection =
        delayedBy(connection = connection, delay = LINK_DELAY, time = NetworkTime(clock = testScheduler.timeSource))

    private suspend fun TestScope.serve(connection: Connection, block: suspend (Connection) -> Unit) =
        serveOverDelayedNetwork(
            connection = connection,
            delay = LINK_DELAY,
            time = NetworkTime(clock = testScheduler.timeSource),
            serve = block,
        )

    private fun TestScope.recordArrivals(incoming: Flow<ByteArray>): List<Pair<Int, Long>> {
        val arrivals = mutableListOf<Pair<Int, Long>>()
        launch { incoming.collect { frame -> arrivals += frame.first().toInt() to currentTime } }
        return arrivals
    }
}

private class FakeSlowFirstSendConnection(
    private val delegate: Connection,
    private val firstSend: Duration,
) : Connection by delegate {
    private var sends = 0

    override suspend fun send(frame: ByteArray) {
        if (sends++ == 0) delay(firstSend)
        delegate.send(frame = frame)
    }
}

private class FakeFailingSendConnection(
    private val delegate: Connection,
    private val failure: Exception,
) : Connection by delegate {
    var isClosed = false
        private set

    override suspend fun send(frame: ByteArray): Unit = throw failure

    override fun close() {
        isClosed = true
        delegate.close()
    }
}

private class FakeRecordingConnection(
    private val delegate: Connection,
    private val now: () -> Long,
) : Connection by delegate {
    val log = mutableListOf<String>()

    override suspend fun send(frame: ByteArray) {
        log += "sent ${frame.first()} at ${now()}"
        delegate.send(frame = frame)
    }

    override fun close() {
        log += "closed at ${now()}"
        delegate.close()
    }
}

private class FakeCountingConnection(private val delegate: Connection) : Connection by delegate {
    var framesRead = 0
        private set

    override val incoming: Flow<ByteArray> = delegate.incoming.onEach { framesRead++ }
}
