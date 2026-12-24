package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MAX_NESTING_DEPTH
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.admission.AdmissionResult
import dev.tonholo.ssrcompose.producer.internal.reason.ReasonTexts
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.internal.scene.SceneTaskWatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select

private const val UNREADABLE_FRAME_REASON = "a frame that cannot be decoded"
private const val DETAIL_SEPARATOR = ": "

/** Owns one accepted session and decides which messages it sends. */
internal class Conversation(
    private val connection: Connection,
    setup: ConversationSetup,
    private val events: MutableSharedFlow<ProducerEvent>,
    environment: ProducerEnvironment,
) {
    private val codec = setup.admitted.codec
    private val introduction = setup.admitted.introduction
    private val documentBytes = setup.limits.documentBytes
    private val consumer = Consumer(
        device = setup.admitted.introduction.device,
        app = setup.admitted.introduction.app,
        catalogVersion = setup.admitted.introduction.catalogVersion,
        fonts = checkNotNull(environment.heldFonts.consumerFonts(version = setup.admitted.introduction.fontVersion)) {
            "Font version ${setup.admitted.introduction.fontVersion?.value} was accepted but its fonts were not loaded"
        },
    )
    private val wantedFonts = WantedFonts(consumer = consumer, initial = consumer.fonts)
    private val taskWatch = SceneTaskWatch(
        limit = setup.limits.sceneTaskLimit,
        clock = environment.measuringClock,
        report = { event -> events.tryEmit(event) },
    )
    private val triggerBudget = TriggerBudget(
        perSecond = setup.limits.callbacksPerSecond,
        timeSource = environment.measuringClock,
    )
    private val deviceChanges = DeviceChanges(initial = consumer.device, events = events, budget = triggerBudget)
    private val opening = ScreenOpening(
        screens = setup.screens,
        consumer = consumer,
        environment = environment,
        measuring = ScreenMeasuring(limits = setup.limits, events = events),
        wantedFonts = wantedFonts,
        deviceChanges = deviceChanges,
        taskWatch = taskWatch,
    )
    private val measurements = Measurements(
        perSecond = setup.limits.measurementsPerSecond,
        clock = environment.measuringClock,
        deviceChanges = deviceChanges,
    )
    private val triggers = Triggers(budget = triggerBudget, events = events)
    private val switches = Switches(budget = triggerBudget, events = events)
    private val fontChanges = FontChanges(
        held = environment.heldFonts,
        budget = triggerBudget,
    )
    private var opened: OpenedScreen? = null
    private var sending: Deferred<Unit>? = null
    private var latestOpenWhileSending: ConsumerMessage.OpenScreen? = null
    private var unheldVersion: FontBundleVersion? = null

    /** Sends acceptance and serves screens until input ends or the session is refused. */
    suspend fun run(incoming: ReceiveChannel<ByteArray>): Unit = coroutineScope {
        send(message = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = codec.contractVersion)))
        val watching = launch { taskWatch.reportLongTasks() }
        try {
            while (true) {
                if (!handleNext(incoming = incoming)) break
            }
            if (unheldVersion == null) sending?.cancel()
            opened?.close()
            unheldVersion?.let { version ->
                val kind = RefusalKind.FontVersionNotSupported
                val refused = introduction.copy(fontVersion = version)
                events.tryEmit(ProducerEvent.Refused(kind = kind, introduction = refused))
                connection.sendLast(frame = codec.encode(refusal(kind = kind)), incoming = incoming, earlier = sending)
            }
        } finally {
            watching.cancel()
            sending?.cancel()
            opened?.cancel()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun CoroutineScope.handleNext(incoming: ReceiveChannel<ByteArray>): Boolean = select {
        sending?.onAwait {
            sending = null
            val request = latestOpenWhileSending
            latestOpenWhileSending = null
            if (request != null) open(request = request)
            true
        }
        measurements.untilDue()?.let { due ->
            onTimeout(timeout = due) {
                measurements.applyDue(screen = opened)
                true
            }
        }
        fontChanges.untilDue()?.let { due ->
            onTimeout(timeout = due) {
                unheldVersion = wantedFonts.follow(change = fontChanges.takeDue(), screen = opened)
                unheldVersion == null
            }
        }
        switches.untilDue()?.let { due ->
            onTimeout(timeout = due) {
                switches.applyDue(screen = opened)
                true
            }
        }
        incoming.onReceiveCatching { received ->
            received.exceptionOrNull()?.let { throw it }
            val frame = received.getOrNull() ?: return@onReceiveCatching false
            receive(frame = frame)
            unheldVersion == null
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
            is ConsumerMessage.OpenScreen -> {
                measurements.openingScreen()
                latestOpenWhileSending = message
            }
            is ConsumerMessage.ComponentMeasured -> measurements.receive(screen = opened, message = message)
            is ConsumerMessage.ScreenApplied -> measurements.applied(screen = opened, message = message)
            is ConsumerMessage.ViewportChanged -> {
                val waiting = latestOpenWhileSending
                if (waiting == null) {
                    measurements.receive(screen = opened, message = message)
                } else {
                    latestOpenWhileSending = waiting.copy(viewport = message.viewport)
                }
            }
            is ConsumerMessage.FontVersionChanged -> {
                val change = fontChanges.receive(version = message.fontVersion)
                unheldVersion = wantedFonts.follow(change = change, screen = opened)
            }
            is ConsumerMessage.DeviceChanged -> measurements.receive(screen = opened, message = message)
            is ConsumerMessage.Trigger -> triggers.receive(screen = opened, message = message)
            is ConsumerMessage.Switched -> switches.receive(screen = opened, message = message)
            is ConsumerMessage.Introduce,
            null,
            -> Unit
        }
    }

    private fun decode(frame: ByteArray): ConsumerMessage? = try {
        codec.decodeConsumerMessage(frame = frame)
    } catch (_: MessageDecodingException) {
        if (triggerBudget.tryTake()) {
            events.tryEmit(ProducerEvent.MessageRefused(screen = opened?.name, reason = UNREADABLE_FRAME_REASON))
        }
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
        measurements.openingScreen()
        switches.clear()
        opened = opening.open(scope = this, request = request)?.also { it.viewport = request.viewport }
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
                event = ProducerEvent.ScreenNotSendable(screen = screen.name, reason = frame.fullReason()),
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
            fontVersion = frame.fontVersion,
        )
        val encoded = codec.encode(message = message)
        val refusal = codec.refusalFor(encoded = encoded, documentBytes = documentBytes)
        if (refusal != null) {
            reject(screen = screen, event = ProducerEvent.ScreenNotSendable(screen = screen.name, reason = refusal))
            return
        }
        measurements.sending(frame = frame)
        switches.sending(frame = frame)
        send(frame = encoded)
    }

    private suspend fun CoroutineScope.reject(screen: OpenedScreen, event: ProducerEvent) {
        screen.close()
        opened = null
        measurements.clearScreen()
        switches.clear()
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

/** Registration and limits for one accepted conversation. */
internal data class ConversationSetup(
    val admitted: AdmissionResult.Admitted,
    val screens: ScreenRegistry,
    val limits: ProducerLimits,
)

private fun ScreenFrame.NotSendable.fullReason(): String =
    listOfNotNull(reason.description, detail).joinToString(separator = DETAIL_SEPARATOR)

private fun MessageCodec.refusalFor(encoded: ByteArray, documentBytes: Int): String? = when {
    encoded.size > documentBytes -> "a document larger than $documentBytes bytes"
    isNestedTooDeeply(frame = encoded) ->
        "a document nested deeper than $MAX_NESTING_DEPTH levels; boxes, slots and list values all add levels"
    else -> null
}

private fun screenUnavailable(screen: String) =
    ProducerMessage.ScreenUnavailable(screen = screen, reason = ReasonTexts.screenUnavailable())
