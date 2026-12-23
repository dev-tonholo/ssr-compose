package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val SHOWN_TICK = 0
private const val NEXT_TICK = 1
private const val TICKER_ID = 2
private const val PANEL_ID = 3
private const val BADGE_ID = 4
private const val TICKER = "Ticker"
private const val PANEL = "Panel"
private const val BADGE = "Badge"
private const val CONTENT = "content"
private const val TICK_PARAM = "tick"
private const val OPEN_PARAM = "open"
private const val WIDTH_DP = 100f
private const val ROW_HEIGHT_DP = 20f
private const val PANEL_HEIGHT_DP = 60f

class PendingScreenCopiesTest {
    @Test
    fun `given a shown closed panel, when it opens while another component changes, then the screen is shown`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = screen(
                revision = FIRST_REVISION,
                pending = false,
                content = panelScreen(tick = SHOWN_TICK, open = false),
            ),
        )

        // Act
        var applied: ConsumerMessage.ScreenApplied? = null
        runSsrScreen(connection = connection, bindings = bindings()) { scene ->
            scene.renderUntil { connection.applied(revision = FIRST_REVISION) != null }
            connection.deliver(
                message = screen(
                    revision = SECOND_REVISION,
                    pending = true,
                    content = panelScreen(tick = NEXT_TICK, open = true),
                ),
            )
            scene.renderUntil { connection.applied(revision = SECOND_REVISION) != null }
            applied = connection.applied(revision = SECOND_REVISION)
        }

        // Assert
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = true),
            actual = applied,
        )
    }

    @Test
    fun `given sizes that are all right, when the first screen is pending, then only the asked one is reported`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        val badge = row(id = BADGE_ID, name = BADGE)
        val ticker = row(id = TICKER_ID, name = TICKER).copy(measured = false)
        connection.deliver(
            message = screen(revision = FIRST_REVISION, pending = true, content = documentOf(ticker, badge)),
        )

        // Act
        var applied: ConsumerMessage.ScreenApplied? = null
        runSsrScreen(connection = connection, bindings = bindings()) { scene ->
            scene.renderUntil { connection.applied(revision = FIRST_REVISION) != null }
            applied = connection.applied(revision = FIRST_REVISION)
        }

        // Assert
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = FIRST_REVISION, shown = true),
            actual = applied,
        )
        assertEquals(
            expected = listOf(Measurement(id = TICKER_ID, width = WIDTH_DP, height = ROW_HEIGHT_DP)),
            actual = connection.messagesAfterIntroduction()
                .filterIsInstance<ConsumerMessage.ComponentMeasured>()
                .flatMap { message -> message.components },
        )
    }

    private fun screen(revision: Long, pending: Boolean, content: ScreenDocument) =
        ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = pending, content = content)

    /** A ticker and a panel that shows its slot only when it is [open]. */
    private fun panelScreen(tick: Int, open: Boolean): ScreenDocument {
        val ticker = row(id = TICKER_ID, name = TICKER).copy(
            values = mapOf(TICK_PARAM to DataValue.Text(value = tick.toString())),
            measured = tick == SHOWN_TICK,
        )
        val space = if (open) SlotSpace(maxWidth = WIDTH_DP, maxHeight = PANEL_HEIGHT_DP) else null
        val content = SlotContent(
            width = WIDTH_DP,
            height = PANEL_HEIGHT_DP,
            space = space,
            nodes = listOf(row(id = BADGE_ID, name = BADGE)),
        )
        val panel = componentNode(id = PANEL_ID, name = PANEL).copy(
            y = ROW_HEIGHT_DP,
            width = WIDTH_DP,
            height = PANEL_HEIGHT_DP,
            values = mapOf(OPEN_PARAM to DataValue.Flag(value = open)),
            slots = mapOf(CONTENT to content),
        )
        return documentOf(ticker, panel)
    }

    private fun row(id: Int, name: String): DocumentNode.Component =
        componentNode(id = id, name = name).copy(width = WIDTH_DP, height = ROW_HEIGHT_DP)

    private fun bindings() = ComponentBindings {
        listOf(TICKER, BADGE).forEach { name ->
            bind(name = name) { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = ROW_HEIGHT_DP.dp)) }
        }
        bind(name = PANEL) { placed ->
            Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = PANEL_HEIGHT_DP.dp)) {
                if (placed.flag(name = OPEN_PARAM)) placed.slot(name = CONTENT)()
            }
        }
    }

    private fun FakeConnection.applied(revision: Long): ConsumerMessage.ScreenApplied? = messagesAfterIntroduction()
        .filterIsInstance<ConsumerMessage.ScreenApplied>()
        .lastOrNull { message -> message.revision == revision }
}
