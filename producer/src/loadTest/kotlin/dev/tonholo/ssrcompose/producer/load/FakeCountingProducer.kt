package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.Producer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Counts the sessions that [delegate] is asked to serve. */
internal class FakeCountingProducer(private val delegate: Producer) : Producer by delegate {
    val served = MutableStateFlow(value = 0)

    override suspend fun serve(connection: Connection) {
        served.update { it + 1 }
        delegate.serve(connection = connection)
    }
}
