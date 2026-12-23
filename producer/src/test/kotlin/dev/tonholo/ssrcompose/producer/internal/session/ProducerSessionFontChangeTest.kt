package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.testing.OPEN_SANS_FILE
import dev.tonholo.ssrcompose.producer.testing.ROBOTO_REGULAR_FILE
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.TestFace
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testFamily
import dev.tonholo.ssrcompose.producer.testing.testHeldFonts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val BRAND = "brand"
private const val CARD = "Card"
private const val TEXT = "Producer fonts"
private const val TEXT_SIZE_SP = 14
private const val MOVED_COUNT = 5
private const val WINDOW_MILLIS = 1_000L
private val VERSION_1 = FontBundleVersion(value = "1")
private val VERSION_2 = FontBundleVersion(value = "2")
private val VERSION_3 = FontBundleVersion(value = "3")
private val UNHELD = FontBundleVersion(value = "unheld")
private val FILE_OF_VERSION = mapOf(
    VERSION_1 to ROBOTO_REGULAR_FILE,
    VERSION_2 to OPEN_SANS_FILE,
    VERSION_3 to ROBOTO_REGULAR_FILE,
)
private const val FONT_REFUSAL_REASON =
    "This version of the app is no longer supported. Please update the app."
private val ONE_CHANGE_PER_WINDOW = ProducerLimits(callbacksPerSecond = 1)

@OptIn(ExperimentalCoroutinesApi::class)
class ProducerSessionFontChangeTest {
    @Test
    fun `given a screen with moved state, when the font version changes, then it keeps the state and names it`() =
        runTest {
            // Arrange
            lateinit var counter: MutableIntState
            val producer = fontProducer(
                HOME to {
                    val count = remember { mutableIntStateOf(value = 0) }.also { counter = it }
                    ShownText(text = "${count.intValue}")
                },
            )
            withClient(producer = producer, introduction = versionOne()) { client ->
                client.acknowledge(screen = client.open(screen = HOME))
                counter.intValue = MOVED_COUNT
                val moved = client.awaitScreen()
                client.acknowledge(screen = moved)

                // Act
                client.changeFonts(version = VERSION_2)
                val changed = client.awaitScreen()

                // Assert
                assertEquals(expected = VERSION_2, actual = changed.fontVersion)
                assertEquals(expected = "$MOVED_COUNT", actual = changed.text())
            }
        }

    @Test
    fun `given a document that stays equal, when the version changes, then a new revision names it`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to { ShownText(text = TEXT) })
        withClient(producer = producer, introduction = versionOne()) { client ->
            val first = client.open(screen = HOME)
            client.acknowledge(screen = first)

            // Act
            client.changeFonts(version = VERSION_2)
            val changed = client.awaitScreen()

            // Assert
            assertEquals(expected = first.content, actual = changed.content)
            assertEquals(expected = VERSION_2, actual = changed.fontVersion)
            assertTrue(actual = changed.revision > first.revision)
        }
    }

    @Test
    fun `given a text in a bundle family, when the version changes, then it is laid out with the new font`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to { BrandText() })
        withClient(producer = producer, introduction = versionOne()) { client ->
            val first = client.open(screen = HOME)
            client.acknowledge(screen = first)

            // Act
            client.changeFonts(version = VERSION_2)
            val changed = client.awaitScreen()

            // Assert
            assertNotEquals(illegal = first.content, actual = changed.content)
        }
    }

    @Test
    fun `given a frame not acknowledged, when the version changes, then the next frame waits and names it`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to { ShownText(text = TEXT) })
        withClient(producer = producer, introduction = versionOne()) { client ->
            val first = client.open(screen = HOME)

            // Act
            client.changeFonts(version = VERSION_2)
            advanceUntilIdle()
            client.expectNoReply()
            client.acknowledge(screen = first)
            val changed = client.awaitScreen()

            // Assert
            assertEquals(expected = VERSION_2, actual = changed.fontVersion)
        }
    }

    @Test
    fun `given the version in use, when the app changes to it, then no frame is sent`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })
        withClient(producer = producer, introduction = versionOne()) { client ->
            val first = client.open(screen = HOME)
            client.send(message = ConsumerMessage.ScreenApplied(revision = first.revision, shown = false))

            // Act
            client.changeFonts(version = VERSION_1)
            advanceUntilIdle()

            // Assert
            client.expectNoReply()
        }
    }

    @Test
    fun `given a used up limit, when two changes arrive, then only the latest applies in the next second`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to { ShownText(text = TEXT) }, limits = ONE_CHANGE_PER_WINDOW)
        withClient(producer = producer, introduction = versionOne()) { client ->
            client.acknowledge(screen = client.open(screen = HOME))
            val windowStart = testScheduler.currentTime
            client.changeFonts(version = VERSION_2)
            client.acknowledge(screen = client.awaitScreen())

            // Act
            client.changeFonts(version = VERSION_3)
            client.changeFonts(version = VERSION_1)
            advanceTimeBy(delayTimeMillis = windowStart + WINDOW_MILLIS - 1 - testScheduler.currentTime)
            runCurrent()
            client.expectNoReply()
            val latest = client.awaitScreen()

            // Assert
            assertEquals(expected = VERSION_1, actual = latest.fontVersion)
            client.acknowledge(screen = latest)
            advanceUntilIdle()
            client.expectNoReply()
        }
    }

    @Test
    fun `given no open screen, when the version changes and one opens, then its first frame names it`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to { ShownText(text = TEXT) })
        withClient(producer = producer, introduction = versionOne()) { client ->
            // Act
            client.changeFonts(version = VERSION_2)
            val first = client.open(screen = HOME)

            // Assert
            assertEquals(expected = VERSION_2, actual = first.fontVersion)
        }
    }

    @Test
    fun `given a change the open screen has not applied, when another opens, then its first frame names it`() =
        runTest {
            // Arrange
            val producer = fontProducer(HOME to { ShownText(text = TEXT) }, DETAILS to { ShownText(text = TEXT) })
            withClient(producer = producer, introduction = versionOne()) { client ->
                client.open(screen = HOME)

                // Act
                client.changeFonts(version = VERSION_2)
                val other = client.open(screen = DETAILS)

                // Assert
                assertEquals(expected = DETAILS, actual = other.screen)
                assertEquals(expected = VERSION_2, actual = other.fontVersion)
            }
        }

    @Test
    fun `given a session with a version, when it changes to none, then screens name none and it goes on`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to { ShownText(text = TEXT) }, DETAILS to { ShownText(text = TEXT) })
        withClient(producer = producer, introduction = versionOne()) { client ->
            client.acknowledge(screen = client.open(screen = HOME))

            // Act
            client.changeFonts(version = null)
            val changed = client.awaitScreen()
            val other = client.open(screen = DETAILS)

            // Assert
            assertNull(actual = changed.fontVersion)
            assertEquals(expected = DETAILS, actual = other.screen)
            assertNull(actual = other.fontVersion)
        }
    }

    @Test
    fun `given a version not held, when the app changes to it, then a refusal ends the session and the event names it`() =
        runTest {
            // Arrange
            val producer = fontProducer(HOME to { ShownText(text = TEXT) })
            turbineScope {
                val events = producer.events.testIn(scope = backgroundScope)
                withClient(producer = producer, introduction = versionOne()) { client ->
                    client.acknowledge(screen = client.open(screen = HOME))

                    // Act
                    client.changeFonts(version = UNHELD)
                    val reply = client.awaitReply()
                    client.awaitServed()

                    // Assert
                    assertEquals(expected = fontRefusal(), actual = reply)
                    client.expectNoReply()
                    val expected = ProducerEvent.Refused(
                        kind = RefusalKind.FontVersionNotSupported,
                        introduction = versionOne().copy(fontVersion = UNHELD),
                    )
                    assertEquals(expected = expected, actual = events.awaitItem())
                }
                events.cancel()
            }
        }

    @Test
    fun `given fonts loaded for a version not admitted, when the app changes to it, then it is refused`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to {}, admitted = setOf(VERSION_1))
        withClient(producer = producer, introduction = versionOne()) { client ->
            // Act
            client.changeFonts(version = VERSION_2)
            val reply = client.awaitReply()

            // Assert
            assertEquals(expected = fontRefusal(), actual = reply)
        }
    }

    @Test
    fun `given a used up limit, when a version not held waits, then the session is refused later`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to {}, limits = ONE_CHANGE_PER_WINDOW)
        withClient(producer = producer, introduction = versionOne()) { client ->
            client.changeFonts(version = VERSION_2)

            // Act
            client.changeFonts(version = UNHELD)
            runCurrent()
            client.expectNoReply()
            val reply = client.awaitReply()

            // Assert
            assertEquals(expected = fontRefusal(), actual = reply)
        }
    }

    @Test
    fun `given a screen being sent, when the version is not held, then the screen leaves and the refusal follows`() =
        runTest {
            // Arrange
            val producer = fontProducer(HOME to { ShownText(text = TEXT) })
            val release = CompletableDeferred<Unit>()
            val blocked = CompletableDeferred<ProducerMessage.Screen>()
            withClient(
                producer = producer,
                introduction = versionOne(),
                wrapServer = { server -> blockingConnection(server = server, release = release, blocked = blocked) },
            ) { client ->
                client.request(screen = HOME)
                blocked.awaitCompleted()

                // Act
                client.changeFonts(version = UNHELD)
                advanceUntilIdle()
                client.expectNoReply()
                release.complete(Unit)
                val screen = client.awaitScreen()
                val refusal = client.awaitReply()
                client.awaitServed()

                // Assert
                assertEquals(expected = VERSION_1, actual = screen.fontVersion)
                assertEquals(expected = fontRefusal(), actual = refusal)
            }
        }

    @Test
    fun `given a refusal behind a send that hangs, when the app closes, then the session ends`() = runTest {
        // Arrange
        val producer = fontProducer(HOME to { ShownText(text = TEXT) })
        val blocked = CompletableDeferred<ProducerMessage.Screen>()
        withClient(
            producer = producer,
            introduction = versionOne(),
            wrapServer = { server ->
                blockingConnection(server = server, release = CompletableDeferred(), blocked = blocked)
            },
        ) { client ->
            client.request(screen = HOME)
            blocked.awaitCompleted()
            client.changeFonts(version = UNHELD)
            advanceUntilIdle()

            // Act
            client.closeAndJoin()

            // Assert
            client.awaitComplete()
        }
    }

    private fun TestScope.fontProducer(
        vararg screens: Pair<String, @Composable () -> Unit>,
        limits: ProducerLimits = ProducerLimits(),
        admitted: Set<FontBundleVersion> = FILE_OF_VERSION.keys,
    ) = screenProducer(
        screens = screens,
        fontVersions = admitted,
        limits = limits,
        environment = screenEnvironment(
            virtualScene = true,
            heldFonts = testHeldFonts(
                versions = FILE_OF_VERSION.entries.associate { (version, file) ->
                    version.value to mapOf(BRAND to testFamily(TestFace(file = file)))
                },
                files = FILE_OF_VERSION.values.distinct(),
            ),
        ),
    )
}

@Composable
private fun BrandText() = ScaledBasicText(
    text = TEXT,
    style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(fontFamily = LocalConsumer.current.fonts.family(name = BRAND)),
)

private fun versionOne() = screenIntroduction().copy(fontVersion = VERSION_1)

private suspend fun ScreenClient.changeFonts(version: FontBundleVersion?) =
    send(message = ConsumerMessage.FontVersionChanged(fontVersion = version))

private suspend fun ScreenClient.acknowledge(screen: ProducerMessage.Screen) =
    send(message = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = true))

private fun ProducerMessage.Screen.text(): String =
    assertIs<DocumentNode.Text>(value = content.root.children.single()).text

private fun blockingConnection(
    server: Connection,
    release: CompletableDeferred<Unit>,
    blocked: CompletableDeferred<ProducerMessage.Screen>,
): Connection = FakeConnection(
    delegate = server,
    sending = CompletableDeferred(),
    releaseFirstScreen = release,
    blockedScreen = blocked,
)

private fun fontRefusal() = ProducerMessage.Answered(
    answer = Answer.Refused(
        kind = RefusalKind.FontVersionNotSupported,
        reason = FONT_REFUSAL_REASON,
    ),
)
