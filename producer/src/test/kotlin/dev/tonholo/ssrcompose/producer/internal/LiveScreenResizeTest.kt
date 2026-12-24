package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.measuring.SendWindow
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.testing.DEFAULT_SCENE_HEIGHT_PX
import dev.tonholo.ssrcompose.producer.testing.DEFAULT_SCENE_WIDTH_PX
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.shown
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import dev.tonholo.ssrcompose.producer.testing.withDensity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val CARD = "Card"
private const val TEXT = "Served by the producer"
private const val MIDDLE_WIDTH_PX = 500
private const val RESIZED_WIDTH_PX = 600
private const val RESIZED_HEIGHT_PX = 500
private const val DENSE_WIDTH_PX = 1000
private const val DENSE_HEIGHT_PX = 1200
private const val DENSE_DENSITY = 2f
private val RESIZED_ROOT_DP = 600f to 500f
private val DENSE_ROOT_DP = 500f to 600f
private const val CARD_WIDTH_DP = 120f
private const val CARD_HEIGHT_DP = 40f
private const val NEW_CARD_WIDTH_DP = 150f
private const val NEW_CARD_HEIGHT_DP = 52f
private val MOST_CARD_WIDTH = 200.dp
private val MOST_CARD_HEIGHT = 100.dp
private const val CONTENT_SLOT = "content"
private const val SLOT_WIDTH_DP = 80f
private const val SLOT_HEIGHT_DP = 30f
private const val MARK_SIDE_DP = 10
private const val MARK_X_DP = 70f
private const val MARK_Y_DP = 20f
private const val FRACTIONAL_WIDTH_DP = 100.4f
private const val WHOLE_WIDTH_DP = 100f
private const val ODD_DENSITY = 2.625f
private const val ODD_WIDTH_PX = 1050
private const val ODD_HEIGHT_PX = 2100
private const val NEAREST_ODD_WIDTH_DP = 264f / ODD_DENSITY
private const val HUGE_WIDTH_DP = 40_000f
private const val HUGE_HEIGHT_DP = 10_000f
private const val LARGE_FONT_SCALE = 1.3f

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenResizeTest {
    @Test
    fun `given a screen nothing collects yet, when it is resized, then its first frame has the new size`() = runTest {
        // Arrange
        val screen = testLiveScreen { ShownText(text = TEXT) }

        // Act
        screen.resize(setup = resizedSetup())

        // Assert
        screen.frames().test {
            assertEquals(expected = RESIZED_ROOT_DP, actual = awaitItem().rootSize())
        }
    }

    @Test
    fun `given an open screen, when another thread resizes it, then a later frame keeps its remembered state`() =
        runTest {
            // Arrange
            var instances = 0
            val screen = testLiveScreen {
                val instance = remember { ++instances }
                ShownText(text = "instance $instance")
            }

            screen.frames().test {
                val first = awaitItem().sent()
                advanceUntilIdle()

                // Act
                withContext(context = Dispatchers.Default) { screen.resize(setup = resizedSetup()) }
                val second = awaitItem()

                // Assert
                assertTrue(actual = second.sent().revision > first.revision)
                assertEquals(expected = RESIZED_ROOT_DP, actual = second.rootSize())
                assertEquals(expected = listOf("instance 1"), actual = second.shown().texts)
            }
        }

    @Test
    fun `given a frame out and two resizes, when it is acknowledged, then one frame has the newest size only`() =
        runTest {
            // Arrange
            val composedSizes = mutableListOf<IntSize>()
            val screen = testLiveScreen(options = LiveScreenTestOptions(window = SendWindow())) {
                val size = LocalWindowInfo.current.containerSize
                SideEffect { composedSizes += size }
                ShownText(text = TEXT)
            }

            screen.frames().test {
                val first = awaitItem().sent()

                // Act
                screen.resize(setup = resizedSetup(widthPx = MIDDLE_WIDTH_PX))
                advanceUntilIdle()
                screen.resize(setup = resizedSetup())
                advanceUntilIdle()
                expectNoEvents()
                screen.applied(revision = first.revision, shown = true)
                val second = awaitItem()
                advanceUntilIdle()

                // Assert
                assertEquals(expected = RESIZED_ROOT_DP, actual = second.rootSize())
                assertEquals(
                    expected = listOf(
                        IntSize(width = DEFAULT_SCENE_WIDTH_PX, height = DEFAULT_SCENE_HEIGHT_PX),
                        IntSize(width = RESIZED_WIDTH_PX, height = RESIZED_HEIGHT_PX),
                    ),
                    actual = composedSizes,
                )
                expectNoEvents()
            }
        }

    @Test
    fun `given an open screen, when it is resized to the setup it has, then no frame is sent`() = runTest {
        // Arrange
        val screen = testLiveScreen { ConsumerComponent(catalogVersion = SESSION_CATALOG, name = CARD) }

        screen.frames().test {
            awaitItem()

            // Act
            screen.resize(setup = liveSetup())
            advanceUntilIdle()

            // Assert
            expectNoEvents()
        }
    }

    @Test
    fun `given an open screen, when it is resized with another density, then its frame is in the new density`() =
        runTest {
            // Arrange
            val screen = testLiveScreen { ShownText(text = TEXT) }

            screen.frames().test {
                awaitItem()

                // Act
                screen.resize(setup = denseSetup())
                val resized = awaitItem()

                // Assert
                assertEquals(expected = DENSE_ROOT_DP, actual = resized.rootSize())
            }
        }

    @Test
    fun `given a measured component that fills the screen, when resized, then it is pending until measured again`() =
        runTest {
            // Arrange
            val screen = testLiveScreen { ConsumerComponent(catalogVersion = SESSION_CATALOG, name = CARD) }

            screen.frames().test {
                val first = awaitItem()
                screen.measureCard(frame = first, width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)
                val settled = awaitItem()

                // Act
                screen.resize(setup = resizedSetup())
                val resized = awaitItem()
                screen.measureCard(frame = resized, width = NEW_CARD_WIDTH_DP, height = NEW_CARD_HEIGHT_DP)
                val measuredAgain = awaitItem()

                // Assert
                assertFalse(actual = settled.sent().pending)
                assertTrue(actual = resized.sent().pending)
                assertFalse(actual = resized.component(name = CARD).measured)
                assertFalse(actual = measuredAgain.sent().pending)
                assertEquals(expected = NEW_CARD_HEIGHT_DP, actual = measuredAgain.component(name = CARD).height)
            }
        }

    @Test
    fun `given a measured component under its own limits, when resized, then it keeps its measured size`() = runTest {
        // Arrange
        val screen = limitedCardScreen()

        screen.frames().test {
            val first = awaitItem()
            screen.measureCard(frame = first, width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)
            awaitItem()

            // Act
            screen.resize(setup = resizedSetup())
            val resized = awaitItem()

            // Assert
            val card = resized.component(name = CARD)
            assertFalse(actual = resized.sent().pending)
            assertTrue(actual = card.measured)
            assertEquals(expected = CARD_WIDTH_DP to CARD_HEIGHT_DP, actual = card.width to card.height)
        }
    }

    @Test
    fun `given a measured component under its own limits, when the density changes, then it is measured anew`() =
        runTest {
            // Arrange
            val screen = limitedCardScreen()

            screen.frames().test {
                screen.measureCard(frame = awaitItem(), width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)
                awaitItem()

                // Act
                screen.resize(setup = denseSetup())
                val dense = awaitItem()

                // Assert
                assertTrue(actual = dense.sent().pending)
                assertFalse(actual = dense.component(name = CARD).measured)
            }
        }

    @Test
    fun `given a new density applied, when a report for the old one arrives, then it is ignored`() = runTest {
        // Arrange
        val screen = limitedCardScreen()

        screen.frames().test {
            screen.measureCard(frame = awaitItem(), width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)
            val settled = awaitItem()
            screen.resize(setup = denseSetup())
            awaitItem()

            // Act
            screen.measureCard(frame = settled, width = NEW_CARD_WIDTH_DP, height = NEW_CARD_HEIGHT_DP)
            advanceUntilIdle()

            // Assert
            expectNoEvents()
        }
    }

    @Test
    fun `given a component measured at 120 dp, when the density doubles, then it is still 120 dp and pending`() =
        runTest {
            // Arrange
            val screen = limitedCardScreen()

            screen.frames().test {
                screen.measureCard(frame = awaitItem(), width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)
                awaitItem()

                // Act
                screen.resize(setup = liveSetup().withDensity(density = DENSE_DENSITY))
                val dense = awaitItem()

                // Assert
                val card = dense.component(name = CARD)
                assertTrue(actual = dense.sent().pending)
                assertEquals(expected = CARD_WIDTH_DP to CARD_HEIGHT_DP, actual = card.width to card.height)
            }
        }

    @Test
    fun `given a measured slot, when the density doubles, then its space and its content keep their dp`() = runTest {
        // Arrange
        val screen = markedSlotScreen()
        val space = SlotSpace(maxWidth = SLOT_WIDTH_DP, maxHeight = SLOT_HEIGHT_DP)

        screen.frames().test {
            val first = awaitItem()
            screen.measured(
                revision = first.sent().revision,
                components = listOf(
                    first.reportOf(
                        name = CARD,
                        width = CARD_WIDTH_DP,
                        height = CARD_HEIGHT_DP,
                        slots = mapOf(CONTENT_SLOT to space),
                    ),
                ),
            )
            awaitItem()

            // Act
            screen.resize(setup = denseSetup())
            val dense = awaitItem()

            // Assert
            val slot = dense.component(name = CARD).slots.getValue(key = CONTENT_SLOT)
            val mark = slot.nodes.single()
            assertEquals(expected = space, actual = slot.space)
            assertEquals(expected = SLOT_WIDTH_DP to SLOT_HEIGHT_DP, actual = slot.width to slot.height)
            assertEquals(expected = MARK_X_DP to MARK_Y_DP, actual = mark.x to mark.y)
        }
    }

    @Test
    fun `given a fractional size, when the density goes up and back, then it is not rounded twice`() = runTest {
        // Arrange
        val screen = limitedCardScreen()

        screen.frames().test {
            screen.measureCard(frame = awaitItem(), width = FRACTIONAL_WIDTH_DP, height = CARD_HEIGHT_DP)
            awaitItem()

            // Act
            screen.resize(setup = oddSetup())
            val odd = awaitItem()
            screen.resize(setup = liveSetup())
            val back = awaitItem()

            // Assert
            assertEquals(expected = NEAREST_ODD_WIDTH_DP, actual = odd.component(name = CARD).width)
            assertEquals(expected = WHOLE_WIDTH_DP, actual = back.component(name = CARD).width)
        }
    }

    @Test
    fun `given a size the new density cannot hold, when it changes, then it is laid out as never measured`() =
        runTest {
            // Arrange
            val screen = limitedCardScreen()

            screen.frames().test {
                val first = awaitItem()
                screen.measureCard(frame = first, width = HUGE_WIDTH_DP, height = HUGE_HEIGHT_DP)
                awaitItem()

                // Act
                screen.resize(setup = denseSetup())
                val dense = awaitItem()

                // Assert
                val unmeasured = first.component(name = CARD)
                val card = dense.component(name = CARD)
                assertTrue(actual = dense.sent().pending)
                assertEquals(expected = unmeasured.width to unmeasured.height, actual = card.width to card.height)
            }
        }

    @Test
    fun `given a measured component, when only the font scale changes, then its size stays`() = runTest {
        // Arrange
        val screen = limitedCardScreen()

        screen.frames().test {
            screen.measureCard(frame = awaitItem(), width = FRACTIONAL_WIDTH_DP, height = CARD_HEIGHT_DP)
            awaitItem()

            // Act
            screen.resize(setup = liveSetup().withDensity(density = 1f, fontScale = LARGE_FONT_SCALE))
            val scaled = awaitItem()

            // Assert
            val card = scaled.component(name = CARD)
            assertTrue(actual = scaled.sent().pending)
            assertEquals(expected = WHOLE_WIDTH_DP to CARD_HEIGHT_DP, actual = card.width to card.height)
        }
    }

    @Test
    fun `given a hidden component, when the density changes and it is shown again, then it keeps its dp`() = runTest {
        // Arrange
        var shown by mutableStateOf(value = true)
        val screen = testLiveScreen {
            PlacedWhen(isPlaced = { shown }) { LimitedCard() }
        }

        screen.frames().test {
            screen.measureCard(frame = awaitItem(), width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)
            awaitItem()
            shown = false
            awaitItem()
            screen.resize(setup = denseSetup())
            awaitItem()

            // Act
            shown = true
            val again = awaitItem()

            // Assert
            val card = again.component(name = CARD)
            assertEquals(expected = CARD_WIDTH_DP to CARD_HEIGHT_DP, actual = card.width to card.height)
        }
    }

    @Test
    fun `given a component under a server's own density, when it is reported, then its size is the scene's dp`() =
        runTest {
            // Arrange
            val screen = testLiveScreen {
                CompositionLocalProvider(LocalDensity provides Density(density = DENSE_DENSITY)) {
                    ConsumerComponent(catalogVersion = SESSION_CATALOG, name = CARD)
                }
            }

            screen.frames().test {
                // Act
                screen.measureCard(frame = awaitItem(), width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)
                val measured = awaitItem()

                // Assert
                val card = measured.component(name = CARD)
                assertEquals(expected = CARD_WIDTH_DP to CARD_HEIGHT_DP, actual = card.width to card.height)
            }
        }

    @Composable
    private fun PlacedWhen(isPlaced: () -> Boolean, content: @Composable () -> Unit) {
        Layout(content = content) { measurables, constraints ->
            val placeables = measurables.map { measurable -> measurable.measure(constraints = constraints) }
            layout(width = constraints.maxWidth, height = constraints.maxHeight) {
                if (isPlaced()) placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
            }
        }
    }

    @Composable
    private fun LimitedCard(slots: Map<String, @Composable () -> Unit> = emptyMap()) {
        Box(modifier = Modifier.sizeIn(maxWidth = MOST_CARD_WIDTH, maxHeight = MOST_CARD_HEIGHT)) {
            ConsumerComponent(catalogVersion = SESSION_CATALOG, name = CARD, slots = slots)
        }
    }

    private fun TestScope.limitedCardScreen(): LiveScreen = testLiveScreen { LimitedCard() }

    private fun TestScope.markedSlotScreen(): LiveScreen = testLiveScreen {
        LimitedCard(
            slots = mapOf(
                CONTENT_SLOT to {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                        Box(modifier = Modifier.size(size = MARK_SIDE_DP.dp).background(color = Color.Red))
                    }
                },
            ),
        )
    }

    private fun oddSetup(): SceneSetup = resizedSetup(widthPx = ODD_WIDTH_PX, heightPx = ODD_HEIGHT_PX)
        .withDensity(density = ODD_DENSITY)

    private fun denseSetup(): SceneSetup = resizedSetup(widthPx = DENSE_WIDTH_PX, heightPx = DENSE_HEIGHT_PX)
        .withDensity(density = DENSE_DENSITY)

    private fun resizedSetup(widthPx: Int = RESIZED_WIDTH_PX, heightPx: Int = RESIZED_HEIGHT_PX): SceneSetup =
        liveSetup().copy(widthPx = widthPx, heightPx = heightPx)

    private fun LiveScreen.measureCard(frame: ScreenFrame, width: Float, height: Float) = measured(
        revision = frame.sent().revision,
        components = listOf(frame.reportOf(name = CARD, width = width, height = height)),
    )

    private fun ScreenFrame.rootSize(): Pair<Float, Float> = sent().document.root.let { root ->
        root.width to root.height
    }
}
