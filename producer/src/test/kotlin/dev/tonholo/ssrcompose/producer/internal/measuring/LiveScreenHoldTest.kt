package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.Revisions
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput
import dev.tonholo.ssrcompose.producer.internal.reader.ReadComponent
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead
import dev.tonholo.ssrcompose.producer.internal.reader.SlotSize
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportAtDensityOne
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SECTION = "Section"
private const val CARD = "Card"
private const val CONTENT_SLOT = "content"
private const val EXTRA_SLOT = "extra"
private const val MEASURING_ROUNDS = 2
private const val NESTING_LEVEL = 1
private const val SECTION_WIDTH_DP = 200f
private const val BASE_HEIGHT_DP = 40f
private const val HEIGHT_STEP_DP = 10f
private const val FINAL_HEIGHT_DP = 99f
private const val RECOVERED_HEIGHT_DP = 111f
private const val SLOT_BASE_WIDTH_DP = 100f
private const val SLOT_STEP_DP = 10f
private const val SLOT_HEIGHT_DP = 50f
private const val INITIAL_SLOT_TEXT_HEIGHT_DP = 10
private const val COMPONENT_ID = 1
private const val HELD_SIZE_PX = 250
private const val INITIAL_CONTEXT = 0L
private const val INITIAL_REVISION = 1L
private val HOLD_DURATION = 1.seconds
private val HALF_HOLD = 500.milliseconds
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenHoldTest {
    @Test
    fun `given a screen holding, when a report names slots the component does not give, then only given slots stay`() =
        runTest {
            // Arrange
            val givenSpace = SlotSpace(maxWidth = SLOT_BASE_WIDTH_DP, maxHeight = SLOT_HEIGHT_DP)
            val screen = sectionScreen()

            screen.frames().test {
                val held = reachHoldLimit(screen = screen)

                // Act
                screen.measured(
                    revision = held.sent().revision,
                    components = listOf(
                        held.reportOf(
                            name = SECTION,
                            width = SECTION_WIDTH_DP,
                            height = FINAL_HEIGHT_DP,
                            slots = mapOf(CONTENT_SLOT to givenSpace, EXTRA_SLOT to givenSpace),
                        ),
                    ),
                )
                advanceTimeBy(delayTime = HOLD_DURATION)
                val released = awaitItem()

                // Assert
                val slots = released.component(name = SECTION).slots
                assertEquals(expected = givenSpace, actual = slots[CONTENT_SLOT]?.space)
                assertNull(actual = slots[EXTRA_SLOT])
            }
        }

    @Test
    fun `given a held report for a component, when it leaves the read, then pruneHeld drops it`() {
        // Arrange
        val clock = TestTimeSource()
        val records = ComponentRecords()
        val rounds = MeasuringRounds(limitOffset = 0, clock = clock, observer = FakeMeasuringObserver())
        val numbering = FrameNumbering(revisions = Revisions(), records = records, rounds = rounds)
        val component = readComponent(slots = emptyMap())
        val emptyDoc = ScreenDocument(
            root = DocumentNode.Box(id = 0, x = 0f, y = 0f, width = 0f, height = 0f, children = emptyList()),
        )
        numbering.frameToSend(read = ScreenRead.Document(document = emptyDoc, components = listOf(component)), fontVersion = null)
        rounds.hold(
            id = COMPONENT_ID,
            revision = INITIAL_REVISION,
            measurement = reportAtDensityOne(
                size = IntSize(width = HELD_SIZE_PX, height = HELD_SIZE_PX),
                slots = emptyMap(),
            ),
            givenSlots = emptySet(),
        )

        // Act
        numbering.frameToSend(read = ScreenRead.Document(document = emptyDoc, components = emptyList()), fontVersion = null)

        // Assert
        assertFalse(actual = rounds.isHeld(id = COMPONENT_ID))
    }

    @Test
    fun `given a held report with a slot space, when the slot is no longer given, then pruneHeld drops it`() {
        // Arrange
        val clock = TestTimeSource()
        val records = ComponentRecords()
        val rounds = MeasuringRounds(limitOffset = 0, clock = clock, observer = FakeMeasuringObserver())
        val numbering = FrameNumbering(revisions = Revisions(), records = records, rounds = rounds)
        val slotSize = SlotSize(width = SLOT_BASE_WIDTH_DP, height = SLOT_HEIGHT_DP)
        val withSlot = readComponent(slots = mapOf(CONTENT_SLOT to slotSize))
        val withoutSlot = readComponent(slots = emptyMap())
        val emptyDoc = ScreenDocument(
            root = DocumentNode.Box(id = 0, x = 0f, y = 0f, width = 0f, height = 0f, children = emptyList()),
        )
        numbering.frameToSend(read = ScreenRead.Document(document = emptyDoc, components = listOf(withSlot)), fontVersion = null)
        rounds.hold(
            id = COMPONENT_ID,
            revision = INITIAL_REVISION,
            measurement = reportAtDensityOne(
                size = IntSize(width = HELD_SIZE_PX, height = HELD_SIZE_PX),
                slots = mapOf(
                    CONTENT_SLOT to Constraints(maxWidth = HELD_SIZE_PX, maxHeight = HELD_SIZE_PX),
                ),
            ),
            givenSlots = setOf(CONTENT_SLOT),
        )

        // Act
        numbering.frameToSend(read = ScreenRead.Document(document = emptyDoc, components = listOf(withoutSlot)), fontVersion = null)

        // Assert
        assertEquals(expected = emptySet(), actual = rounds.heldSlots(id = COMPONENT_ID))
    }

    private fun readComponent(slots: Map<String, SlotSize>): ReadComponent = ReadComponent(
        id = COMPONENT_ID,
        input = ComponentInput(
            name = CARD,
            values = emptyMap(),
            callbacks = emptyMap(),
            minWidth = 0f,
            maxWidth = SECTION_WIDTH_DP,
            minHeight = 0f,
            maxHeight = null,
            slots = slots,
            measuringContext = INITIAL_CONTEXT,
        ),
        hole = ComponentHole(),
        level = NESTING_LEVEL,
        inUnspacedSlot = false,
    )

    @Test
    fun `given a manual clock, when a report arrives at 500ms during hold, then it releases 1s after the last report`() =
        runTest {
            // Arrange
            val manualClock = TestTimeSource()
            val space = mapOf(CONTENT_SLOT to SlotSpace(maxWidth = SLOT_BASE_WIDTH_DP, maxHeight = SLOT_HEIGHT_DP))
            val screen = sectionScreen(clock = manualClock)

            screen.frames().test {
                val held = reachHoldLimit(screen = screen)

                // Act
                manualClock += HALF_HOLD
                advanceTimeBy(delayTime = HALF_HOLD)
                runCurrent()
                reportSection(screen = screen, frame = held, height = FINAL_HEIGHT_DP, slots = space)
                runCurrent()
                manualClock += HALF_HOLD
                advanceTimeBy(delayTime = HALF_HOLD)
                runCurrent()
                expectNoEvents()
                manualClock += HALF_HOLD
                advanceTimeBy(delayTime = HALF_HOLD)
                val released = awaitItem()

                // Assert
                assertEquals(expected = FINAL_HEIGHT_DP, actual = released.component(name = SECTION).height)
            }
        }

    @Test
    fun `given a screen holding with a held report, when contextChanged is called, then the hold ends and resets`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = sectionScreen(observer = observer)

            screen.frames().test {
                val held = reachHoldLimit(screen = screen)
                val heldHeight = held.component(name = SECTION).height
                val heldSpace = checkNotNull(held.component(name = SECTION).slots.getValue(key = CONTENT_SLOT).space)
                reportSection(
                    screen = screen,
                    frame = held,
                    height = FINAL_HEIGHT_DP,
                    slots = mapOf(CONTENT_SLOT to heldSpace),
                )
                runCurrent()

                // Act
                screen.contextChanged()
                val afterContext = awaitItem()
                advanceTimeBy(delayTime = HOLD_DURATION)
                advanceUntilIdle()
                reportSection(
                    screen = screen,
                    frame = afterContext,
                    height = RECOVERED_HEIGHT_DP,
                    slots = mapOf(CONTENT_SLOT to heldSpace),
                )
                val settled = awaitItem()

                // Assert
                assertTrue(actual = afterContext.sent().pending)
                assertEquals(expected = heldHeight, actual = afterContext.component(name = SECTION).height)
                assertFalse(actual = settled.sent().pending)
                assertEquals(expected = RECOVERED_HEIGHT_DP, actual = settled.component(name = SECTION).height)
                assertEquals(expected = 1, actual = observer.layoutNotSettled)
            }
        }

    private fun TestScope.sectionScreen(
        observer: FakeMeasuringObserver = FakeMeasuringObserver(),
        clock: TimeSource = testScheduler.timeSource,
        extra: @Composable () -> Unit = {},
    ): LiveScreen = testLiveScreen(
        options = LiveScreenTestOptions(
            measuringRounds = MEASURING_ROUNDS,
            measuringObserver = observer,
            clock = clock,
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
        extra()
    }

    private suspend fun ReceiveTurbine<ScreenFrame>.reachHoldLimit(screen: LiveScreen): ScreenFrame {
        var latest = awaitItem()
        val initialSpace = mapOf(CONTENT_SLOT to SlotSpace(maxWidth = SLOT_BASE_WIDTH_DP, maxHeight = SLOT_HEIGHT_DP))
        reportSection(screen = screen, frame = latest, height = BASE_HEIGHT_DP, slots = initialSpace)
        latest = awaitItem()
        repeat(times = NESTING_LEVEL + MEASURING_ROUNDS) { round ->
            val step = (round + 1).toFloat()
            val space = SlotSpace(maxWidth = SLOT_BASE_WIDTH_DP + step * SLOT_STEP_DP, maxHeight = SLOT_HEIGHT_DP)
            reportSection(
                screen = screen,
                frame = latest,
                height = BASE_HEIGHT_DP + step * HEIGHT_STEP_DP,
                slots = mapOf(CONTENT_SLOT to space),
            )
            latest = awaitItem()
        }
        return latest
    }

    private fun reportSection(
        screen: LiveScreen,
        frame: ScreenFrame,
        height: Float,
        slots: Map<String, SlotSpace>,
    ) {
        screen.measured(
            revision = frame.sent().revision,
            components = listOf(
                frame.reportOf(name = SECTION, width = SECTION_WIDTH_DP, height = height, slots = slots),
            ),
        )
    }
}
