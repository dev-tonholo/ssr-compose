package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.Producer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter

/** Serves as [delegate] does, but hears nothing more from client [unheard] once [stopHearing] is called. */
internal class FakeUnheardProducer(
    private val delegate: Producer,
    private val unheard: Int,
) : Producer by delegate {
    private val isHearing = MutableStateFlow(value = true)

    fun stopHearing() {
        isHearing.value = false
    }

    override suspend fun serve(connection: Connection) {
        val client = connection as LoadClient
        if (client.number != unheard) return delegate.serve(connection = client)
        val deaf = object : Connection by client {
            override val incoming: Flow<ByteArray> = client.incoming.filter { isHearing.value }
        }
        delegate.serve(connection = deaf)
    }
}
