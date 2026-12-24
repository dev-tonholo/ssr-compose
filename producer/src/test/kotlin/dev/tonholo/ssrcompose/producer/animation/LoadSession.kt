package dev.tonholo.ssrcompose.producer.animation

import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.internal.session.FakeDeviceDocuments
import dev.tonholo.ssrcompose.producer.internal.session.VIEWPORT
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource.Monotonic.ValueTimeMark
import kotlin.time.TimeSource.Monotonic.markNow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

internal val ANSWER_TIMEOUT = 2.minutes

/** A screen as the client got it, with the time its bytes arrived. */
internal data class Received(val screen: ProducerMessage.Screen, val at: ValueTimeMark)

/** One client of one producer session, joined in memory. It acknowledges a document [ackDelay] after it. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal class LoadSession(producer: Producer, scope: CoroutineScope, private val ackDelay: Duration) {
    private val pair = InMemoryConnection.pair()
    private val client = pair.first
    private val serving = scope.launch { producer.serve(connection = pair.second) }
    private val replies = client.incoming.produceIn(scope = scope)
    private val documents = FakeDeviceDocuments()

    /** Opens [screen] and gives its first document. It fails when both together take [ANSWER_TIMEOUT]. */
    suspend fun open(screen: String): Received = withTimeout(timeout = ANSWER_TIMEOUT) {
        introduce()
        send(message = ConsumerMessage.OpenScreen(screen = screen, viewport = VIEWPORT))
        receive()
    }

    suspend fun receive(): Received {
        val frame = replies.receive()
        val at = markNow()
        val message = CODEC.decodeProducerMessage(frame = frame)
        val screen = when (message) {
            is ProducerMessage.Screen -> documents.received(screen = message)
            is ProducerMessage.ScreenPatch -> documents.received(patch = message)
            else -> error(message = "No screen was sent: $message")
        }
        return Received(screen = screen, at = at)
    }

    suspend fun acknowledge(received: Received) {
        delay(duration = ackDelay - received.at.elapsedNow())
        documents.answered(revision = received.screen.revision, isShown = true)
        send(message = ConsumerMessage.ScreenApplied(revision = received.screen.revision, shown = true))
    }

    suspend fun close() {
        serving.cancelAndJoin()
        replies.cancel()
        client.close()
        pair.second.close()
    }

    private suspend fun introduce() {
        val introduce = ConsumerMessage.Introduce(introduction = screenIntroduction())
        client.send(frame = CODEC.encodeFirstFrame(introduce = introduce))
        val answer = CODEC.decodeProducerMessage(frame = replies.receive())
        check(answer is ProducerMessage.Answered) { "The session was not accepted: $answer" }
    }

    private suspend fun send(message: ConsumerMessage) {
        client.send(frame = CODEC.encode(message = message))
    }
}
