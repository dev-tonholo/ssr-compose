package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull

private const val GREETING = "Greeting"
private const val TICK_PARAM = "tick"
private const val TEXT_SP = 14
private const val MEASURED_WIDTH_DP = 120f
private const val MEASURED_HEIGHT_DP = 40f
private const val PANEL = "Panel"
private const val CONTENT = "content"
private const val FOOTER = "Footer"
private const val PANEL_TAG = "panel"
private const val GROWTH_DP = 20f
private const val SETTLING_FRAMES = 3
private val FRAME_INTERVAL = 16.milliseconds
private val SETTLE_TIMEOUT = 5.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ConfirmedShowContractTest {
    @Test
    fun `given a home tick with unchanged size, when confirmed, then producer sends one Screen`() =
        runTest {
            // Arrange
            var ticks by mutableIntStateOf(value = 0)
            val producer = producer {
                ScaledBasicText(
                    text = "Tick $ticks",
                    style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = TEXT_SP.sp),
                )
                ConsumerComponent(
                    catalogVersion = CatalogVersion(value = CATALOG),
                    name = GREETING,
                    values = mapOf(TICK_PARAM to DataValue.Text(value = ticks.toString())),
                )
            }
            lateinit var recording: RecordingConnection
            withSession(
                producer = producer,
                clock = testScheduler.timeSource,
                serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
            ) { session ->
                val initial = session.awaitPending()
                val componentId = initial.document.root.componentId()
                val measurement = Measurement(
                    id = componentId,
                    width = MEASURED_WIDTH_DP,
                    height = MEASURED_HEIGHT_DP,
                )
                session.reportMeasurements(revision = initial.revision, components = listOf(measurement))
                session.reportHandled(revision = initial.revision, shown = false)
                val shown = session.awaitShown()
                session.reportHandled(revision = shown.revision, shown = true)
                runCurrent()

                // Act
                ticks++
                val tickPending = session.pendingDocument.filterNotNull().first { it.revision > shown.revision }
                session.reportMeasurements(revision = tickPending.revision, components = listOf(measurement))
                session.confirmPending(revision = tickPending.revision)
                session.reportHandled(revision = tickPending.revision, shown = true)
                recording.awaitRecorded(exchange = Exchange.AppliedReceived(revision = tickPending.revision))

                // Assert
                val current = assertIs<SessionState.Showing>(value = session.state.value)
                assertEquals(expected = tickPending.revision, actual = current.revision)
                assertNull(actual = session.pendingDocument.value)
                assertTrue(actual = current.applied.componentsById.getValue(key = componentId).measured)
                val tickExchanges = recording.exchanges.filter { exchange -> exchange.revision >= tickPending.revision }
                assertEquals(
                    expected = listOf(
                        Exchange.ScreenSent(revision = tickPending.revision),
                        Exchange.MeasuredReceived(revision = tickPending.revision),
                        Exchange.AppliedReceived(revision = tickPending.revision),
                    ),
                    actual = tickExchanges,
                )
            }
        }

    @Test
    fun `given a slot component that grows from an effect, when its value changes, then content below is under it`() {
        // Arrange
        var ticks by mutableIntStateOf(value = 0)
        val producer = producer { PanelAboveFooter(tick = ticks) }
        lateinit var recording: RecordingConnection
        val draws = mutableListOf<PanelDraw>()
        val correction = CompletableDeferred<Unit>()

        // Act
        var answeredWhileHeld = false
        var heldDraws = emptyList<PanelDraw>()
        var settled = false
        var drawnPanel: Rect? = null
        var drawnFooter: Rect? = null
        var startHeight: Float? = null
        runProducerScreen(
            producer = producer,
            bindings = growingPanelBindings(onDraw = draws::add),
            serverSide = { connection ->
                RecordingConnection(
                    delegate = connection,
                    beforeSend = { screen ->
                        if (screen.tick() == "1" && recording.hasSentTick(tick = "1")) correction.await()
                    },
                ).also { recording = it }
            },
        ) { scene ->
            scene.renderUntil {
                recording.lastShown()?.tick() == "0" && draws.any { draw -> draw.height > 0f }
            }
            startHeight = recording.lastShown()?.panel()?.height
            ticks++
            answeredWhileHeld = scene.renderUntil { recording.hasReplyToTick(tick = "1") }
            scene.render().close()
            heldDraws = draws.toList()
            correction.complete(value = Unit)
            settled = scene.renderUntil { recording.lastShown()?.tick() == "1" && recording.isLastSentShown() }
            repeat(times = SETTLING_FRAMES) { scene.render().close() }
            drawnPanel = scene.boundsOf { node -> node.config.getOrNull(SemanticsProperties.TestTag) == PANEL_TAG }
            drawnFooter = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text -> text.text == FOOTER }
            }
        }

        // Assert
        assertTrue(actual = answeredWhileHeld)
        assertTrue(actual = settled)
        val first = assertNotNull(actual = startHeight)
        val oldHeight = heldDraws.last { draw -> draw.tick == "0" }.height
        assertTrue(
            actual = heldDraws.none { draw -> draw.tick == "1" && draw.height == oldHeight },
            message = "draws: $heldDraws",
        )
        val shownWithNewTick = recording.shownScreens().filter { screen -> screen.tick() == "1" }
        assertTrue(actual = shownWithNewTick.none { screen -> screen.panel().height == first })
        val last = shownWithNewTick.last()
        assertEquals(expected = first + GROWTH_DP, actual = last.panel().height)
        assertEquals(expected = last.panel().let { panel -> panel.y + panel.height }, actual = last.footer().y)
        val panelBounds = assertNotNull(actual = drawnPanel)
        assertEquals(expected = first + GROWTH_DP, actual = panelBounds.height)
        assertEquals(expected = panelBounds.bottom, actual = assertNotNull(actual = drawnFooter).top)
    }
}

@Composable
private fun PanelAboveFooter(tick: Int) {
    val style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = TEXT_SP.sp)
    Column {
        ConsumerComponent(
            catalogVersion = CatalogVersion(value = CATALOG),
            name = PANEL,
            values = mapOf(TICK_PARAM to DataValue.Text(value = tick.toString())),
            slots = mapOf(CONTENT to { ScaledBasicText(text = CONTENT, style = style) }),
        )
        ScaledBasicText(text = FOOTER, style = style)
    }
}

private data class PanelDraw(val tick: String, val height: Float)

/** A panel that shows its slot and, once its value changed, grows from an effect. */
private fun growingPanelBindings(onDraw: (PanelDraw) -> Unit) = ComponentBindings {
    bind(PANEL) { placed ->
        val tick = placed.text(name = TICK_PARAM)
        var growth by remember { mutableStateOf(value = 0.dp) }
        LaunchedEffect(tick) { if (tick != "0") growth = GROWTH_DP.dp }
        Column(
            modifier = Modifier
                .testTag(tag = PANEL_TAG)
                .drawBehind { onDraw(PanelDraw(tick = tick, height = size.height)) },
        ) {
            placed.slot(name = CONTENT)()
            Spacer(modifier = Modifier.height(height = growth))
        }
    }
}

private fun RecordingConnection.shownScreens(): List<ProducerMessage.Screen> {
    val shown = applied.filter { reply -> reply.shown }.mapTo(destination = HashSet()) { reply -> reply.revision }
    return screens.filter { screen -> screen.revision in shown }
}

private fun RecordingConnection.lastShown() = shownScreens().lastOrNull()

private fun RecordingConnection.isLastSentShown() = screens.lastOrNull()?.revision == lastShown()?.revision

private fun RecordingConnection.hasSentTick(tick: String) = screens.any { screen -> screen.tick() == tick }

private fun RecordingConnection.hasReplyToTick(tick: String): Boolean {
    val revisions = screens.filter { screen -> screen.tick() == tick }.map { screen -> screen.revision }
    return applied.any { reply -> reply.revision in revisions }
}

private fun ProducerMessage.Screen.panel() =
    content.root.depthFirst().filterIsInstance<DocumentNode.Component>().single()

private fun ProducerMessage.Screen.footer() =
    content.root.depthFirst().filterIsInstance<DocumentNode.Text>().single { node -> node.text == FOOTER }

private fun ProducerMessage.Screen.tick() = (panel().values[TICK_PARAM] as? DataValue.Text)?.value

private fun DocumentNode.depthFirst(): Sequence<DocumentNode> = sequence {
    yield(value = this@depthFirst)
    if (this@depthFirst is DocumentNode.Box) children.forEach { child -> yieldAll(child.depthFirst()) }
}

private suspend fun ImageComposeScene.renderUntil(done: () -> Boolean): Boolean =
    withTimeoutOrNull(timeout = SETTLE_TIMEOUT) {
        do {
            render().close()
            val finished = done()
            if (!finished) delay(duration = FRAME_INTERVAL)
        } while (!finished)
        true
    } ?: false

private fun ImageComposeScene.boundsOf(matches: (SemanticsNode) -> Boolean): Rect? =
    semanticsOwners.firstNotNullOfOrNull { owner -> owner.rootSemanticsNode.find(matches = matches) }?.boundsInRoot

private fun SemanticsNode.find(matches: (SemanticsNode) -> Boolean): SemanticsNode? =
    takeIf(predicate = matches) ?: children.firstNotNullOfOrNull { child -> child.find(matches = matches) }

private fun DocumentNode.Box.componentId(): Int = children.filterIsInstance<DocumentNode.Component>().single().id
