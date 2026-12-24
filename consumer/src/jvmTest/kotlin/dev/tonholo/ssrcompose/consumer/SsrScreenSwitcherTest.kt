package dev.tonholo.ssrcompose.consumer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.textBox
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SWITCHER_ID = 10
private const val COLLAPSED_ID = 11
private const val EXPANDED_ID = 12
private const val MARKER_ID = 13
private const val COLLAPSED = "Show more"
private const val EXPANDED = "All of it"
private const val MARKER = "Next revision"
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 50f
private const val MARKER_TOP_DP = 100f

private fun label(id: Int, text: String) =
    textBox(text = text, width = WIDTH_DP, height = HEIGHT_DP).copy(id = id)

private val switcher = DocumentNode.Switcher(
    id = SWITCHER_ID,
    x = 0f,
    y = 0f,
    width = WIDTH_DP,
    height = HEIGHT_DP,
    selected = 0,
    largestWidth = WIDTH_DP,
    largestHeight = HEIGHT_DP,
    variants = listOf(
        listOf(
            label(id = COLLAPSED_ID, text = COLLAPSED)
                .copy(click = Click.Local(switcher = SWITCHER_ID, variant = 1)),
        ),
        listOf(label(id = EXPANDED_ID, text = EXPANDED)),
    ),
)

class SsrScreenSwitcherTest {
    @Test
    fun `given SsrScreen, when a local click is tapped, then the variant shows and Switched is sent`() {
        // Arrange
        val connection = connectionShowing(switcher)
        var expandedShown = false

        // Act
        runSsrScreen(connection = connection) { scene ->
            scene.awaitText(text = COLLAPSED)
            val position = Offset(x = WIDTH_DP / 2, y = HEIGHT_DP / 2)
            scene.sendPointerEvent(eventType = PointerEventType.Press, position = position)
            scene.sendPointerEvent(eventType = PointerEventType.Release, position = position)
            expandedShown = scene.awaitText(text = EXPANDED)
            scene.renderUntil { connection.switches().isNotEmpty() }
        }

        // Assert
        val expected = true to listOf(ConsumerMessage.Switched(switcher = SWITCHER_ID, variant = 1))
        assertEquals(expected = expected, actual = expandedShown to connection.switches())
    }

    @Test
    fun `given a switched variant, when a revision selects the old one, then the chosen variant stays`() {
        // Arrange
        val connection = connectionShowing(switcher)
        var shown = Triple(first = false, second = false, third = true)

        // Act
        runSsrScreen(connection = connection) { scene ->
            scene.awaitText(text = COLLAPSED)
            val position = Offset(x = WIDTH_DP / 2, y = HEIGHT_DP / 2)
            scene.sendPointerEvent(eventType = PointerEventType.Press, position = position)
            scene.sendPointerEvent(eventType = PointerEventType.Release, position = position)
            scene.awaitText(text = EXPANDED)
            val marker = label(id = MARKER_ID, text = MARKER).copy(y = MARKER_TOP_DP)
            connection.deliverScreen(revision = 2L, switcher, marker)
            shown = Triple(
                first = scene.awaitText(text = MARKER),
                second = scene.hasText(text = EXPANDED),
                third = scene.hasText(text = COLLAPSED),
            )
        }

        // Assert
        assertEquals(expected = Triple(first = true, second = true, third = false), actual = shown)
    }
}

private fun connectionShowing(vararg nodes: DocumentNode) = FakeConnection().also { connection ->
    connection.deliver(message = ACCEPTED)
    connection.deliverScreen(revision = 1L, *nodes)
}

private fun FakeConnection.deliverScreen(revision: Long, vararg nodes: DocumentNode) {
    val content = documentOf(*nodes)
    deliver(message = ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = false, content = content))
}

private fun FakeConnection.switches() = messagesAfterIntroduction().filterIsInstance<ConsumerMessage.Switched>()
