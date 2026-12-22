package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.ConsumerMessage

const val SLOT_WAIT_TIMEOUT_MILLIS = 5_000L
const val FIRST_PENDING_REVISION = 2L
const val SECOND_PENDING_REVISION = 3L
const val SECTION_ID = 9
const val SECTION_COMPONENT = "Section"
const val SECTION_SLOT = "content"
const val SECTION_HEIGHT_DP = 160f
const val SLOT_WIDTH_DP = 347.4f

/** A `Section` no report is held for, whose slot holds [slotNodes] in no known space. */
fun unmeasuredSectionDocument(vararg slotNodes: DocumentNode) = documentOf(
    componentNode(id = SECTION_ID, name = SECTION_COMPONENT).copy(
        measured = false,
        slots = mapOf(
            SECTION_SLOT to SlotContent(
                width = SLOT_WIDTH_DP,
                height = SECTION_HEIGHT_DP,
                nodes = slotNodes.toList(),
            ),
        ),
    ),
)

fun FakeConnection.reportsFor(revision: Long): List<ConsumerMessage.ComponentMeasured> =
    sentMessages.filterIsInstance<ConsumerMessage.ComponentMeasured>().filter { it.revision == revision }

/** Shows the screen of [connection] inside [host]. */
fun ComposeContentTestRule.showSsrScreen(
    connection: FakeConnection,
    bindings: ComponentBindings,
    host: @Composable (content: @Composable () -> Unit) -> Unit = { content -> content() },
) {
    setContent {
        host {
            SsrScreen(
                screen = SCREEN,
                bindings = bindings,
                catalogVersion = CATALOG_VERSION,
                connection = { connection },
                app = APP,
            )
        }
    }
}

/** Waits until [connection] sent the screen `OpenScreen` asked for, so a document shown next has a later revision. */
fun ComposeContentTestRule.awaitOpenedScreen(connection: FakeConnection) {
    waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) { connection.lastRevision > 0L }
}

fun ComposeContentTestRule.showPendingAndAwaitReport(
    connection: FakeConnection,
    document: ScreenDocument,
    revision: Long,
) {
    awaitOpenedScreen(connection = connection)
    connection.show(document = document, pending = true)
    waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) { connection.reportsFor(revision = revision).isNotEmpty() }
    waitForIdle()
}
