package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.LocalStateLedMeasurements
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.consumer.internal.session.DEVICE
import dev.tonholo.ssrcompose.consumer.internal.session.SessionDocuments
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.unhosted
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val INITIAL_DENSITY = 1f
private const val UPDATED_DENSITY = 2f
internal const val UPDATED_FONT_SCALE = 2f
internal const val SHOWN = 3L
internal const val PENDING = 4L
private const val PANEL = "Panel"
private const val ROW = "Row"
internal const val SLOT = "content"
internal const val PANEL_ID = 2
internal const val ROW_ID = 3
internal const val COLLAPSED = 80
internal const val EXPANDED = 160
private const val ROW_HEIGHT = 10
private const val ROW_WIDTH = 40
private const val CHANGED_WIDTH = 24f
internal const val FRESH_ROW_WIDTH = 30

private val LocalPanel = staticCompositionLocalOf { false }

class PendingOwnershipTest {
    @Test
    fun `given a first document with a closed panel, when pending, then its parent reports the hidden slot`() {
        // Arrange
        val probe = FakeScreen(shown = null, mode = PanelMode.Visibility)
        val panel = panelNode(width = EXPANDED, rows = listOf(changedRow()), measured = false)

        probe.compose { frame ->
            // Act
            probe.hold(document = documentOf(panel))
            frame.measure()

            // Assert
            val expected = Measurement(id = PANEL_ID, width = EXPANDED.toFloat(), height = ROW_HEIGHT.toFloat())
            assertEquals(expected = listOf(expected), actual = probe.reported())
            assertTrue(actual = probe.panelDraws.isEmpty())
        }
    }

    @Test
    fun `given a newer copy added in front, when pending clears the space, then the first copy reports`() {
        // Arrange
        val panel = panelNode(width = COLLAPSED)
        val probe = FakeScreen(shown = documentOf(panel), mode = PanelMode.Copies)
        val asked = panel.copy(measured = false, slots = panel.slots.mapValues { [_, slot] -> slot.copy(space = null) })

        probe.compose { frame ->
            frame.measure()
            probe.expand()
            frame.measure()

            // Act
            probe.hold(document = documentOf(asked))
            frame.measure()

            // Assert
            assertEquals(expected = EXPANDED.toFloat(), actual = probe.reported().single().slots[SLOT]?.maxWidth)
        }
    }

    @Test
    fun `given an off-screen parent with an open slot, when pending, then only its off-screen child composes`() {
        // Arrange
        val row = rowNode()
        val nested = changedRow().copy(id = ROW_ID + 1)
        val panel = panelNode(width = COLLAPSED, rows = listOf(nested, row), measured = false)
        val probe = FakeScreen(shown = documentOf(row), mode = PanelMode.SlotWidth)

        probe.compose { frame ->
            frame.measure()
            probe.rowLocals.clear()

            // Act
            probe.hold(document = documentOf(panel))
            frame.measure()

            // Assert
            assertEquals(expected = listOf(PANEL_ID, nested.id), actual = probe.reported().map(Measurement::id))
            assertEquals(expected = listOf(true), actual = probe.rowLocals)
        }
    }

    @Test
    fun `given an expanded panel, when a sibling changes, then only the sibling is reported`() {
        // Arrange
        val panel = panelNode(width = EXPANDED)
        val probe = FakeScreen(shown = documentOf(panel, rowNode()), mode = PanelMode.Size)

        probe.compose { frame ->
            probe.expand()
            frame.measure()

            // Act
            probe.hold(document = documentOf(panel, changedRow()))
            frame.measure()

            // Assert
            assertEquals(expected = listOf(ROW_ID), actual = probe.reported().map(Measurement::id))
            assertEquals(expected = EXPANDED, actual = probe.panelDraws.last())
        }
    }

    @Test
    fun `given a shown row, when its pending constraint changes, then the old frame stays`() {
        // Arrange
        val probe = FakeScreen(shown = documentOf(rowNode()), mode = PanelMode.Size)

        probe.compose { frame ->
            frame.measure()

            // Act
            probe.hold(document = documentOf(changedRow()))
            frame.measure()

            // Assert
            assertEquals(expected = ROW_WIDTH, actual = probe.rowDraws.last())
            assertEquals(expected = CHANGED_WIDTH, actual = probe.reported().single().width)
            val next = PENDING + 1
            probe.hold(document = documentOf(rowNode().copy(measured = false)), revision = next)
            frame.measure()
            assertEquals(expected = ROW_WIDTH.toFloat(), actual = probe.reported(revision = next).single().width)
            assertTrue(actual = probe.rowDraws.all { it == ROW_WIDTH })
        }
    }

    @Test
    fun `given a shown slot only the live panel opens, when a row arrives, then the row reports`() {
        // Arrange
        val panel = panelNode(width = EXPANDED)
        val probe = FakeScreen(shown = documentOf(panel), mode = PanelMode.Visibility)

        probe.compose { frame ->
            probe.expand()
            frame.measure()

            // Act
            probe.hold(document = documentOf(panelNode(width = EXPANDED, rows = listOf(changedRow()))))
            frame.measure()

            // Assert
            assertEquals(expected = listOf(ROW_ID), actual = probe.reported().map(Measurement::id))
            assertTrue(actual = probe.rowLocals.single())
            assertTrue(actual = probe.rowDraws.isEmpty())
        }
    }

    @Test
    fun `given a pending document, when the shown panel hides its slot, then the report omits it`() {
        // Arrange
        val panel = panelNode(width = EXPANDED)
        val probe = FakeScreen(shown = documentOf(panel), mode = PanelMode.Visibility)

        probe.compose { frame ->
            probe.expand()
            frame.measure()
            probe.hold(document = documentOf(panel, changedRow()))
            frame.measure()
            assertEquals(expected = listOf(ROW_ID), actual = probe.reported().map(Measurement::id))

            // Act
            probe.collapse()
            frame.recompose()

            // Assert
            val reports = probe.reported().filter { it.id == PANEL_ID }
            assertEquals(expected = listOf(emptySet()), actual = reports.map { it.slots.keys })
        }
    }

    @Test
    fun `given a hidden shown slot, when a pending document arrives, then the parent reports`() {
        // Arrange
        val panel = panelNode(width = EXPANDED)
        val probe = FakeScreen(shown = documentOf(panel), mode = PanelMode.Visibility)

        probe.compose { frame ->
            frame.measure()

            // Act
            probe.hold(document = documentOf(panelNode(width = EXPANDED, rows = listOf(changedRow()))))
            frame.recompose()

            // Assert
            assertEquals(expected = listOf(PANEL_ID), actual = probe.reported().map(Measurement::id))
            assertTrue(actual = probe.reported().single().slots.isEmpty())
        }
    }

    @Test
    fun `given a live size queued for the shown frame, when held aside, then the pending frame sends it`() {
        // Arrange
        val panel = panelNode(width = COLLAPSED)
        val probe = FakeScreen(shown = documentOf(panel), mode = PanelMode.Size)

        probe.compose { frame ->
            probe.expand()
            frame.measure()
            assertEquals(expected = EXPANDED.toFloat(), actual = probe.reported(revision = SHOWN).single().width)

            // Act
            probe.hold(document = documentOf(panel, changedRow()))
            frame.recompose()
        }

        // Assert
        val sent = probe.firstSent()
        assertEquals(expected = PENDING, actual = sent.revision)
        assertEquals(expected = EXPANDED.toFloat(), actual = sent.components.single().width)
    }

    @Test
    fun `given changed slot content returning each round, when pending, then its owners alternate`() {
        // Arrange
        val probe = FakeScreen(shown = documentOf(panelNode(width = COLLAPSED)), mode = PanelMode.SlotWidth)

        probe.compose { frame ->
            probe.expand()
            frame.measure()

            // Act
            val answers = (PENDING..PENDING + 3).map { revision ->
                val input = if (revision % 2 == 0L) EXPANDED else COLLAPSED
                probe.hold(document = documentOf(panelNode(width = input, measured = false)), revision = revision)
                frame.measure()
                probe.reported(revision = revision).single().slots.getValue(key = SLOT).maxWidth
            }

            // Assert
            val compact = COLLAPSED.toFloat()
            val wide = EXPANDED.toFloat()
            assertEquals(expected = listOf(compact, wide, compact, wide), actual = answers)
            assertTrue(actual = probe.panelDraws.all { it == COLLAPSED })
        }
    }
}

internal fun rowNode() = componentNode(id = ROW_ID, name = ROW).copy(
    width = ROW_WIDTH.toFloat(),
    height = ROW_HEIGHT.toFloat(),
    measured = true,
)

internal fun changedRow() = rowNode().copy(maxWidth = CHANGED_WIDTH, measured = false)

internal fun panelNode(width: Int, rows: List<DocumentNode.Component> = emptyList(), measured: Boolean = true) =
    componentNode(id = PANEL_ID, name = PANEL).copy(
        width = width.toFloat(),
        height = ROW_HEIGHT.toFloat(),
        measured = measured,
        slots = mapOf(
            SLOT to SlotContent(
                width = width.toFloat(),
                height = ROW_HEIGHT.toFloat(),
                space = SlotSpace(minWidth = 0f, maxWidth = width.toFloat(), minHeight = 0f, maxHeight = null),
                nodes = rows,
            ),
        ),
    )

/** Controls how the fake panel draws its slot. */
internal enum class PanelMode { Size, Visibility, SlotWidth, Copies }

/** Drives a screen with hand-written component bindings. */
internal class FakeScreen(
    private val shown: ScreenDocument?,
    private val mode: PanelMode,
    stateLed: Boolean = false,
) {
    private val tracking = StateLedMeasurementState(
        currentDevice = { DEVICE.copy(density = density.value.density, fontScale = density.value.fontScale) },
    )
    val documents = SessionDocuments(stateLed = tracking)
    private val initial = shown?.let { shownFrame(revision = SHOWN, document = it) }
    private var nextRowWidth = if (shown?.root?.children?.any { it.id == ROW_ID } == true) {
        ROW_WIDTH
    } else {
        FRESH_ROW_WIDTH
    }
    val density = mutableStateOf(value = Density(density = INITIAL_DENSITY))
    private val livePanel = mutableStateOf(value = false)
    private val reportBatches = mutableListOf<Pair<Long, List<Measurement>>>()
    val handledFrames = mutableListOf<HandledFrame>()
    val stateLedEnabled = mutableStateOf(value = stateLed)
    var panelCompositions = 0
        private set
    val panelDraws = mutableListOf<Int>()
    val rowDraws = mutableListOf<Int>()
    val rowLocals = mutableListOf<Boolean>()

    private val bindings = ComponentBindings {
        bind(name = PANEL) { scope ->
            val instance = remember { panelState() }
            Panel(expanded = instance.value, mode = mode, slot = scope.slot(name = SLOT), onPlaced = panelDraws::add)
        }
        bind(name = ROW) {
            rowLocals += LocalPanel.current
            val width = remember { nextRowWidth.also { nextRowWidth = FRESH_ROW_WIDTH } }
            ProbeBox(width = width, onPlaced = rowDraws::add)
        }
    }

    private var hasFirstPanel = false

    init {
        documents.replace(next = initial ?: SessionState.Connecting)
    }

    private fun panelState(): MutableState<Boolean> {
        panelCompositions++
        return when {
            mode == PanelMode.Copies -> livePanel
            hasFirstPanel -> mutableStateOf(value = false)
            else -> livePanel.also { hasFirstPanel = true }
        }
    }

    fun ownerOf(id: Int, pending: ScreenDocument): ComponentOwners.Tree {
        val latest = DocumentReconciler.reconcile(
            held = initial?.applied,
            received = pending,
            density = density.value.density,
        ).applied
        return ComponentOwners(
            shown = initial?.applied,
            latest = latest,
            shownComponentIds = setOf(id),
            toPixels = { with(density.value) { it.dp.roundToPx() } },
            changedIds = latest.componentIdsDifferingFrom(shown = initial?.applied),
        ).ownerOf(id = id)
    }

    fun changeDensity() { density.value = Density(density = UPDATED_DENSITY) }

    fun expand() { livePanel.value = true }

    fun collapse() { livePanel.value = false }

    fun hold(document: ScreenDocument, revision: Long = PENDING) {
        val onScreen = (documents.state.value as? SessionState.Showing)?.applied
        documents.holdAside(document = pendingFrame(revision = revision, document = document, shown = onScreen))
    }

    fun reported(revision: Long = PENDING) = reportBatches.filter { it.first == revision }.flatMap { it.second }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun firstSent(): ConsumerMessage.ComponentMeasured {
        val sent = mutableListOf<ConsumerMessage>()
        runTest {
            backgroundScope.launch { documents.sendReports { sent += it } }
            runCurrent()
        }
        return sent.filterIsInstance<ConsumerMessage.ComponentMeasured>().single()
    }

    fun compose(interact: (FakeFrame) -> Unit) {
        val applier = FakeLayoutApplier()
        composeAndRecompose(content = { InHeadlessUi { Content() } }, applier = applier) { recompose ->
            interact(FakeFrame(applier = applier, applyChanges = recompose))
        }
    }

    private fun report(revision: Long, components: List<Measurement>) {
        val generation = tracking.generation()
        components.forEach { tracking.components.sent(measurement = it, generation = generation) }
        reportBatches += revision to components
        documents.report(revision = revision, components = components)
    }

    @Composable
    private fun Content() {
        val shown by documents.state.collectAsState()
        val pending by documents.pending.collectAsState()
        val components = remember { AppComponents(bindings = bindings, fonts = DocumentFonts { null }) }
        val reports = remember {
            ScreenReports(
                onReport = ::report,
                onHandled = { revision, shown -> handledFrames += HandledFrame(revision = revision, shown = shown) },
                stateLed = tracking,
            )
        }
        CompositionLocalProvider(
            LocalDensity provides density.value,
            LocalStateLedMeasurements provides stateLedEnabled.value,
        ) {
            ScreenContent(
                shown = shown as? SessionState.Showing,
                pending = pending,
                components = components,
                reports = reports,
                offScreen = unhosted(pending = pending),
            )
        }
    }
}

internal data class HandledFrame(val revision: Long, val shown: Boolean)

/** Advances composition and layout in the host test. */
internal class FakeFrame(private val applier: FakeLayoutApplier, private val applyChanges: () -> Unit) {
    fun recompose() = repeat(times = 3) { applyChanges() }

    fun measure() {
        recompose()
        applier.measureAndPlace()
        recompose()
    }
}

@Composable
private fun Panel(
    expanded: Boolean,
    mode: PanelMode,
    slot: @Composable () -> Unit,
    onPlaced: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val width = if (expanded || LocalDensity.current.fontScale == UPDATED_FONT_SCALE) EXPANDED else COLLAPSED
    Layout(
        modifier = modifier,
        content = {
            if (mode == PanelMode.Copies && expanded) slot()
            if (mode != PanelMode.Visibility || expanded) {
                CompositionLocalProvider(LocalPanel provides true, content = slot)
            }
        },
    ) { children, bounds ->
        val slotWidth = if (mode == PanelMode.Visibility) EXPANDED else width
        val placeables = children.mapIndexed { index, child ->
            val maxWidth = if (mode == PanelMode.Copies && index > 0) COLLAPSED else slotWidth
            child.measure(constraints = Constraints(maxWidth = maxWidth))
        }
        val boxWidth = when (mode) {
            PanelMode.Size -> width
            PanelMode.Visibility -> EXPANDED
            PanelMode.SlotWidth, PanelMode.Copies -> COLLAPSED
        }
        val measuredWidth = boxWidth.coerceIn(minimumValue = bounds.minWidth, maximumValue = bounds.maxWidth)
        layout(width = measuredWidth, height = ROW_HEIGHT) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
            onPlaced(boxWidth)
        }
    }
}

@Composable
private fun ProbeBox(width: Int, onPlaced: (Int) -> Unit, modifier: Modifier = Modifier) {
    Layout(modifier = modifier, content = {}) { _, bounds ->
        val measuredWidth = width.coerceIn(minimumValue = bounds.minWidth, maximumValue = bounds.maxWidth)
        layout(width = measuredWidth, height = ROW_HEIGHT) { onPlaced(measuredWidth) }
    }
}
