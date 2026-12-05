package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.FIRST_PENDING_REVISION
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.SECTION_COMPONENT
import dev.tonholo.ssrcompose.consumer.testing.SECTION_HEIGHT_DP
import dev.tonholo.ssrcompose.consumer.testing.SECTION_ID
import dev.tonholo.ssrcompose.consumer.testing.SECOND_PENDING_REVISION
import dev.tonholo.ssrcompose.consumer.testing.SECTION_SLOT
import dev.tonholo.ssrcompose.consumer.testing.SLOT_WAIT_TIMEOUT_MILLIS
import dev.tonholo.ssrcompose.consumer.testing.SLOT_WIDTH_DP
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.reportsFor
import dev.tonholo.ssrcompose.consumer.testing.showPendingAndAwaitReport
import dev.tonholo.ssrcompose.consumer.testing.showSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.unmeasuredSectionDocument
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

private const val REPORTS_AFTER_ONE_CHANGE = 2
private const val SLOT_TEXT_ID = 11
private const val BADGE_ID = 12
private const val BADGE_COMPONENT = "Badge"
private const val BADGE_WIDTH_DP = 80f
private const val BADGE_HEIGHT_DP = 30f
private const val SECTION_TITLE_PARAM = "title"
private const val SECTION_TITLE = "Today"
private const val SECTION_X_DP = 16f
private const val SECTION_Y_DP = 16f
private const val SECTION_WIDTH_DP = 379.4f
private const val SECTION_PADDING_DP = 16f
private const val SECTION_TITLE_HEIGHT_DP = 24f
private const val SLOT_HEIGHT_DP = 20f
private const val SLOT_NODE_X_DP = 12f
private const val SLOT_NODE_Y_DP = 32f
private const val SLOT_NODE_WIDTH_DP = 300f
private const val SLOT_CHANGED_X_DP = 24f
private const val SLOT_UPDATED_REVISIONS = 3L
private const val SLOT_TEXT = "Rendered by the server, inside the app's Section"
private const val TEXT_SIZE_SP = 14f
private const val TEXT_WEIGHT = 400
private const val BLACK_COLOR = 0xFF000000u

private fun slotTextNode(x: Float, y: Float, width: Float) = DocumentNode.Text(
    id = SLOT_TEXT_ID,
    x = x,
    y = y,
    width = width,
    height = SLOT_HEIGHT_DP,
    text = SLOT_TEXT,
    style = TextStyleSpec(size = TEXT_SIZE_SP, weight = TEXT_WEIGHT, color = DocumentColor(argb = BLACK_COLOR)),
)

private fun drawnSectionDocument(slotNode: DocumentNode) = documentOf(
    componentNode(
        id = SECTION_ID,
        name = SECTION_COMPONENT,
        values = mapOf(SECTION_TITLE_PARAM to DataValue.Text(value = SECTION_TITLE)),
    ).copy(
        x = SECTION_X_DP,
        y = SECTION_Y_DP,
        width = SECTION_WIDTH_DP,
        height = SECTION_HEIGHT_DP,
        maxWidth = SECTION_WIDTH_DP,
        slots = mapOf(
            SECTION_SLOT to SlotContent(
                width = SLOT_WIDTH_DP,
                height = SECTION_HEIGHT_DP,
                space = SlotSpace(maxWidth = SLOT_WIDTH_DP, maxHeight = null),
                nodes = listOf(slotNode),
            ),
        ),
    ),
)

class SsrScreenSlotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_example_3_with_slot__when_shown_in_ssr_screen__then_slot_text_is_drawn_at_its_box_inside_section() {
        // Arrange
        val connection = FakeConnection(
            document = drawnSectionDocument(slotNode = slotTextNode(x = 0f, y = 0f, width = SLOT_WIDTH_DP)),
        )
        val bindings = ComponentBindings {
            bind(name = SECTION_COMPONENT) { placed ->
                Column(modifier = Modifier.padding(all = SECTION_PADDING_DP.dp)) {
                    BasicText(
                        text = placed.text(name = SECTION_TITLE_PARAM),
                        modifier = Modifier.size(width = SLOT_WIDTH_DP.dp, height = SECTION_TITLE_HEIGHT_DP.dp),
                    )
                    placed.slot(name = SECTION_SLOT)()
                }
            }
        }

        // Act
        composeRule.showSsrScreen(connection = connection, bindings = bindings)
        val bounds = awaitSlotTextBounds()

        // Assert
        assertDpEquals(expected = (SECTION_X_DP + SECTION_PADDING_DP).dp, actual = bounds.left)
        assertDpEquals(
            expected = (SECTION_Y_DP + SECTION_PADDING_DP + SECTION_TITLE_HEIGHT_DP).dp,
            actual = bounds.top,
        )
        assertDpEquals(expected = SLOT_WIDTH_DP.dp, actual = bounds.right - bounds.left)
        assertDpEquals(expected = SLOT_HEIGHT_DP.dp, actual = bounds.bottom - bounds.top)
    }

    @Test
    fun given_a_slot_node_away_from_the_slot_corner__when_shown__then_it_is_drawn_at_the_producers_box() {
        // Arrange
        val slotNode = slotTextNode(x = SLOT_NODE_X_DP, y = SLOT_NODE_Y_DP, width = SLOT_NODE_WIDTH_DP)
        val connection = FakeConnection(document = drawnSectionDocument(slotNode = slotNode))
        val bindings = ComponentBindings {
            bind(name = SECTION_COMPONENT) { placed -> placed.slot(name = SECTION_SLOT)() }
        }

        // Act
        composeRule.showSsrScreen(connection = connection, bindings = bindings)
        val bounds = awaitSlotTextBounds()

        // Assert
        assertDpEquals(expected = (SECTION_X_DP + SLOT_NODE_X_DP).dp, actual = bounds.left)
        assertDpEquals(expected = (SECTION_Y_DP + SLOT_NODE_Y_DP).dp, actual = bounds.top)
        assertDpEquals(expected = SLOT_NODE_WIDTH_DP.dp, actual = bounds.right - bounds.left)
        assertDpEquals(expected = SLOT_HEIGHT_DP.dp, actual = bounds.bottom - bounds.top)
    }

    @Test
    fun given_a_binding_that_never_calls_its_slot__when_it_is_measured__then_the_report_leaves_the_slot_out() {
        // Arrange
        val connection = FakeConnection(document = documentOf())
        val bindings = ComponentBindings {
            bind(name = SECTION_COMPONENT) {
                Box(modifier = Modifier.size(width = BADGE_WIDTH_DP.dp, height = BADGE_HEIGHT_DP.dp))
            }
        }
        composeRule.showSsrScreen(connection = connection, bindings = bindings)
        composeRule.waitForIdle()

        // Act
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredSectionDocument(slotTextNode(x = 0f, y = 0f, width = SLOT_WIDTH_DP)),
            revision = FIRST_PENDING_REVISION,
        )

        // Assert
        val section = connection.reportsFor(revision = FIRST_PENDING_REVISION).last().components.single()
        assertEquals(expected = emptySet(), actual = section.slots.keys)
        composeRule.onNodeWithText(text = SLOT_TEXT).assertDoesNotExist()
    }

    @Test
    fun given_a_reported_slot__when_a_new_revision_keeps_the_component_call__then_its_report_holds_the_slot() {
        // Arrange
        val connection = FakeConnection(document = documentOf())
        val bindings = ComponentBindings {
            bind(name = SECTION_COMPONENT) { placed -> placed.slot(name = SECTION_SLOT)() }
        }
        composeRule.showSsrScreen(connection = connection, bindings = bindings)
        composeRule.waitForIdle()
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredSectionDocument(),
            revision = FIRST_PENDING_REVISION,
        )

        // Act
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredSectionDocument(),
            revision = SECOND_PENDING_REVISION,
        )

        // Assert
        val section = connection.reportsFor(revision = SECOND_PENDING_REVISION).first().components.single()
        assertEquals(expected = setOf(SECTION_SLOT), actual = section.slots.keys)
    }

    @Test
    fun given_a_reported_slot__when_the_binding_stops_showing_it__then_the_next_report_leaves_it_out() {
        // Arrange
        var showsSlot by mutableStateOf(value = true)
        val connection = FakeConnection(document = documentOf())
        val bindings = ComponentBindings {
            bind(name = SECTION_COMPONENT) { placed -> if (showsSlot) placed.slot(name = SECTION_SLOT)() }
        }
        composeRule.showSsrScreen(connection = connection, bindings = bindings)
        composeRule.waitForIdle()
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredSectionDocument(),
            revision = FIRST_PENDING_REVISION,
        )

        // Act
        composeRule.runOnUiThread { showsSlot = false }
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            connection.reportsFor(revision = FIRST_PENDING_REVISION).size == REPORTS_AFTER_ONE_CHANGE
        }

        // Assert
        val section = connection.reportsFor(revision = FIRST_PENDING_REVISION).last().components.single()
        assertEquals(expected = emptySet(), actual = section.slots.keys)
    }

    @Test
    fun given_a_component_in_a_slot__when_a_new_revision_keeps_both_calls__then_its_report_holds_both() {
        // Arrange
        val connection = FakeConnection(document = documentOf())
        val bindings = ComponentBindings {
            bind(name = SECTION_COMPONENT) { placed -> placed.slot(name = SECTION_SLOT)() }
            bind(name = BADGE_COMPONENT) {
                Box(modifier = Modifier.size(width = BADGE_WIDTH_DP.dp, height = BADGE_HEIGHT_DP.dp))
            }
        }
        val badge = componentNode(id = BADGE_ID, name = BADGE_COMPONENT).copy(measured = false)
        composeRule.showSsrScreen(connection = connection, bindings = bindings)
        composeRule.waitForIdle()
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredSectionDocument(badge),
            revision = FIRST_PENDING_REVISION,
        )

        // Act
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredSectionDocument(badge),
            revision = SECOND_PENDING_REVISION,
        )

        // Assert
        val reportedIds = connection.reportsFor(revision = SECOND_PENDING_REVISION)
            .flatMap { message -> message.components }
            .map { measurement -> measurement.id }
        assertEquals(expected = setOf(SECTION_ID, BADGE_ID), actual = reportedIds.toSet())
    }

    @Test
    fun given_a_measured_slot__when_space_or_child_placement_changes__then_the_next_revision_reports_size() {
        // Arrange
        val text = slotTextNode(x = SLOT_NODE_X_DP, y = 0f, width = SLOT_NODE_WIDTH_DP)
        val initial = SlotContent(width = SLOT_WIDTH_DP, height = SLOT_HEIGHT_DP, nodes = listOf(text))
        val withSpace = initial.copy(space = SlotSpace(maxWidth = SLOT_WIDTH_DP, maxHeight = null))
        val moved = withSpace.copy(nodes = listOf(text.copy(x = SLOT_CHANGED_X_DP)))
        val section = componentNode(id = SECTION_ID, name = SECTION_COMPONENT).copy(measured = false)
        val connection = FakeConnection(document = documentOf())
        val bindings = ComponentBindings {
            bind(name = SECTION_COMPONENT) { placed -> placed.slot(name = SECTION_SLOT)() }
        }
        composeRule.showSsrScreen(connection = connection, bindings = bindings)

        // Act
        listOf(initial, withSpace, moved).forEachIndexed { index, slot ->
            composeRule.showPendingAndAwaitReport(
                connection = connection,
                document = documentOf(section.copy(slots = mapOf(SECTION_SLOT to slot))),
                revision = FIRST_PENDING_REVISION + index,
            )
        }

        // Assert
        val sizes = (FIRST_PENDING_REVISION until FIRST_PENDING_REVISION + SLOT_UPDATED_REVISIONS).map { revision ->
            connection.reportsFor(revision = revision).first().components.single { it.id == SECTION_ID }
        }
        assertEquals(expected = sizes.first().width, actual = sizes[1].width)
        assertEquals(expected = sizes.first().height, actual = sizes[1].height)
        assertEquals(expected = sizes.first().width, actual = sizes.last().width)
        assertEquals(expected = sizes.first().height, actual = sizes.last().height)
    }

    private fun awaitSlotTextBounds(): DpRect {
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            runCatching { composeRule.onNodeWithText(text = SLOT_TEXT).assertIsDisplayed() }.isSuccess
        }
        return composeRule.onNodeWithText(text = SLOT_TEXT).getUnclippedBoundsInRoot()
    }
}
