package dev.tonholo.ssrcompose.consumer

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.FIRST_PENDING_REVISION
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.SECOND_PENDING_REVISION
import dev.tonholo.ssrcompose.consumer.testing.SECTION_COMPONENT
import dev.tonholo.ssrcompose.consumer.testing.SECTION_HEIGHT_DP
import dev.tonholo.ssrcompose.consumer.testing.SECTION_ID
import dev.tonholo.ssrcompose.consumer.testing.SECTION_SLOT
import dev.tonholo.ssrcompose.consumer.testing.SLOT_WAIT_TIMEOUT_MILLIS
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.reportsFor
import dev.tonholo.ssrcompose.consumer.testing.showPendingAndAwaitReport
import dev.tonholo.ssrcompose.consumer.testing.showSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.unmeasuredSectionDocument
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test

private const val FIRST_COPY_MAX_DP = 160f
private const val SECOND_COPY_MAX_DP = 80f
private const val SPACER_HEIGHT_DP = 40f
private const val HEIGHT_TOLERANCE_DP = 1f
private const val REPORTS_AFTER_ONE_CHANGE = 2
private const val FIRST_SHOWN_REVISION = 3L
private const val SECOND_OFF_SCREEN_REVISION = 4L
private const val SECOND_SHOWN_REVISION = 5L
private const val SLOT_CONTENT_SIDE_DP = 10f
private const val MARKER_ID = 12
private const val MARKER_COMPONENT = "Marker"
private const val COPIES_TAG = "slot-copies"

class SsrScreenSlotCopyTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_two_copies_of_a_slot__when_one_leaves__then_the_report_holds_the_space_of_the_other() {
        // Arrange
        var showsFirst by mutableStateOf(value = true)
        val connection = FakeConnection(document = documentOf())
        showPendingSection(connection = connection, bindings = twoCopyBindings(showsFirst = { showsFirst }))

        // Act
        composeRule.runOnUiThread { showsFirst = false }
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            connection.reportsFor(revision = FIRST_PENDING_REVISION).size == REPORTS_AFTER_ONE_CHANGE
        }

        // Assert
        val space = assertNotNull(actual = lastSlotSpace(connection = connection, revision = FIRST_PENDING_REVISION))
        assertDpEquals(expected = SECOND_COPY_MAX_DP.dp, actual = assertNotNull(actual = space.maxWidth).dp)
    }

    @Test
    fun given_a_newer_copy_in_front_of_an_older_one__when_a_new_revision_comes__then_the_older_space_is_reported() {
        // Arrange
        var showsFirst by mutableStateOf(value = false)
        val connection = FakeConnection(document = documentOf())
        showPendingSection(connection = connection, bindings = twoCopyBindings(showsFirst = { showsFirst }))
        composeRule.runOnUiThread { showsFirst = true }
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            connection.reportsFor(revision = FIRST_PENDING_REVISION).size == REPORTS_AFTER_ONE_CHANGE
        }

        // Act
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredSectionDocument(),
            revision = SECOND_PENDING_REVISION,
        )

        // Assert
        val space = assertNotNull(actual = lastSlotSpace(connection = connection, revision = SECOND_PENDING_REVISION))
        assertDpEquals(expected = SECOND_COPY_MAX_DP.dp, actual = assertNotNull(actual = space.maxWidth).dp)
    }

    @Test
    fun given_a_copy_added_in_front_in_the_shown_tree__when_the_off_screen_report_is_shown__then_no_report_follows() {
        // Arrange
        var showsFirst by mutableStateOf(value = false)
        val connection = FakeConnection(document = documentOf())
        composeRule.showSsrScreen(connection = connection, bindings = twoCopyBindings(showsFirst = { showsFirst }))
        composeRule.waitForIdle()
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredCopiesDocument(),
            revision = FIRST_PENDING_REVISION,
        )
        showSettled(connection = connection, reportRevision = FIRST_PENDING_REVISION)
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithTag(testTag = COPIES_TAG).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.runOnUiThread { showsFirst = true }
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            connection.reportsFor(revision = FIRST_SHOWN_REVISION).isNotEmpty()
        }
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredCopiesDocument(),
            revision = SECOND_OFF_SCREEN_REVISION,
        )
        val offScreen = assertNotNull(
            actual = lastSlotSpace(connection = connection, revision = SECOND_OFF_SCREEN_REVISION),
        )
        assertDpEquals(expected = FIRST_COPY_MAX_DP.dp, actual = assertNotNull(actual = offScreen.maxWidth).dp)

        // Act
        showSettled(
            connection = connection,
            reportRevision = SECOND_OFF_SCREEN_REVISION,
            componentNode(id = MARKER_ID, name = MARKER_COMPONENT).copy(measured = false),
        )
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            connection.reportsFor(revision = SECOND_SHOWN_REVISION).isNotEmpty()
        }
        composeRule.waitForIdle()

        // Assert
        val reportedIds = connection.reportsFor(revision = SECOND_SHOWN_REVISION)
            .flatMap { report -> report.components.map { component -> component.id } }
        assertEquals(expected = listOf(MARKER_ID), actual = reportedIds)
    }

    @Test
    fun given_a_slot_crossfading_between_wrappers__when_the_old_one_leaves__then_the_new_space_is_reported() {
        // Arrange
        var inColumn by mutableStateOf(value = false)
        var grown by mutableStateOf(value = false)
        val connection = FakeConnection(document = documentOf())
        val bindings = ComponentBindings {
            bind(name = SECTION_COMPONENT) { placed ->
                val content = placed.slot(name = SECTION_SLOT)
                Column {
                    Crossfade(targetState = inColumn) { usesColumn ->
                        if (usesColumn) {
                            Column(modifier = Modifier.widthIn(max = SECOND_COPY_MAX_DP.dp)) { content() }
                        } else {
                            Box(modifier = Modifier.widthIn(max = FIRST_COPY_MAX_DP.dp)) { content() }
                        }
                    }
                    if (grown) Spacer(modifier = Modifier.height(height = SPACER_HEIGHT_DP.dp))
                }
            }
        }
        showPendingSection(connection = connection, bindings = bindings)

        // Act
        composeRule.runOnUiThread { inColumn = true }
        composeRule.waitForIdle()
        composeRule.runOnUiThread { grown = true }
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            val height = connection.reportsFor(revision = FIRST_PENDING_REVISION).last().components.single().height
            abs(x = height - (SECTION_HEIGHT_DP + SPACER_HEIGHT_DP)) < HEIGHT_TOLERANCE_DP
        }

        // Assert
        val space = assertNotNull(actual = lastSlotSpace(connection = connection, revision = FIRST_PENDING_REVISION))
        assertDpEquals(expected = SECOND_COPY_MAX_DP.dp, actual = assertNotNull(actual = space.maxWidth).dp)
    }

    private fun twoCopyBindings(showsFirst: () -> Boolean) = ComponentBindings {
        bind(name = MARKER_COMPONENT) {}
        bind(name = SECTION_COMPONENT) { placed ->
            val content = placed.slot(name = SECTION_SLOT)
            Column(modifier = Modifier.testTag(tag = COPIES_TAG)) {
                if (showsFirst()) Box(modifier = Modifier.widthIn(max = FIRST_COPY_MAX_DP.dp)) { content() }
                Box(modifier = Modifier.widthIn(max = SECOND_COPY_MAX_DP.dp)) { content() }
            }
        }
    }

    private fun showPendingSection(connection: FakeConnection, bindings: ComponentBindings) {
        composeRule.showSsrScreen(connection = connection, bindings = bindings)
        composeRule.waitForIdle()
        composeRule.showPendingAndAwaitReport(
            connection = connection,
            document = unmeasuredSectionDocument(),
            revision = FIRST_PENDING_REVISION,
        )
    }

    private fun unmeasuredCopiesDocument() = documentOf(
        componentNode(id = SECTION_ID, name = SECTION_COMPONENT).copy(measured = false, slots = slotIn(space = null)),
    )

    /** Shows the section as the producer settles it from the report of [reportRevision], with [others] after it. */
    private fun showSettled(connection: FakeConnection, reportRevision: Long, vararg others: DocumentNode) {
        val reported = connection.reportsFor(revision = reportRevision).last().components.single()
        val section = componentNode(id = SECTION_ID, name = SECTION_COMPONENT).copy(
            width = reported.width,
            height = reported.height,
            slots = slotIn(space = reported.slots[SECTION_SLOT]),
        )
        connection.show(document = documentOf(section, *others))
    }

    private fun slotIn(space: SlotSpace?) = mapOf(
        SECTION_SLOT to SlotContent(
            width = SLOT_CONTENT_SIDE_DP,
            height = SLOT_CONTENT_SIDE_DP,
            space = space,
            nodes = emptyList(),
        ),
    )

    private fun lastSlotSpace(connection: FakeConnection, revision: Long): SlotSpace? =
        connection.reportsFor(revision = revision).last().components.single().slots[SECTION_SLOT]
}
