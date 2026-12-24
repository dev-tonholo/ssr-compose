package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput
import dev.tonholo.ssrcompose.producer.internal.reader.ReadComponent
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

private const val COMPONENT_A = 1
private const val COMPONENT_B = 2
private const val COMPONENT_C = 3
private const val CALLS_OVER_THIRTY = 40
private const val MAX_TWO_MEASUREMENTS = 2
private const val MAX_TEN_MEASUREMENTS = 10
private const val MAX_SLOT_SPACES = 100
private const val WIDTH_DP = 100f
private const val OLD_HEIGHT_DP = 40f
private const val NEW_HEIGHT_DP = 80f
private const val REV_1 = 1L
private const val REV_2 = 2L
private const val REV_3 = 3L
private const val REV_4 = 4L
private const val DISTINCT_REPORTS_OVER_CAP = 65
private const val EVENT_CAP = 64
private const val INITIAL_CONTEXT = 0L
private const val DENSITY_ONE = 1f
private const val MAX_TWO_TRIGGERS = 2
private val TAP_A = ActionId(value = "a")
private val TAP_B = ActionId(value = "b")
private val TAP_C = ActionId(value = "c")

class MeasuringEventQueueTest {
    @Test
    fun `given a full trigger queue, when one more is offered, then it is refused`() {
        // Arrange
        val queue = MeasuringEventQueue(maxTriggers = MAX_TWO_TRIGGERS)
        queue.offerTrigger(action = TAP_A)
        queue.offerTrigger(action = TAP_B)

        // Act
        val queued = queue.offerTrigger(action = TAP_C)

        // Assert
        assertFalse(actual = queued)
        assertEquals(expected = listOf(TAP_A, TAP_B), actual = queue.takeTriggers())
    }

    @Test
    fun `given queued triggers, when the context changes and reports compact, then they are still there`() {
        // Arrange
        val queue = MeasuringEventQueue(maxMeasurements = MAX_TWO_MEASUREMENTS)
        queue.offerTrigger(action = TAP_A)

        // Act
        queue.offer(event = MeasuringEvent.ContextChanged)
        repeat(times = CALLS_OVER_THIRTY) { index ->
            queue.offer(
                event = MeasuringEvent.Reported(
                    revision = REV_1,
                    components = listOf(Measurement(id = index, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
                ),
            )
        }

        // Assert
        assertEquals(expected = listOf(TAP_A), actual = queue.takeTriggers())
    }

    @Test
    fun `given a queued switch, when the context changes, then it is still there`() {
        // Arrange
        val queue = MeasuringEventQueue()
        queue.switches.offer(switcher = COMPONENT_A, variant = 1)

        // Act
        queue.offer(event = MeasuringEvent.ContextChanged)

        // Assert
        assertEquals(expected = mapOf(COMPONENT_A to 1), actual = queue.switches.take())
    }

    @Test
    fun `given 40 single-component calls for distinct components, when drained, then all 40 survive`() {
        // Arrange
        val queue = MeasuringEventQueue()

        // Act
        repeat(times = CALLS_OVER_THIRTY) { index ->
            queue.offer(
                event = MeasuringEvent.Reported(
                    revision = REV_1 + index,
                    components = listOf(
                        Measurement(id = index + 1, width = WIDTH_DP, height = OLD_HEIGHT_DP),
                    ),
                ),
            )
        }
        val drainedIds = queue.takeAll()
            .filterIsInstance<MeasuringEvent.Reported>()
            .flatMap { report -> report.components.map { component -> component.id } }

        // Assert
        assertEquals(expected = (1..CALLS_OVER_THIRTY).toList(), actual = drainedIds)
    }

    @Test
    fun `given out-of-order revisions exceeding bound, when compacted, then latest revision per component wins`() {
        // Arrange
        val queue = MeasuringEventQueue(maxMeasurements = MAX_TWO_MEASUREMENTS, maxSlotSpaces = MAX_SLOT_SPACES)

        // Act
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_3,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = NEW_HEIGHT_DP)),
            ),
        )
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_4,
                components = listOf(Measurement(id = COMPONENT_B, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )
        val measurementsById = queue.takeAll()
            .filterIsInstance<MeasuringEvent.Reported>()
            .flatMap { report -> report.components }
            .associateBy { measurement -> measurement.id }

        // Assert
        assertEquals(expected = NEW_HEIGHT_DP, actual = measurementsById.getValue(key = COMPONENT_A).height)
    }

    @Test
    fun `given out-of-order revisions exceeding bound, when trimmed, then oldest revision is dropped first`() {
        // Arrange
        val queue = MeasuringEventQueue(maxMeasurements = MAX_TWO_MEASUREMENTS, maxSlotSpaces = MAX_SLOT_SPACES)

        // Act
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_2,
                components = listOf(Measurement(id = COMPONENT_B, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_3,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = NEW_HEIGHT_DP)),
            ),
        )
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_4,
                components = listOf(Measurement(id = COMPONENT_C, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )
        val survivingIds = queue.takeAll()
            .filterIsInstance<MeasuringEvent.Reported>()
            .flatMap { report -> report.components.map { component -> component.id } }
            .toSet()

        // Assert
        assertEquals(expected = setOf(COMPONENT_A, COMPONENT_C), actual = survivingIds)
    }

    @Test
    fun `given rising revisions forcing compaction, when drained, then folded revisions are preserved`() {
        // Arrange
        val queue = MeasuringEventQueue(maxMeasurements = MAX_TEN_MEASUREMENTS, maxSlotSpaces = MAX_SLOT_SPACES)

        // Act
        repeat(times = CALLS_OVER_THIRTY) { index ->
            queue.offer(
                event = MeasuringEvent.Reported(
                    revision = REV_1 + index,
                    components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
                ),
            )
        }
        val drained = queue.takeAll()
        val folded = drained.filterIsInstance<MeasuringEvent.FoldedRevisions>().flatMap { it.revisions }
        val surviving = drained.filterIsInstance<MeasuringEvent.Reported>().map { it.revision }

        // Assert
        assertEquals(expected = (REV_1 until REV_1 + CALLS_OVER_THIRTY).toList(), actual = (folded + surviving).sorted())
    }

    @Test
    fun `given equal revisions forcing compaction, when drained, then newest measurement and call count survive`() {
        // Arrange
        val queue = MeasuringEventQueue(maxMeasurements = MAX_TWO_MEASUREMENTS, maxSlotSpaces = MAX_SLOT_SPACES)

        // Act
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = NEW_HEIGHT_DP)),
            ),
        )
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(Measurement(id = COMPONENT_B, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )
        val report = queue.takeAll().filterIsInstance<MeasuringEvent.Reported>().single()
        val componentA = report.components.single { measurement -> measurement.id == COMPONENT_A }

        // Assert
        assertEquals(expected = NEW_HEIGHT_DP, actual = componentA.height)
        assertEquals(expected = 1, actual = report.extraCallsById[COMPONENT_A])
    }

    @Test
    fun `given oversized single-revision batch, when compacted, then oldest entries trim and newest survives`() {
        // Arrange
        val queue = MeasuringEventQueue(maxMeasurements = MAX_TWO_MEASUREMENTS, maxSlotSpaces = MAX_SLOT_SPACES)

        // Act
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(
                    Measurement(id = COMPONENT_B, width = WIDTH_DP, height = OLD_HEIGHT_DP),
                    Measurement(id = COMPONENT_C, width = WIDTH_DP, height = OLD_HEIGHT_DP),
                ),
            ),
        )
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = NEW_HEIGHT_DP)),
            ),
        )
        val survivingIds = queue.takeAll()
            .filterIsInstance<MeasuringEvent.Reported>()
            .flatMap { report -> report.components.map { measurement -> measurement.id } }
            .toSet()

        // Assert
        assertEquals(expected = setOf(COMPONENT_C, COMPONENT_A), actual = survivingIds)
    }

    @Test
    fun `given 65 reports with distinct components and revisions, when compacted, then event count stays within 64`() {
        // Arrange
        val queue = MeasuringEventQueue()

        // Act
        repeat(times = DISTINCT_REPORTS_OVER_CAP) { index ->
            queue.offer(
                event = MeasuringEvent.Reported(
                    revision = REV_1 + index,
                    components = listOf(Measurement(id = index + 1, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
                ),
            )
        }
        val queuedCount = queue.queuedEventCount
        val drained = queue.takeAll()
        val survivingIds = drained
            .filterIsInstance<MeasuringEvent.Reported>()
            .flatMap { report -> report.components.map { measurement -> measurement.id } }
            .toSet()

        // Assert
        assertEquals(expected = true, actual = queuedCount <= EVENT_CAP)
        assertEquals(expected = (1..DISTINCT_REPORTS_OVER_CAP).toSet(), actual = survivingIds)
    }

    @Test
    fun `given a stale report at revision 1 merged with revision 3, when applied, then stale report is ignored`() {
        // Arrange
        val hole = ComponentHole()
        val records = ComponentRecords()
        records.show(
            components = listOf(
                ReadComponent(
                    id = COMPONENT_A,
                    input = ComponentInput(
                        name = "Card",
                        values = emptyMap(),
                        callbacks = emptyMap(),
                        minWidth = 0f,
                        maxWidth = WIDTH_DP,
                        minHeight = 0f,
                        maxHeight = null,
                        slots = emptyMap(),
                        measuringContext = INITIAL_CONTEXT,
                    ),
                    hole = hole,
                    level = 1,
                    inUnspacedSlot = false,
                ),
            ),
        )
        records.numbered(revision = REV_2)
        val applier = ReportApplier(records = records, observer = FakeMeasuringObserver())
        val queue = MeasuringEventQueue()

        // Act
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )
        repeat(times = DISTINCT_REPORTS_OVER_CAP - 1) { index ->
            queue.offer(
                event = MeasuringEvent.Reported(
                    revision = REV_3 + index,
                    components = listOf(Measurement(id = index + 2, width = WIDTH_DP, height = NEW_HEIGHT_DP)),
                ),
            )
        }
        applier.apply(
            events = queue.takeAll(),
            density = Density(density = DENSITY_ONE),
            measuringContext = INITIAL_CONTEXT,
        )

        // Assert
        assertNull(actual = hole.measurement)
    }

    @Test
    fun `given an acknowledgement offered before a report, when drained, then it follows the report`() {
        // Arrange
        val queue = MeasuringEventQueue()
        queue.offer(event = MeasuringEvent.Applied(revision = REV_1, shown = true))
        queue.offer(
            event = MeasuringEvent.Reported(
                revision = REV_1,
                components = listOf(Measurement(id = COMPONENT_A, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
            ),
        )

        // Act
        val drained = queue.takeAll()

        // Assert
        assertEquals(
            expected = listOf(MeasuringEvent.Reported::class, MeasuringEvent.Applied::class),
            actual = drained.map { event -> event::class },
        )
    }

    @Test
    fun `given two acknowledgements, when drained, then only the latest is kept`() {
        // Arrange
        val queue = MeasuringEventQueue()
        queue.offer(event = MeasuringEvent.Applied(revision = REV_1, shown = true))
        queue.offer(event = MeasuringEvent.Applied(revision = REV_2, shown = false))

        // Act
        val drained = queue.takeAll()

        // Assert
        assertEquals(expected = listOf(MeasuringEvent.Applied(revision = REV_2, shown = false)), actual = drained)
    }

    @Test
    fun `given an acknowledgement and reports over the bound, when compacted, then the acknowledgement is kept`() {
        // Arrange
        val queue = MeasuringEventQueue(maxMeasurements = MAX_TWO_MEASUREMENTS, maxSlotSpaces = MAX_SLOT_SPACES)
        queue.offer(event = MeasuringEvent.Applied(revision = REV_1, shown = true))
        repeat(times = CALLS_OVER_THIRTY) { index ->
            queue.offer(
                event = MeasuringEvent.Reported(
                    revision = REV_2 + index,
                    components = listOf(Measurement(id = index + 1, width = WIDTH_DP, height = OLD_HEIGHT_DP)),
                ),
            )
        }

        // Act
        val drained = queue.takeAll()

        // Assert
        assertEquals(
            expected = MeasuringEvent.Applied(revision = REV_1, shown = true),
            actual = drained.last(),
        )
    }

    @Test
    fun `given an acknowledgement waiting, when the context changes, then the acknowledgement is kept`() {
        // Arrange
        val queue = MeasuringEventQueue()
        queue.offer(event = MeasuringEvent.Applied(revision = REV_1, shown = true))

        // Act
        queue.offer(event = MeasuringEvent.ContextChanged)
        val drained = queue.takeAll()

        // Assert
        assertEquals(
            expected = listOf(MeasuringEvent.ContextChanged, MeasuringEvent.Applied(revision = REV_1, shown = true)),
            actual = drained,
        )
    }
}
