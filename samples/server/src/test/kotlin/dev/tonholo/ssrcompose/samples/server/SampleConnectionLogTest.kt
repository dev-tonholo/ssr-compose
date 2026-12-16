package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest

class SampleConnectionLogTest {
    @Test
    fun `given a missing screen request, when logged, then request and catalog values stay private`() {
        // Arrange
        val screen = "untrusted-screen"
        val catalog = "untrusted-catalog"
        val event = ProducerEvent.ScreenNotRegistered(screen = screen, catalogVersion = CatalogVersion(value = catalog))

        // Act
        val message = event.printable()

        // Assert
        assertContains(charSequence = message, other = "ScreenNotRegistered")
        assertFalse(actual = screen in message)
        assertFalse(actual = catalog in message)
    }

    @Test
    fun `given serve returns, when the session ends, then the server reports completion`() = runTest {
        // Arrange
        val producer = FakeProducer { }
        [val server, val client] = InMemoryConnection.pair()
        val messages = mutableListOf<String>()

        // Act
        client.use { producer.serveSampleConnection(connection = server, log = messages::add) }

        // Assert
        assertContains(charSequence = messages.single(), other = "ended")
    }

    @Test
    fun `given serve fails, when the session ends, then the server reports the failure safely`() = runTest {
        // Arrange
        val detail = "private handshake detail"
        val failure = IllegalStateException(detail)
        val producer = FakeProducer { throw failure }
        [val server, val client] = InMemoryConnection.pair()
        val messages = mutableListOf<String>()

        // Act
        val thrown = client.use {
            assertFailsWith<IllegalStateException> {
                producer.serveSampleConnection(connection = server, log = messages::add)
            }
        }

        // Assert
        assertEquals(expected = detail, actual = thrown.message)
        val message = messages.single()
        assertContains(charSequence = message, other = "IllegalStateException")
        assertFalse(actual = detail in message)
    }
}

private class FakeProducer(private val serveBlock: () -> Unit) : Producer {
    override val events = emptyFlow<ProducerEvent>()

    override suspend fun serve(connection: Connection) = serveBlock()
}
