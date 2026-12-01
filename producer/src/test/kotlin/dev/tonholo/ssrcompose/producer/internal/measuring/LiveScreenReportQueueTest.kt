package dev.tonholo.ssrcompose.producer.internal.measuring

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val SECTION = "Section"
private const val CONTENT_SLOT = "content"
private const val SHORT_MEASURING_ROUNDS = 1
private const val MESSAGES_PER_WINDOW = 30
private const val MAX_MEASUREMENTS_PER_MESSAGE = 10_000
private const val QUEUE_PAYLOAD_BOUND = MESSAGES_PER_WINDOW * MAX_MEASUREMENTS_PER_MESSAGE
private const val QUEUE_EVENT_BOUND = 64
private const val OVER_BOUND_CALLS = 31
private const val EMPTY_BURST_TO_COMPACT = 65
private const val EMPTY_AND_CONTEXT_COUNT = 500_000
private const val CARD_WIDTH_DP = 120f
private const val BASE_HEIGHT_DP = 40f
private const val HEIGHT_STEP_DP = 10f
private const val LATEST_HEIGHT_DP = 188f
private const val SLOT_WIDTH_DP = 100f
private const val SLOT_STEP_DP = 10f
private const val SLOT_HEIGHT_DP = 50f
private const val SLOT_BOX_HEIGHT_DP = 10
private const val UNKNOWN_ID_OFFSET = 1_000
private val NEAR_HOLD_END = 900.milliseconds
private val REMAINING_HOLD = 200.milliseconds
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenReportQueueTest {
    @Test
    fun `given a held scene thread, when reports exceed payload bound, then queue stays bounded and latest applies`() =
        runTest {
            // Arrange
            val screen = cardScreen()
            val filler = fillerMeasurements()

            screen.frames().test {
                val first = awaitItem()
                val cardId = first.component(name = CARD).id
                val revision = first.sent().revision
                runCurrent()

                // Act
                repeat(times = OVER_BOUND_CALLS) {
                    screen.measured(revision = revision, components = filler)
                }
                screen.measured(
                    revision = revision,
                    components = listOf(
                        Measurement(id = cardId, width = CARD_WIDTH_DP, height = LATEST_HEIGHT_DP),
                    ),
                )
                val queuedBeforeRun = screen.queuedMeasurementCount
                val settled = awaitItem()

                // Assert
                assertTrue(actual = queuedBeforeRun <= QUEUE_PAYLOAD_BOUND)
                assertEquals(expected = LATEST_HEIGHT_DP, actual = settled.component(name = CARD).height)
            }
        }

    @Test
    fun `given a held scene thread, when unknown-id reports force compaction, then observer fires per call`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = cardScreen(observer = observer)
            val filler = fillerMeasurements()

            screen.frames().test {
                val first = awaitItem()
                val revision = first.sent().revision
                runCurrent()

                // Act
                repeat(times = OVER_BOUND_CALLS) {
                    screen.measured(revision = revision, components = filler)
                }
                advanceUntilIdle()

                // Assert
                assertEquals(expected = OVER_BOUND_CALLS, actual = observer.unknownComponents)
            }
        }

    @Test
    fun `given a held scene thread, when 1000000 empty reports and context changes arrive, then queue stays bounded`() =
        runTest {
            // Arrange
            val screen = cardScreen()

            screen.frames().test {
                val first = awaitItem()
                val revision = first.sent().revision
                runCurrent()

                // Act
                repeat(times = EMPTY_AND_CONTEXT_COUNT) {
                    screen.measured(revision = revision, components = emptyList())
                }
                repeat(times = EMPTY_AND_CONTEXT_COUNT) {
                    screen.contextChanged()
                }
                val queuedEventsBeforeRun = screen.queuedEventCount
                val afterContext = awaitItem()

                // Assert
                assertTrue(actual = queuedEventsBeforeRun <= QUEUE_EVENT_BOUND)
                assertTrue(actual = afterContext.sent().pending)
            }
        }

    @Test
    fun `given a screen holding, when an empty-report burst forces compaction before 1s, then hold does not release`() =
        runTest {
            // Arrange
            val screen = testLiveScreen(
                options = LiveScreenTestOptions(measuringRounds = SHORT_MEASURING_ROUNDS),
            ) {
                ConsumerComponent(
                    catalogVersion = CATALOG,
                    name = SECTION,
                    slots = mapOf(
                        CONTENT_SLOT to {
                            Box(modifier = Modifier.fillMaxWidth().height(height = SLOT_BOX_HEIGHT_DP.dp))
                        },
                    ),
                )
            }

            screen.frames().test {
                val revision = reachHold(screen = screen).sent().revision

                // Act
                advanceTimeBy(delayTime = NEAR_HOLD_END)
                runCurrent()
                repeat(times = EMPTY_BURST_TO_COMPACT) {
                    screen.measured(revision = revision, components = emptyList())
                }
                runCurrent()
                advanceTimeBy(delayTime = REMAINING_HOLD)
                runCurrent()

                // Assert
                expectNoEvents()
            }
        }

    private suspend fun ReceiveTurbine<ScreenFrame>.reachHold(screen: LiveScreen): ScreenFrame {
        var latest = awaitItem()
        val initialSpace = mapOf(CONTENT_SLOT to SlotSpace(maxWidth = SLOT_WIDTH_DP, maxHeight = SLOT_HEIGHT_DP))
        screen.measured(
            revision = latest.sent().revision,
            components = listOf(
                latest.reportOf(
                    name = SECTION,
                    width = CARD_WIDTH_DP,
                    height = BASE_HEIGHT_DP,
                    slots = initialSpace,
                ),
            ),
        )
        latest = awaitItem()
        repeat(times = 1 + SHORT_MEASURING_ROUNDS) { round ->
            val step = (round + 1).toFloat()
            screen.measured(
                revision = latest.sent().revision,
                components = listOf(
                    latest.reportOf(
                        name = SECTION,
                        width = CARD_WIDTH_DP,
                        height = BASE_HEIGHT_DP + step * HEIGHT_STEP_DP,
                        slots = mapOf(
                            CONTENT_SLOT to SlotSpace(
                                maxWidth = SLOT_WIDTH_DP + step * SLOT_STEP_DP,
                                maxHeight = SLOT_HEIGHT_DP,
                            ),
                        ),
                    ),
                ),
            )
            latest = awaitItem()
        }
        return latest
    }

    private fun TestScope.cardScreen(observer: FakeMeasuringObserver = FakeMeasuringObserver()): LiveScreen =
        testLiveScreen(options = LiveScreenTestOptions(measuringObserver = observer)) {
            ConsumerComponent(catalogVersion = CATALOG, name = CARD)
        }

    private fun fillerMeasurements(): List<Measurement> = List(size = MAX_MEASUREMENTS_PER_MESSAGE) { index ->
        Measurement(id = index + UNKNOWN_ID_OFFSET, width = CARD_WIDTH_DP, height = BASE_HEIGHT_DP)
    }
}
