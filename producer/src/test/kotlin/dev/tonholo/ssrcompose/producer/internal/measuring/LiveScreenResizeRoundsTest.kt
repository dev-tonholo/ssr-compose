package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import dev.tonholo.ssrcompose.producer.testing.withDensity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SECTION = "Section"
private const val CARD = "Card"
private const val CONTENT_SLOT = "content"
private const val MEASURING_ROUNDS = 2
private const val NESTING_LEVEL = 1
private const val SECTION_WIDTH_DP = 200f
private const val BASE_HEIGHT_DP = 40f
private const val HEIGHT_STEP_DP = 10f
private const val HELD_HEIGHT_DP = 99f
private const val SLOT_BASE_WIDTH_DP = 100f
private const val SLOT_STEP_DP = 10f
private const val SLOT_HEIGHT_DP = 50f
private const val SLOT_CONTENT_HEIGHT_DP = 10
private const val CARD_WIDTH_DP = 120f
private const val CARD_HEIGHT_DP = 40f
private const val WIDTH_TOO_LARGE_WHEN_DENSE_DP = 100_000f
private const val DENSE_DENSITY = 3f
private const val RESIZED_WIDTH_PX = 600
private const val RESIZED_HEIGHT_PX = 500
private const val DRAG_STEPS = 10
private const val DRAG_STEP_PX = 50
private val MOST_SECTION_WIDTH = 200.dp
private val MOST_SECTION_HEIGHT = 100.dp

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenResizeRoundsTest {
    @Test
    fun `given a dragged window, when ten sizes arrive before it settles, then only the last one is not pending`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = testLiveScreen(
                options = LiveScreenTestOptions(measuringObserver = observer, window = SendWindow()),
            ) {
                Card()
            }
            val widths = List(size = DRAG_STEPS) { step -> liveSetup().widthPx + (step + 1) * DRAG_STEP_PX }
            val pendingWhileDragging = mutableListOf<Boolean>()

            screen.frames().test {
                measureAndAcknowledge(screen = screen, frame = awaitItem())
                var held = awaitItem()

                // Act
                widths.forEach { width ->
                    screen.resize(setup = liveSetup().copy(widthPx = width))
                    measureAndAcknowledge(screen = screen, frame = held)
                    held = awaitItem()
                    pendingWhileDragging += held.sent().pending
                }
                measureAndAcknowledge(screen = screen, frame = held)
                val settled = awaitItem()

                // Assert
                assertEquals(expected = List(size = DRAG_STEPS) { true }, actual = pendingWhileDragging)
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
                assertFalse(actual = settled.sent().pending)
                assertEquals(expected = widths.last().toFloat(), actual = settled.component(name = CARD).width)
            }
        }

    @Test
    fun `given a held report, when a resize leaves its component's space alone, then the reported size is kept`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = sectionScreen(
                observer = observer,
                modifier = Modifier.sizeIn(maxWidth = MOST_SECTION_WIDTH, maxHeight = MOST_SECTION_HEIGHT),
            )
            val limit = NESTING_LEVEL + MEASURING_ROUNDS

            screen.frames().test {
                val initial = awaitItem()
                reportSection(screen = screen, frame = initial, height = BASE_HEIGHT_DP, slotStep = 0)
                val latest = sendPingPongRounds(screen = screen, startFrame = awaitItem(), steps = 1..limit)
                reportSection(screen = screen, frame = latest, height = HELD_HEIGHT_DP, slotStep = limit)
                runCurrent()
                expectNoEvents()

                // Act
                screen.resize(setup = liveSetup().copy(widthPx = RESIZED_WIDTH_PX, heightPx = RESIZED_HEIGHT_PX))
                val resized = awaitItem()

                // Assert
                assertEquals(expected = HELD_HEIGHT_DP, actual = resized.component(name = SECTION).height)
            }
        }

    @Test
    fun `given a layout that never settles, when it is resized once, then it still reaches the round limit`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = sectionScreen(observer = observer)
            val limit = NESTING_LEVEL + MEASURING_ROUNDS

            screen.frames().test {
                val initial = awaitItem()
                reportSection(screen = screen, frame = initial, height = BASE_HEIGHT_DP, slotStep = 0)
                sendPingPongRounds(screen = screen, startFrame = awaitItem(), steps = 1 until limit)
                screen.resize(setup = liveSetup().copy(widthPx = RESIZED_WIDTH_PX, heightPx = RESIZED_HEIGHT_PX))
                val resized = awaitItem()

                // Act
                val belowLimit = sendPingPongRounds(screen = screen, startFrame = resized, steps = limit..<2 * limit - 1)
                val notSettledBelowLimit = observer.layoutNotSettled
                val atLimit = sendPingPongRounds(
                    screen = screen,
                    startFrame = belowLimit,
                    steps = 2 * limit - 1..2 * limit - 1,
                )

                // Assert
                assertEquals(expected = 0, actual = notSettledBelowLimit)
                assertTrue(actual = belowLimit.sent().pending)
                assertFalse(actual = atLimit.sent().pending)
                assertEquals(expected = 1, actual = observer.layoutNotSettled)
            }
        }

    @Test
    fun `given a size too large for the new density, when another never settles, then the screen stays pending`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = sectionScreen(observer = observer, besideSection = { Card() })
            val limit = NESTING_LEVEL + MEASURING_ROUNDS

            screen.frames().test {
                val initial = awaitItem()
                reportCard(screen = screen, frame = initial, width = WIDTH_TOO_LARGE_WHEN_DENSE_DP)
                reportSection(screen = screen, frame = initial, height = BASE_HEIGHT_DP, slotStep = 0)
                awaitItem()
                screen.resize(setup = liveSetup().withDensity(density = DENSE_DENSITY))
                val dense = awaitItem()

                // Act
                val pastLimit = sendPingPongRounds(screen = screen, startFrame = dense, steps = 1..limit + 2)
                reportCard(screen = screen, frame = pastLimit, width = CARD_WIDTH_DP)
                val cardMeasured = awaitItem()

                // Assert
                assertTrue(actual = pastLimit.sent().pending)
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
                assertEquals(expected = CARD_WIDTH_DP, actual = cardMeasured.component(name = CARD).width)
            }
        }

    private fun TestScope.sectionScreen(
        observer: FakeMeasuringObserver,
        modifier: Modifier = Modifier,
        besideSection: @Composable () -> Unit = {},
    ): LiveScreen = testLiveScreen(
        options = LiveScreenTestOptions(measuringRounds = MEASURING_ROUNDS, measuringObserver = observer),
    ) {
        besideSection()
        Box(modifier = modifier) {
            ConsumerComponent(
                catalogVersion = SESSION_CATALOG,
                name = SECTION,
                slots = mapOf(
                    CONTENT_SLOT to {
                        Box(modifier = Modifier.fillMaxWidth().height(height = SLOT_CONTENT_HEIGHT_DP.dp))
                    },
                ),
            )
        }
    }

    @Composable
    private fun Card() = ConsumerComponent(catalogVersion = SESSION_CATALOG, name = CARD)

    private fun reportCard(screen: LiveScreen, frame: ScreenFrame, width: Float) = screen.measured(
        revision = frame.sent().revision,
        components = listOf(frame.reportOf(name = CARD, width = width, height = CARD_HEIGHT_DP)),
    )

    private fun measureAndAcknowledge(screen: LiveScreen, frame: ScreenFrame) {
        val width = checkNotNull(frame.component(name = CARD).maxWidth)
        reportCard(screen = screen, frame = frame, width = width)
        screen.applied(revision = frame.sent().revision, shown = false)
    }

    private suspend fun ReceiveTurbine<ScreenFrame>.sendPingPongRounds(
        screen: LiveScreen,
        startFrame: ScreenFrame,
        steps: IntRange,
    ): ScreenFrame {
        var latest = startFrame
        for (step in steps) {
            reportSection(
                screen = screen,
                frame = latest,
                height = BASE_HEIGHT_DP + step * HEIGHT_STEP_DP,
                slotStep = step,
            )
            latest = awaitItem()
        }
        return latest
    }

    private fun reportSection(screen: LiveScreen, frame: ScreenFrame, height: Float, slotStep: Int) {
        val space = SlotSpace(maxWidth = SLOT_BASE_WIDTH_DP + slotStep * SLOT_STEP_DP, maxHeight = SLOT_HEIGHT_DP)
        screen.measured(
            revision = frame.sent().revision,
            components = listOf(
                frame.reportOf(
                    name = SECTION,
                    width = SECTION_WIDTH_DP,
                    height = height,
                    slots = mapOf(CONTENT_SLOT to space),
                ),
            ),
        )
    }
}
