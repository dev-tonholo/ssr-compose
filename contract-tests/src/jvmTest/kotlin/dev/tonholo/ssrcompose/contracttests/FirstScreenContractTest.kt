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
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val HOME = "home"
private const val CATALOG = "1"
private const val APP_VERSION = "1"
private const val APP_VARIANT = "contract-test"
private const val LANGUAGE = "en"
private const val FONT_SCALE = 1f
private const val FONT_SCALE_SAMPLE_SP = 1f
private const val EXAMPLE_CHILD_COUNT = 2
private const val GREETING = "Greeting"
private const val MEASURED_WIDTH_DP = 120f
private const val MEASURED_HEIGHT_DP = 40f
private const val VIEWPORT_WIDTH_PX = 2057
private const val VIEWPORT_HEIGHT_PX = 4217
private const val DENSITY = 5f
private const val PADDING_DP = 16
private const val CARD_HEIGHT_DP = 96
private const val CARD_RADIUS_DP = 12
private const val CARD_TEXT = "Tapped 2 times"
private const val CARD_TEXT_SP = 16
private const val FOOTER_TEXT = "Served by the producer"
private const val FOOTER_TEXT_SP = 14
private const val FOOTER_MAX_LINES = 2
private val CARD_COLOR = Color(color = 0xFF6200EE)
private val FOOTER_COLOR = Color(color = 0xDE000000)

class FirstScreenContractTest {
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
            val (cardNode, footerNode) = children
            val card = assertIs<DocumentNode.Box>(value = cardNode)
            val cardText = assertIs<DocumentNode.Text>(value = card.children.single())
            val footer = assertIs<DocumentNode.Text>(value = footerNode)
            assertEquals(expected = CARD_TEXT, actual = cardText.text)
            assertEquals(expected = FOOTER_TEXT, actual = footer.text)
            assertEquals(expected = PADDING_DP.toFloat(), actual = card.x)
            assertEquals(expected = CARD_HEIGHT_DP.toFloat(), actual = card.height)
            assertEquals(expected = card.y + card.height + PADDING_DP, actual = footer.y)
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

private fun DocumentNode.Box.greeting(): DocumentNode.Component {
    val component = assertIs<DocumentNode.Component>(value = children.single())
    assertEquals(expected = GREETING, actual = component.name)
    return component
}

private fun producer(content: @Composable () -> Unit) = Producer {
    catalog(version = CATALOG) {
        screen(name = HOME, content = content)
    }
}

private suspend fun withSession(producer: Producer, verify: suspend (ConsumerSession) -> Unit) = coroutineScope {
    val (server, client) = InMemoryConnection.pair()
    val session = ConsumerSession(
        screen = HOME,
        catalogVersion = CatalogVersion(value = CATALOG),
        app = AppIdentity(version = APP_VERSION, variant = APP_VARIANT),
        deviceValues = FakeDeviceValues(),
        openConnection = { client },
        codec = MessageCodec.json(),
        decodingContext = EmptyCoroutineContext,
        mainContext = EmptyCoroutineContext,
    )
    val serving = launch { producer.serve(connection = server) }
    val consuming = launch { session.run() }
    try {
        verify(session)
    } finally {
        consuming.cancel()
        client.close()
        serving.cancel()
        server.close()
    }
}

private suspend fun ConsumerSession.awaitShown() = state.first { it != SessionState.Connecting }.let { result ->
    assertIs<SessionState.Showing>(value = result, message = result.toString())
}

private suspend fun ConsumerSession.awaitPending() =
    state.combine(flow = pendingDocument) { current, pending -> current to pending }
        .first { (current, pending) -> current != SessionState.Connecting || pending != null }
        .let { (current, pending) ->
            assertEquals(expected = SessionState.Connecting, actual = current)
            assertNotNull(actual = pending)
        }

private class FakeDeviceValues : DeviceValues {
    override val current = DeviceContext(
        density = DENSITY,
        screenWidthPx = VIEWPORT_WIDTH_PX,
        screenHeightPx = VIEWPORT_HEIGHT_PX,
        theme = Theme.Light,
        language = LANGUAGE,
        fontScale = FONT_SCALE,
        fontScaleCurve = FontScaleCurve(
            points = listOf(FontScalePoint(sp = FONT_SCALE_SAMPLE_SP, dp = FONT_SCALE_SAMPLE_SP * FONT_SCALE)),
        ),
        layoutDirection = LayoutDirection.Ltr,
    )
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
