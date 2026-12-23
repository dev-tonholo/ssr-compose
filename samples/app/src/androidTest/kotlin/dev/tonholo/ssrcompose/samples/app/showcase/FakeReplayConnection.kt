@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.test.platform.app.InstrumentationRegistry
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.samples.app.FakeServerConnection
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val RECORDING_ASSET = "delivery.recording"
private const val CAUSE_SEPARATOR = "\t"
private const val INTRODUCED = "Introduced"
private const val OPENED = "Opened"
private const val MEASURED = "Measured"
private const val SLOT_MEASURED = "SlotMeasured"
private const val TICKED = "Ticked"
private val recordingCodec = MessageCodec.json()
private val wireCodec = MessageCodec.cbor()

/** A frame the sample producer recorded, with what made it send the frame. */
internal class ReplayedFrame(val cause: String, val bytes: ByteArray)

/** The frames the sample producer recorded for the delivery screen, one line each. */
internal fun recordedDeliveryFrames(): List<ReplayedFrame> =
    InstrumentationRegistry.getInstrumentation().context.assets.open(RECORDING_ASSET).use { stream ->
        stream.bufferedReader().readLines().map { line ->
            ReplayedFrame(
                cause = line.substringBefore(delimiter = CAUSE_SEPARATOR),
                bytes = wireCodec.encode(
                    message = recordingCodec.decodeProducerMessage(
                        frame = line.substringAfter(delimiter = CAUSE_SEPARATOR).encodeToByteArray(),
                    ),
                ),
            )
        }
    }

/**
 * Replays the screens of a recorded session. Each screen is sent when the app does again what made the producer
 * send it: open the screen, report its measurements, or report the space of a slot. The screens that followed a
 * server tick wait for [releaseTicks].
 */
internal class FakeReplayConnection(frames: List<ReplayedFrame>) : FakeServerConnection() {
    private val steps = frames.filter { it.cause != INTRODUCED }
    private val state = Mutex()
    private var next = 0

    val recorded: List<ProducerMessage.Screen> =
        steps.map { assertIsScreen(message = codec.decodeProducerMessage(frame = it.bytes)) }

    override suspend fun onMessage(message: ConsumerMessage) {
        val reported = when (message) {
            is ConsumerMessage.OpenScreen -> setOf(OPENED)
            is ConsumerMessage.ComponentMeasured -> measuredCauses(message = message)
            else -> return
        }
        state.withLock {
            if (steps.getOrNull(next)?.cause in reported) deliverNext()
        }
    }

    private fun measuredCauses(message: ConsumerMessage.ComponentMeasured): Set<String> =
        if (message.components.any { it.slots.isNotEmpty() }) setOf(MEASURED, SLOT_MEASURED) else setOf(MEASURED)

    /** Sends the screens that followed server ticks. */
    suspend fun releaseTicks() = state.withLock {
        while (steps.getOrNull(next)?.cause == TICKED) deliverNext()
    }

    private suspend fun deliverNext() {
        deliver(frame = steps[next++].bytes)
    }
}

private fun assertIsScreen(message: ProducerMessage): ProducerMessage.Screen =
    message as? ProducerMessage.Screen ?: error("a recorded step is not a screen")
