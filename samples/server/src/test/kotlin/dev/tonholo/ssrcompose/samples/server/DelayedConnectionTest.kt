package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

private val LINK_DELAY = 150.milliseconds
private val SEND_GAP = 100.milliseconds
private val SLOW_SEND = 50.milliseconds
private val BEFORE_ARRIVAL = 60.milliseconds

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
    fun `given messages still waiting, when closed, then they are dropped and both sides end`() = runTest {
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
        assertEquals(expected = emptyList(), actual = sent + received)
        assertEquals(expected = BEFORE_ARRIVAL.inWholeMilliseconds, actual = currentTime)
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
    fun `given no delay, when a connection is wrapped, then it is the connection itself`() = runTest {
        // Arrange
        val (near, _) = InMemoryConnection.pair()

        // Act
        val connection = delayedBy(connection = near, delay = Duration.ZERO)

        // Assert
        assertSame(expected = near, actual = connection)
    }

    private fun TestScope.delayed(connection: Connection): Connection =
        delayedBy(connection = connection, delay = LINK_DELAY, clock = testScheduler.timeSource)

    private fun TestScope.recordArrivals(incoming: Flow<ByteArray>): List<Pair<Int, Long>> {
        val arrivals = mutableListOf<Pair<Int, Long>>()
        launch { incoming.collect { frame -> arrivals += frame.single().toInt() to currentTime } }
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
