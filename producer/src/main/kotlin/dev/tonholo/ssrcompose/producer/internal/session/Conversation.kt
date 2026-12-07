package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.admission.AdmissionResult
import dev.tonholo.ssrcompose.producer.internal.reason.ReasonTexts
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.selects.select

/** Owns one accepted session and decides which messages it sends. */
internal class Conversation(
    private val connection: Connection,
    admitted: AdmissionResult.Admitted,
    screens: ScreenRegistry,
    private val events: MutableSharedFlow<ProducerEvent>,
    private val documentBytes: Int,
) {
    private val codec = admitted.codec
    private val consumer = Consumer(
        device = admitted.introduction.device,
        app = admitted.introduction.app,
        catalogVersion = admitted.introduction.catalogVersion,
    )
    private val opening = ScreenOpening(screens = screens, consumer = consumer)
    private var opened: OpenedScreen? = null
    private var sending: Deferred<Unit>? = null
    private var latestOpenWhileSending: ConsumerMessage.OpenScreen? = null

    /** Sends acceptance and serves screens until input ends. */
    suspend fun run(incoming: ReceiveChannel<ByteArray>): Unit = coroutineScope {
        send(message = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = codec.contractVersion)))
        try {
            while (true) {
                if (!handleNext(incoming = incoming)) break
            }
        } finally {
            sending?.cancel()
            opened?.cancel()
        }
    }

    private suspend fun CoroutineScope.handleNext(incoming: ReceiveChannel<ByteArray>): Boolean = select {
        sending?.onAwait {
            sending = null
            val request = latestOpenWhileSending
            latestOpenWhileSending = null
            if (request != null) open(request = request)
            true
        }
        incoming.onReceiveCatching { received ->
            received.exceptionOrNull()?.let { throw it }
            val frame = received.getOrNull() ?: return@onReceiveCatching false
            receive(frame = frame)
            true
        }
        if (sending == null) {
            opened?.let { screen ->
                screen.events.onReceive { event ->
                    handle(screen = screen, event = event)
                    true
                }
            }
        }
    }

    private suspend fun CoroutineScope.receive(frame: ByteArray) {
        when (val message = decode(frame = frame)) {
            is ConsumerMessage.OpenScreen if sending == null -> open(request = message)
            is ConsumerMessage.OpenScreen -> latestOpenWhileSending = message
            is ConsumerMessage.ComponentMeasured,
            is ConsumerMessage.DeviceChanged,
            is ConsumerMessage.FontVersionChanged,
            is ConsumerMessage.Introduce,
            is ConsumerMessage.Switched,
            is ConsumerMessage.Trigger,
            is ConsumerMessage.ViewportChanged,
            null,
            -> Unit
        }
    }

    private fun decode(frame: ByteArray): ConsumerMessage? = try {
        codec.decodeConsumerMessage(frame = frame)
    } catch (_: MessageDecodingException) {
        null
    }

    private suspend fun CoroutineScope.open(request: ConsumerMessage.OpenScreen) {
        opened?.let { screen ->
            when (val event = screen.events.tryReceive().getOrNull()) {
                null -> Unit
                is ScreenEvent.Frame if event.frame is ScreenFrame.Sent -> Unit
                else -> {
                    latestOpenWhileSending = request
                    handle(screen = screen, event = event)
                    return
                }
            }
            screen.close()
        }
        opened = opening.open(scope = this, request = request)
        if (opened != null) return
        events.tryEmit(
            ProducerEvent.ScreenNotRegistered(screen = request.screen, catalogVersion = consumer.catalogVersion),
        )
        send(message = screenUnavailable(screen = request.screen))
    }

    private suspend fun CoroutineScope.handle(screen: OpenedScreen, event: ScreenEvent) {
        when (event) {
            is ScreenEvent.Frame -> handleFrame(screen = screen, frame = event.frame)
            is ScreenEvent.Stopped -> reject(
                screen = screen,
                event = ProducerEvent.ScreenStopped(screen = screen.name, cause = event.cause),
            )
        }
    }

    private suspend fun CoroutineScope.handleFrame(screen: OpenedScreen, frame: ScreenFrame) {
        when (frame) {
            is ScreenFrame.Sent -> sendScreen(screen = screen, frame = frame)
            is ScreenFrame.NotSendable -> reject(
                screen = screen,
                event = ProducerEvent.ScreenNotSendable(screen = screen.name, reason = frame.reason.description),
            )
            is ScreenFrame.OtherCatalog -> reject(
                screen = screen,
                event = ProducerEvent.ComponentFromOtherCatalog(
                    component = frame.component,
                    screen = screen.name,
                    session = consumer.catalogVersion,
                    bridge = frame.bridge,
                ),
            )
        }
    }

    private suspend fun CoroutineScope.sendScreen(screen: OpenedScreen, frame: ScreenFrame.Sent) {
        val message = ProducerMessage.Screen(
            screen = screen.name,
            revision = frame.revision,
            pending = frame.pending,
            content = frame.document,
        )
        val encoded = codec.encode(message = message)
        when {
            encoded.size > documentBytes -> reject(
                screen = screen,
                event = ProducerEvent.ScreenNotSendable(
                    screen = screen.name,
                    reason = "a document larger than $documentBytes bytes",
                ),
            )
            else -> send(frame = encoded)
        }
    }

    private suspend fun CoroutineScope.reject(screen: OpenedScreen, event: ProducerEvent) {
        screen.close()
        opened = null
        events.tryEmit(event)
        send(message = screenUnavailable(screen = screen.name))
    }

    private fun CoroutineScope.send(message: ProducerMessage) {
        send(frame = codec.encode(message = message))
    }

    private fun CoroutineScope.send(frame: ByteArray) {
        sending = async(start = CoroutineStart.UNDISPATCHED) { connection.send(frame = frame) }
    }
}

private fun screenUnavailable(screen: String) =
    ProducerMessage.ScreenUnavailable(screen = screen, reason = ReasonTexts.screenUnavailable())
