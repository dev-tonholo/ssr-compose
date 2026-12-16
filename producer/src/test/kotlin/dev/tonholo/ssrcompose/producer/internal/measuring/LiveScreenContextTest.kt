package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import dev.tonholo.ssrcompose.producer.testing.LIVE_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.TEST_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.linearCurve
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val TEXT = "Served by the producer"
private const val OLD_WIDTH_DP = 120f
private const val OLD_HEIGHT_DP = 40f
private const val NEW_WIDTH_DP = 150f
private const val NEW_HEIGHT_DP = 52f
private const val DEVICE_CHANGES = 3
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenContextTest {
    @Test
    fun `given a report in flight, when the font scale changes to 1,3, then it is ignored and the next one applies`() =
        runTest {
            // Arrange
            var device by mutableStateOf(value = deviceAt(fontScale = LIVE_FONT_SCALE))
            val screen = testLiveScreen(scaledTextScene = { device }) {
                ConsumerComponent(catalogVersion = CATALOG, name = CARD)
            }

            screen.frames().test {
                val first = awaitItem()

                // Act
                screen.contextChanged()
                device = deviceAt(fontScale = TEST_FONT_SCALE)
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(first.reportOf(name = CARD, width = OLD_WIDTH_DP, height = OLD_HEIGHT_DP)),
                )
                val second = awaitItem()
                screen.measured(
                    revision = second.sent().revision,
                    components = listOf(second.reportOf(name = CARD, width = NEW_WIDTH_DP, height = NEW_HEIGHT_DP)),
                )
                val third = awaitItem()

                // Assert
                assertTrue(actual = second.sent().pending)
                assertFalse(actual = second.component(name = CARD).measured)
                assertEquals(expected = 0f, actual = second.component(name = CARD).height)
                assertFalse(actual = third.sent().pending)
                assertEquals(expected = NEW_HEIGHT_DP, actual = third.component(name = CARD).height)
            }
        }

    @Test
    fun `given a settled screen, when an old report follows a context change before a render, then it is ignored`() =
        runTest {
            // Arrange
            val screen = testLiveScreen { ConsumerComponent(catalogVersion = CATALOG, name = CARD) }

            screen.frames().test {
                val first = awaitItem()
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(first.reportOf(name = CARD, width = OLD_WIDTH_DP, height = OLD_HEIGHT_DP)),
                )
                val settled = awaitItem()
                advanceUntilIdle()

                // Act
                screen.contextChanged()
                screen.measured(
                    revision = settled.sent().revision,
                    components = listOf(settled.reportOf(name = CARD, width = NEW_WIDTH_DP, height = NEW_HEIGHT_DP)),
                )
                val changed = awaitItem()
                advanceUntilIdle()

                // Assert
                assertTrue(actual = changed.sent().pending)
                assertFalse(actual = changed.component(name = CARD).measured)
                assertEquals(expected = OLD_HEIGHT_DP, actual = changed.component(name = CARD).height)
                expectNoEvents()
            }
        }

    @Test
    fun `given a screen settled after a context change, when the context changes again, then it is pending again`() =
        runTest {
            // Arrange
            val screen = testLiveScreen { ConsumerComponent(catalogVersion = CATALOG, name = CARD) }
            val pendingAfterEachChange = mutableListOf<Boolean>()

            screen.frames().test {
                var latest = awaitItem()
                repeat(times = DEVICE_CHANGES) {
                    screen.measured(
                        revision = latest.sent().revision,
                        components = listOf(
                            latest.reportOf(name = CARD, width = OLD_WIDTH_DP, height = OLD_HEIGHT_DP),
                        ),
                    )
                    screen.applied(revision = latest.sent().revision, shown = false)
                    awaitItem()

                    // Act
                    screen.contextChanged()
                    latest = awaitItem()
                    pendingAfterEachChange.add(element = latest.sent().pending)
                }

                // Assert
                assertEquals(expected = List(size = DEVICE_CHANGES) { true }, actual = pendingAfterEachChange)
            }
        }

    @Test
    fun `given a screen with no app component, when the context changes, then nothing new is sent`() = runTest {
        // Arrange
        val screen = testLiveScreen { ShownText(text = TEXT) }

        screen.frames().test {
            awaitItem()

            // Act
            screen.contextChanged()
            advanceUntilIdle()

            // Assert
            expectNoEvents()
        }
    }

    private fun deviceAt(fontScale: Float): ScaledTextScene =
        ScaledTextScene(curve = linearCurve(scale = fontScale), fontScale = fontScale)
}
