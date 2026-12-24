package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import androidx.compose.runtime.snapshotFlow
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.internal.device.DeviceValues
import dev.tonholo.ssrcompose.consumer.internal.device.ScreenSpace
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.consumer.internal.document.firstFamilyMissingFrom
import dev.tonholo.ssrcompose.consumer.internal.measure.StateLedMeasurementState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.BuiltBytes
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext

private const val MIN_WINDOW_PX = 1
private const val SEND_CANCELLED = "The connection cancelled a send"

/**
 * One app's conversation with the producer about one screen.
 *
 * [run] waits for a window size and a usable [screenSpace], opens a connection with [openConnection], introduces
 * the app, opens [screen] and publishes what the producer sends in [state]. While the screen is open, it sends each
 * new room of [screenSpace] once it has settled, a trigger for each tap on a remote click, and the variant of each
 * switcher the user changed. Each time it asks for the screen, the choices start empty. It runs until its coroutine is
 * cancelled, which closes the connection.
 * Frames are taken from the connection and decoded in [decodingContext], and messages are encoded and sent there,
 * one at a time, so large ones do not hold up the caller.
 * [fonts] is read on the main thread. Its version is sent in the introduction, and each change of it after that. Each
 * document is drawn with the fonts of the version it names, so a version that was never sent ends the conversation,
 * and a document that names a family those fonts lack is held and at once reported as a mismatch.
 * A patch is put on the shown document it starts from and is drawn with its fonts. One that cannot be is answered
 * with `PatchNotApplied`, and the screen stays.
 *
 * The state of the session lives on the main thread, so it has one owner and needs no locks. [run] switches to
 * [mainContext] itself, whatever context it is called from. The report, retry, trigger and switch functions must be
 * called on the main thread.
 */
@MainThread
internal class ConsumerSession(
    private val screen: String,
    private val catalogVersion: CatalogVersion,
    private val app: AppIdentity,
    private val deviceValues: DeviceValues,
    private val screenSpace: ScreenSpace,
    private val openConnection: suspend () -> Connection,
    private val codec: MessageCodec,
    private val decodingContext: CoroutineContext,
    private val fonts: () -> AppFonts?,
    private val mainContext: CoroutineContext = Dispatchers.Main.immediate,
    clock: TimeSource = TimeSource.Monotonic,
) {
    val stateLed = StateLedMeasurementState(currentDevice = { deviceValues.current })

    /** The variants the user chose on the screen that is open. [switched] sends them. */
    val switches = PendingSwitches()
    private val documents = SessionDocuments(clock = clock, stateLed = stateLed, switches = switches)
    val state: StateFlow<SessionState> get() = documents.state

    /** The latest pending screen, or null once a screen that is not pending, a problem or a new request replaces it. */
    val pendingDocument: StateFlow<PendingDocument?> get() = documents.pending

    /** The document on screen, or null while none is shown. */
    val shownDocument: AppliedDocument?
        get() = (documents.state.value as? SessionState.Showing)?.applied

    /** Each request carries the answer count of the problem it was made for. */
    private val retries = Channel<Long>(capacity = Channel.CONFLATED)
    private val unreadableReports = Channel<Long>(capacity = Channel.CONFLATED)
    private val taps = WaitingTaps()

    /** Tells whether a retry from the problem on screen is welcome, which the screen's retry button asks first. */
    val offersRetry: Boolean get() = documents.offersRetry

    /**
     * Asks for the screen again, or introduces the app again when the last conversation ended.
     * Callers check [offersRetry] first.
     */
    @MainThread
    fun retry() {
        retries.trySend(element = documents.answers)
    }

    /**
     * Shows a mismatch of [component] when [revision] is shown or pending, which also drops a newer pending screen.
     * For any other revision, nothing changes.
     */
    @MainThread
    fun reportMismatch(revision: Long, component: String) {
        if (documents.isHolding(revision = revision)) {
            val mismatch = SessionState.Problem(problem = ScreenProblem.Mismatch(component = component))
            documents.replaceWithProblem(problem = mismatch)
        }
    }

    /**
     * Sends the measured [components] of [revision], merged with others waiting, in at most 20 messages per second.
     * Only the pending revision, else the shown one, is reported. What still waits when that changes is dropped, unless
     * an acknowledgement waits behind it and a problem caused the change.
     */
    @MainThread
    fun reportMeasurements(revision: Long, components: List<Measurement>) {
        documents.report(revision = revision, components = components)
    }

    /** Says the screen is done with [revision], so the next frame can be taken. [shown] tells if it showed it. */
    @MainThread
    fun reportHandled(revision: Long, shown: Boolean) {
        documents.handled(revision = revision, shown = shown)
    }

    /**
     * Promotes [revision] from pending to shown. Its queued reports still go out before its acknowledgement, unchanged,
     * and what is reported after this goes out after it.
     */
    @MainThread
    fun confirmPending(revision: Long) {
        documents.confirm(revision = revision)
    }

    /** Ends the conversation as unreadable when [revision] is shown or pending. */
    @MainThread
    fun reportUnreadable(revision: Long) {
        if (documents.isHolding(revision = revision)) unreadableReports.trySend(element = revision)
    }

    /**
     * Sends a trigger for [action], which the user tapped. A tap counts only while a screen is shown, and is lost when
     * too many already wait to leave, or when the conversation ends or the user retries first.
     */
    @MainThread
    fun trigger(action: ActionId) {
        if (documents.state.value is SessionState.Showing) taps.add(action = action)
    }

    @MainThread
    suspend fun run(): Nothing = withContext(context = mainContext) { converseUntilCancelled() }

    private suspend fun converseUntilCancelled(): Nothing {
        var reconnecting = false
        while (true) {
            if (reconnecting) screenSpace.expectLoadingMeasure()
            reconnecting = true
            documents.replace(next = SessionState.Connecting)
            screenSpace.awaitLoadingMeasure()
            snapshotFlow { screenSpace.current }.filterNotNull().first()
            val device = deviceValues.devicesWithWindow().first()
            val ending = SessionState.Problem(problem = converse(device = device))
            documents.replace(next = ending)
            retries.receive()
        }
    }

    /**
     * A connection that opens after the session is cancelled is closed without being used.
     * A retry asked for before the conversation ends is dropped; one asked for while the connection closes is kept.
     */
    private suspend fun converse(device: DeviceContext): ScreenProblem = connectionEndedOnFailure {
        var openedConnection = false
        val connection = try {
            openConnection().also { openedConnection = true }
        } finally {
            if (!openedConnection) retries.tryReceive()
        }
        connection.use { opened ->
            try {
                currentCoroutineContext().ensureActive()
                talkOver(connection = opened, device = device)
            } finally {
                retries.tryReceive()
            }
        }
    }

    private suspend fun talkOver(connection: Connection, device: DeviceContext) = coroutineScope {
        val conversation = Conversation(connection = connection, device = device, scope = this)
        val talking = async { conversation.talk() }
        val ending = documents.endingOf(talking = talking, unreadableReports = unreadableReports)
        coroutineContext.cancelChildren()
        ending ?: ScreenProblem.ConnectionEnded
    }

    private inner class Conversation(
        private val connection: Connection,
        private val device: DeviceContext,
        private val scope: CoroutineScope,
    ) {
        private var accepted = false
        private var sentDevice = device
        private var previousScreenRevision: Long? = null
        private val announcedFonts = AnnouncedFonts()
        private val sender = MessageSender(connection = connection, codec = codec)

        /** Returns the problem that ended the conversation, or null when the connection ended by itself. */
        suspend fun talk(): ScreenProblem? {
            val introduction = Introduction(
                contractVersion = codec.contractVersion,
                catalogVersion = catalogVersion,
                app = app,
                device = device,
                fontVersion = announcedFonts.introduce(fonts = fonts()),
            )
            val introduce = ConsumerMessage.Introduce(introduction = introduction)
            withContext(context = decodingContext) {
                connection.send(frame = codec.encodeFirstFrame(introduce = introduce))
            }
            scope.launchSending(context = decodingContext) { sender.run() }
            return connection.firstProblem(codec = codec, decodingContext = decodingContext, handle = ::receive)
        }

        private suspend fun receive(message: ProducerMessage?, frameBytes: Int): ScreenProblem? = when (message) {
            null -> ScreenProblem.AnswerUnreadable
            is ProducerMessage.Answered -> onAnswer(answer = message.answer)
            is ProducerMessage.Screen -> whenAccepted { onScreen(message = message, frameBytes = frameBytes) }
            is ProducerMessage.ScreenPatch -> whenAccepted { onPatch(message = message, frameBytes = frameBytes) }
            is ProducerMessage.ScreenUnavailable -> whenAccepted {
                if (message.screen == screen) documents.showUnavailable(reason = message.reason)
                null
            }
        }

        private suspend fun decode(
            message: ProducerMessage.Screen,
            frameBytes: Int,
            drawnWith: AppFonts?,
        ): DecodedScreen {
            val families = drawnWith?.families?.keys.orEmpty()
            while (true) {
                val held = documents.held
                val shown = shownDocument
                val density = sentDevice.density
                val decoded = withContext(context = decodingContext) {
                    val result = DocumentReconciler.reconcile(
                        held = held,
                        received = message.content,
                        density = density,
                        pending = message.pending,
                    )
                    DecodedScreen(
                        result = result,
                        missingFamily = message.content.firstFamilyMissingFrom(families = families),
                        changedIds = if (message.pending) {
                            result.applied.componentIdsDifferingFrom(shown = shown)
                        } else {
                            emptySet()
                        },
                        builtBytes = BuiltBytes(screen = frameBytes.toLong()),
                    )
                }
                if (documents.held === held && shownDocument === shown) return decoded
            }
        }

        private suspend fun onAnswer(answer: Answer): ScreenProblem? = when (answer) {
            is Answer.Refused -> ScreenProblem.Refused(kind = answer.kind, reason = answer.reason)
            is Answer.Accepted -> when {
                answer.contractVersion != codec.contractVersion -> ScreenProblem.AnswerUnreadable
                accepted -> null
                else -> {
                    onAccepted()
                    null
                }
            }
        }

        /** A retry asked for while connecting is dropped, because this opens the screen anyway. */
        private suspend fun onAccepted() {
            accepted = true
            retries.tryReceive()
            openScreen()
            scope.launch { documents.viewport.follow(space = screenSpace) }
            scope.launchSending { followDevice() }
            scope.launchSending {
                announcedFonts.follow(fonts = fonts) { change -> sender.send(message = change) }
            }
            scope.launchSending { answerRetries() }
            scope.launchSending {
                switches.sendWith { switched -> sender.send(message = switched) }
            }
            scope.launchSending(context = decodingContext) {
                taps.sendWith { trigger -> sender.send(message = trigger) }
            }
            scope.launchSending {
                documents.sendReports(waitingContext = decodingContext) { report -> sender.send(message = report) }
            }
        }

        private suspend fun openScreen() {
            taps.clear()
            switches.clear()
            val viewport = checkNotNull(screenSpace.current)
            val openScreen = ConsumerMessage.OpenScreen(screen = screen, viewport = viewport)
            documents.viewport.opening(viewport = viewport) {
                sender.send(message = openScreen)
            }
        }

        private suspend fun followDevice() {
            deviceValues.devicesWithWindow()
                .distinctUntilChanged()
                .dropWhile { current -> current == device }
                .collect { current ->
                    sentDevice = current
                    stateLed.deviceChanged(next = current)
                    sender.send(message = ConsumerMessage.DeviceChanged(device = current))
                }
        }

        private suspend fun answerRetries() {
            var lastRetriedAnswers: Long? = null
            while (true) {
                val answers = retries.receive()
                if (answers == lastRetriedAnswers || answers != documents.answers) continue
                lastRetriedAnswers = answers
                screenSpace.expectLoadingMeasure()
                documents.replace(next = SessionState.Connecting)
                screenSpace.awaitLoadingMeasureOrAnswer(documents = documents)
                if (documents.isAwaitingAnswer) openScreen()
            }
        }

        private inline fun whenAccepted(handle: () -> ScreenProblem?): ScreenProblem? =
            if (accepted) handle() else ScreenProblem.AnswerUnreadable

        private suspend fun onScreen(message: ProducerMessage.Screen, frameBytes: Int): ScreenProblem? {
            if (message.screen != screen) return null
            previousScreenRevision?.let { revision -> documents.awaitHandled(revision = revision) }
            val named = message.fontVersion
            val drawnWith = named?.let { version -> announcedFonts[version] }
            return if (named != null && drawnWith == null) {
                ScreenProblem.AnswerUnreadable
            } else {
                val decoded = decode(message = message, frameBytes = frameBytes, drawnWith = drawnWith)
                stateLed.fontsChanged(next = named)
                documents.publish(
                    revision = message.revision,
                    pending = message.pending,
                    decoded = decoded,
                    fonts = drawnWith,
                )
                previousScreenRevision = message.revision
                null
            }
        }

        /** A patch that cannot be put on the shown document is answered, and changes nothing else. */
        private suspend fun onPatch(message: ProducerMessage.ScreenPatch, frameBytes: Int): ScreenProblem? {
            previousScreenRevision?.let { revision -> documents.awaitHandled(revision = revision) }
            val shown = (documents.state.value as? SessionState.Showing)
                ?.takeIf { showing -> showing.revision == message.base }
            val density = sentDevice.density
            val patched = shown?.let { base ->
                withContext(context = decodingContext) {
                    patchedScreen(shown = base, patch = message, frameBytes = frameBytes, density = density)
                }
            }
            if (patched == null || shownDocument !== shown.applied) {
                documents.refusePatch(revision = message.revision)
            } else {
                documents.publish(
                    revision = message.revision,
                    pending = message.pending,
                    decoded = patched,
                    fonts = shown.fonts,
                    isPatched = true,
                )
                previousScreenRevision = message.revision
            }
            return null
        }
    }
}

/** A report for a screen that is neither shown nor pending is dropped. */
private suspend fun SessionDocuments.endingOf(
    talking: Deferred<ScreenProblem?>,
    unreadableReports: ReceiveChannel<Long>,
): ScreenProblem? = select {
    talking.onAwait { problem -> problem }
    unreadableReports.onReceive { revision ->
        val stillHeld = isHolding(revision = revision)
        if (stillHeld) {
            ScreenProblem.AnswerUnreadable
        } else {
            endingOf(talking = talking, unreadableReports = unreadableReports)
        }
    }
}

private fun MessageCodec.decodeProducerMessageOrNull(frame: ByteArray): ProducerMessage? = try {
    decodeProducerMessage(frame = frame)
} catch (_: MessageDecodingException) {
    null
}

/**
 * Takes and decodes frames in [decodingContext] and returns the first problem [handle] gives back. [handle] runs in
 * the context of the caller, and the next frame is taken only after it returns.
 */
private suspend fun Connection.firstProblem(
    codec: MessageCodec,
    decodingContext: CoroutineContext,
    handle: suspend (ProducerMessage?, frameBytes: Int) -> ScreenProblem?,
): ScreenProblem? {
    val callerContext = currentCoroutineContext().minusKey(key = Job)
    return withContext(context = decodingContext) {
        incoming
            .map { frame ->
                val message = codec.decodeProducerMessageOrNull(frame = frame)
                withContext(context = callerContext) { handle(message, frame.size) }
            }
            .filterNotNull()
            .firstOrNull()
    }
}

private fun SessionDocuments.showUnavailable(reason: String) {
    val unavailable = SessionState.Problem(problem = ScreenProblem.Unavailable(reason = reason))
    replaceWithProblem(problem = unavailable)
}

/** Rethrows only the cancellation of the session itself. Any other failure means the connection ended. */
private suspend inline fun connectionEndedOnFailure(block: () -> ScreenProblem): ScreenProblem =
    runCatching(block).getOrElse {
        currentCoroutineContext().ensureActive()
        ScreenProblem.ConnectionEnded
    }

private suspend fun ScreenSpace.awaitLoadingMeasure() {
    snapshotFlow { loadingMeasured }.first { measured -> measured }
}

/** Returns once the loading layout is measured, or once the producer has answered, which makes a retry moot. */
private suspend fun ScreenSpace.awaitLoadingMeasureOrAnswer(documents: SessionDocuments) {
    combine(documents.state, documents.pending, snapshotFlow { loadingMeasured }) { state, pending, measured ->
        measured || state !is SessionState.Connecting || pending != null
    }.first { settled -> settled }
}

private val SessionDocuments.isAwaitingAnswer: Boolean
    get() = state.value is SessionState.Connecting && pending.value == null

private fun DeviceValues.devicesWithWindow() = snapshotFlow { current }
    .filter { device -> device.screenWidthPx >= MIN_WINDOW_PX && device.screenHeightPx >= MIN_WINDOW_PX }

/** A send that the connection cancels while the conversation goes on ends the conversation as a failure. */
private fun CoroutineScope.launchSending(
    context: CoroutineContext = EmptyCoroutineContext,
    send: suspend () -> Unit,
) = launch(context = context) {
    try {
        send()
    } catch (cancellation: CancellationException) {
        currentCoroutineContext().ensureActive()
        throw IllegalStateException(SEND_CANCELLED, cancellation)
    }
}
