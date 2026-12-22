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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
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
import kotlinx.coroutines.yield

class ProbeRestTest {
    private val log = mutableListOf<String>()
    private var frame = 0

    @Test
    fun frameBetweenYields() {
        for (visible in listOf(true, false)) for (turns in 0..4) repeat(2) {
            println("PROBE_B visible=$visible turnsBeforeFrame=$turns -> ${grows(visible, turns)}")
        }
    }

    private fun grows(visible: Boolean, turns: Int): String {
        val bindings = ComponentBindings {
            bind("Card") {
                var height by remember { mutableStateOf(40.dp) }
                Box(modifier = Modifier.size(width = 100.dp, height = height).onSizeChanged { height = 60.dp })
            }
        }
        return session(bindings, visible, first = text()) { scene, connection ->
            connection.deliver(message = screen(2, node(3, "Card")))
            repeat(12) { repeat(turns) { yield() }; scene.render().close(); yield() }
            repeat(20) { scene.render().close(); delay(5) }
        }
    }

    @Test
    fun liveGrowsBeforeArrival() {
        for (grow in listOf(false, true)) repeat(2) {
            var height by mutableStateOf(40.dp)
            frame = 0; log.clear()
            val bindings = ComponentBindings {
                bind("A") { Box(Modifier.size(100.dp, height).drawBehind { log += "f$frame A${size.height.toInt()}" }) }
                bind("B") { Box(Modifier.size(100.dp, 40.dp).drawBehind { log += "f$frame B" }) }
                bind("C") { Box(Modifier.size(100.dp, 40.dp).drawBehind { log += "f$frame C" }) }
            }
            val out = session(bindings, true, first = null) { scene, connection ->
                connection.deliver(message = ProducerMessage.Screen(screen = SCREEN, revision = 1, pending = false, content = documentOf(node(3, "A").copy(measured = true), node(4, "B", 100f).copy(measured = true))))
                repeat(20) { scene.render().close(); delay(5) }
                log.clear()
                if (grow) height = 60.dp
                connection.deliver(message = screen(2, node(3, "A").copy(measured = true), node(5, "C", 100f)))
                delay(60)
                repeat(20) { frame++; scene.render().close(); delay(5) }
            }
            println("PROBE_C grow=$grow -> $out draws=$log")
        }
    }

    @Test
    fun stateAcrossHiddenRevisions() {
        for (visible in listOf(true, false)) repeat(2) {
            var starts = 0
            val bindings = ComponentBindings {
                bind("Card") {
                    LaunchedEffect(Unit) { starts++ }
                    Box(Modifier.size(100.dp, 41.dp))
                }
            }
            val out = session(bindings, visible, first = text()) { scene, connection ->
                for (revision in 2L..4L) {
                    connection.deliver(message = screen(revision, node(3, "Card")))
                    repeat(20) { scene.render().close(); delay(5) }
                }
            }
            println("PROBE_D visible=$visible effectStarts=$starts -> $out")
        }
    }

    private fun session(
        bindings: ComponentBindings,
        visible: Boolean,
        first: DocumentNode?,
        act: suspend (ImageComposeScene, FakeConnection) -> Unit,
    ): String {
        val connection = FakeConnection()
        var measures by mutableStateOf(true)
        connection.deliver(message = ACCEPTED)
        if (first != null) connection.deliver(message = ProducerMessage.Screen(screen = SCREEN, revision = 1, pending = false, content = documentOf(first)))
        return runBlocking(context = Dispatchers.Main) {
            withDesktopScene(context = coroutineContext) { scene ->
                scene.setContent {
                    Host({ measures }) {
                        SsrScreen(screen = SCREEN, bindings = bindings, catalogVersion = CATALOG_VERSION, connection = { connection }, app = APP)
                    }
                }
                repeat(10) { scene.render().close(); delay(5) }
                measures = visible
                repeat(3) { scene.render().close(); delay(5) }
                act(scene, connection)
                connection.messagesAfterIntroduction().drop(1).map { m ->
                    when (m) {
                        is ConsumerMessage.ComponentMeasured -> "r${m.revision}:" + m.components.map { "${it.id}=${it.height}" }
                        is ConsumerMessage.ScreenApplied -> "r${m.revision}:shown=${m.shown}"
                        else -> m.toString()
                    }
                }.toString()
            }
        }
    }

    private fun text() = DocumentNode.Text(id = 2, x = 0f, y = 0f, width = 100f, height = 40f, text = "Old", style = plainStyle())
    private fun node(id: Int, name: String, y: Float = 0f) = componentNode(id = id, name = name).copy(y = y, width = 100f, height = 40f, measured = false)
    private fun screen(revision: Long, vararg nodes: DocumentNode) = ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = true, content = documentOf(*nodes))

    @Composable
    private fun Host(measures: () -> Boolean, content: @Composable () -> Unit) {
        Layout(content = content) { measurables, constraints ->
            if (!measures()) return@Layout layout(width = 0, height = 0) {}
            val placeables = measurables.map { it.measure(constraints) }
            layout(constraints.maxWidth, constraints.maxHeight) { placeables.forEach { it.place(0, 0) } }
        }
    }
}
