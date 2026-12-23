package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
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
private val FILE_OF_VERSION = mapOf(
    VERSION_1 to ROBOTO_REGULAR_FILE,
    VERSION_2 to OPEN_SANS_FILE,
    VERSION_3 to ROBOTO_REGULAR_FILE,
)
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

    private fun TestScope.fontProducer(
        vararg screens: Pair<String, @Composable () -> Unit>,
        limits: ProducerLimits = ProducerLimits(),
    ) = screenProducer(
        screens = screens,
        fontVersions = FILE_OF_VERSION.keys,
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
