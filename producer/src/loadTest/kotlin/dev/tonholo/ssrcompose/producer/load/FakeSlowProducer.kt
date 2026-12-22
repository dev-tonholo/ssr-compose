package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlin.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.emptyFlow

private const val INTRODUCTION = 0
private const val OPEN_REQUEST = 1

/**
 * Sends each client one empty screen after [pause]. Before that it holds the thread for [busy], which it adds to
 * [clock]. The clients in [silent] never get their screen.
 */
internal class FakeSlowProducer(
    private val clock: FakeClock,
    private val pause: Duration = Duration.ZERO,
    private val busy: Duration = Duration.ZERO,
    private val silent: Set<Int> = emptySet(),
) : Producer {
    private val codec = MessageCodec.json()

    override val events: Flow<ProducerEvent> = emptyFlow()

    override suspend fun serve(connection: Connection) {
        val number = (connection as LoadClient).number
        connection.incoming.collectIndexed { index, _ ->
            if (index == INTRODUCTION) connection.send(frame = codec.encode(message = accepted()))
            if (index == OPEN_REQUEST && number !in silent) {
                clock.held += busy
                delay(duration = pause)
                connection.send(frame = codec.encode(message = emptyScreen()))
            }
        }
    }

    private fun accepted() = ProducerMessage.Answered(answer = Answer.Accepted(codec.contractVersion))

    private fun emptyScreen() = ProducerMessage.Screen(
        screen = LoadScreen.Empty.label,
        revision = 1,
        pending = false,
        content = ScreenDocument(root = DocumentNode.Box(id = 0, x = 0f, y = 0f, width = 1f, height = 1f)),
    )
}
