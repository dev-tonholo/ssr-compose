package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.APP
import dev.tonholo.ssrcompose.consumer.internal.session.CATALOG_VERSION
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private const val FAR_ROW = 900
private const val FIRST_TEXT_ID = 5_000
private const val FAR_NAME = "far"
private const val FAR_WIDTH = 100f
private const val FAR_HEIGHT = 10f
private const val GROWN_HEIGHT = 20f
private const val FIRST_REVISION = 1L
private val FRAME_INTERVAL = 16.milliseconds
private val SCREEN_TIMEOUT = 5.seconds

class FarComponentMeasuredTest {
    @Test
    fun `given a component far from the viewport, when its size changes, then the new size is reported`() {
        // Arrange
        val grown = mutableStateOf(value = false)
        val reports = mutableListOf<Measurement>()
        val document = documentWithFarComponent(measured = true)
        val probe = RowsProbe()

        // Act
        withDesktopScene { scene ->
            scene.show(
                document = document,
                probe = probe,
                components = farComponents(grown = grown),
                reports = ScreenReports(onReport = { _, measurements -> reports += measurements }),
            )
            grown.value = true
            scene.settle()
        }

        // Assert
        assertEquals(
            expected = Measurement(id = FIRST_ROW_NODE_ID + FAR_ROW, width = FAR_WIDTH, height = GROWN_HEIGHT),
            actual = reports.last(),
        )
    }

    @Test
    fun `given a pending document asking for a far component, when measured, then it is shown with no scroll`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = FIRST_REVISION,
                pending = true,
                content = documentWithFarComponent(measured = false),
            ),
        )

        // Act
        val shownOnTime = runScene(connection = connection) { scene ->
            withTimeoutOrNull(timeout = SCREEN_TIMEOUT) {
                while (!connection.hasShownApplied()) {
                    scene.render().close()
                    delay(duration = FRAME_INTERVAL)
                }
                true
            } ?: false
        }

        // Assert
        assertTrue(actual = shownOnTime)
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = FIRST_REVISION, shown = true),
            actual = connection.messagesAfterIntroduction().last(),
        )
    }

    private fun runScene(connection: FakeConnection, block: suspend (ImageComposeScene) -> Boolean): Boolean =
        runBlocking(context = Dispatchers.Main.immediate) {
            withDesktopScene(context = coroutineContext) { scene ->
                scene.setContent {
                    SsrScreen(
                        screen = SCREEN,
                        bindings = farBindings(grown = mutableStateOf(value = false)),
                        catalogVersion = CATALOG_VERSION,
                        connection = { connection },
                        app = APP,
                    )
                }
                block(scene)
            }
        }

    private fun FakeConnection.hasShownApplied() = messagesAfterIntroduction()
        .filterIsInstance<ConsumerMessage.ScreenApplied>()
        .any { applied -> applied.shown }
}

private fun documentWithFarComponent(measured: Boolean) = scrollOf(
    children = textRows() + listOf(
        rowNode(index = FAR_ROW, x = 0f, y = FAR_ROW * ROW_SIDE, width = FAR_WIDTH, height = FAR_HEIGHT)
            .copy(name = FAR_NAME, maxHeight = null, measured = measured),
    ),
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = (FAR_ROW + 1) * ROW_SIDE,
)

private fun textRows() = (0 until FAR_ROW).map { index ->
    DocumentNode.Text(
        id = FIRST_TEXT_ID + index,
        x = 0f,
        y = index * ROW_SIDE,
        width = VIEWPORT_SIDE,
        height = ROW_SIDE,
        text = rowLabel(index = index),
        style = plainStyle(),
    )
}

private fun farBindings(grown: State<Boolean>) = ComponentBindings {
    bind(name = FAR_NAME) {
        Box(modifier = Modifier.size(width = FAR_WIDTH.dp, height = (if (grown.value) GROWN_HEIGHT else FAR_HEIGHT).dp))
    }
}

private fun farComponents(grown: State<Boolean>) = AppComponents(
    fonts = DocumentFonts { null },
    bindings = farBindings(grown = grown),
)
