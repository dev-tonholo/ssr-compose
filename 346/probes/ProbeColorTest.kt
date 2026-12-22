package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.APP
import dev.tonholo.ssrcompose.consumer.internal.session.CATALOG_VERSION
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

class ProbeColorTest {
    @Test
    fun probe() {
        for (visible in listOf(true, false)) for (behind in listOf(false, true)) for (writes in listOf(false, true)) {
            for (again in listOf(false, true)) repeat(3) {
                println("PROBE visible=$visible behind=$behind writesColor=$writes afterRejected=$again -> ${run(visible, behind, writes, again)}")
            }
        }
    }

    private fun run(visible: Boolean, behind: Boolean, writes: Boolean, again: Boolean): String {
        val connection = FakeConnection()
        var measures by mutableStateOf(true)
        connection.deliver(message = ACCEPTED)
        connection.deliver(message = ProducerMessage.Screen(screen = SCREEN, revision = 1, pending = false, content = documentOf(
            DocumentNode.Text(id = 2, x = 0f, y = 0f, width = 100f, height = 40f, text = "Old", style = plainStyle()))))
        val bindings = ComponentBindings {
            bind("Card") {
                var color by remember { mutableStateOf(Color.Red) }
                if (writes) LaunchedEffect(Unit) { color = Color.Blue }
                Box(modifier = Modifier.size(width = 100.dp, height = 40.dp).background(color = color))
            }
            bind("Tall") { Box(modifier = Modifier.size(width = 100.dp, height = 60.dp)) }
        }
        var frames = 0
        return runBlocking(context = Dispatchers.Main) {
            withDesktopScene(context = coroutineContext) { scene ->
                scene.setContent {
                    Host({ measures }) {
                        SsrScreen(screen = SCREEN, bindings = bindings, catalogVersion = CATALOG_VERSION, connection = { connection }, app = APP)
                    }
                }
                scene.until(connection, 1)
                if (again) { deliver(connection, 2, 3, "Tall"); scene.until(connection, 2); repeat(3) { scene.render().close(); delay(5) } }
                measures = visible
                repeat(2) { scene.render().close(); delay(5) }
                if (behind) connection.deliver(message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = dev.tonholo.ssrcompose.consumer.internal.session.UNAVAILABLE_REASON))
                deliver(connection, 3, 4, "Card")
                frames = scene.until(connection, 3)
                val first = connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>().filter { it.revision == 3L }
                "frames=$frames all=${connection.messagesAfterIntroduction().drop(1)} applied=${first.map { it.shown }} measured=${connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ComponentMeasured>().filter { it.revision == 3L }.map { m -> m.components.map { it.height } }}"
            }
        }
    }

    private suspend fun ImageComposeScene.until(connection: FakeConnection, revision: Long): Int {
        var n = 0
        while (n < 60 && connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>().none { it.revision == revision }) {
            render().close(); n++; delay(8)
        }
        return n
    }

    private fun deliver(connection: FakeConnection, revision: Long, id: Int, name: String) = connection.deliver(
        message = ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = true, content = documentOf(
            componentNode(id = id, name = name).copy(width = 100f, height = 40f, measured = false))))

    @Composable
    private fun Host(measures: () -> Boolean, content: @Composable () -> Unit) {
        Layout(content = content) { measurables, constraints ->
            if (!measures()) return@Layout layout(width = 0, height = 0) {}
            val placeables = measurables.map { it.measure(constraints) }
            layout(constraints.maxWidth, constraints.maxHeight) { placeables.forEach { it.place(0, 0) } }
        }
    }
}
