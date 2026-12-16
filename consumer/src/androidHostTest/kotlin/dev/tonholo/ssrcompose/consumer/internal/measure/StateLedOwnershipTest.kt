package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SETTLED = PENDING + 1
private const val TRACE_LIMIT = 4
private const val LABEL = "label"
private const val SLOT_BOX = ROW_ID + 1
private const val FONT_SCALE_WITH_SAME_PANEL_SIZE = 1.5f

class StateLedOwnershipTest {
    @Test
    fun `given a settled panel, when expanding changes its slot width, then it settles without a fresh copy`() {
        // Arrange
        val panel = panelNode(width = COLLAPSED).withSlotWidth(width = COLLAPSED)
        val screen = stateLedScreen(panel = panel)

        screen.compose { frame ->
            screen.settleInitial(panel = panel, frame = frame)

            // Act
            screen.expand()
            frame.measure()
            val rounds = screen.answerUntilSettled(panel = panel, frame = frame)

            // Assert
            assertEquals(expected = 1, actual = rounds)
            assertEquals(expected = 1, actual = screen.panelCompositions)
        }
    }

    @Test
    fun `given a settled expanded panel, when a server value changes, then the live panel still answers`() {
        // Arrange
        val panel = panelNode(width = COLLAPSED).withSlotWidth(width = COLLAPSED)
        val screen = stateLedScreen(panel = panel)
        val wide = panel.withSlotWidth(width = EXPANDED)

        screen.compose { frame ->
            screen.settleInitial(panel = panel, frame = frame)
            screen.expand()
            frame.measure()
            screen.show(document = documentOf(wide), revision = PENDING)
            frame.measure()
            val changed = wide.copy(values = mapOf(LABEL to DataValue.Text(value = "New label")))

            // Act
            screen.hold(document = documentOf(changed.copy(measured = false)), revision = SETTLED)
            frame.measure()
            val answer = screen.reported(revision = SETTLED).single()
            screen.show(document = documentOf(changed), revision = SETTLED + 1)
            frame.measure()

            // Assert
            assertEquals(expected = EXPANDED, actual = answer.slotWidth())
            assertTrue(actual = screen.reported(revision = SETTLED + 1).isEmpty())
        }
    }

    @Test
    fun `given a slot opened by live state, when a row arrives with changed slot content, then both answer`() {
        // Arrange
        val open = panelNode(width = EXPANDED)
        val closed = open.copy(slots = open.slots.mapValues { [_, slot] -> slot.copy(space = null) })
        val screen = stateLedScreen(panel = closed, mode = PanelMode.Visibility)
        val next = open.copy(
            slots = open.slots.mapValues { [_, slot] ->
                slot.copy(width = COLLAPSED.toFloat(), nodes = listOf(changedRow()))
            },
            measured = false,
        )

        screen.compose { frame ->
            screen.settleInitial(panel = closed, frame = frame)
            screen.expand()
            frame.measure()

            // Act
            screen.hold(document = documentOf(next), revision = SETTLED)
            frame.measure()

            // Assert
            val answers = screen.reported(revision = SETTLED).associateBy(Measurement::id)
            assertEquals(expected = setOf(PANEL_ID, ROW_ID), actual = answers.keys)
            assertEquals(expected = EXPANDED, actual = answers.getValue(key = PANEL_ID).slotWidth())
            assertTrue(actual = screen.rowLocals.single())
        }
    }

    @Test
    fun `given a panel stays the same size after a font scale change, when it expands, then the live panel answers`() {
        // Arrange
        val panel = panelNode(width = COLLAPSED).withSlotWidth(width = COLLAPSED)
        val screen = stateLedScreen(panel = panel, mode = PanelMode.Size)
        val expanded = panel.withSlotWidth(width = EXPANDED).copy(width = EXPANDED.toFloat())

        screen.compose { frame ->
            screen.settleInitial(panel = panel, frame = frame)
            screen.density.value = Density(
                density = screen.density.value.density,
                fontScale = FONT_SCALE_WITH_SAME_PANEL_SIZE,
            )
            frame.measure()
            assertTrue(actual = screen.reported(revision = PENDING).isEmpty())

            // Act
            screen.expand()
            frame.measure()
            screen.show(document = documentOf(expanded), revision = SETTLED)
            frame.measure()
            val changed = expanded.copy(measured = false, values = mapOf(LABEL to DataValue.Text(value = "New label")))
            screen.hold(document = documentOf(changed), revision = SETTLED + 1)
            frame.measure()

            // Assert
            assertEquals(expected = EXPANDED.toFloat(), actual = screen.reported(revision = SETTLED + 1).single().width)
        }
    }

    @Test
    fun `given a settled panel, when only font scale changes its measurement, then pending can use a fresh copy`() {
        // Arrange
        val panel = panelNode(width = COLLAPSED)
        val screen = stateLedScreen(panel = panel)

        screen.compose { frame ->
            screen.settleInitial(panel = panel, frame = frame)

            // Act
            screen.density.value = Density(density = screen.density.value.density, fontScale = UPDATED_FONT_SCALE)
            frame.measure()
            val changed = panel.withSlotWidth(width = EXPANDED).copy(measured = false)
            screen.hold(document = documentOf(changed), revision = SETTLED)
            frame.measure()

            // Assert
            assertEquals(expected = EXPANDED, actual = screen.reported(revision = PENDING).single().slotWidth())
            assertEquals(expected = 2, actual = screen.panelCompositions)
        }
    }

    @Test
    fun `given a state-led panel, when its id leaves and returns, then a pending change uses a fresh copy`() {
        // Arrange
        val panel = panelNode(width = COLLAPSED)
        val screen = stateLedScreen(panel = panel)

        screen.compose { frame ->
            screen.settleInitial(panel = panel, frame = frame)
            screen.expand()
            frame.measure()
            assertEquals(expected = 1, actual = screen.answerUntilSettled(panel = panel, frame = frame))

            // Act
            screen.show(document = documentOf(), revision = SETTLED + 2)
            frame.measure()
            screen.show(document = documentOf(panel), revision = SETTLED + 3)
            frame.measure()
            val beforePending = screen.panelCompositions
            val changed = panel.withSlotWidth(width = EXPANDED).copy(measured = false)
            screen.hold(document = documentOf(changed), revision = SETTLED + 4)
            frame.measure()

            // Assert
            assertEquals(expected = beforePending + 1, actual = screen.panelCompositions)
            assertEquals(expected = COLLAPSED, actual = screen.reported(revision = SETTLED + 4).single().slotWidth())
        }
    }

    @Test
    fun `given both copies measured, when enabling the rule for a state-led panel, then only the live size is sent`() {
        // Arrange
        val panel = panelNode(width = COLLAPSED)
        val screen = stateLedScreen(panel = panel)
        val pending = documentOf(panel.withSlotWidth(width = EXPANDED).copy(measured = false))

        screen.compose { frame ->
            screen.settleInitial(panel = panel, frame = frame)
            screen.expand()
            frame.measure()
            screen.stateLedEnabled.value = false
            screen.hold(document = pending, revision = SETTLED)
            frame.measure()
            assertEquals(expected = COLLAPSED, actual = screen.reported(revision = SETTLED).single().slotWidth())

            // Act
            screen.stateLedEnabled.value = true
            screen.hold(document = pending, revision = SETTLED + 1)
            frame.measure()

            // Assert
            assertEquals(expected = EXPANDED, actual = screen.reported(revision = SETTLED + 1).single().slotWidth())
        }
    }
}

private fun stateLedScreen(panel: DocumentNode.Component, mode: PanelMode = PanelMode.SlotWidth) =
    FakeScreen(shown = documentOf(panel.copy(measured = false)), mode = mode, stateLed = true)

private fun FakeScreen.settleInitial(panel: DocumentNode.Component, frame: FakeFrame) {
    frame.measure()
    show(document = documentOf(panel), revision = PENDING)
    frame.measure()
}

private fun FakeScreen.answerUntilSettled(panel: DocumentNode.Component, frame: FakeFrame): Int {
    var width = reported(revision = PENDING).last().slotWidth()
    for (round in 1..TRACE_LIMIT) {
        val revision = PENDING + round
        val next = panel.withSlotWidth(width = width)
        hold(document = documentOf(next.copy(measured = false)), revision = revision)
        frame.measure()
        val answer = reported(revision = revision).single().slotWidth()
        if (answer == width) {
            show(document = documentOf(next), revision = revision + 1)
            frame.measure()
            if (reported(revision = revision + 1).isEmpty()) return round
        }
        width = answer
    }
    error("The shown and off-screen reports alternated for $TRACE_LIMIT pending rounds")
}

private fun Measurement.slotWidth() = checkNotNull(slots.getValue(key = SLOT).maxWidth).toInt()

private fun DocumentNode.Component.withSlotWidth(width: Int) = copy(
    slots = slots.mapValues { [_, slot] ->
        val space = checkNotNull(slot.space)
        val content = DocumentNode.Box(id = SLOT_BOX, x = 0f, y = 0f, width = width.toFloat(), height = slot.height)
        slot.copy(width = content.width, space = space.copy(maxWidth = content.width), nodes = listOf(content))
    },
)

private fun FakeScreen.show(document: ScreenDocument, revision: Long) {
    documents.replace(
        next = shownFrame(
            revision = revision,
            document = document,
            held = documents.held,
            density = density.value.density,
        ),
    )
}
