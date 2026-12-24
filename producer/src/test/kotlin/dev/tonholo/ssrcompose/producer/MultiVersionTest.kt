package dev.tonholo.ssrcompose.producer

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.MessageFrame
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.font.HeldFonts
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.internal.session.DETAILS
import dev.tonholo.ssrcompose.producer.internal.session.HOME
import dev.tonholo.ssrcompose.producer.internal.session.VIEWPORT
import dev.tonholo.ssrcompose.producer.internal.session.assertUnavailable
import dev.tonholo.ssrcompose.producer.internal.session.createProducer
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import dev.tonholo.ssrcompose.producer.internal.session.withClient
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.testServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.texts
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private val OLDER_CATALOG = CatalogVersion(value = "1")
private val NEWER_CATALOG = CatalogVersion(value = "2")
private const val OLDER_COMPONENT = "LegacyBanner"
private const val NEWER_COMPONENT = "Banner"
private const val SECOND_CONTRACT_VERSION = 2
private const val THIRD_CONTRACT_VERSION = 3

class MultiVersionTest {
    @Test
    fun `given a component only the older catalog has, when an older app opens it, then its bridge places it`() =
        runTest {
            // Arrange
            val producer = createProducer(
                screens = mapOf(
                    OLDER_CATALOG to mapOf(
                        HOME to { ConsumerComponent(catalogVersion = OLDER_CATALOG, name = OLDER_COMPONENT) },
                    ),
                    NEWER_CATALOG to mapOf(
                        HOME to { ConsumerComponent(catalogVersion = NEWER_CATALOG, name = NEWER_COMPONENT) },
                    ),
                ),
            )

            withClient(producer = producer, introduction = screenIntroduction(catalog = OLDER_CATALOG)) { client ->
                // Act
                val screen = client.open(screen = HOME)

                // Assert
                val component = assertIs<DocumentNode.Component>(value = screen.content.root.children.single())
                assertEquals(expected = OLDER_COMPONENT, actual = component.name)
            }
        }

    @Test
    fun `given a screen of one version only, when another version asks, then it is unavailable and reported`() =
        runTest {
            // Arrange
            val producer = createProducer(
                screens = mapOf(
                    OLDER_CATALOG to mapOf(HOME to { ShownText(text = HOME) }),
                    NEWER_CATALOG to mapOf(DETAILS to { ShownText(text = DETAILS) }),
                ),
            )

            producer.events.test {
                withClient(producer = producer, introduction = screenIntroduction(catalog = NEWER_CATALOG)) { client ->
                    // Act
                    client.request(screen = HOME)
                    val answer = client.awaitReply()
                    val event = awaitItem()
                    val next = client.open(screen = DETAILS)

                    // Assert
                    assertUnavailable(actual = answer)
                    assertEquals(
                        expected = ProducerEvent.ScreenNotRegistered(screen = HOME, catalogVersion = NEWER_CATALOG),
                        actual = event,
                    )
                    assertEquals(expected = listOf(DETAILS), actual = next.content.root.texts())
                }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `given three contract versions, when apps of each connect, then each is accepted with its own`() = runTest {
        // Arrange
        val codecs = listOf(
            MessageCodec.cbor(),
            TestContractCodec(version = SECOND_CONTRACT_VERSION),
            TestContractCodec(version = THIRD_CONTRACT_VERSION),
        )
        val producer = contractProducer(codecs = codecs)

        turbineScope {
            val apps = codecs.map { codec ->
                [val server, val client] = InMemoryConnection.pair()
                backgroundScope.launch { producer.serve(connection = server) }
                ContractApp(connection = client, replies = client.incoming.testIn(scope = backgroundScope), codec = codec)
            }

            // Act
            val answers = apps.map { app -> app.introduce() }
            val screens = apps.map { app -> app.open(screen = HOME) }

            // Assert
            assertEquals(
                expected = codecs.map { codec ->
                    ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = codec.contractVersion))
                },
                actual = answers,
            )
            screens.forEach { screen ->
                val shown = assertIs<ProducerMessage.Screen>(value = screen)
                assertEquals(expected = listOf(HOME), actual = shown.content.root.texts())
            }
            apps.forEach { app -> app.close() }
        }
    }

    @Test
    fun `given two open sessions, when each screen reads its consumer, then neither sees the other's`() = runTest {
        // Arrange
        val producer = createProducer(
            screens = mapOf(
                OLDER_CATALOG to mapOf(
                    HOME to {
                        val consumer = LocalConsumer.current
                        ShownText(text = "${consumer.app.version} ${consumer.device.language}")
                    },
                ),
            ),
        )
        val base = screenIntroduction(catalog = OLDER_CATALOG)
        val english = base.copy(
            app = AppIdentity(version = "1.2.0", variant = "release"),
            device = base.device.copy(language = "en-US"),
        )
        val portuguese = base.copy(
            app = AppIdentity(version = "3.4.0", variant = "release"),
            device = base.device.copy(language = "pt-BR"),
        )

        withClient(producer = producer, introduction = english) { first ->
            withClient(producer = producer, introduction = portuguese) { second ->
                // Act
                first.request(screen = HOME)
                second.request(screen = HOME)
                val firstScreen = first.awaitScreen()
                val secondScreen = second.awaitScreen()

                // Assert
                assertEquals(expected = listOf("1.2.0 en-US"), actual = firstScreen.content.root.texts())
                assertEquals(expected = listOf("3.4.0 pt-BR"), actual = secondScreen.content.root.texts())
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.contractProducer(codecs: List<MessageCodec>): Producer {
    val dispatcher = StandardTestDispatcher(scheduler = testScheduler)
    return DefaultProducer(
        registration = Registration(
            screens = ScreenRegistry(screens = mapOf(OLDER_CATALOG to mapOf(HOME to { ShownText(text = HOME) }))),
            contractVersions = codecs.map { codec -> codec.contractVersion }.toSet(),
        ),
        limits = ProducerLimits(),
        environment = ProducerEnvironment(
            textLayout = testServerTextLayout().withFonts(fonts = HeldFonts.Empty.engineFonts),
            codecs = codecs.associateBy { codec -> codec.contractVersion },
            sessionContext = dispatcher,
        ),
    )
}

private class ContractApp(
    private val connection: Connection,
    private val replies: ReceiveTurbine<ByteArray>,
    private val codec: MessageCodec,
) {
    suspend fun introduce(): ProducerMessage {
        val introduction = screenIntroduction(catalog = OLDER_CATALOG).copy(contractVersion = codec.contractVersion)
        val introduce = ConsumerMessage.Introduce(introduction = introduction)
        connection.send(frame = codec.encodeFirstFrame(introduce = introduce))
        return awaitReply()
    }

    suspend fun open(screen: String): ProducerMessage {
        val request = ConsumerMessage.OpenScreen(screen = screen, viewport = VIEWPORT)
        connection.send(frame = codec.encode(message = request))
        return awaitReply()
    }

    suspend fun close() {
        connection.close()
        replies.cancelAndIgnoreRemainingEvents()
    }

    private suspend fun awaitReply(): ProducerMessage = codec.decodeProducerMessage(frame = replies.awaitItem())
}

private class TestContractCodec(
    version: Int,
    private val delegate: MessageCodec = MessageCodec.cbor(),
) : MessageCodec by delegate {
    override val contractVersion = ContractVersion(value = version)

    override fun encodeFirstFrame(introduce: ConsumerMessage.Introduce): ByteArray {
        val introduction = introduce.introduction.copy(contractVersion = delegate.contractVersion)
        val frame = delegate.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))
        return frame.withPrefix(version = contractVersion)
    }

    override fun decodeFirstFrame(frame: ByteArray): ConsumerMessage.Introduce {
        if (MessageFrame.readContractVersion(frame = frame) != contractVersion) {
            throw MessageDecodingException(message = "Not a frame of this test contract version")
        }
        val decoded = delegate.decodeFirstFrame(frame = frame.withPrefix(version = delegate.contractVersion))
        val introduction = decoded.introduction.copy(contractVersion = contractVersion)
        return ConsumerMessage.Introduce(introduction = introduction)
    }
}

private fun ByteArray.withPrefix(version: ContractVersion): ByteArray {
    val prefix = ByteBuffer.allocate(MessageFrame.CONTRACT_VERSION_BYTES).putInt(version.value).array()
    return prefix + copyOfRange(fromIndex = MessageFrame.CONTRACT_VERSION_BYTES, toIndex = size)
}
