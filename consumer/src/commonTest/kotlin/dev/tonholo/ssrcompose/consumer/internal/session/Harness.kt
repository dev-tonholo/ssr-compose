@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent

internal class Harness(
    val scope: TestScope,
    device: DeviceContext = DEVICE,
    space: Viewport? = SPACE,
    private val connections: MutableList<FakeConnection> = mutableListOf(FakeConnection()),
    private val openFailure: Throwable? = null,
    private val opening: Opening = Opening.AtOnce,
    decodingContext: CoroutineContext = UnconfinedTestDispatcher(scheduler = scope.testScheduler),
    mainContext: CoroutineContext = EmptyCoroutineContext,
    codec: MessageCodec = MessageCodec.json(),
    fonts: () -> AppFonts? = { null },
) {
    enum class Opening { AtOnce, Cancellable, IgnoringCancellation }

    private var pendingOpen: Continuation<Connection>? = null
    var openCancelled = false
        private set
    val deviceValues = FakeDeviceValues(initial = device)
    val screenSpace = FakeScreenSpace(initial = space)
    var opened = 0
        private set
    val session = ConsumerSession(
        screen = SCREEN,
        catalogVersion = CATALOG_VERSION,
        app = APP,
        deviceValues = deviceValues,
        screenSpace = screenSpace,
        openConnection = {
            openFailure?.let { throw it }
            when (opening) {
                Opening.AtOnce -> connections[opened++]
                Opening.Cancellable -> suspendCancellableCoroutine { continuation ->
                    continuation.invokeOnCancellation { openCancelled = true }
                    pendingOpen = continuation
                }
                Opening.IgnoringCancellation -> suspendCoroutine { continuation -> pendingOpen = continuation }
            }
        },
        codec = codec,
        decodingContext = decodingContext,
        fonts = fonts,
        mainContext = mainContext,
        clock = scope.testScheduler.timeSource,
    )
    val connection: FakeConnection get() = connections.first()

    fun start(dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(scheduler = scope.testScheduler)): Job =
        scope.backgroundScope.launch(context = dispatcher) { session.run() }

    fun finishOpening() {
        checkNotNull(pendingOpen).resume(value = connections[opened++])
        scope.runCurrent()
    }

    fun failOpening(cause: Throwable) {
        checkNotNull(pendingOpen).resumeWithException(exception = cause)
        scope.runCurrent()
    }

    fun changeDevice(device: DeviceContext) {
        deviceValues.current = device
        Snapshot.sendApplyNotifications()
        scope.runCurrent()
    }

    fun changeSpace(space: Viewport?) {
        screenSpace.current = space
        Snapshot.sendApplyNotifications()
        scope.runCurrent()
    }

    fun changeRoom(room: Viewport?) {
        screenSpace.room = room
        Snapshot.sendApplyNotifications()
        scope.runCurrent()
    }

    fun accept() {
        connection.deliver(message = ACCEPTED)
        scope.runCurrent()
    }

    fun deliverUnavailable(screen: String = SCREEN) {
        handleLastFrame()
        connection.deliver(message = ProducerMessage.ScreenUnavailable(screen = screen, reason = UNAVAILABLE_REASON))
        scope.runCurrent()
    }

    private var lastRevision = 0L
    private var lastWasPending = false

    fun deliverScreen(
        document: ScreenDocument = DOCUMENT,
        screen: String = SCREEN,
        revision: Long = lastRevision + 1,
        pending: Boolean = false,
        fontVersion: FontBundleVersion? = null,
        on: FakeConnection = connection,
    ) {
        queueScreen(
            document = document,
            screen = screen,
            revision = revision,
            pending = pending,
            fontVersion = fontVersion,
            on = on,
        )
        scope.runCurrent()
    }

    fun queueScreen(
        document: ScreenDocument = DOCUMENT,
        screen: String = SCREEN,
        revision: Long = lastRevision + 1,
        pending: Boolean = false,
        fontVersion: FontBundleVersion? = null,
        on: FakeConnection = connection,
    ) {
        handleLastFrame()
        offerScreen(
            document = document,
            screen = screen,
            revision = revision,
            pending = pending,
            fontVersion = fontVersion,
            on = on,
        )
    }

    /** Delivers a `Screen` without handling the one before it, so it waits until the session takes it. */
    fun offerScreen(
        document: ScreenDocument = DOCUMENT,
        screen: String = SCREEN,
        revision: Long = lastRevision + 1,
        pending: Boolean = false,
        fontVersion: FontBundleVersion? = null,
        on: FakeConnection = connection,
    ) {
        lastRevision = revision
        lastWasPending = pending
        val message = ProducerMessage.Screen(
            screen = screen,
            revision = revision,
            pending = pending,
            fontVersion = fontVersion,
            content = document,
        )
        on.deliver(message = message)
    }

    /** Handles the frame delivered last, so the session can see what follows it on the connection. */
    fun handleLastFrame() {
        handle(revision = lastRevision, shown = !lastWasPending)
    }

    fun handle(revision: Long, shown: Boolean) {
        session.reportHandled(revision = revision, shown = shown)
        scope.runCurrent()
    }
}

internal fun TestScope.acceptedHarness(
    codec: MessageCodec = MessageCodec.json(),
    fonts: () -> AppFonts? = { null },
): Harness {
    val harness = Harness(scope = this, codec = codec, fonts = fonts)
    harness.start()
    runCurrent()
    harness.accept()
    return harness
}

internal fun TestScope.showingDocument(revision: Long): Harness =
    acceptedHarness().also { harness -> harness.deliverScreen(revision = revision) }

internal fun TestScope.holdingPending(revision: Long): Harness =
    acceptedHarness().also { harness -> harness.deliverScreen(revision = revision, pending = true) }

internal fun Harness.showing(): SessionState.Showing = assertIs<SessionState.Showing>(value = session.state.value)

internal fun Harness.problem(): ScreenProblem = assertIs<SessionState.Problem>(value = session.state.value).problem

internal fun TestScope.advance(milliseconds: Long) {
    advanceTimeBy(delayTimeMillis = milliseconds)
    runCurrent()
}

internal fun Harness.report(revision: Long, vararg components: Measurement) {
    session.reportMeasurements(revision = revision, components = components.toList())
    scope.runCurrent()
}

internal fun Harness.reportsSent(on: FakeConnection = connection): List<ConsumerMessage.ComponentMeasured> =
    on.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ComponentMeasured>()
