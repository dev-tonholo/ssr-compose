package dev.tonholo.ssrcompose.producer.animation

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.internal.session.VIEWPORT
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import kotlin.time.Duration
import kotlin.time.TimeSource.Monotonic.ValueTimeMark
import kotlin.time.TimeSource.Monotonic.markNow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch

/** A screen as the client got it, with the time its bytes arrived. */
internal data class Received(val screen: ProducerMessage.Screen, val at: ValueTimeMark)

/** One client of one producer session, joined in memory. It acknowledges a document [ackDelay] after it. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal class LoadSession(producer: Producer, scope: CoroutineScope, private val ackDelay: Duration) {
    private val pair = InMemoryConnection.pair()
    private val client = pair.first
    private val serving = scope.launch { producer.serve(connection = pair.second) }
    private val replies = client.incoming.produceIn(scope = scope)

    suspend fun open(screen: String) {
        val introduce = ConsumerMessage.Introduce(introduction = screenIntroduction())
        client.send(frame = CODEC.encodeFirstFrame(introduce = introduce))
        val answer = CODEC.decodeProducerMessage(frame = replies.receive())
        check(answer is ProducerMessage.Answered) { "The session was not accepted: $answer" }
        send(message = ConsumerMessage.OpenScreen(screen = screen, viewport = VIEWPORT))
    }

    suspend fun receive(): Received {
        val frame = replies.receive()
        val at = markNow()
        val message = CODEC.decodeProducerMessage(frame = frame)
        check(message is ProducerMessage.Screen) { "No screen was sent: $message" }
        return Received(screen = message, at = at)
    }

    suspend fun acknowledge(received: Received) {
        delay(duration = ackDelay - received.at.elapsedNow())
        send(message = ConsumerMessage.ScreenApplied(revision = received.screen.revision, shown = true))
    }

    suspend fun close() {
        replies.cancel()
        client.close()
        serving.cancelAndJoin()
        pair.second.close()
    }

    private suspend fun send(message: ConsumerMessage) {
        client.send(frame = CODEC.encode(message = message))
    }
}

/** The texts of a document, in order. */
internal fun DocumentNode.texts(): List<String> = when (this) {
    is DocumentNode.Text -> listOf(text)
    is DocumentNode.Box -> children.flatMap { it.texts() }
    is DocumentNode.Scroll -> children.flatMap { it.texts() }
    is DocumentNode.Switcher -> variants[selected].flatMap { it.texts() }
    is DocumentNode.Component -> emptyList()
}
