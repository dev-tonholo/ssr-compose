package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

private const val SECTION = "Section"
private const val CARD = "Card"
private const val GREETING = "Greeting"
private const val CONTENT = "content"
private const val OUTER_TEXT = "Outer text"
private const val INNER_TEXT = "Inner text"
private const val TEXT_SP = 14
private const val TEXT_HEIGHT_DP = 20
private const val SCREEN_PADDING_DP = 16
private const val OUTER_PADDING_DP = 8
private const val INNER_PADDING_DP = 4
private const val SECTION_WIDTH = 379.4f
private const val SECTION_HEIGHT = 200f
private const val SECTION_SLOT_WIDTH = 347.4f
private const val CARD_WIDTH = 300f
private const val CARD_HEIGHT = 100f
private const val CARD_SLOT_WIDTH = 280f
private const val GREETING_WIDTH = 120f
private const val GREETING_HEIGHT = 40f
private const val SECTION_X = 16f
private const val SECTION_Y = 16f
private const val OUTER_TEXT_X = 8f
private const val OUTER_TEXT_Y = 0f
private const val CARD_X = 8f
private const val CARD_Y = 20f
private const val INNER_TEXT_X = 4f
private const val INNER_TEXT_Y = 0f
private const val GREETING_X = 4f
private const val GREETING_Y = 20f

class SlotContractTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `given two levels of slots, when the app measures them, then it shows the same nesting and positions`() =
        runTest {
            // Arrange
            val producer = producer { TwoLevelSlots() }
            withSession(producer = producer, clock = testScheduler.timeSource) { session ->
                // Act
                val shown = session.measureUntilShown()

                // Assert
                val section = shown.document.root.children.single()
                    .assertComponent(name = SECTION, x = SECTION_X, y = SECTION_Y)
                val [outerText, cardNode] = section.slotNodes()
                outerText.assertText(text = OUTER_TEXT, x = OUTER_TEXT_X, y = OUTER_TEXT_Y)
                val card = cardNode.assertComponent(name = CARD, x = CARD_X, y = CARD_Y)
                val [innerText, greeting] = card.slotNodes()
                innerText.assertText(text = INNER_TEXT, x = INNER_TEXT_X, y = INNER_TEXT_Y)
                greeting.assertComponent(name = GREETING, x = GREETING_X, y = GREETING_Y)
            }
        }
}

private suspend fun ConsumerSession.measureUntilShown(): SessionState.Showing {
    var revision: Long? = null
    while (true) {
        val [current, pending] = state.combine(flow = pendingDocument) { current, pending -> current to pending }
            .first { [current, pending] ->
                current != SessionState.Connecting || pending != null && pending.revision != revision
            }
        if (current != SessionState.Connecting) return assertIs<SessionState.Showing>(value = current)
        val next = checkNotNull(pending)
        revision = next.revision
        reportMeasurements(revision = next.revision, components = next.document.root.measurements())
        reportHandled(revision = next.revision, shown = false)
    }
}

private fun DocumentNode.measurements(): List<Measurement> = when (this) {
    is DocumentNode.Box -> children.flatMap { it.measurements() }
    is DocumentNode.Component ->
        listOf(measurement()) + slots.values.flatMap { slot -> slot.nodes.flatMap { it.measurements() } }
    else -> emptyList()
}

private fun DocumentNode.Component.measurement(): Measurement = when (name) {
    SECTION -> Measurement(
        id = id,
        width = SECTION_WIDTH,
        height = SECTION_HEIGHT,
        slots = mapOf(CONTENT to SlotSpace(maxWidth = SECTION_SLOT_WIDTH, maxHeight = null)),
    )
    CARD -> Measurement(
        id = id,
        width = CARD_WIDTH,
        height = CARD_HEIGHT,
        slots = mapOf(CONTENT to SlotSpace(maxWidth = CARD_SLOT_WIDTH, maxHeight = null)),
    )
    else -> Measurement(id = id, width = GREETING_WIDTH, height = GREETING_HEIGHT)
}

private fun DocumentNode.Component.slotNodes(): List<DocumentNode> {
    val nodes = slots.getValue(key = CONTENT).nodes
    assertEquals(expected = 2, actual = nodes.size, message = nodes.toString())
    return nodes
}

private fun DocumentNode.assertComponent(name: String, x: Float, y: Float): DocumentNode.Component {
    val component = assertIs<DocumentNode.Component>(value = this)
    assertEquals(expected = name, actual = component.name)
    assertEquals(expected = x, actual = component.x, message = name)
    assertEquals(expected = y, actual = component.y, message = name)
    return component
}

private fun DocumentNode.assertText(text: String, x: Float, y: Float) {
    val node = assertIs<DocumentNode.Text>(value = this)
    assertEquals(expected = text, actual = node.text)
    assertEquals(expected = x, actual = node.x, message = text)
    assertEquals(expected = y, actual = node.y, message = text)
}

@Composable
private fun TwoLevelSlots() {
    Box(modifier = Modifier.padding(all = SCREEN_PADDING_DP.dp)) {
        SlotComponent(name = SECTION) {
            Column(modifier = Modifier.padding(start = OUTER_PADDING_DP.dp)) {
                SlotText(text = OUTER_TEXT)
                SlotComponent(name = CARD) {
                    Column(modifier = Modifier.padding(start = INNER_PADDING_DP.dp)) {
                        SlotText(text = INNER_TEXT)
                        ConsumerComponent(catalogVersion = CatalogVersion(value = CATALOG), name = GREETING)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotComponent(name: String, content: @Composable () -> Unit) {
    ConsumerComponent(
        catalogVersion = CatalogVersion(value = CATALOG),
        name = name,
        slots = mapOf(CONTENT to content),
    )
}

@Composable
private fun SlotText(text: String) {
    ScaledBasicText(
        text = text,
        modifier = Modifier.height(height = TEXT_HEIGHT_DP.dp),
        style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = TEXT_SP.sp),
    )
}
