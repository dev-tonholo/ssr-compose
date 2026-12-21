package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.internal.device.DeviceValues
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.core.handshake.FontScalePoint
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val EXAMPLE_CHILD_COUNT = 2
private const val GREETING = "Greeting"
private const val SECTION = "Section"
private const val CONTENT = "content"
private const val SLOT_TEXT = "Rendered by the server, inside the app's Section"
private const val SECTION_WIDTH = 379.4f
private const val SECTION_HEIGHT = 160f
private const val SLOT_WIDTH = 347.4f
private const val MEASURED_WIDTH_DP = 120f
private const val MEASURED_HEIGHT_DP = 40f
private const val PADDING_DP = 16
private const val CARD_HEIGHT_DP = 96
private const val CARD_RADIUS_DP = 12
private const val CARD_TEXT = "Tapped 2 times"
private const val CARD_TEXT_SP = 16
private const val FOOTER_TEXT = "Served by the producer"
private const val FOOTER_TEXT_SP = 14
private const val FOOTER_MAX_LINES = 2
private const val FOOTER_LAID_OUT_LINES = 1
private const val TITLE = "title"
private const val TITLE_TEXT = "Hi"
private const val BELOW_TEXT = "Below the app's card"
private const val BELOW_TEXT_SP = 14
private const val COMPONENT_WIDTH_DP = 379.4f
private const val COMPONENT_HEIGHT_DP = 120f
private const val COMPONENT_X_DP = 16f
private const val COMPONENT_Y_DP = 16f
private const val BELOW_TEXT_X_DP = 16f
private const val BELOW_TEXT_Y_DP = 152f
private const val BELOW_TEXT_WIDTH_DP = 379.4f
private const val BELOW_TEXT_HEIGHT_DP = 16.4f
private const val BELOW_TEXT_WEIGHT = 400
private const val OFFERED_WIDTH_DP = 379.4f
private const val OFFERED_HEIGHT_DP = 811.4f
private val CARD_COLOR = Color(color = 0xFF6200EE)
private val BELOW_TEXT_COLOR = DocumentColor(argb = 0xFF000000u)
private val FOOTER_COLOR = Color(color = 0xDE000000)

class FirstScreenContractTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `given R20 example three, when the consumer measures it, then it shows measured slot content`() = runTest {
        // Arrange
        val producer = producer { ExampleThree() }
        withSession(producer = producer, clock = testScheduler.timeSource) { session ->
            val first = session.awaitPending()
            val section = assertIs<DocumentNode.Component>(value = first.document.root.children.single())
            val space = SlotSpace(maxWidth = SLOT_WIDTH, maxHeight = null)
            val sectionReport = Measurement(
                id = section.id,
                width = SECTION_WIDTH,
                height = SECTION_HEIGHT,
                slots = mapOf(CONTENT to space),
            )

            // Act
            session.reportMeasurements(revision = first.revision, components = listOf(sectionReport))
            session.reportHandled(revision = first.revision, shown = false)
            val second = session.pendingDocument.filterNotNull().first { it.revision > first.revision }
            val slot = assertIs<DocumentNode.Component>(value = second.document.root.children.single())
                .slots.getValue(key = CONTENT)
            val nested = slot.nodes.filterIsInstance<DocumentNode.Component>().single()
            session.reportMeasurements(
                revision = second.revision,
                components = listOf(
                    sectionReport,
                    Measurement(id = nested.id, width = MEASURED_WIDTH_DP, height = MEASURED_HEIGHT_DP),
                ),
            )
            session.reportHandled(revision = second.revision, shown = false)
            val finalPending = session.pendingDocument.filterNotNull().first { it.revision > second.revision }
            session.reportMeasurements(revision = finalPending.revision, components = listOf(sectionReport))
            session.reportHandled(revision = finalPending.revision, shown = false)
            val shown = session.awaitShown()

            // Assert
            val placed = assertIs<DocumentNode.Component>(value = shown.document.root.children.single())
            val content = placed.slots.getValue(key = CONTENT)
            assertEquals(expected = SECTION_WIDTH, actual = placed.width)
            assertEquals(expected = SECTION_HEIGHT, actual = placed.height)
            assertEquals(expected = space, actual = content.space)
            val text = content.nodes.filterIsInstance<DocumentNode.Text>().single()
            assertEquals(expected = SLOT_TEXT, actual = text.text)
            val child = content.nodes.filterIsInstance<DocumentNode.Component>().single()
            assertTrue(actual = child.measured)
            assertEquals(expected = MEASURED_WIDTH_DP, actual = child.width)
            assertEquals(expected = MEASURED_HEIGHT_DP, actual = child.height)
        }
    }

    @Test
    fun `given R20 example one, when the consumer opens it, then the screen is shown`() = runTest {
        // Arrange
        val producer = producer { ExampleOne() }

        // Act
        withSession(producer = producer) { session ->
            val shown = session.awaitShown()

            // Assert
            val children = shown.document.root.children
            assertEquals(expected = EXAMPLE_CHILD_COUNT, actual = children.size)
            [val cardNode, val footerNode] = children
            val card = assertIs<DocumentNode.Box>(value = cardNode)
            val cardText = assertIs<DocumentNode.Text>(value = card.children.single())
            val footer = assertIs<DocumentNode.Text>(value = footerNode)
            assertEquals(expected = CARD_TEXT, actual = cardText.text)
            assertEquals(expected = FOOTER_TEXT, actual = footer.text)
            assertEquals(expected = FOOTER_LAID_OUT_LINES, actual = footer.maxLines)
            assertEquals(expected = PADDING_DP.toFloat(), actual = card.x)
            assertEquals(expected = CARD_HEIGHT_DP.toFloat(), actual = card.height)
            assertEquals(expected = card.y + card.height + PADDING_DP, actual = footer.y)
        }
    }

    @Test
    fun `given R20 example two, when the consumer measures the component, then the text below it moves into place`() =
        runTest {
            // Arrange
            val producer = producer { ExampleTwo() }
            withSession(producer = producer) { session ->
                val pending = session.awaitPending()
                val component = assertIs<DocumentNode.Component>(value = pending.document.root.children.first())
                assertEquals(expected = OFFERED_WIDTH_DP, actual = component.maxWidth)
                assertEquals(expected = OFFERED_HEIGHT_DP, actual = component.maxHeight)
                val measurement = Measurement(
                    id = component.id,
                    width = COMPONENT_WIDTH_DP,
                    height = COMPONENT_HEIGHT_DP,
                )

                // Act
                session.reportMeasurements(revision = pending.revision, components = listOf(measurement))
                session.reportHandled(revision = pending.revision, shown = false)
                val shown = session.awaitShown()

                // Assert
                val pendingText = pending.document.root.children.filterIsInstance<DocumentNode.Text>().single()
                assertEquals(expected = BELOW_TEXT, actual = pendingText.text)
                assertTrue(actual = pendingText.y < BELOW_TEXT_Y_DP)
                assertTrue(actual = shown.revision > pending.revision)
                [val componentNode, val textNode] = shown.document.root.children
                val text = assertIs<DocumentNode.Text>(value = textNode)
                assertEquals(expected = BELOW_TEXT, actual = text.text)
                assertEquals(expected = BELOW_TEXT_X_DP, actual = text.x)
                assertEquals(expected = BELOW_TEXT_Y_DP, actual = text.y)
                assertEquals(expected = BELOW_TEXT_WIDTH_DP, actual = text.width)
                assertEquals(expected = BELOW_TEXT_HEIGHT_DP, actual = text.height)
                assertEquals(expected = BELOW_TEXT_SP.toFloat(), actual = text.style.size)
                assertEquals(expected = BELOW_TEXT_WEIGHT, actual = text.style.weight)
                assertEquals(expected = BELOW_TEXT_COLOR, actual = text.style.color)
                val placed = assertIs<DocumentNode.Component>(value = componentNode)
                assertEquals(expected = component.id, actual = placed.id)
                assertEquals(expected = GREETING, actual = placed.name)
                assertEquals(expected = DataValue.Text(value = TITLE_TEXT), actual = placed.values[TITLE])
                assertEquals(expected = COMPONENT_X_DP, actual = placed.x)
                assertEquals(expected = COMPONENT_Y_DP, actual = placed.y)
                assertEquals(expected = COMPONENT_WIDTH_DP, actual = placed.width)
                assertEquals(expected = COMPONENT_HEIGHT_DP, actual = placed.height)
                assertEquals(expected = OFFERED_WIDTH_DP, actual = placed.maxWidth)
                assertEquals(expected = OFFERED_HEIGHT_DP, actual = placed.maxHeight)
            }
        }

    @Test
    fun `given a pending component, when measured, then the next screen is shown`() =
        runTest {
            // Arrange
            val producer = producer {
                ConsumerComponent(catalogVersion = CatalogVersion(value = CATALOG), name = GREETING)
            }
            withSession(producer = producer) { session ->
                val pending = session.awaitPending()
                val component = pending.document.root.greeting()
                val measurement = Measurement(id = component.id, width = MEASURED_WIDTH_DP, height = MEASURED_HEIGHT_DP)

                // Act
                session.reportMeasurements(revision = pending.revision, components = listOf(measurement))
                session.reportHandled(revision = pending.revision, shown = false)
                val shown = session.awaitShown()

                // Assert
                assertTrue(actual = shown.revision > pending.revision)
                assertNull(actual = session.pendingDocument.value)
                val placed = shown.document.root.greeting()
                assertEquals(expected = MEASURED_WIDTH_DP, actual = placed.width)
                assertEquals(expected = MEASURED_HEIGHT_DP, actual = placed.height)
            }
        }
}

@Composable
private fun ExampleTwo(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(all = PADDING_DP.dp)) {
        ConsumerComponent(
            catalogVersion = CatalogVersion(value = CATALOG),
            name = GREETING,
            values = mapOf(TITLE to DataValue.Text(value = TITLE_TEXT)),
        )
        Spacer(modifier = Modifier.height(height = PADDING_DP.dp))
        ScaledBasicText(
            text = BELOW_TEXT,
            modifier = Modifier.fillMaxWidth(),
            style = TextStyle(
                fontFamily = LocalConsumer.current.fonts.default,
                fontSize = BELOW_TEXT_SP.sp,
            ),
        )
    }
}

@Composable
private fun ExampleThree() {
    Box(modifier = Modifier.padding(all = PADDING_DP.dp)) {
        ConsumerComponent(
            catalogVersion = CatalogVersion(value = CATALOG),
            name = SECTION,
            slots = mapOf(
                CONTENT to {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ScaledBasicText(
                            text = SLOT_TEXT,
                            style = TextStyle(
                                fontFamily = LocalConsumer.current.fonts.default,
                                fontSize = FOOTER_TEXT_SP.sp,
                            ),
                        )
                        ConsumerComponent(catalogVersion = CatalogVersion(value = CATALOG), name = GREETING)
                    }
                },
            ),
        )
    }
}

private fun DocumentNode.Box.greeting(): DocumentNode.Component {
    val component = assertIs<DocumentNode.Component>(value = children.single())
    assertEquals(expected = GREETING, actual = component.name)
    return component
}

@Composable
private fun ExampleOne(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(all = PADDING_DP.dp)) {
        ExampleCard()
        Spacer(modifier = Modifier.height(height = PADDING_DP.dp))
        ScaledBasicText(
            text = FOOTER_TEXT,
            modifier = Modifier.fillMaxWidth(),
            style = TextStyle(
                fontFamily = LocalConsumer.current.fonts.default,
                fontSize = FOOTER_TEXT_SP.sp,
                color = FOOTER_COLOR,
            ),
            maxLines = FOOTER_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExampleCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height = CARD_HEIGHT_DP.dp)
            .background(color = CARD_COLOR, shape = RoundedCornerShape(size = CARD_RADIUS_DP.dp))
            .padding(all = PADDING_DP.dp),
    ) {
        ScaledBasicText(
            text = CARD_TEXT,
            style = TextStyle(
                fontFamily = LocalConsumer.current.fonts.default,
                fontSize = CARD_TEXT_SP.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
            ),
        )
    }
}
