package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SECTION = "Section"
private const val CONTENT = "content"
private const val COLLAPSED_WIDTH = 80f
private const val EXPANDED_WIDTH = 160f
private const val CONTENT_HEIGHT = 10f
private const val TOP_LEVEL_COMPONENT_DEPTH = 1
private const val EXTRA_ROUNDS = 4
private const val ROUND_LIMIT = TOP_LEVEL_COMPONENT_DEPTH + EXTRA_ROUNDS
private val HOLD_DURATION = 1.seconds
private val ONE_TICK = 1.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenAlternatingOwnersTest {
    @Test
    fun `given rules one to three, when trees alternate reports, then each burst ends with a collapsed frame`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = testLiveScreen(
                options = LiveScreenTestOptions(measuringObserver = observer, measuringRounds = EXTRA_ROUNDS),
            ) {
                ConsumerComponent(
                    catalogVersion = SESSION_CATALOG,
                    name = SECTION,
                    slots = mapOf(
                        CONTENT to {
                            Box(modifier = Modifier.fillMaxWidth().height(height = CONTENT_HEIGHT.dp))
                        },
                    ),
                )
            }

            screen.frames().test {
                val shown = showCollapsedSection(screen = screen)

                // Act
                screen.reportSection(frame = shown, width = EXPANDED_WIDTH)
                val firstForced = finishBurst(screen = screen, firstPending = awaitItem(), roundLimit = ROUND_LIMIT)
                val callbacksAfterFirstBurst = observer.layoutNotSettled
                screen.reportSection(frame = firstForced, width = EXPANDED_WIDTH)
                runCurrent()
                advanceTimeBy(delayTime = HOLD_DURATION - ONE_TICK)
                runCurrent()
                expectNoEvents()
                val callbacksDuringHold = observer.layoutNotSettled
                advanceTimeBy(delayTime = ONE_TICK)
                val secondForced = finishBurst(screen = screen, firstPending = awaitItem(), roundLimit = ROUND_LIMIT)

                // Assert
                assertCollapsedFrame(frame = firstForced)
                assertCollapsedFrame(frame = secondForced)
                assertEquals(expected = 1, actual = callbacksAfterFirstBurst)
                assertEquals(expected = 1, actual = callbacksDuringHold)
                assertEquals(expected = 2, actual = observer.layoutNotSettled)
            }
        }

    private suspend fun ReceiveTurbine<ScreenFrame>.finishBurst(
        screen: LiveScreen,
        firstPending: ScreenFrame,
        roundLimit: Int,
    ): ScreenFrame {
        var latest = firstPending
        var expectedWidth = EXPANDED_WIDTH
        repeat(times = roundLimit) { round ->
            assertTrue(actual = latest.sent().pending, message = "Expected pending input for round ${round + 1}")
            assertEquals(expected = expectedWidth, actual = latest.slotWidth())
            val ownerWidth = if (latest.slotWidth() == COLLAPSED_WIDTH) EXPANDED_WIDTH else COLLAPSED_WIDTH
            screen.reportSection(frame = latest, width = ownerWidth)
            latest = awaitItem()
            expectedWidth = ownerWidth
        }
        return latest
    }

    private fun assertCollapsedFrame(frame: ScreenFrame) {
        assertFalse(actual = frame.sent().pending, message = "The round limit should force a frame")
        assertEquals(expected = COLLAPSED_WIDTH, actual = frame.component(name = SECTION).width)
        assertEquals(expected = COLLAPSED_WIDTH, actual = frame.slotWidth())
    }

    private suspend fun ReceiveTurbine<ScreenFrame>.showCollapsedSection(screen: LiveScreen): ScreenFrame {
        screen.reportSection(frame = awaitItem(), width = COLLAPSED_WIDTH)
        val sized = awaitItem()
        assertTrue(actual = sized.sent().pending)
        screen.reportSection(frame = sized, width = COLLAPSED_WIDTH)
        screen.applied(revision = sized.sent().revision, shown = false)
        return awaitItem().also { shown ->
            assertFalse(actual = shown.sent().pending)
            assertEquals(expected = COLLAPSED_WIDTH, actual = shown.slotWidth())
        }
    }

    private fun ScreenFrame.slotWidth() = component(name = SECTION).slots.getValue(key = CONTENT).width

    private fun LiveScreen.reportSection(frame: ScreenFrame, width: Float) {
        measured(
            revision = frame.sent().revision,
            components = listOf(
                frame.reportOf(
                    name = SECTION,
                    width = width,
                    height = CONTENT_HEIGHT,
                    slots = mapOf(CONTENT to SlotSpace(maxWidth = width, maxHeight = CONTENT_HEIGHT)),
                ),
            ),
        )
    }
}
