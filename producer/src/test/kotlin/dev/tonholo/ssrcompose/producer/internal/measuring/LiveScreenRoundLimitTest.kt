package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testDevice
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val SECTION = "Section"
private const val CARD = "Card"
private const val CONTENT_SLOT = "content"
private const val MEASURING_ROUNDS = 2
private const val NESTING_LEVEL = 1
private const val ANIMATING_REPORTS = 10
private const val BURST_REPORTS = 6
private const val UNKNOWN_ID = -999
private const val OVERSIZED_DP = 100_000f
private const val DENSE_DENSITY = 3.5f
private const val DENSE_SCREEN_PX = 2_000
private const val SECTION_WIDTH_DP = 200f
private const val BASE_HEIGHT_DP = 40f
private const val HEIGHT_STEP_DP = 10f
private const val FINAL_HEIGHT_DP = 99f
private const val SLOT_BASE_WIDTH_DP = 100f
private const val SLOT_STEP_DP = 10f
private const val SLOT_HEIGHT_DP = 50f
private const val INITIAL_SLOT_TEXT_HEIGHT_DP = 10
private val HOLD_DURATION = 1.seconds
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenRoundLimitTest {
    @Test
    fun `given a ping-pong layout, when reports reach nesting plus measuring rounds, then it sends not pending`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val setup = SceneSetup(
                widthPx = DENSE_SCREEN_PX,
                heightPx = DENSE_SCREEN_PX,
                density = Density(density = DENSE_DENSITY, fontScale = 1f),
                layoutDirection = LayoutDirection.Ltr,
                device = testDevice(density = DENSE_DENSITY),
            )
            val screen = testLiveScreen(
                setup = setup,
                options = LiveScreenTestOptions(
                    measuringRounds = MEASURING_ROUNDS,
                    measuringObserver = observer,
                ),
            ) {
                ConsumerComponent(
                    catalogVersion = CATALOG,
                    name = SECTION,
                    slots = mapOf(
                        CONTENT_SLOT to {
                            Box(modifier = Modifier.fillMaxWidth().height(height = INITIAL_SLOT_TEXT_HEIGHT_DP.dp))
                        },
                    ),
                )
            }
            val limit = NESTING_LEVEL + MEASURING_ROUNDS

            screen.frames().test {
                val initial = reportInitialSection(screen = screen, frame = awaitItem())

                // Act
                val latest = sendPingPongRounds(screen = screen, startFrame = initial, rounds = limit)

                // Assert
                assertFalse(actual = latest.sent().pending)
                assertEquals(
                    expected = BASE_HEIGHT_DP + limit * HEIGHT_STEP_DP,
                    actual = latest.component(name = SECTION).height,
                )
                assertEquals(expected = 1, actual = observer.layoutNotSettled)
            }
        }

    @Test
    fun `given slot content changing each frame, when stale reports reach limit, then it holds and settles after 1s`() =
        runTest {
            // Arrange
            var slotHeight by mutableStateOf(value = INITIAL_SLOT_TEXT_HEIGHT_DP)
            val observer = FakeMeasuringObserver()
            val space = mapOf(CONTENT_SLOT to SlotSpace(maxWidth = SLOT_BASE_WIDTH_DP, maxHeight = SLOT_HEIGHT_DP))
            val screen = pingPongScreen(observer = observer, slotHeight = { slotHeight })
            val limit = NESTING_LEVEL + MEASURING_ROUNDS

            screen.frames().test {
                reportInitialSection(screen = screen, frame = awaitItem(), slots = space)
                slotHeight += 1
                var previous = awaitItem()
                reportSection(
                    screen = screen,
                    report = SectionReport(
                        frame = previous, revision = previous.sent().revision, height = BASE_HEIGHT_DP, slots = space,
                    ),
                )
                screen.applied(revision = previous.sent().revision, shown = false)
                previous = awaitItem()

                // Act
                val lastLateFrame = sendLateReports(
                    screen = screen,
                    startFrame = previous,
                    rounds = limit,
                    slots = space,
                    onFrame = { slotHeight += 1 },
                )
                val heldFrame = awaitItem()
                assertFalse(actual = heldFrame.sent().pending)
                assertEquals(expected = 1, actual = observer.layoutNotSettled)
                reportSection(
                    screen = screen,
                    report = SectionReport(
                        frame = heldFrame,
                        revision = lastLateFrame.sent().revision - 1,
                        height = FINAL_HEIGHT_DP,
                        slots = space,
                    ),
                )
                advanceTimeBy(delayTime = HOLD_DURATION)
                val releasedPending = awaitItem()
                assertTrue(actual = releasedPending.sent().pending)
                reportSection(
                    screen = screen,
                    report = SectionReport(
                        frame = releasedPending,
                        revision = releasedPending.sent().revision,
                        height = FINAL_HEIGHT_DP,
                        slots = space,
                    ),
                )
                screen.applied(revision = releasedPending.sent().revision, shown = false)
                val settled = awaitItem()

                // Assert
                assertFalse(actual = settled.sent().pending)
                assertEquals(expected = FINAL_HEIGHT_DP, actual = settled.component(name = SECTION).height)
                assertEquals(expected = 1, actual = observer.layoutNotSettled)
            }
        }

    @Test
    fun `given an animating component with no slot content, when many reports arrive, then it never hits the limit`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = testLiveScreen(
                options = LiveScreenTestOptions(measuringRounds = MEASURING_ROUNDS, measuringObserver = observer),
            ) {
                ConsumerComponent(catalogVersion = CATALOG, name = CARD)
            }

            screen.frames().test {
                var latest = awaitItem()

                // Act
                repeat(times = ANIMATING_REPORTS) { step ->
                    screen.measured(
                        revision = latest.sent().revision,
                        components = listOf(
                            latest.reportOf(
                                name = CARD,
                                width = SECTION_WIDTH_DP,
                                height = BASE_HEIGHT_DP + (step + 1) * HEIGHT_STEP_DP,
                            ),
                        ),
                    )
                    latest = awaitItem()
                    assertFalse(actual = latest.sent().pending)
                }

                // Assert
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
            }
        }

    @Test
    fun `given a burst of late reports naming one older revision, when they arrive, then they count as one round`() =
        runTest {
            // Arrange
            var slotHeight by mutableStateOf(value = INITIAL_SLOT_TEXT_HEIGHT_DP)
            val observer = FakeMeasuringObserver()
            val space = mapOf(CONTENT_SLOT to SlotSpace(maxWidth = SLOT_BASE_WIDTH_DP, maxHeight = SLOT_HEIGHT_DP))
            val screen = pingPongScreen(observer = observer, slotHeight = { slotHeight })
            val limit = NESTING_LEVEL + MEASURING_ROUNDS

            screen.frames().test {
                val second = reportInitialSection(screen = screen, frame = awaitItem(), slots = space)
                slotHeight += 1
                var previous = awaitItem()
                assertTrue(actual = previous.sent().pending)

                // Act
                repeat(times = BURST_REPORTS) { step ->
                    reportSection(
                        screen = screen,
                        report = SectionReport(
                            frame = second,
                            revision = second.sent().revision,
                            height = BASE_HEIGHT_DP + step * HEIGHT_STEP_DP,
                            slots = space,
                        ),
                    )
                    advanceUntilIdle()
                }
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
                sendLateReports(
                    screen = screen,
                    startFrame = previous,
                    rounds = limit - 1,
                    slots = space,
                ) { slotHeight += 1 }
                val held = awaitItem()

                // Assert
                assertFalse(actual = held.sent().pending)
                assertEquals(expected = 1, actual = observer.layoutNotSettled)
            }
        }

    @Test
    fun `given rounds below the limit, when contextChanged is called, then the count resets`() = runTest {
        // Arrange
        val observer = FakeMeasuringObserver()
        val screen = pingPongScreen(observer = observer)
        val limit = NESTING_LEVEL + MEASURING_ROUNDS

        screen.frames().test {
            val initial = reportInitialSection(screen = screen, frame = awaitItem())
            sendPingPongRounds(screen = screen, startFrame = initial, rounds = limit - 1)

            // Act
            screen.contextChanged()
            val afterContext = awaitItem()
            val latest = sendPingPongRounds(
                screen = screen,
                startFrame = afterContext,
                rounds = limit - 1,
                stepOffset = limit,
            )

            // Assert
            assertTrue(actual = latest.sent().pending)
            assertEquals(expected = 0, actual = observer.layoutNotSettled)
        }
    }

    @Test
    fun `given one round below limit, when unknown-id or oversized report arrives, then limit is not reached`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val setup = SceneSetup(
                widthPx = DENSE_SCREEN_PX,
                heightPx = DENSE_SCREEN_PX,
                density = Density(density = DENSE_DENSITY, fontScale = 1f),
                layoutDirection = LayoutDirection.Ltr,
                device = testDevice(density = DENSE_DENSITY),
            )
            val screen = testLiveScreen(
                setup = setup,
                options = LiveScreenTestOptions(
                    measuringRounds = MEASURING_ROUNDS,
                    measuringObserver = observer,
                ),
            ) {
                ConsumerComponent(
                    catalogVersion = CATALOG,
                    name = SECTION,
                    slots = mapOf(
                        CONTENT_SLOT to {
                            Box(modifier = Modifier.fillMaxWidth().height(height = INITIAL_SLOT_TEXT_HEIGHT_DP.dp))
                        },
                    ),
                )
            }
            val limit = NESTING_LEVEL + MEASURING_ROUNDS

            screen.frames().test {
                val initial = reportInitialSection(screen = screen, frame = awaitItem())
                val nearLimit = sendPingPongRounds(screen = screen, startFrame = initial, rounds = limit - 1)

                // Act
                screen.measured(
                    revision = nearLimit.sent().revision,
                    components = listOf(Measurement(id = UNKNOWN_ID, width = SECTION_WIDTH_DP, height = BASE_HEIGHT_DP)),
                )
                screen.measured(
                    revision = nearLimit.sent().revision,
                    components = listOf(
                        nearLimit.reportOf(name = SECTION, width = OVERSIZED_DP, height = BASE_HEIGHT_DP),
                    ),
                )
                advanceUntilIdle()

                // Assert
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
                expectNoEvents()
            }
        }

    private fun TestScope.pingPongScreen(
        observer: FakeMeasuringObserver,
        slotHeight: () -> Int = { INITIAL_SLOT_TEXT_HEIGHT_DP },
    ): LiveScreen = testLiveScreen(
        options = LiveScreenTestOptions(measuringRounds = MEASURING_ROUNDS, measuringObserver = observer),
    ) {
        ConsumerComponent(
            catalogVersion = CATALOG,
            name = SECTION,
            slots = mapOf(
                CONTENT_SLOT to {
                    Box(modifier = Modifier.fillMaxWidth().height(height = slotHeight().dp))
                },
            ),
        )
    }

    private suspend fun ReceiveTurbine<ScreenFrame>.reportInitialSection(
        screen: LiveScreen,
        frame: ScreenFrame,
        slots: Map<String, SlotSpace> = mapOf(
            CONTENT_SLOT to SlotSpace(maxWidth = SLOT_BASE_WIDTH_DP, maxHeight = SLOT_HEIGHT_DP),
        ),
    ): ScreenFrame {
        screen.measured(
            revision = frame.sent().revision,
            components = listOf(
                frame.reportOf(
                    name = SECTION,
                    width = SECTION_WIDTH_DP,
                    height = BASE_HEIGHT_DP,
                    slots = slots,
                ),
            ),
        )
        return awaitItem()
    }

    private suspend fun ReceiveTurbine<ScreenFrame>.sendPingPongRounds(
        screen: LiveScreen,
        startFrame: ScreenFrame,
        rounds: Int,
        stepOffset: Int = 0,
    ): ScreenFrame {
        var latest = startFrame
        repeat(times = rounds) { round ->
            val step = (stepOffset + round + 1).toFloat()
            screen.measured(
                revision = latest.sent().revision,
                components = listOf(
                    latest.reportOf(
                        name = SECTION,
                        width = SECTION_WIDTH_DP,
                        height = BASE_HEIGHT_DP + step * HEIGHT_STEP_DP,
                        slots = mapOf(
                            CONTENT_SLOT to SlotSpace(
                                maxWidth = SLOT_BASE_WIDTH_DP + step * SLOT_STEP_DP,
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

    private data class SectionReport(
        val frame: ScreenFrame,
        val revision: Long,
        val height: Float,
        val slots: Map<String, SlotSpace>,
    )

    private suspend fun ReceiveTurbine<ScreenFrame>.sendLateReports(
        screen: LiveScreen,
        startFrame: ScreenFrame,
        rounds: Int,
        slots: Map<String, SlotSpace>,
        onFrame: () -> Unit,
    ): ScreenFrame {
        var previous = startFrame
        repeat(times = rounds) { round ->
            onFrame()
            val next = awaitItem()
            assertTrue(actual = next.sent().pending)
            reportSection(
                screen = screen,
                report = SectionReport(
                    frame = previous,
                    revision = previous.sent().revision,
                    height = BASE_HEIGHT_DP + (round + 1) * HEIGHT_STEP_DP,
                    slots = slots,
                ),
            )
            previous = next
        }
        return previous
    }

    private fun reportSection(screen: LiveScreen, report: SectionReport) {
        screen.measured(
            revision = report.revision,
            components = listOf(
                report.frame.reportOf(
                    name = SECTION,
                    width = SECTION_WIDTH_DP,
                    height = report.height,
                    slots = report.slots,
                ),
            ),
        )
    }
}
