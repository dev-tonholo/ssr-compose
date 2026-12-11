package dev.tonholo.ssrcompose.samples.app.harness

import dev.tonholo.ssrcompose.core.connection.Connection
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class CountingConnectionTest {
    @Test
    fun `given three incoming frames, when collected, then frames and bytes received are counted`() = runTest {
        // Arrange
        val counters = ownedCounters()
        val connection = CountingConnection(
            delegate = FakeConnection(incoming = flowOf(ByteArray(size = 10), ByteArray(size = 20), ByteArray(size = 5))),
            counters = counters,
        )

        // Act
        val frames = connection.incoming.toList()

        // Assert
        assertEquals(expected = 3, actual = frames.size)
        assertEquals(expected = WireTotals(frames = 3, bytes = 35), actual = counters.received())
    }

    @Test
    fun `given two sent frames, when sent, then they reach the delegate and are counted`() = runTest {
        // Arrange
        val counters = ownedCounters()
        val delegate = FakeConnection()
        val connection = CountingConnection(delegate = delegate, counters = counters)

        // Act
        connection.send(frame = ByteArray(size = 4))
        connection.send(frame = ByteArray(size = 6))

        // Assert
        assertEquals(expected = listOf(4, 6), actual = delegate.sent.map { it.size })
        assertEquals(expected = WireTotals(frames = 2, bytes = 10), actual = counters.sent())
    }

    @Test
    fun `given counters owned by a dispatcher, when read from elsewhere, then the read waits for the owner`() = runTest {
        // Arrange
        val owner = FakeQueueDispatcher()
        val counters = WireCounters(owner = owner)
        val read = async(Dispatchers.Unconfined) { counters.received() }

        // Act
        val readBeforeOwnerRuns = read.isCompleted
        owner.runQueued()

        // Assert
        assertFalse(actual = readBeforeOwnerRuns)
        assertEquals(expected = WireTotals(frames = 0, bytes = 0), actual = read.await())
    }

    @Test
    fun `given a counting connection, when closed, then the delegate is closed`() {
        // Arrange
        val delegate = FakeConnection()
        val connection = CountingConnection(delegate = delegate, counters = WireCounters(owner = StandardTestDispatcher()))

        // Act
        connection.close()

        // Assert
        assertTrue(actual = delegate.closed)
    }

    @Test
    fun `given counted frames, when the difference is taken, then it holds what came after`() {
        // Arrange
        val before = WireTotals(frames = 2, bytes = 30)
        val after = WireTotals(frames = 5, bytes = 100)

        // Act
        val difference = after - before

        // Assert
        assertEquals(expected = WireTotals(frames = 3, bytes = 70), actual = difference)
    }
}

private fun TestScope.ownedCounters() = WireCounters(owner = StandardTestDispatcher(scheduler = testScheduler))

private class FakeConnection(override val incoming: Flow<ByteArray> = flowOf()) : Connection {
    val sent = mutableListOf<ByteArray>()
    var closed = false
        private set

    override suspend fun send(frame: ByteArray) {
        sent += frame
    }

    override fun close() {
        closed = true
    }
}

private class FakeQueueDispatcher : CoroutineDispatcher() {
    private val queued = ArrayDeque<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        queued += block
    }

    fun runQueued() {
        while (queued.isNotEmpty()) queued.removeFirst().run()
    }
}
