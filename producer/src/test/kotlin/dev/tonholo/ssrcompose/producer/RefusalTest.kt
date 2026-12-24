package dev.tonholo.ssrcompose.producer

import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.internal.session.HOME
import dev.tonholo.ssrcompose.producer.internal.session.screenEnvironment
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import dev.tonholo.ssrcompose.producer.internal.session.screenProducer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val FRAME_BYTES_OVER_THE_LIMIT = 9_000

class RefusalTest {
    @Test
    fun `given a first frame over the limit, when served, then it is refused and reported with no screen`() = runTest {
        // Arrange
        val codec = MessageCodec.json()
        val producer = screenProducer(HOME to {}, environment = screenEnvironment(codec = codec))
        val introduce = ConsumerMessage.Introduce(introduction = screenIntroduction())
        val introduction = codec.encodeFirstFrame(introduce = introduce)
        val padding = ByteArray(size = FRAME_BYTES_OVER_THE_LIMIT - introduction.size) { ' '.code.toByte() }

        turbineScope {
            val [server, client] = InMemoryConnection.pair()
            val replies = client.incoming.testIn(scope = backgroundScope)
            val events = producer.events.testIn(scope = backgroundScope)

            // Act
            val serving = launch { producer.serve(connection = server) }
            client.send(frame = introduction + padding)
            val reply = CODEC.decodeProducerMessage(frame = replies.awaitItem())

            // Assert
            val answer = assertIs<ProducerMessage.Answered>(value = reply).answer
            assertEquals(
                expected = RefusalKind.IntroductionNotValid,
                actual = assertIs<Answer.Refused>(value = answer).kind,
            )
            assertEquals(
                expected = ProducerEvent.Refused(kind = RefusalKind.IntroductionNotValid, introduction = null),
                actual = events.awaitItem(),
            )
            serving.join()
            replies.expectNoEvents()
            replies.cancelAndIgnoreRemainingEvents()
            events.cancel()
            client.close()
            server.close()
        }
    }
}
