@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext

private val ShowcaseVersion = CatalogVersion(value = "showcase")
private const val DELIVERY_SCREEN = "delivery"
private const val CARD = "OrderCard"
private const val MAP = "CourierMap"
private const val CARD_SLOT = "content"
private const val MAP_HEIGHT = 300f
private const val STEPS_HEIGHT = 36f
private const val CARD_HEIGHT = 76f
private const val CARD_DIVIDER_AND_PADDING = 41f
private const val CARD_CONTENT_INSET = 40f

/**
 * The ticks of the sample delivery until the courier picks the order up, grouped by the frame each group sends.
 * The first tick changes nothing, so it shares a group with the second.
 */
internal val DeliveryTickSteps = listOf(2, 1, 1)
private val TickInterval = 1500.milliseconds
private val FrameWait = 60.seconds

/** What made the producer send a frame. */
internal enum class FrameCause { Introduced, Opened, Measured, SlotMeasured, Ticked }

internal class RecordedFrame(val cause: FrameCause, val bytes: ByteArray) {
    val message: ProducerMessage get() = codec.decodeProducerMessage(frame = bytes)
}

/** The frames the producer sent to the app, in order. */
internal class DeliveryFrames(val frames: List<RecordedFrame>) {
    val messages: List<ProducerMessage> get() = frames.map { it.message }
}

/**
 * Plays the sample delivery against the real sample producer as the app does. It opens the screen and answers each
 * pending document with the sizes the app would report. Then it opens the order card, so the app reports the space of
 * its slot. Then it runs each of [tickSteps] as that many server ticks and reads one frame after them. A step that
 * sends no frame fails the run, and so does a frame that nothing has read at the end. It does not check which tick of
 * a step sent its frame.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun TestScope.playDelivery(tickSteps: List<Int>): DeliveryFrames {
    val dispatcher = StandardTestDispatcher(scheduler = testScheduler)
    val startTick = Channel<Unit>()
    val waitingForTick = Channel<Unit>(capacity = Channel.UNLIMITED)
    val producer = sampleProducer(waitForTick = { period ->
        startTick.receive()
        withContext(context = dispatcher) {
            waitingForTick.send(Unit)
            delay(period)
        }
    })
    [val server, val appEnd] = InMemoryConnection.pair()
    val client = WholeScreenConnection(delegate = appEnd)
    backgroundScope.launch { server.use { producer.serve(connection = it) } }
    val frames = mutableListOf<RecordedFrame>()
    client.use {
        client.incoming.test(timeout = FrameWait) {
            val app = SimulatedApp(client = client, incoming = this, frames = frames)
            app.introduce()
            app.openScreen()
            app.openCard()
            tickSteps.forEach { ticks ->
                repeat(times = ticks) {
                    startTick.send(Unit)
                    waitingForTick.receive()
                    advanceTimeBy(delayTime = TickInterval)
                    runCurrent()
                }
                app.settleTick()
            }
            ensureAllEventsConsumed()
        }
    }
    return DeliveryFrames(frames = frames)
}

private class SimulatedApp(
    private val client: Connection,
    private val incoming: ReceiveTurbine<ByteArray>,
    private val frames: MutableList<RecordedFrame>,
) {
    private var cardOpen = false
    private var shown: ProducerMessage.Screen? = null

    suspend fun introduce() {
        client.send(frame = introductionFrame(catalogVersion = ShowcaseVersion))
        val answered = assertIs<ProducerMessage.Answered>(value = next(FrameCause.Introduced))
        assertIs<Answer.Accepted>(value = answered.answer)
    }

    suspend fun openScreen() {
        client.send(
            frame = codec.encode(message = ConsumerMessage.OpenScreen(screen = DELIVERY_SCREEN, viewport = viewport)),
        )
        settle(first = assertIs<ProducerMessage.Screen>(value = next(FrameCause.Opened)))
    }

    suspend fun openCard() {
        cardOpen = true
        val current = checkNotNull(shown)
        client.send(frame = codec.encode(message = current.reportedSizes()))
        settle(first = assertIs<ProducerMessage.Screen>(value = next(FrameCause.SlotMeasured)))
    }

    suspend fun settleTick() {
        settle(first = assertIs<ProducerMessage.Screen>(value = next(FrameCause.Ticked)))
    }

    private suspend fun settle(first: ProducerMessage.Screen) {
        var screen = first
        while (screen.pending) {
            client.send(frame = codec.encode(message = screen.reportedSizes()))
            client.acknowledge(screen = screen, shown = false)
            screen = assertIs<ProducerMessage.Screen>(value = next(FrameCause.Measured))
        }
        client.acknowledge(screen = screen)
        shown = screen
    }

    private suspend fun next(cause: FrameCause): ProducerMessage {
        val bytes = incoming.awaitItem()
        frames += RecordedFrame(cause = cause, bytes = bytes)
        return codec.decodeProducerMessage(frame = bytes)
    }

    private fun ProducerMessage.Screen.reportedSizes() = ConsumerMessage.ComponentMeasured(
        revision = revision,
        components = components().map { component -> component.reported() },
    )

    private fun DocumentNode.Component.reported(): Measurement {
        val width = maxWidth ?: viewport.width
        val slotHeight = slots[CARD_SLOT]?.height ?: 0f
        return when {
            name == CARD && cardOpen -> Measurement(
                id = id,
                width = width,
                height = CARD_HEIGHT + CARD_DIVIDER_AND_PADDING + slotHeight,
                slots = mapOf(CARD_SLOT to SlotSpace(maxWidth = width - CARD_CONTENT_INSET, maxHeight = null)),
            )
            name == CARD -> Measurement(id = id, width = width, height = CARD_HEIGHT)
            name == MAP -> Measurement(id = id, width = width, height = MAP_HEIGHT)
            else -> Measurement(id = id, width = width, height = STEPS_HEIGHT)
        }
    }
}
