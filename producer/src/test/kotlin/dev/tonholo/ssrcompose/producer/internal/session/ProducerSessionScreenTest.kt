package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import dev.tonholo.ssrcompose.producer.testing.LIVE_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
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
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val HOME = "home"
private const val SCREEN_UNAVAILABLE_REASON = "This screen cannot be shown right now."
private const val MISSING = "missing"
private const val DETAILS = "details"
private const val A2 = "A2"
private const val A3 = "A3"
private const val COMPONENT = "Card"
private const val FIRST_REVISION = 1L
private const val SMALL_DOCUMENT_LIMIT = 100
private const val UPDATE_COUNT = 5
private const val INITIAL_COUNT = 0
private const val LAZY_ROWS = 3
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
                        reason = SCREEN_UNAVAILABLE_REASON,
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
    fun `given throwing composition, when opened, then reports the failure and allows another open`() = runTest {
        // Arrange
        val failure = IllegalStateException("First composition failed")
        val producer = screenProducer(HOME to { throw failure }, DETAILS to {})
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                // Act
                client.request(screen = HOME)
                val reply = client.awaitReply()
                val event = events.awaitItem()
                val next = client.open(screen = DETAILS)

                // Assert
                assertUnavailable(actual = reply)
                assertStopped(event = event, failure = failure)
                assertEquals(expected = DETAILS, actual = next.screen)
            }
            events.cancel()
        }
    }

    @Test
    fun `given a shown screen, when its effect throws, then reports the failure and allows another open`() = runTest {
        // Arrange
        val failure = IllegalStateException("Screen effect failed")
        val fail = CompletableDeferred<Unit>()
        val disposed = CompletableDeferred<Unit>()
        val producer = screenProducer(
            HOME to {
                DisposeInto(disposed = disposed)
                LaunchedEffect(Unit) {
                    fail.await()
                    throw failure
                }
            },
            DETAILS to {},
        )
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                client.open(screen = HOME)

                // Act
                fail.complete(Unit)
                val reply = client.awaitReply()
                val event = events.awaitItem()
                val disposedAtReply = disposed.isCompleted
                val next = client.open(screen = DETAILS)

                // Assert
                assertUnavailable(actual = reply)
                assertStopped(event = event, failure = failure)
                assertTrue(actual = disposedAtReply)
                assertEquals(expected = DETAILS, actual = next.screen)
            }
            events.cancel()
        }
    }

    @Test
    fun `given a lazy list, when opened, then refuses and disposes it and allows another open`() = runTest {
        // Arrange
        val disposed = CompletableDeferred<Unit>()
        val producer = screenProducer(
            HOME to {
                DisposeInto(disposed = disposed)
                LazyColumn { items(count = LAZY_ROWS) { ScreenText(text = it.toString()) } }
            },
            DETAILS to {},
        )
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                // Act
                client.request(screen = HOME)
                val reply = client.awaitReply()
                val event = events.awaitItem()
                val disposedAtReply = disposed.isCompleted
                val next = client.open(screen = DETAILS)

                // Assert
                assertUnavailable(actual = reply)
                assertNotSendable(event = event, detail = "lazy list")
                assertTrue(actual = disposedAtReply)
                assertEquals(expected = DETAILS, actual = next.screen)
            }
            events.cancel()
        }
    }

    @Test
    fun `given a component from another catalog, when opened, then reports both versions and allows another open`() =
        runTest {
            // Arrange
            val producer = screenProducer(
                HOME to { ConsumerComponent(catalogVersion = OTHER_CATALOG, name = COMPONENT) },
                DETAILS to {},
            )
            turbineScope {
                val events = producer.events.testIn(scope = backgroundScope)
                withClient(producer = producer) { client ->
                    // Act
                    client.request(screen = HOME)
                    val reply = client.awaitReply()
                    val event = events.awaitItem()
                    val next = client.open(screen = DETAILS)

                    // Assert
                    assertUnavailable(actual = reply)
                    assertEquals(
                        expected = ProducerEvent.ComponentFromOtherCatalog(
                            component = COMPONENT,
                            screen = HOME,
                            session = CATALOG,
                            bridge = OTHER_CATALOG,
                        ),
                        actual = event,
                    )
                    assertEquals(expected = DETAILS, actual = next.screen)
                }
                events.cancel()
            }
        }

    @Test
    fun `given a document over the byte limit, when opened, then refuses it and sends a smaller screen`() = runTest {
        // Arrange
        val codec = FakeCompactEmptyScreenCodec()
        val disposed = CompletableDeferred<Unit>()
        val producer = screenProducer(
            HOME to {
                DisposeInto(disposed = disposed)
                ScreenText(text = EXAMPLE_FOOTER_TEXT)
            },
            DETAILS to {},
            limits = ProducerLimits(documentBytes = SMALL_DOCUMENT_LIMIT),
            codec = codec,
        )
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer, codec = codec) { client ->
                // Act
                client.request(screen = HOME)
                val reply = client.awaitReply()
                val event = events.awaitItem()
                val disposedAtReply = disposed.isCompleted
                val next = client.open(screen = DETAILS)

                // Assert
                assertUnavailable(actual = reply)
                assertNotSendable(event = event, detail = "$SMALL_DOCUMENT_LIMIT bytes")
                assertTrue(actual = disposedAtReply)
                assertEquals(expected = DETAILS, actual = next.screen)
            }
            events.cancel()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `given a held send, when state changes five times, then sends only the latest update after release`() = runTest {
        // Arrange
        val sending = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val count = mutableStateOf(value = INITIAL_COUNT)
        val composed = List(size = UPDATE_COUNT + 1) { CompletableDeferred<Unit>() }
        val producer = screenProducer(
            HOME to {
                val value = count.value
                ScreenText(text = value.toString())
                SideEffect { composed[value].complete(Unit) }
            },
            DETAILS to {},
        )
        withClient(
            producer = producer,
            wrapServer = { server -> FakeConnection(delegate = server, sending = sending, releaseFirstScreen = release) },
        ) { client ->
            client.request(screen = HOME)
            sending.awaitCompleted()

            // Act
            for (value in 1..UPDATE_COUNT) {
                count.value = value
                composed[value].awaitCompleted()
                awaitInRealTime { withContext(sceneDispatcher) {} }
                runCurrent()
            }
            release.complete(Unit)
            val first = client.awaitScreen()
            val latest = client.awaitScreen()
            runCurrent()
            val next = client.open(screen = DETAILS)

            // Assert
            assertEquals(expected = INITIAL_COUNT.toString(), actual = first.content.root.children.single().asText())
            assertEquals(expected = UPDATE_COUNT.toString(), actual = latest.content.root.children.single().asText())
            assertEquals(expected = DETAILS, actual = next.screen)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `given a held screen send, when the screen fails and recovers, then reports the failure and disposes it`() =
        runTest {
            // Arrange
            val sending = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val failedComposition = CompletableDeferred<Unit>()
            val recoveredComposition = CompletableDeferred<Unit>()
            val disposed = CompletableDeferred<Unit>()
            val count = mutableStateOf(value = INITIAL_COUNT)
            val producer = screenProducer(
                HOME to {
                    DisposeInto(disposed = disposed)
                    when (val value = count.value) {
                        INITIAL_COUNT -> ScreenText(text = "initial")
                        UPDATE_COUNT -> {
                            LazyColumn { items(count = LAZY_ROWS) { ScreenText(text = it.toString()) } }
                            SideEffect { failedComposition.complete(Unit) }
                        }
                        else -> {
                            ScreenText(text = value.toString())
                            SideEffect { recoveredComposition.complete(Unit) }
                        }
                    }
                },
            )
            turbineScope {
                val events = producer.events.testIn(scope = backgroundScope)
                withClient(
                    producer = producer,
                    wrapServer = { server ->
                        FakeConnection(delegate = server, sending = sending, releaseFirstScreen = release)
                    },
                ) { client ->
                    client.request(screen = HOME)
                    sending.awaitCompleted()

                    // Act
                    count.value = UPDATE_COUNT
                    failedComposition.awaitCompleted()
                    awaitInRealTime { withContext(sceneDispatcher) {} }
                    runCurrent()
                    count.value = INITIAL_COUNT + 1
                    awaitInRealTime {
                        select<Unit> {
                            recoveredComposition.onAwait {}
                            disposed.onAwait {}
                        }
                    }
                    awaitInRealTime { withContext(sceneDispatcher) {} }
                    runCurrent()
                    release.complete(Unit)
                    client.awaitScreen()
                    val reply = client.awaitReply()

                    // Assert
                    assertUnavailable(actual = reply)
                    assertNotSendable(event = events.awaitItem(), detail = "lazy list")
                    assertTrue(actual = disposed.isCompleted)
                }
                events.cancel()
            }
        }

    @Test
    fun `given a rendered screen, when encoded, then the codec runs off the scene thread`() = runTest {
        // Arrange
        val sceneThread = CompletableDeferred<Thread>()
        val codec = FakeThreadRecordingCodec()
        val producer = screenProducer(
            HOME to { SideEffect { sceneThread.complete(Thread.currentThread()) } },
            DETAILS to {},
            codec = codec,
        )
        withClient(producer = producer) { client ->
            // Act
            client.open(screen = HOME)
            val next = client.open(screen = DETAILS)

            // Assert
            val rendering = sceneThread.awaitCompleted()
            assertTrue(actual = codec.encodingThreads.isNotEmpty())
            codec.encodingThreads.forEach { assertNotSame(illegal = rendering, actual = it) }
            assertEquals(expected = DETAILS, actual = next.screen)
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
    fun `given a failed screen with a held send, when another open queues, then reports failure before replacement`() =
        runTest {
            // Arrange
            val sending = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val disposed = CompletableDeferred<Unit>()
            val showLazyList = mutableStateOf(value = false)
            val producer = screenProducer(
                HOME to {
                    DisposeInto(disposed = disposed)
                    if (showLazyList.value) {
                        LazyColumn { items(count = LAZY_ROWS) { ScreenText(text = it.toString()) } }
                    } else {
                        ScreenText(text = HOME)
                    }
                },
                DETAILS to {},
            )
            turbineScope {
                val events = producer.events.testIn(scope = backgroundScope)
                withClient(
                    producer = producer,
                    wrapServer = { server ->
                        FakeConnection(delegate = server, sending = sending, releaseFirstScreen = release)
                    },
                ) { client ->
                    client.request(screen = HOME)
                    sending.awaitCompleted()

                    // Act
                    showLazyList.value = true
                    disposed.awaitCompleted()
                    client.request(screen = DETAILS)
                    runCurrent()
                    release.complete(Unit)
                    val first = client.awaitScreen()
                    val failure = client.awaitReply()

                    // Assert
                    assertEquals(expected = HOME, actual = first.screen)
                    assertUnavailable(actual = failure)
                    assertNotSendable(event = events.awaitItem(), detail = "lazy list")
                    assertEquals(expected = DETAILS, actual = client.awaitScreen().screen)
                }
                events.cancel()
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
        limits: ProducerLimits = ProducerLimits(),
        codec: MessageCodec = CODEC,
    ): Producer = createProducer(
        screens = mapOf(CATALOG to screens.toMap()),
        fontVersions = fontVersions,
        limits = limits,
        codec = codec,
    )

    private fun TestScope.createProducer(
        screens: Map<CatalogVersion, Map<String, @Composable () -> Unit>>,
        fontVersions: Set<FontBundleVersion> = emptySet(),
        limits: ProducerLimits = ProducerLimits(),
        codec: MessageCodec = CODEC,
    ): Producer =
        DefaultProducer(
            registration = Registration(
                screens = ScreenRegistry(screens = screens),
                contractVersions = setOf(CONTRACT),
                fontVersions = fontVersions,
            ),
            limits = limits,
            environment = ProducerEnvironment(
                codecs = mapOf(CONTRACT to codec),
                sessionContext = StandardTestDispatcher(scheduler = testScheduler),
            ),
        )

    private suspend fun TestScope.withClient(
        producer: Producer,
        introduction: Introduction = screenIntroduction(),
        wrapServer: (Connection) -> Connection = { it },
        codec: MessageCodec = CODEC,
        exercise: suspend (ScreenClient) -> Unit,
    ) {
        turbineScope {
            val (server, client) = InMemoryConnection.pair()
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
}

private class ScreenClient(
    private val connection: Connection,
    private val replies: ReceiveTurbine<ByteArray>,
    private val job: Job,
    private val codec: MessageCodec = CODEC,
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

    suspend fun awaitReply(): ProducerMessage = codec.decodeProducerMessage(frame = replies.awaitItem())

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

private class FakeCompactEmptyScreenCodec : MessageCodec by CODEC {
    private val emptyScreenFrame = byteArrayOf(0)
    private var emptyScreen: ProducerMessage.Screen? = null

    override fun encode(message: ProducerMessage): ByteArray = when (message) {
        is ProducerMessage.Screen if message.content.root.children.isEmpty() -> {
            emptyScreen = message
            emptyScreenFrame
        }
        else -> CODEC.encode(message = message)
    }

    override fun decodeProducerMessage(frame: ByteArray): ProducerMessage =
        when {
            frame.contentEquals(emptyScreenFrame) -> checkNotNull(emptyScreen)
            else -> CODEC.decodeProducerMessage(frame = frame)
        }
}

private class FakeThreadRecordingCodec : MessageCodec by CODEC {
    val encodingThreads = mutableListOf<Thread>()

    override fun encode(message: ProducerMessage): ByteArray {
        if (message is ProducerMessage.Screen) encodingThreads.add(Thread.currentThread())
        return CODEC.encode(message = message)
    }
}

private fun assertUnavailable(actual: ProducerMessage) {
    assertEquals(
        expected = ProducerMessage.ScreenUnavailable(screen = HOME, reason = SCREEN_UNAVAILABLE_REASON),
        actual = actual,
    )
}

private fun assertStopped(event: ProducerEvent, failure: IllegalStateException) {
    val stopped = assertIs<ProducerEvent.ScreenStopped>(value = event)
    assertEquals(expected = HOME, actual = stopped.screen)
    assertEquals(expected = failure.message, actual = assertIs<IllegalStateException>(value = stopped.cause).message)
}

private fun assertNotSendable(event: ProducerEvent, detail: String) {
    val refusal = assertIs<ProducerEvent.ScreenNotSendable>(value = event)
    assertEquals(expected = HOME, actual = refusal.screen)
    assertTrue(actual = detail in refusal.reason, message = refusal.reason)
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
