@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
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
import kotlinx.coroutines.test.runCurrent

internal class Harness(
    val scope: TestScope,
    device: DeviceContext = DEVICE,
    private val connections: MutableList<FakeConnection> = mutableListOf(FakeConnection()),
    private val openFailure: Throwable? = null,
    private val opening: Opening = Opening.AtOnce,
    decodingContext: CoroutineContext = UnconfinedTestDispatcher(scheduler = scope.testScheduler),
) {
    enum class Opening { AtOnce, Cancellable, IgnoringCancellation }

    private var pendingOpen: Continuation<Connection>? = null
    var openCancelled = false
        private set
    val deviceValues = FakeDeviceValues(initial = device)
    var opened = 0
        private set
    val session = ConsumerSession(
        screen = SCREEN,
        catalogVersion = CATALOG_VERSION,
        app = APP,
        deviceValues = deviceValues,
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
        codec = MessageCodec.json(),
        decodingContext = decodingContext,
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

    fun accept() {
        connection.deliver(message = ACCEPTED)
        scope.runCurrent()
    }

    fun deliverUnavailable(screen: String = SCREEN) {
        connection.deliver(message = ProducerMessage.ScreenUnavailable(screen = screen, reason = UNAVAILABLE_REASON))
        scope.runCurrent()
    }

    private var lastRevision = 0L

    fun deliverScreen(
        document: ScreenDocument = DOCUMENT,
        screen: String = SCREEN,
        revision: Long = lastRevision + 1,
        pending: Boolean = false,
        on: FakeConnection = connection,
    ) {
        queueScreen(document = document, screen = screen, revision = revision, pending = pending, on = on)
        scope.runCurrent()
    }

    fun queueScreen(
        document: ScreenDocument = DOCUMENT,
        screen: String = SCREEN,
        revision: Long = lastRevision + 1,
        pending: Boolean = false,
        on: FakeConnection = connection,
    ) {
        lastRevision = revision
        val message = ProducerMessage.Screen(
            screen = screen,
            revision = revision,
            pending = pending,
            content = document,
        )
        on.deliver(message = message)
    }
}

internal fun TestScope.acceptedHarness(): Harness {
    val harness = Harness(scope = this)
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
