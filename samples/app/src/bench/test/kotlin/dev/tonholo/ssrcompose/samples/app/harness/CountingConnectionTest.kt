package dev.tonholo.ssrcompose.samples.app.harness

import dev.tonholo.ssrcompose.core.connection.Connection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val COUNTING_COROUTINES = 8
private const val FRAMES_PER_COROUTINE = 10_000
private const val FRAME_BYTES = 3

class CountingConnectionTest {
    @Test
    fun `given three incoming frames, when collected, then frames and bytes received are counted`() = runTest {
        // Arrange
        val counters = WireCounters()
        val connection = CountingConnection(
            delegate = FakeConnection(incoming = flowOf(ByteArray(size = 10), ByteArray(size = 20), ByteArray(size = 5))),
            counters = counters,
        )

        // Act
        val frames = connection.incoming.toList()

        // Assert
        assertEquals(expected = 3, actual = frames.size)
        assertEquals(expected = WireTotals(frames = 3, bytes = 35), actual = counters.received)
    }

    @Test
    fun `given two sent frames, when sent, then they reach the delegate and are counted`() = runTest {
        // Arrange
        val counters = WireCounters()
        val delegate = FakeConnection()
        val connection = CountingConnection(delegate = delegate, counters = counters)

        // Act
        connection.send(frame = ByteArray(size = 4))
        connection.send(frame = ByteArray(size = 6))

        // Assert
        assertEquals(expected = listOf(4, 6), actual = delegate.sent.map { it.size })
        assertEquals(expected = WireTotals(frames = 2, bytes = 10), actual = counters.sent)
    }

    @Test
    fun `given frames counted by many coroutines at once, when read, then none is lost`() = runTest {
        // Arrange
        val counters = WireCounters()
        val frame = ByteArray(size = FRAME_BYTES)

        // Act
        withContext(context = Dispatchers.Default) {
            repeat(times = COUNTING_COROUTINES) {
                launch { repeat(times = FRAMES_PER_COROUTINE) { counters.onReceived(frame = frame) } }
            }
        }

        // Assert
        val frames = COUNTING_COROUTINES.toLong() * FRAMES_PER_COROUTINE
        assertEquals(expected = WireTotals(frames = frames, bytes = frames * FRAME_BYTES), actual = counters.received)
    }

    @Test
    fun `given a counting connection, when closed, then the delegate is closed`() {
        // Arrange
        val delegate = FakeConnection()
        val connection = CountingConnection(delegate = delegate, counters = WireCounters())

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
