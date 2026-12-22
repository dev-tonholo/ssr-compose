package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.tonholo.ssrcompose.consumer.internal.document.rememberBundledFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.testing.APP
import dev.tonholo.ssrcompose.consumer.testing.CATALOG_VERSION
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitOpenedScreen
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hosted
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.consumer.testing.reportsFor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

private const val PENDING_REVISION = 2L
private const val SHOWN_REVISION = 1L
private const val DENSITY = 2f
private const val LARGE_ID = 2
private const val SMALL_ID = 3
private const val SLOT_CONTENT_ID = 4
private const val LARGE_COMPONENT = "LargeBox"
private const val SMALL_COMPONENT = "SmallBox"
private const val SHOWN_COMPONENT = "ShownBox"
private const val PENDING_COMPONENT = "PendingBox"
private const val MIN_WIDTH_DP = 80f
private const val MAX_WIDTH_DP = 200f
private const val MIN_HEIGHT_DP = 30f
private const val OVERSIZED_WIDTH_DP = 500f
private const val UNDERSIZED_WIDTH_DP = 20f
private const val UNDERSIZED_HEIGHT_DP = 10f
private const val INITIAL_SHOWN_HEIGHT_DP = 40f
private const val UPDATED_SHOWN_HEIGHT_DP = 120f
private const val WAIT_TIMEOUT_MILLIS = 5_000L
private const val OFF_SCREEN_TAG = "off-screen-node"
private const val DIALOG_COMPONENT = "DialogHost"
private const val DIALOG_TEXT = "Pending dialog"
private const val SHOWN_TAG = "shown-node"
private const val PANEL_SLOT = "content"
private const val EXPANDED_TAG = "expanded"
private const val SIBLING_TAG = "sibling-node"

class SsrScreenMeasuringTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_pending_component_with_min_and_max__when_measured_off_screen__then_size_is_clamped_and_reported() {
        // Arrange
        val reported = mutableListOf<Measurement>()
        val largeNode = componentNode(id = LARGE_ID, name = LARGE_COMPONENT).copy(
            minWidth = MIN_WIDTH_DP,
            maxWidth = MAX_WIDTH_DP,
            minHeight = MIN_HEIGHT_DP,
            maxHeight = null,
            measured = false,
        )
        val smallNode = componentNode(id = SMALL_ID, name = SMALL_COMPONENT).copy(
            minWidth = MIN_WIDTH_DP,
            maxWidth = MAX_WIDTH_DP,
            minHeight = MIN_HEIGHT_DP,
            maxHeight = null,
            measured = false,
        )
        val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(largeNode, smallNode))
        val bindings = ComponentBindings {
            bind(LARGE_COMPONENT) {
                Box(modifier = Modifier.size(width = OVERSIZED_WIDTH_DP.dp, height = UNDERSIZED_HEIGHT_DP.dp))
            }
            bind(SMALL_COMPONENT) {
                Box(modifier = Modifier.size(width = UNDERSIZED_WIDTH_DP.dp, height = UNDERSIZED_HEIGHT_DP.dp))
            }
        }

        // Act
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                ScreenContent(
                    shown = null,
                    pending = pending,
                    components = AppComponents(bindings = bindings, fonts = rememberBundledFonts()),
                    reports = ScreenReports(onReport = { _, components -> reported += components }),
                    offScreen = hosted(pending = pending),
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MILLIS) { reported.size == 2 }

        // Assert
        val expected = listOf(
            Measurement(id = LARGE_ID, width = MAX_WIDTH_DP, height = MIN_HEIGHT_DP),
            Measurement(id = SMALL_ID, width = MIN_WIDTH_DP, height = MIN_HEIGHT_DP),
        )
        assertEquals(expected = expected, actual = reported)
    }

    @Test
    fun given_a_pending_document__when_measured_off_screen__then_it_draws_nothing_and_clears_semantics() {
        // Arrange
        var placedCount = 0
        val node = componentNode(id = LARGE_ID, name = LARGE_COMPONENT).copy(measured = false)
        val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(node))
        val bindings = ComponentBindings {
            bind(LARGE_COMPONENT) {
                Box(
                    modifier = Modifier
                        .size(width = MIN_WIDTH_DP.dp, height = MIN_HEIGHT_DP.dp)
                        .testTag(tag = OFF_SCREEN_TAG)
                        .onPlaced { placedCount++ },
                )
            }
        }

        // Act
        composeRule.setContent {
            ScreenContent(
                shown = null,
                pending = pending,
                components = AppComponents(bindings = bindings, fonts = rememberBundledFonts()),
                reports = ScreenReports(),
                offScreen = hosted(pending = pending),
            )
        }
        composeRule.waitForIdle()

        // Assert
        composeRule.onNodeWithTag(testTag = OFF_SCREEN_TAG, useUnmergedTree = false).assertDoesNotExist()
        assertEquals(expected = 0, actual = placedCount)
    }

    @Test
    fun given_a_shown_screen__when_a_pending_screen_arrives__then_shown_tree_stops_reporting() {
        // Arrange
        var shownHeight by mutableStateOf(INITIAL_SHOWN_HEIGHT_DP.dp)
        val shownDocument = documentOf(
            componentNode(id = LARGE_ID, name = SHOWN_COMPONENT).copy(
                height = INITIAL_SHOWN_HEIGHT_DP,
                measured = false,
            ),
        )
        val pendingDocument = documentOf(
            componentNode(id = SMALL_ID, name = PENDING_COMPONENT).copy(
                minWidth = MIN_WIDTH_DP,
                maxWidth = MAX_WIDTH_DP,
                minHeight = MIN_HEIGHT_DP,
                maxHeight = null,
                measured = false,
            ),
        )
        val connection = FakeConnection(document = shownDocument)
        val bindings = ComponentBindings {
            bind(SHOWN_COMPONENT) {
                Box(modifier = Modifier.size(width = MIN_WIDTH_DP.dp, height = shownHeight))
            }
            bind(PENDING_COMPONENT) {
                Box(modifier = Modifier.size(width = MIN_WIDTH_DP.dp, height = MIN_HEIGHT_DP.dp))
            }
        }

        // Act
        composeRule.setContent {
            SsrScreen(
                screen = SCREEN,
                bindings = bindings,
                catalogVersion = CATALOG_VERSION,
                connection = { connection },
                app = APP,
            )
        }
        waitForReport(connection = connection, revision = SHOWN_REVISION)
        val countBeforePending = countReports(connection = connection, revision = SHOWN_REVISION)
        connection.show(document = pendingDocument, pending = true)
        waitForReport(connection = connection, revision = PENDING_REVISION)
        composeRule.runOnUiThread { shownHeight = UPDATED_SHOWN_HEIGHT_DP.dp }
        composeRule.waitForIdle()

        // Assert
        val countAfterPending = countReports(connection = connection, revision = SHOWN_REVISION)
        assertEquals(expected = countBeforePending, actual = countAfterPending)
        assertTrue(actual = countReports(connection = connection, revision = PENDING_REVISION) > 0)
    }

    @Test
    fun given_a_pending_update_with_a_dialog_binding__when_measured_off_screen__then_dialog_is_shown_while_pending() {
        // Arrange
        val shownDocument = documentOf(
            componentNode(id = LARGE_ID, name = SHOWN_COMPONENT).copy(
                height = INITIAL_SHOWN_HEIGHT_DP,
                measured = true,
            ),
        )
        val pendingDocument = documentOf(
            componentNode(id = SMALL_ID, name = DIALOG_COMPONENT).copy(measured = false),
        )
        val connection = FakeConnection(document = shownDocument)
        val bindings = ComponentBindings {
            bind(name = SHOWN_COMPONENT) {
                Box(
                    modifier = Modifier
                        .size(width = MIN_WIDTH_DP.dp, height = INITIAL_SHOWN_HEIGHT_DP.dp)
                        .testTag(tag = SHOWN_TAG),
                )
            }
            bind(name = DIALOG_COMPONENT) {
                Dialog(onDismissRequest = {}) {
                    BasicText(text = DIALOG_TEXT)
                }
            }
        }

        // Act
        composeRule.setContent {
            SsrScreen(
                screen = SCREEN,
                bindings = bindings,
                catalogVersion = CATALOG_VERSION,
                connection = { connection },
                app = APP,
            )
        }
        composeRule.awaitOpenedScreen(connection = connection)
        connection.show(document = pendingDocument, pending = true)
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MILLIS) {
            runCatching { composeRule.onNodeWithText(text = DIALOG_TEXT).assertIsDisplayed() }.isSuccess
        }

        // Assert
        composeRule.onNodeWithText(text = DIALOG_TEXT).assertIsDisplayed()
        composeRule.onNodeWithTag(testTag = SHOWN_TAG).assertExists()
    }

    @Test
    fun given_an_expanded_panel__when_a_sibling_changes__then_the_panel_keeps_its_box() {
        // Arrange
        val panel = componentNode(id = LARGE_ID, name = SHOWN_COMPONENT).copy(
            width = MIN_WIDTH_DP,
            height = INITIAL_SHOWN_HEIGHT_DP,
            measured = true,
        )
        val sibling = componentNode(id = SMALL_ID, name = PENDING_COMPONENT).copy(
            y = INITIAL_SHOWN_HEIGHT_DP,
            width = MIN_WIDTH_DP,
            height = MIN_HEIGHT_DP,
            measured = true,
        )
        val connection = FakeConnection(document = documentOf(panel, sibling))
        val bindings = ComponentBindings {
            bind(name = SHOWN_COMPONENT) {
                var expanded by remember { mutableStateOf(value = false) }
                val height = if (expanded) UPDATED_SHOWN_HEIGHT_DP else INITIAL_SHOWN_HEIGHT_DP
                Box(
                    modifier = Modifier.size(width = MIN_WIDTH_DP.dp, height = height.dp)
                        .testTag(tag = SHOWN_TAG)
                        .clickable { expanded = true },
                )
            }
            bind(name = PENDING_COMPONENT) {
                Box(
                    modifier = Modifier.size(width = MIN_WIDTH_DP.dp, height = MIN_HEIGHT_DP.dp)
                        .testTag(tag = SIBLING_TAG),
                )
            }
        }
        composeRule.setContent {
            SsrScreen(
                screen = SCREEN,
                bindings = bindings,
                catalogVersion = CATALOG_VERSION,
                connection = { connection },
                app = APP,
            )
        }
        awaitSibling { assertTopPositionInRootIsEqualTo(expectedTop = INITIAL_SHOWN_HEIGHT_DP.dp) }
        composeRule.onNodeWithTag(testTag = SHOWN_TAG).performClick()
        waitForReport(connection = connection, revision = SHOWN_REVISION)
        val expanded = panel.copy(height = UPDATED_SHOWN_HEIGHT_DP)
        val below = sibling.copy(y = UPDATED_SHOWN_HEIGHT_DP)
        connection.show(document = documentOf(expanded, below))
        awaitSibling { assertTopPositionInRootIsEqualTo(expectedTop = UPDATED_SHOWN_HEIGHT_DP.dp) }
        val changed = below.copy(maxWidth = UNDERSIZED_WIDTH_DP, measured = false)

        // Act
        connection.show(document = documentOf(expanded, changed), pending = true)
        waitForReport(connection = connection, revision = connection.lastRevision)
        val sizes = connection.reportsFor(revision = connection.lastRevision).flatMap { it.components }
        val nextHeight = sizes.firstOrNull { it.id == LARGE_ID }?.height ?: expanded.height
        val settled = changed.copy(y = nextHeight, width = UNDERSIZED_WIDTH_DP, measured = true)
        connection.show(document = documentOf(expanded.copy(height = nextHeight), settled))
        awaitSibling { assertWidthIsEqualTo(expectedWidth = UNDERSIZED_WIDTH_DP.dp) }

        // Assert
        composeRule.onNodeWithTag(testTag = SHOWN_TAG)
            .assertHeightIsEqualTo(expectedHeight = UPDATED_SHOWN_HEIGHT_DP.dp)
        composeRule.onNodeWithTag(testTag = SIBLING_TAG)
            .assertTopPositionInRootIsEqualTo(expectedTop = UPDATED_SHOWN_HEIGHT_DP.dp)
        assertEquals(expected = listOf(SMALL_ID), actual = sizes.map(Measurement::id))
    }

    @Test
    fun given_an_expanded_panel__when_slot_content_changes__then_it_stays_expanded_and_settles() {
        // Arrange
        val box = DocumentNode.Box(id = SLOT_CONTENT_ID, x = 0f, y = 0f, width = MIN_WIDTH_DP, height = MIN_HEIGHT_DP)
        val slot = SlotContent(width = box.width, height = box.height, nodes = listOf(box))
        val panel = componentNode(id = LARGE_ID, name = SHOWN_COMPONENT).copy(
            width = MIN_WIDTH_DP,
            height = INITIAL_SHOWN_HEIGHT_DP,
            slots = mapOf(PANEL_SLOT to slot),
            measured = false,
        )
        val connection = FakeConnection(document = documentOf(panel))
        val bindings = ComponentBindings {
            bind(name = SHOWN_COMPONENT) { scope -> ExpandableSlot(slot = scope.slot(name = PANEL_SLOT)) }
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalStateLedMeasurements provides true) {
                SsrScreen(
                    screen = SCREEN,
                    bindings = bindings,
                    catalogVersion = CATALOG_VERSION,
                    connection = { connection },
                    app = APP,
                )
            }
        }
        waitForReport(connection = connection, revision = SHOWN_REVISION)
        val initial = connection.reportsFor(revision = SHOWN_REVISION).flatMap { it.components }.single()
        val acknowledged = panel.copy(
            y = MIN_HEIGHT_DP,
            width = initial.width,
            height = initial.height,
            measured = true,
            slots = mapOf(PANEL_SLOT to slot.copy(space = initial.slots.getValue(key = PANEL_SLOT))),
        )
        connection.show(document = documentOf(acknowledged))
        awaitPanelAt(top = MIN_HEIGHT_DP)
        composeRule.onNodeWithTag(testTag = SHOWN_TAG).performClick()
        waitForReport(connection = connection, revision = connection.lastRevision)
        val expanded = connection.reportsFor(revision = connection.lastRevision).flatMap { it.components }.single()

        // Act
        val wideSlot = slot.copy(
            width = MAX_WIDTH_DP,
            space = expanded.slots.getValue(key = PANEL_SLOT),
            nodes = listOf(box.copy(width = MAX_WIDTH_DP)),
        )
        val changed = acknowledged.copy(
            y = INITIAL_SHOWN_HEIGHT_DP,
            measured = false,
            slots = mapOf(PANEL_SLOT to wideSlot),
        )
        connection.show(document = documentOf(changed), pending = true)
        val pendingRevision = connection.lastRevision
        waitForReport(connection = connection, revision = pendingRevision)
        val answer = connection.reportsFor(revision = pendingRevision).flatMap { it.components }.single()
        connection.show(document = documentOf(changed.copy(measured = true)))
        awaitPanelAt(top = INITIAL_SHOWN_HEIGHT_DP)

        // Assert
        assertEquals(expected = expanded, actual = answer)
        assertTrue(actual = checkNotNull(expanded.slots.getValue(key = PANEL_SLOT).maxWidth) > MIN_WIDTH_DP)
        composeRule.onNodeWithTag(testTag = EXPANDED_TAG, useUnmergedTree = true).assertExists()
        assertEquals(expected = 0, actual = countReports(connection = connection, revision = connection.lastRevision))
    }

    private fun awaitPanelAt(top: Float) {
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MILLIS) {
            runCatching {
                composeRule.onNodeWithTag(testTag = SHOWN_TAG).assertTopPositionInRootIsEqualTo(expectedTop = top.dp)
            }.isSuccess
        }
    }

    private fun awaitSibling(assertion: SemanticsNodeInteraction.() -> Unit) {
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MILLIS) {
            runCatching { composeRule.onNodeWithTag(testTag = SIBLING_TAG).assertion() }.isSuccess
        }
    }

    private fun waitForReport(connection: FakeConnection, revision: Long) {
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MILLIS) {
            countReports(connection = connection, revision = revision) > 0
        }
    }

    private fun countReports(connection: FakeConnection, revision: Long): Int =
        connection.sentMessages.count { message ->
            message is ConsumerMessage.ComponentMeasured && message.revision == revision
        }
}

@Composable
private fun ExpandableSlot(slot: @Composable () -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(value = false) }
    val width = if (expanded) MAX_WIDTH_DP else MIN_WIDTH_DP
    Box(
        modifier = modifier.size(width = MIN_WIDTH_DP.dp, height = INITIAL_SHOWN_HEIGHT_DP.dp)
            .testTag(tag = SHOWN_TAG)
            .clickable { expanded = true },
    ) {
        val tag = if (expanded) EXPANDED_TAG else PANEL_SLOT
        Box(modifier = Modifier.requiredWidth(width = width.dp).testTag(tag = tag)) {
            slot()
        }
    }
}
