package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.FakeDeviceDocuments
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.DefaultProducer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.font.HeldFonts
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.testing.LIVE_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.testDevice
import dev.tonholo.ssrcompose.producer.testing.testServerTextLayout
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val EXAMPLE_WIDTH_DP = 411.4f
private const val EXAMPLE_HEIGHT_DP = 843.4f
private const val EXAMPLE_DENSITY = 5f
private val TEST_TIMEOUT = 5.seconds
internal val UNWATCHED_SCENE_TASKS = Duration.INFINITE
internal val VIEWPORT = Viewport(width = EXAMPLE_WIDTH_DP, height = EXAMPLE_HEIGHT_DP)
private val CONTRACT = ContractVersion(value = 1)
internal val CATALOG = CatalogVersion(value = "1")
internal val CODEC = MessageCodec.cbor()
internal const val HOME = "home"
internal const val DETAILS = "details"
internal const val SCREEN_UNAVAILABLE_REASON = "This screen cannot be shown right now."

internal fun TestScope.screenProducer(
    vararg screens: Pair<String, @Composable () -> Unit>,
    fontVersions: Set<FontBundleVersion> = emptySet(),
    limits: ProducerLimits = ProducerLimits(sceneTaskLimit = UNWATCHED_SCENE_TASKS),
    environment: ProducerEnvironment = screenEnvironment(),
): Producer = createProducer(
    screens = mapOf(CATALOG to screens.toMap()),
    fontVersions = fontVersions,
    limits = limits,
    environment = environment,
)

internal fun TestScope.createProducer(
    screens: Map<CatalogVersion, Map<String, @Composable () -> Unit>>,
    fontVersions: Set<FontBundleVersion> = emptySet(),
    limits: ProducerLimits = ProducerLimits(sceneTaskLimit = UNWATCHED_SCENE_TASKS),
    environment: ProducerEnvironment = screenEnvironment(),
): Producer =
    DefaultProducer(
        registration = Registration(
            screens = ScreenRegistry(screens = screens),
            contractVersions = setOf(CONTRACT),
            fontVersions = fontVersions,
        ),
        limits = limits,
        environment = environment,
    )

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.screenEnvironment(
    codec: MessageCodec = CODEC,
    virtualScene: Boolean = false,
    heldFonts: HeldFonts = HeldFonts.Empty,
    sceneContext: CoroutineDispatcher? = null,
): ProducerEnvironment {
    val dispatcher = StandardTestDispatcher(scheduler = testScheduler)
    return ProducerEnvironment(
        textLayout = testServerTextLayout().withFonts(fonts = heldFonts.engineFonts),
        heldFonts = heldFonts,
        codecs = mapOf(CONTRACT to codec),
        sessionContext = dispatcher,
        sceneContext = sceneContext ?: dispatcher.takeIf { virtualScene },
        measuringClock = testScheduler.timeSource,
    )
}

internal suspend fun TestScope.withClient(
    producer: Producer,
    introduction: Introduction = screenIntroduction(),
    wrapServer: (Connection) -> Connection = { it },
    codec: MessageCodec = CODEC,
    exercise: suspend (ScreenClient) -> Unit,
) {
    turbineScope {
        [val server, val client] = InMemoryConnection.pair()
        val replies = client.incoming.testIn(scope = backgroundScope)
        val job = launch { producer.serve(connection = wrapServer(server)) }
        val session = ScreenClient(connection = client, replies = replies, job = job, codec = codec)
        try {
            session.introduce(introduction = introduction)
            exercise(session)
        } finally {
            client.close()
            job.cancel()
            replies.cancelAndIgnoreRemainingEvents()
            server.close()
        }
    }
}

internal class ScreenClient(
    private val connection: Connection,
    private val replies: ReceiveTurbine<ByteArray>,
    private val job: Job,
    private val codec: MessageCodec = CODEC,
) {
    private val documents = FakeDeviceDocuments()

    suspend fun introduce(introduction: Introduction) {
        connection.send(frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)))
        assertEquals(
            expected = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = CONTRACT)),
            actual = awaitReply(),
        )
    }

    suspend fun leave() = connection.close()

    suspend fun request(screen: String) {
        connection.send(frame = CODEC.encode(message = ConsumerMessage.OpenScreen(screen = screen, viewport = VIEWPORT)))
    }

    suspend fun open(screen: String): ProducerMessage.Screen {
        request(screen = screen)
        return awaitScreen()
    }

    suspend fun send(message: ConsumerMessage) {
        if (message is ConsumerMessage.ScreenApplied) {
            documents.answered(revision = message.revision, isShown = message.shown)
        }
        connection.send(frame = codec.encode(message = message))
    }

    fun expectNoReply() = replies.expectNoEvents()

    suspend fun awaitReply(): ProducerMessage = codec.decodeProducerMessage(frame = replies.awaitItem())

    /** The next document, whether it came whole or as a patch. */
    suspend fun awaitScreen(): ProducerMessage.Screen = when (val reply = awaitReply()) {
        is ProducerMessage.ScreenPatch -> documents.received(patch = reply)
        else -> documents.received(screen = assertIs<ProducerMessage.Screen>(value = reply))
    }

    suspend fun awaitComplete() = replies.awaitComplete()

    suspend fun closeAndJoin() {
        connection.close()
        awaitInRealTime { job.join() }
    }

    suspend fun awaitServed() {
        awaitInRealTime { job.join() }
    }

    suspend fun cancelAndJoin() {
        awaitInRealTime { job.cancelAndJoin() }
    }
}

internal class FakeConnection(
    private val delegate: Connection,
    private val sending: CompletableDeferred<Unit>,
    private val received: CompletableDeferred<Unit>? = null,
    private val releaseFirstScreen: CompletableDeferred<Unit> = CompletableDeferred(),
    private val blockedScreen: CompletableDeferred<ProducerMessage.Screen>? = null,
) : Connection by delegate {
    var closeCalls = 0
        private set

    override val incoming = delegate.incoming.onEach { frame ->
        val receivedInput = received ?: return@onEach
        if (sending.isCompleted && CODEC.decodeConsumerMessage(frame = frame) is ConsumerMessage.DeviceChanged) {
            receivedInput.complete(Unit)
        }
    }

    override suspend fun send(frame: ByteArray) {
        val message = CODEC.decodeProducerMessage(frame = frame)
        if (message is ProducerMessage.Screen && sending.complete(Unit)) {
            blockedScreen?.complete(message)
            releaseFirstScreen.await()
        }
        delegate.send(frame = frame)
    }

    override fun close() {
        closeCalls++
        delegate.close()
    }
}

internal suspend fun <T> CompletableDeferred<T>.awaitCompleted(): T = awaitInRealTime { await() }

internal suspend fun <T> awaitInRealTime(action: suspend () -> T): T =
    withContext(context = Dispatchers.Default) { withTimeout(timeout = TEST_TIMEOUT) { action() } }

internal fun screenIntroduction(catalog: CatalogVersion = CATALOG): Introduction = Introduction(
    contractVersion = CONTRACT,
    catalogVersion = catalog,
    app = AppIdentity(version = "1.0.0", variant = "release"),
    device = testDevice(density = EXAMPLE_DENSITY, fontScale = LIVE_FONT_SCALE),
)

internal fun assertUnavailable(actual: ProducerMessage) {
    assertEquals(
        expected = ProducerMessage.ScreenUnavailable(screen = HOME, reason = SCREEN_UNAVAILABLE_REASON),
        actual = actual,
    )
}

internal fun assertNotSendable(event: ProducerEvent, detail: String) {
    val refusal = assertIs<ProducerEvent.ScreenNotSendable>(value = event)
    assertEquals(expected = HOME, actual = refusal.screen)
    assertTrue(actual = detail in refusal.reason, message = refusal.reason)
}

@Composable
internal fun DisposeInto(disposed: CompletableDeferred<Unit>) {
    DisposableEffect(Unit) {
        onDispose { disposed.complete(Unit) }
    }
}
