package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import kotlin.test.Test
import kotlin.test.assertEquals

private const val COMPONENT = "Badge"
private const val COMPONENT_SIDE_DP = 40

class WireCodecContractTest {
    @Test
    fun `given an app and a producer as shipped, when a component is measured, then every frame is CBOR, not JSON`() {
        // Arrange
        val producer = producer {
            ConsumerComponent(catalogVersion = CatalogVersion(value = CATALOG), name = COMPONENT)
        }
        val bindings = ComponentBindings {
            bind(name = COMPONENT) { Box(modifier = Modifier.size(size = COMPONENT_SIDE_DP.dp)) }
        }
        lateinit var recording: RecordingConnection

        // Act
        runProducerScreen(
            producer = producer,
            bindings = bindings,
            serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
        ) { screen ->
            screen.drawUntil { recording.isMeasuredAndShown() || recording.hasUnreadableFrame() }

            // Assert
            val fromProducer = recording.sentFrames
            val fromApp = recording.receivedFrames
            assertEquals(
                expected = listOf(0, 0),
                actual = listOf(
                    fromProducer.count { !MessageCodec.cbor().readsFromProducer(frame = it) },
                    fromApp.drop(n = 1).count { !MessageCodec.cbor().readsFromApp(frame = it) },
                ),
                message = "frames the CBOR codec cannot read, from the producer and from the app",
            )
            assertEquals(
                expected = listOf(0, 0),
                actual = listOf(
                    fromProducer.count { MessageCodec.json().readsFromProducer(frame = it) },
                    fromApp.drop(n = 1).count { MessageCodec.json().readsFromApp(frame = it) },
                ),
                message = "frames the JSON codec reads, from the producer and from the app",
            )
            val first = fromApp.first()
            assertEquals(
                expected = listOf(true, false),
                actual = listOf(MessageCodec.cbor(), MessageCodec.json()).map { codec ->
                    reads { codec.decodeFirstFrame(frame = first) }
                },
                message = "the first frame read by the CBOR codec and by the JSON codec",
            )
            assertEquals(
                expected = true,
                actual = fromApp.drop(n = 1).any { frame ->
                    MessageCodec.cbor().decodeConsumerMessage(frame = frame) is ConsumerMessage.ComponentMeasured
                },
                message = "a component was measured",
            )
        }
    }
}

private fun RecordingConnection.isMeasuredAndShown(): Boolean =
    exchanges.any { it is Exchange.MeasuredReceived } && applied.any { it.shown }

private fun RecordingConnection.hasUnreadableFrame(): Boolean {
    val codec = MessageCodec.cbor()
    val first = receivedFrames.firstOrNull() ?: return false
    return !reads { codec.decodeFirstFrame(frame = first) } ||
        sentFrames.any { !codec.readsFromProducer(frame = it) } ||
        receivedFrames.drop(n = 1).any { !codec.readsFromApp(frame = it) }
}

private fun MessageCodec.readsFromProducer(frame: ByteArray) = reads { decodeProducerMessage(frame = frame) }

private fun MessageCodec.readsFromApp(frame: ByteArray) = reads { decodeConsumerMessage(frame = frame) }

private fun reads(decode: () -> Unit): Boolean = try {
    decode()
    true
} catch (_: MessageDecodingException) {
    false
}
