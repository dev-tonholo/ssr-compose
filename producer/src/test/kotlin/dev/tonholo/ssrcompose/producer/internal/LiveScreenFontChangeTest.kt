package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.measuring.SendWindow
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testConsumerFonts
import dev.tonholo.ssrcompose.producer.testing.testDevice
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val TEXT = "text"
private const val CHANGED_TEXT = "changed text"
private const val CARD_WIDTH_DP = 120f
private const val CARD_HEIGHT_DP = 40f
private const val RESIZED_WIDTH_PX = 600
private const val RESIZED_HEIGHT_PX = 500
private val RESIZED_ROOT_DP = 600f to 500f
private val VERSION_1 = FontBundleVersion(value = "1")
private val VERSION_2 = FontBundleVersion(value = "2")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenFontChangeTest {
    private val consumer = Consumer(
        device = testDevice(),
        app = AppIdentity(version = "1.0.0", variant = "debug"),
        catalogVersion = SESSION_CATALOG,
        fonts = testConsumerFonts(version = VERSION_1.value),
    )

    @Test
    fun `given a change told during a render, when that frame's report arrives, then the component stays pending`() =
        runTest {
            // Arrange
            var text by mutableStateOf(value = TEXT)
            var told = false
            var tell = {}
            val screen = fontScreen {
                val shown = text
                Column {
                    ShownText(text = shown)
                    ConsumerComponent(catalogVersion = SESSION_CATALOG, name = CARD)
                }
                SideEffect {
                    if (shown == CHANGED_TEXT && !told) {
                        told = true
                        tell()
                    }
                }
            }
            tell = screen::contextChanged

            screen.frames().test {
                awaitItem()
                text = CHANGED_TEXT
                val between = awaitItem().sent()
                val switched = awaitItem().sent()

                // Act
                screen.measured(
                    revision = between.revision,
                    components = listOf(between.reportOf(name = CARD, width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)),
                )
                advanceUntilIdle()

                // Assert
                assertEquals(
                    expected = listOf(VERSION_1, VERSION_2),
                    actual = listOf(between.fontVersion, switched.fontVersion),
                )
                assertTrue(actual = switched.pending)
                expectNoEvents()
            }
        }

    @Test
    fun `given a new size and font version waiting, when it renders, then one frame has both and old reports drop`() =
        runTest {
            // Arrange
            val screen = fontScreen(window = SendWindow()) {
                Column {
                    ShownText(text = TEXT)
                    ConsumerComponent(catalogVersion = SESSION_CATALOG, name = CARD)
                }
            }

            screen.frames().test {
                val first = awaitItem().sent()
                screen.resize(
                    setup = liveSetup().copy(widthPx = RESIZED_WIDTH_PX, heightPx = RESIZED_HEIGHT_PX),
                )
                screen.contextChanged()
                advanceUntilIdle()
                expectNoEvents()

                // Act
                screen.applied(revision = first.revision, shown = false)
                val second = awaitItem().sent()
                screen.measured(
                    revision = first.revision,
                    components = listOf(first.reportOf(name = CARD, width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)),
                )
                screen.applied(revision = second.revision, shown = false)
                advanceUntilIdle()

                // Assert
                val root = second.document.root
                assertEquals(expected = RESIZED_ROOT_DP, actual = root.width to root.height)
                assertEquals(expected = VERSION_2, actual = second.fontVersion)
                expectNoEvents()
            }
        }

    private fun TestScope.fontScreen(
        window: SendWindow = SendWindow(framesInFlight = Int.MAX_VALUE),
        content: @Composable () -> Unit,
    ): LiveScreen = testLiveScreen(
        options = LiveScreenTestOptions(
            window = window,
            fonts = { consumer.fonts },
            applyContext = { consumer.fonts = testConsumerFonts(version = VERSION_2.value) },
        ),
        content = content,
    )
}
