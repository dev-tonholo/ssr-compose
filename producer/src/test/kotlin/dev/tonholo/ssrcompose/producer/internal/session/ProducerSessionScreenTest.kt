package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.DefaultProducer
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.font.bundledRobotoFamily
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.testing.LIVE_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val HOME = "home"
private const val MISSING = "missing"
private const val DETAILS = "details"
private const val A2 = "A2"
private const val A3 = "A3"
private const val COMPONENT = "Card"
private const val FIRST_REVISION = 1L
private const val EXAMPLE_WIDTH_DP = 411.4f
private const val EXAMPLE_HEIGHT_DP = 843.4f
private const val EXAMPLE_DENSITY = 5f
private const val EXAMPLE_PADDING_DP = 16
private const val EXAMPLE_CARD_HEIGHT_DP = 96
private const val EXAMPLE_CARD_RADIUS_DP = 12
private const val EXAMPLE_CARD_TEXT = "Tapped 2 times"
private const val EXAMPLE_CARD_TEXT_SP = 16
private const val EXAMPLE_FOOTER_TEXT = "Served by the producer"
private const val EXAMPLE_FOOTER_TEXT_SP = 14
private const val EXAMPLE_FOOTER_MAX_LINES = 2
private const val EXAMPLE_CARD_ARGB = 0xFF6200EE
private const val EXAMPLE_FOOTER_ARGB = 0xDE000000
private val TEST_TIMEOUT = 5.seconds
private val VIEWPORT = Viewport(width = EXAMPLE_WIDTH_DP, height = EXAMPLE_HEIGHT_DP)
private val CONTRACT = ContractVersion(value = 1)
private val CATALOG = CatalogVersion(value = "1")
private val OTHER_CATALOG = CatalogVersion(value = "2")
private val CODEC = MessageCodec.json()

class ProducerSessionScreenTest {
    @Test
    fun `given R20 example one, when opened, then sends revision one ready to show`() = runTest {
        // Arrange
        val producer = screenProducer(HOME to { ExampleOne() })

        withClient(producer = producer) { client ->
            // Act
            val screen = client.open(screen = HOME)

            // Assert
            assertEquals(expected = HOME, actual = screen.screen)
            assertEquals(expected = FIRST_REVISION, actual = screen.revision)
            assertFalse(actual = screen.pending)
            val root = screen.content.root
            assertEquals(expected = VIEWPORT, actual = Viewport(width = root.width, height = root.height))
            val (card, footer) = root.children
            val cardBox = assertIs<DocumentNode.Box>(value = card)
            assertEquals(expected = EXAMPLE_PADDING_DP.toFloat(), actual = cardBox.x)
            assertEquals(expected = EXAMPLE_CARD_HEIGHT_DP.toFloat(), actual = cardBox.height)
            assertEquals(expected = EXAMPLE_CARD_TEXT, actual = cardBox.children.single().asText())
            assertEquals(expected = EXAMPLE_FOOTER_TEXT, actual = footer.asText())
        }
    }

    @Test
    fun `given unknown screen, when opened, then reports it and accepts another open`() = runTest {
        // Arrange
        val producer = screenProducer(HOME to {})
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                // Act
                client.request(screen = MISSING)
                val reply = client.awaitReply()
                val event = events.awaitItem()
                val home = client.open(screen = HOME)

                // Assert
                assertEquals(
                    expected = ProducerMessage.ScreenUnavailable(
                        screen = MISSING,
                        reason = "This screen cannot be shown right now.",
                    ),
                    actual = reply,
                )
                assertEquals(
                    expected = ProducerEvent.ScreenNotRegistered(screen = MISSING, catalogVersion = CATALOG),
                    actual = event,
                )
                assertEquals(expected = HOME, actual = home.screen)
                assertEquals(expected = FIRST_REVISION, actual = home.revision)
            }
            events.cancel()
        }
    }

    @Test
    fun `given open screen, when replaced, then disposes it before composing the next`() = runTest {
        // Arrange
        val disposed = CompletableDeferred<Unit>()
        val disposedWhenComposed = CompletableDeferred<Boolean>()
        val producer = screenProducer(
            HOME to { DisposeInto(disposed = disposed) },
            DETAILS to {
                DisposableEffect(Unit) {
                    disposedWhenComposed.complete(disposed.isCompleted)
                    onDispose {}
                }
            },
        )
        withClient(producer = producer) { client ->
            val first = client.open(screen = HOME)

            // Act
            val second = client.open(screen = DETAILS)

            // Assert
            assertTrue(actual = disposedWhenComposed.awaitCompleted())
            assertEquals(expected = DETAILS, actual = second.screen)
            assertTrue(actual = second.revision > first.revision)
        }
    }

    @Test
    fun `given introduction, when screen reads LocalConsumer, then sees session details`() = runTest {
        // Arrange
        val introduction = screenIntroduction().copy(app = AppIdentity(version = "2.3.4", variant = "preview"))
        val seen = CompletableDeferred<Consumer>()
        val producer = screenProducer(HOME to {
            val consumer = LocalConsumer.current
            DisposableEffect(consumer) {
                seen.complete(consumer)
                onDispose {}
            }
        })

        // Act
        withClient(producer = producer, introduction = introduction) { it.open(screen = HOME) }

        // Assert
        val consumer = seen.awaitCompleted()
        assertEquals(expected = introduction.device, actual = consumer.device)
        assertEquals(expected = introduction.app, actual = consumer.app)
        assertEquals(expected = introduction.catalogVersion, actual = consumer.catalogVersion)
        assertEquals(expected = bundledRobotoFamily(), actual = consumer.fonts.default)
    }

    @Test
    fun `given held font version, when screen opens, then reports no laid out font version`() = runTest {
        // Arrange
        val fontVersion = FontBundleVersion(value = "held")
        val introduction = screenIntroduction().copy(fontVersion = fontVersion)
        val producer = screenProducer(HOME to {}, fontVersions = setOf(fontVersion))
        val openedScreen = CompletableDeferred<ProducerMessage.Screen>()

        // Act
        withClient(producer = producer, introduction = introduction) { client ->
            openedScreen.complete(client.open(screen = HOME))
        }

        // Assert
        assertNull(actual = openedScreen.awaitCompleted().fontVersion)
    }

    @Test
    fun `given open text screen, when state changes, then sends new text at a higher revision`() = runTest {
        // Arrange
        val state = mutableStateOf(value = HOME)
        val producer = screenProducer(HOME to { ScreenText(text = state.value) })
        withClient(producer = producer) { client ->
            val first = client.open(screen = HOME)

            // Act
            state.value = DETAILS
            val second = client.awaitScreen()

            // Assert
            assertEquals(expected = HOME, actual = first.content.root.children.single().asText())
            assertEquals(expected = DETAILS, actual = second.content.root.children.single().asText())
            assertTrue(actual = second.revision > first.revision)
        }
    }

    @Test
    fun `given an app component, when opened, then sends the component pending`() = runTest {
        // Arrange
        val producer = screenProducer(HOME to { ConsumerComponent(catalogVersion = CATALOG, name = COMPONENT) })

        withClient(producer = producer) { client ->
            // Act
            val screen = client.open(screen = HOME)

            // Assert
            assertTrue(actual = screen.pending)
            val component = assertIs<DocumentNode.Component>(value = screen.content.root.children.single())
            assertEquals(expected = COMPONENT, actual = component.name)
        }
    }

    @Test
    fun `given open screen, when app closes, then serve returns after disposing the composition`() = runTest {
        // Arrange
        val disposed = CompletableDeferred<Unit>()
        val producer = screenProducer(HOME to { DisposeInto(disposed = disposed) })
        withClient(producer = producer) { client ->
            client.open(screen = HOME)

            // Act
            client.closeAndJoin()

            // Assert
            assertTrue(actual = disposed.isCompleted)
        }
    }

    @Test
    fun `given open screen, when serve is cancelled, then disposes the composition`() = runTest {
        // Arrange
        val disposed = CompletableDeferred<Unit>()
        val producer = screenProducer(HOME to { DisposeInto(disposed = disposed) })
        withClient(producer = producer) { client ->
            client.open(screen = HOME)

            // Act
            client.cancelAndJoin()

            // Assert
            assertTrue(actual = disposed.isCompleted)
        }
    }

    @Test
    fun `given two catalog versions, when both open home, then each gets its own screen`() = runTest {
        // Arrange
        val producer = createProducer(
            mapOf(
                CATALOG to mapOf(HOME to { CatalogText(label = HOME) }),
                OTHER_CATALOG to mapOf(HOME to { CatalogText(label = DETAILS) }),
            ),
        )
        withClient(producer = producer) { first ->
            withClient(producer = producer, introduction = screenIntroduction(catalog = OTHER_CATALOG)) { second ->
                // Act
                first.request(screen = HOME)
                second.request(screen = HOME)
                val firstScreen = first.awaitScreen()
                val secondScreen = second.awaitScreen()

                // Assert
                assertEquals(
                    expected = "$HOME ${CATALOG.value}",
                    actual = firstScreen.content.root.children.single().asText(),
                )
                assertEquals(
                    expected = "$DETAILS ${OTHER_CATALOG.value}",
                    actual = secondScreen.content.root.children.single().asText(),
                )
                assertEquals(expected = FIRST_REVISION, actual = firstScreen.revision)
                assertEquals(expected = FIRST_REVISION, actual = secondScreen.revision)
            }
        }
    }

    @Test
    fun `given blocked screen send, when app sends more and closes, then serve disposes the screen`() = runTest {
        // Arrange
        val disposed = CompletableDeferred<Unit>()
        val sending = CompletableDeferred<Unit>()
        val received = CompletableDeferred<Unit>()
        val producer = screenProducer(HOME to { DisposeInto(disposed = disposed) })
        val closingMessage = ConsumerMessage.DeviceChanged(device = screenIntroduction().device)
        val (server, client) = InMemoryConnection.pair()
        val connection = FakeConnection(delegate = server, sending = sending, received = received)
        turbineScope {
            val replies = client.incoming.testIn(scope = backgroundScope)
            val job = launch { producer.serve(connection = connection) }
            val session = ScreenClient(connection = client, replies = replies, job = job)
            session.introduce(introduction = screenIntroduction())
            session.request(screen = HOME)

            // Act
            sending.awaitCompleted()
            client.send(frame = CODEC.encode(message = closingMessage))
            received.awaitCompleted()
            session.closeAndJoin()

            // Assert
            assertTrue(actual = disposed.isCompleted)
            assertEquals(expected = 0, actual = connection.closeCalls)
            replies.cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `given blocked screen send, when two opens queue, then only the latest is composed and sent`() = runTest {
        // Arrange
        val sending = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val composedA2 = CompletableDeferred<Unit>()
        val producer = screenProducer(
            HOME to {},
            A2 to { SideEffect { composedA2.complete(Unit) } },
            A3 to {},
        )
        withClient(
            producer = producer,
            wrapServer = { server -> FakeConnection(delegate = server, sending = sending, releaseFirstScreen = release) },
        ) { client ->
            client.request(screen = HOME)
            sending.awaitCompleted()

            // Act
            client.request(screen = A2)
            client.request(screen = A3)
            runCurrent()
            release.complete(Unit)
            val first = client.awaitScreen()
            val latest = client.awaitScreen()
            client.closeAndJoin()

            // Assert
            assertEquals(expected = HOME, actual = first.screen)
            assertEquals(expected = A3, actual = latest.screen)
            assertTrue(actual = latest.revision > first.revision)
            assertFalse(actual = composedA2.isCompleted)
            client.awaitComplete()
        }
    }

    private fun TestScope.screenProducer(
        vararg screens: Pair<String, @Composable () -> Unit>,
        fontVersions: Set<FontBundleVersion> = emptySet(),
    ): Producer = createProducer(screens = mapOf(CATALOG to screens.toMap()), fontVersions = fontVersions)

    private fun TestScope.createProducer(
        screens: Map<CatalogVersion, Map<String, @Composable () -> Unit>>,
        fontVersions: Set<FontBundleVersion> = emptySet(),
    ): Producer =
        DefaultProducer(
            registration = Registration(
                screens = ScreenRegistry(screens = screens),
                contractVersions = setOf(CONTRACT),
                fontVersions = fontVersions,
            ),
            limits = ProducerLimits(),
            environment = ProducerEnvironment(sessionContext = StandardTestDispatcher(scheduler = testScheduler)),
        )

    private suspend fun TestScope.withClient(
        producer: Producer,
        introduction: Introduction = screenIntroduction(),
        wrapServer: (Connection) -> Connection = { it },
        exercise: suspend (ScreenClient) -> Unit,
    ) {
        turbineScope {
            val (server, client) = InMemoryConnection.pair()
            val replies = client.incoming.testIn(scope = backgroundScope)
            val job = launch { producer.serve(connection = wrapServer(server)) }
            val session = ScreenClient(connection = client, replies = replies, job = job)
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
}

private class ScreenClient(
    private val connection: Connection,
    private val replies: ReceiveTurbine<ByteArray>,
    private val job: Job,
) {
    suspend fun introduce(introduction: Introduction) {
        connection.send(frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)))
        assertEquals(
            expected = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = CONTRACT)),
            actual = awaitReply(),
        )
    }

    suspend fun request(screen: String) {
        connection.send(frame = CODEC.encode(message = ConsumerMessage.OpenScreen(screen = screen, viewport = VIEWPORT)))
    }

    suspend fun open(screen: String): ProducerMessage.Screen {
        request(screen = screen)
        return awaitScreen()
    }

    suspend fun awaitReply(): ProducerMessage = CODEC.decodeProducerMessage(frame = replies.awaitItem())

    suspend fun awaitScreen(): ProducerMessage.Screen = assertIs<ProducerMessage.Screen>(value = awaitReply())

    suspend fun awaitComplete() = replies.awaitComplete()

    suspend fun closeAndJoin() {
        connection.close()
        awaitInRealTime { job.join() }
    }

    suspend fun cancelAndJoin() {
        awaitInRealTime { job.cancelAndJoin() }
    }
}

private class FakeConnection(
    private val delegate: Connection,
    private val sending: CompletableDeferred<Unit>,
    private val received: CompletableDeferred<Unit>? = null,
    private val releaseFirstScreen: CompletableDeferred<Unit> = CompletableDeferred(),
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
        if (CODEC.decodeProducerMessage(frame = frame) is ProducerMessage.Screen && sending.complete(Unit)) {
            releaseFirstScreen.await()
        }
        delegate.send(frame = frame)
    }

    override fun close() {
        closeCalls++
        delegate.close()
    }
}

private suspend fun <T> CompletableDeferred<T>.awaitCompleted(): T = awaitInRealTime { await() }

private suspend fun <T> awaitInRealTime(action: suspend () -> T): T =
    withContext(context = Dispatchers.Default) { withTimeout(timeout = TEST_TIMEOUT) { action() } }

private fun screenIntroduction(catalog: CatalogVersion = CATALOG): Introduction = Introduction(
    contractVersion = CONTRACT,
    catalogVersion = catalog,
    app = AppIdentity(version = "1.0.0", variant = "release"),
    device = testDevice(density = EXAMPLE_DENSITY, fontScale = LIVE_FONT_SCALE),
)

private fun DocumentNode.asText(): String = assertIs<DocumentNode.Text>(value = this).text

@Composable
private fun DisposeInto(disposed: CompletableDeferred<Unit>) {
    DisposableEffect(Unit) {
        onDispose { disposed.complete(Unit) }
    }
}

@Composable
private fun CatalogText(modifier: Modifier = Modifier, label: String) {
    ScreenText(
        modifier = modifier,
        text = "$label ${LocalConsumer.current.catalogVersion.value}",
    )
}

@Composable
private fun ScreenText(modifier: Modifier = Modifier, text: String) {
    ScaledBasicText(modifier = modifier, text = text, style = robotoStyle(sizeSp = EXAMPLE_CARD_TEXT_SP))
}

@Composable
private fun ExampleOne(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(all = EXAMPLE_PADDING_DP.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth().height(height = EXAMPLE_CARD_HEIGHT_DP.dp)
                .background(
                    color = Color(color = EXAMPLE_CARD_ARGB),
                    shape = RoundedCornerShape(size = EXAMPLE_CARD_RADIUS_DP.dp),
                )
                .padding(all = EXAMPLE_PADDING_DP.dp),
        ) {
            ScaledBasicText(
                text = EXAMPLE_CARD_TEXT,
                style = robotoStyle(sizeSp = EXAMPLE_CARD_TEXT_SP, weight = FontWeight.Medium).copy(color = Color.White),
            )
        }
        Spacer(modifier = Modifier.height(height = EXAMPLE_PADDING_DP.dp))
        ScaledBasicText(
            text = EXAMPLE_FOOTER_TEXT,
            modifier = Modifier.fillMaxWidth(),
            style = robotoStyle(sizeSp = EXAMPLE_FOOTER_TEXT_SP).copy(color = Color(color = EXAMPLE_FOOTER_ARGB)),
            maxLines = EXAMPLE_FOOTER_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
