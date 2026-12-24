@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.BuiltBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val DENSITY = 1f
private const val SHOWN_REVISION = 1L
private const val PENDING_REVISION = 2L
private const val CARD_ID = 2
private const val SECOND_ID = 3
private const val SWITCHER_ID = 4
private const val HASH_LAST_PARENT_ID = 29
private const val HASH_FIRST_CHILD_ID = 34
private const val CARD = "Card"
private const val OTHER = "Badge"
private const val CONFIRMED_SLOT = "content"
private const val EXTRA_SLOT = "footer"
private const val TITLE = "title"
private const val OLD_TITLE = "Old"
private const val NEW_TITLE = "New"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val WIDTH_PX = 100
private const val HEIGHT_PX = 40
private const val OFF_BY_ONE_HEIGHT_PX = 41
private const val SLOT_MAX_WIDTH_DP = 80f
private const val SLOT_MAX_WIDTH_PX = 80
private const val OFF_BY_ONE_SLOT_WIDTH_PX = 81
private const val COMPOSITION_ORDER = 0L

class PendingConfirmedTest {
    @Test
    fun `given a pending document whose components match, when first frame flushes, then confirmed is true`() =
        runTest {
            // Arrange
            val space = SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null)
            val node = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(
                    CONFIRMED_SLOT to SlotContent(width = 0f, height = 0f, space = space, nodes = emptyList()),
                ),
            )
            val pending = pendingFrame(
                revision = PENDING_REVISION,
                document = documentOf(node),
            )
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = node,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )
            harness.pendingSizes.slotMeasured(
                copy = SlotCopy(componentId = CARD_ID, slot = CONFIRMED_SLOT, compositionOrder = COMPOSITION_ORDER),
                constraints = Constraints(maxWidth = SLOT_MAX_WIDTH_PX),
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(true), actual = harness.confirmations)
        }

    @Test
    fun `given a pending document with one pixel size difference, when flushed, then confirmed is false`() =
        runTest {
            // Arrange
            val node = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val pending = pendingFrame(
                revision = PENDING_REVISION,
                document = documentOf(node),
            )
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = node,
                size = IntSize(width = WIDTH_PX, height = OFF_BY_ONE_HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given a pending document with one pixel slot space difference, when flushed, then confirmed is false`() =
        runTest {
            // Arrange
            val space = SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null)
            val node = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(
                    CONFIRMED_SLOT to SlotContent(width = 0f, height = 0f, space = space, nodes = emptyList()),
                ),
            )
            val pending = pendingFrame(
                revision = PENDING_REVISION,
                document = documentOf(node),
            )
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = node,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )
            harness.pendingSizes.slotMeasured(
                copy = SlotCopy(componentId = CARD_ID, slot = CONFIRMED_SLOT, compositionOrder = COMPOSITION_ORDER),
                constraints = Constraints(maxWidth = OFF_BY_ONE_SLOT_WIDTH_PX),
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given a pending document with a different shown slot name, when flushed, then confirmed is false`() =
        runTest {
            // Arrange
            val space = SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null)
            val node = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(
                    CONFIRMED_SLOT to SlotContent(width = 0f, height = 0f, space = space, nodes = emptyList()),
                ),
            )
            val pending = pendingFrame(
                revision = PENDING_REVISION,
                document = documentOf(node),
            )
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = node,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )
            harness.pendingSizes.slotMeasured(
                copy = SlotCopy(componentId = CARD_ID, slot = EXTRA_SLOT, compositionOrder = COMPOSITION_ORDER),
                constraints = Constraints(maxWidth = SLOT_MAX_WIDTH_PX),
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given a pending document with an unmeasured shown component, when flushed, then confirmed is false`() =
        runTest {
            // Arrange
            val first = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val unmeasuredSecond = componentNode(id = SECOND_ID, name = OTHER).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = true,
            )
            val harness = pendingHarness(
                pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(first, unmeasuredSecond)),
            )
            harness.pendingSizes.componentMeasured(
                node = first,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given an unmeasured component in an inactive variant, when shown components match, then confirmed is true`() =
        runTest {
            // Arrange
            val visible = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val inactive = componentNode(id = SECOND_ID, name = OTHER).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val switcher = DocumentNode.Switcher(
                id = SWITCHER_ID,
                x = 0f,
                y = 0f,
                width = WIDTH_DP,
                height = HEIGHT_DP,
                selected = 0,
                largestWidth = WIDTH_DP,
                largestHeight = HEIGHT_DP,
                variants = listOf(listOf(visible), listOf(inactive)),
            )
            val harness = pendingHarness(
                pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(switcher)),
            )
            harness.pendingSizes.componentMeasured(
                node = visible,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(true), actual = harness.confirmations)
        }

    @Test
    fun `given a pending document not confirmed on first flush, when measured later, then it is not confirmed`() =
        runTest {
            // Arrange
            val node = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val pending = pendingFrame(
                revision = PENDING_REVISION,
                document = documentOf(node),
            )
            val harness = pendingHarness(pending = pending)
            harness.sendFrame()

            // Act
            harness.pendingSizes.componentMeasured(
                node = node,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given a state-led shown component whose input changed in pending, when flushed, then confirmed is false`() =
        runTest {
            // Arrange
            val shownNode = componentNode(
                id = CARD_ID,
                name = CARD,
                values = mapOf(TITLE to DataValue.Text(value = OLD_TITLE)),
            ).copy(width = WIDTH_DP, height = HEIGHT_DP, measured = true)
            val pendingNode = componentNode(
                id = CARD_ID,
                name = CARD,
                values = mapOf(TITLE to DataValue.Text(value = NEW_TITLE)),
            ).copy(width = WIDTH_DP, height = HEIGHT_DP, measured = false)
            val shown = shownFrame(revision = SHOWN_REVISION, document = documentOf(shownNode), density = DENSITY)
            (val applied, val changes, val confirmed) = DocumentReconciler.reconcile(
                held = shown.applied,
                received = documentOf(pendingNode),
                density = DENSITY,
                pending = true,
            )
            val pending = PendingDocument(
                revision = PENDING_REVISION,
                applied = applied,
                changes = changes,
                confirmed = checkNotNull(confirmed),
                builtBytes = BuiltBytes(screen = 0),
                changedIds = applied.componentIdsDifferingFrom(shown = shown.applied),
            )
            val harness = pendingHarness(
                pending = pending,
                shown = shown,
                stateLedIds = setOf(CARD_ID),
            )
            harness.shownSizes.componentComposed(id = CARD_ID)
            harness.shownSizes.componentMeasured(
                node = shownNode,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given a pending parent that does not show its slot, when child is unmeasured, then confirmed is true`() =
        runTest {
            // Arrange
            val child = componentNode(id = SECOND_ID, name = OTHER).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val parent = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(
                    CONFIRMED_SLOT to SlotContent(width = 0f, height = 0f, space = null, nodes = listOf(child)),
                ),
            )
            val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(parent))
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = parent,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(true), actual = harness.confirmations)
        }

    @Test
    fun `given a pending parent with a matching nested component in its slot, when flushed, then confirmed is true`() =
        runTest {
            // Arrange
            val space = SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null)
            val child = componentNode(id = SECOND_ID, name = OTHER).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val parent = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(
                    CONFIRMED_SLOT to SlotContent(
                        width = SLOT_MAX_WIDTH_DP,
                        height = HEIGHT_DP,
                        space = space,
                        nodes = listOf(child),
                    ),
                ),
            )
            val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(parent))
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = parent,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )
            harness.pendingSizes.slotMeasured(
                copy = SlotCopy(componentId = CARD_ID, slot = CONFIRMED_SLOT, compositionOrder = COMPOSITION_ORDER),
                constraints = Constraints(maxWidth = SLOT_MAX_WIDTH_PX),
            )
            harness.pendingSizes.componentMeasured(
                node = child,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(true), actual = harness.confirmations)
        }

    @Test
    fun `given a pending parent with a mismatched nested component, when flushed, then confirmed is false`() =
        runTest {
            // Arrange
            val space = SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null)
            val child = componentNode(id = SECOND_ID, name = OTHER).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val parent = componentNode(id = CARD_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(
                    CONFIRMED_SLOT to SlotContent(
                        width = SLOT_MAX_WIDTH_DP,
                        height = HEIGHT_DP,
                        space = space,
                        nodes = listOf(child),
                    ),
                ),
            )
            val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(parent))
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = parent,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )
            harness.pendingSizes.slotMeasured(
                copy = SlotCopy(componentId = CARD_ID, slot = CONFIRMED_SLOT, compositionOrder = COMPOSITION_ORDER),
                constraints = Constraints(maxWidth = SLOT_MAX_WIDTH_PX),
            )
            harness.pendingSizes.componentMeasured(
                node = child,
                size = IntSize(width = WIDTH_PX, height = OFF_BY_ONE_HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given a measurement taken for older content, when flushed, then confirmed is false`() =
        runTest {
            // Arrange
            val olderNode = componentNode(
                id = CARD_ID,
                name = CARD,
                values = mapOf(TITLE to DataValue.Text(value = OLD_TITLE)),
            ).copy(width = WIDTH_DP, height = HEIGHT_DP, measured = false)
            val pendingNode = componentNode(
                id = CARD_ID,
                name = CARD,
                values = mapOf(TITLE to DataValue.Text(value = NEW_TITLE)),
            ).copy(width = WIDTH_DP, height = HEIGHT_DP, measured = false)
            val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(pendingNode))
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = olderNode,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given a child id that hashes before its parent, when child is mismatched, then confirmed is false`() =
        runTest {
            // Arrange
            val space = SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null)
            val child = componentNode(id = HASH_FIRST_CHILD_ID, name = OTHER).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val parent = componentNode(id = HASH_LAST_PARENT_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(
                    CONFIRMED_SLOT to SlotContent(
                        width = SLOT_MAX_WIDTH_DP,
                        height = HEIGHT_DP,
                        space = space,
                        nodes = listOf(child),
                    ),
                ),
            )
            val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(parent))
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = parent,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )
            harness.pendingSizes.slotMeasured(
                copy = SlotCopy(
                    componentId = HASH_LAST_PARENT_ID,
                    slot = CONFIRMED_SLOT,
                    compositionOrder = COMPOSITION_ORDER,
                ),
                constraints = Constraints(maxWidth = SLOT_MAX_WIDTH_PX),
            )
            harness.pendingSizes.componentMeasured(
                node = child,
                size = IntSize(width = WIDTH_PX, height = OFF_BY_ONE_HEIGHT_PX),
                density = DENSITY,
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }

    @Test
    fun `given a child id that hashes before its parent, when child is unmeasured, then confirmed is false`() =
        runTest {
            // Arrange
            val space = SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null)
            val child = componentNode(id = HASH_FIRST_CHILD_ID, name = OTHER).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
            )
            val parent = componentNode(id = HASH_LAST_PARENT_ID, name = CARD).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(
                    CONFIRMED_SLOT to SlotContent(
                        width = SLOT_MAX_WIDTH_DP,
                        height = HEIGHT_DP,
                        space = space,
                        nodes = listOf(child),
                    ),
                ),
            )
            val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(parent))
            val harness = pendingHarness(pending = pending)
            harness.pendingSizes.componentMeasured(
                node = parent,
                size = IntSize(width = WIDTH_PX, height = HEIGHT_PX),
                density = DENSITY,
            )
            harness.pendingSizes.slotMeasured(
                copy = SlotCopy(
                    componentId = HASH_LAST_PARENT_ID,
                    slot = CONFIRMED_SLOT,
                    compositionOrder = COMPOSITION_ORDER,
                ),
                constraints = Constraints(maxWidth = SLOT_MAX_WIDTH_PX),
            )

            // Act
            harness.sendFrame()

            // Assert
            assertEquals(expected = listOf(false), actual = harness.confirmations)
        }
}

private class PendingTestHarness(
    private val scope: TestScope,
    val shownSizes: MeasuredSizes,
    val pendingSizes: MeasuredSizes,
    val confirmations: MutableList<Boolean>,
    private val clock: BroadcastFrameClock,
) {
    private var frameTimeNanos = 0L

    fun sendFrame() {
        scope.runCurrent()
        clock.sendFrame(timeNanos = frameTimeNanos++)
        scope.runCurrent()
    }
}

private fun TestScope.pendingHarness(
    pending: PendingDocument,
    shown: dev.tonholo.ssrcompose.consumer.internal.session.SessionState.Showing? = null,
    stateLedIds: Set<Int> = emptySet(),
): PendingTestHarness {
    val clock = BroadcastFrameClock()
    val shownSizes = MeasuredSizes()
    val pendingSizes = MeasuredSizes()
    val confirmations = mutableListOf<Boolean>()
    val owners = mutableStateOf(
        value = ComponentOwners(
            shown = ShownComponents(
                applied = shown?.applied,
                composedIds = shownSizes.composedIds,
                stateLedIds = stateLedIds,
            ),
            latest = pending.applied,
            toPixels = { dp -> dp.toInt() },
            changedIds = pending.changedIds,
        ),
    )
    val collector = MeasureCollector(
        applied = pending.applied,
        changes = pending.changes,
        density = Density(density = DENSITY),
        sources = MeasureSources(
            shown = shownSizes,
            pending = MeasureSources.PendingMeasurements(sizes = pendingSizes, owners = owners),
        ),
        send = {},
    )
    backgroundScope.launch(context = clock) {
        collector.collect(onFirstFlush = { confirmed -> confirmations += confirmed })
    }
    runCurrent()
    return PendingTestHarness(
        scope = this,
        shownSizes = shownSizes,
        pendingSizes = pendingSizes,
        confirmations = confirmations,
        clock = clock,
    )
}
