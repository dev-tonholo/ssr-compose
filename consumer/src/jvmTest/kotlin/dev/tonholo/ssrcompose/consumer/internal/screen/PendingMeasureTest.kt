package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.ScreenRendering
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.UnsettledComponents
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

private const val REVISION = 1L
private const val SECOND_REVISION = 2L
private const val SECOND_CARD = "SecondCard"
private const val CARD_ID = 2
private const val CARD = "Card"
private const val MISSING = "missing"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val GROWN_DP = 60f
private const val LATER_FRAMES = 3
private const val OTHER_DP = 50f

/** A size the app gives to its components from its own composition. */
private val LocalHeight = staticCompositionLocalOf { HEIGHT_DP }

class PendingMeasureTest {
    @Test
    fun `given a component with an unreadable value, when its box matches, then it is not confirmed`() {
        // Arrange
        val arrival = Arrival(
            card = { scope ->
                FittingBox { BasicText(text = scope.text(name = MISSING)) }
            },
        )

        // Act
        arrival.run()

        // Assert
        assertEquals(expected = emptyList(), actual = arrival.confirmed)
    }

    @Test
    fun `given a live screen one frame behind the session, when a document arrives, then it waits for the frame`() {
        // Arrange
        var composed = 0
        var composedOnArrival = 0
        val arrival = Arrival(
            card = {
                remember { composed++ }
                FittingBox()
            },
        )
        val sessionShows = shownFrame(revision = REVISION, document = documentOf()).applied

        // Act
        arrival.onFollowed = { composedOnArrival = composed }
        arrival.run(sessionShows = sessionShows)

        // Assert
        assertEquals(expected = 0, actual = composedOnArrival)
        assertEquals(expected = emptyList(), actual = arrival.confirmed)
    }

    @Test
    fun `given a document replaced while its effects run, when follow goes on, then it is not confirmed`() {
        // Arrange
        val life = EffectLife()
        lateinit var arrival: Arrival
        arrival = Arrival(
            card = {
                life.Track { arrival.pending = false }
                FittingBox()
            },
        )

        // Act
        arrival.onFollowed = life::snapshot
        arrival.run()

        // Assert
        assertEquals(expected = emptyList(), actual = arrival.confirmed)
        assertEquals(expected = emptyList(), actual = arrival.reported)
        assertNull(actual = arrival.measure.held)
        assertEquals(expected = 1, actual = life.disposedAfterFollow)
    }

    @Test
    fun `given a screen closed while the effects run, when follow is cancelled, then nothing is left`() {
        // Arrange
        val life = EffectLife()
        lateinit var arrival: Arrival
        arrival = Arrival(
            card = {
                life.Track { arrival.following?.cancel() }
                FittingBox()
            },
        )

        // Act
        arrival.onFollowed = life::snapshot
        arrival.run()

        // Assert
        assertEquals(expected = emptyList(), actual = arrival.confirmed)
        assertEquals(expected = emptyList(), actual = arrival.reported)
        assertEquals(expected = 1, actual = life.disposedAfterFollow)
    }

    @Test
    fun `given a frame drawn during an arrival, when the component then grows, then no old size is reported`() {
        // Arrange
        lateinit var arrival: Arrival
        arrival = Arrival(
            card = {
                var height by remember { mutableStateOf(value = HEIGHT_DP) }
                LaunchedEffect(Unit) {
                    arrival.drawFrame()
                    height = GROWN_DP
                }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp))
            },
        )

        // Act
        arrival.run()

        // Assert
        assertEquals(expected = emptyList(), actual = arrival.reported.filter { it.height == HEIGHT_DP })
    }

    @Test
    fun `given a component that reads a state and then writes it, when it is composed, then it is not confirmed`() {
        // Arrange
        val arrival = Arrival(
            card = {
                val height = remember { mutableStateOf(value = HEIGHT_DP) }
                val composedHeight = height.value
                height.value = GROWN_DP
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = composedHeight.dp))
            },
        )

        // Act
        arrival.run()

        // Assert
        assertEquals(expected = emptyList(), actual = arrival.confirmed)
    }

    @Test
    fun `given an app state that waits for a frame, when a component writes it again, then it is not confirmed`() {
        // Arrange
        var appHeight by mutableStateOf(value = HEIGHT_DP)
        val arrival = Arrival(
            host = { content -> CompositionLocalProvider(LocalHeight provides appHeight, content = content) },
            card = {
                val height = LocalHeight.current
                SideEffect { appHeight = GROWN_DP }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp))
            },
        )
        arrival.beforeFollow = {
            appHeight = OTHER_DP
            Snapshot.sendApplyNotifications()
            repeat(times = LATER_FRAMES) { yield() }
        }

        // Act
        arrival.run()

        // Assert
        assertEquals(expected = emptyList(), actual = arrival.confirmed)
    }

    @Test
    fun `given an app state read in an outer composition, when a component writes it, then it is not confirmed`() {
        listOf<@Composable (write: () -> Unit) -> Unit>(
            { write -> SideEffect(effect = write) },
            { write -> write() },
        ).forEach { writing ->
            // Arrange
            var appHeight by mutableStateOf(value = HEIGHT_DP)
            val arrival = Arrival(
                host = { content ->
                    CompositionLocalProvider(LocalHeight provides appHeight) { BoxWithConstraints { content() } }
                },
                card = {
                    val height = LocalHeight.current
                    writing { appHeight = GROWN_DP }
                    Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp))
                },
            )

            // Act
            arrival.run()

            // Assert
            assertEquals(expected = emptyList(), actual = arrival.confirmed)
        }
    }

    @Test
    fun `given a node that asks for a new measure with no state, when it then grows, then its old size is confirmed`() {
        // Arrange
        val arrival = Arrival(card = { Box(modifier = GrowingElement) })

        // Act
        arrival.run()

        // Assert
        assertEquals(expected = listOf(REVISION), actual = arrival.confirmed)
    }

    @Test
    fun `given a no on arrival, when follow returns, then whoever reads what is held was told`() {
        // Arrange
        val arrival = Arrival(card = { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = GROWN_DP.dp)) })
        val observer = SnapshotStateObserver(onChangedExecutor = { notify -> notify() })
        var told = false
        var toldOnReturn = false
        observer.start()
        observer.observeReads(scope = Unit, onValueChangedForScope = { told = true }) { arrival.measure.held }
        arrival.onReturn = { toldOnReturn = told }

        // Act
        arrival.run()
        observer.stop()

        // Assert
        assertTrue(actual = toldOnReturn)
    }

    @Test
    fun `given a later measure that waits, when the document is replaced, then the new one is measured once`() {
        // Arrange
        val confirmed = mutableListOf<Long>()
        var passes = 0
        var measures by mutableStateOf(value = true)
        val measure = PendingMeasure(isPending = { true }, onConfirmed = { confirmed += it })
        val rendering = ScreenRendering(
            components = AppComponents(
                bindings = ComponentBindings {
                    bind(CARD) {
                        var written by remember { mutableStateOf(value = false) }
                        LaunchedEffect(Unit) { written = true }
                        FittingBox()
                    }
                    bind(SECOND_CARD) { CountedBox(onPass = { passes++ }) }
                },
                fonts = DocumentFonts { null },
            ),
            reports = ScreenReports(onConfirmed = { confirmed += it }),
            shownSizes = MeasuredSizes(),
            stateLed = null,
            unsettled = UnsettledComponents(),
        )

        // Act
        runBlocking(context = Dispatchers.Main) {
            withDesktopScene(context = coroutineContext) { scene ->
                scene.setContent {
                    OnlyWhile(measures = { measures }) {
                        PendingHost(measure = measure, shown = null, rendering = rendering)
                    }
                }
                scene.render().close()
                measures = false
                scene.render().close()
                measure.follow(next = cardDocument(), shown = null)
                scene.render().close()
                yield()
                val replacing = launch {
                    measure.follow(
                        next = cardDocument(revision = SECOND_REVISION, name = SECOND_CARD),
                        shown = null,
                    )
                }
                yield()
                replacing.join()
                repeat(times = LATER_FRAMES) {
                    scene.render().close()
                    yield()
                }
            }
        }

        // Assert
        assertEquals(expected = 1, actual = passes)
        assertEquals(expected = listOf(SECOND_REVISION), actual = confirmed)
    }

    /** Composes the host in a scene on a dispatcher that posts, and hands it one pending document. */
    private class Arrival(
        private val host: @Composable (content: @Composable () -> Unit) -> Unit = { content -> content() },
        private val card: @Composable (scope: PlacedComponentScope) -> Unit,
    ) {
        var drawFrame: () -> Unit = {}
        var beforeFollow: suspend () -> Unit = {}
        val confirmed = mutableListOf<Long>()
        val reported = mutableListOf<Measurement>()
        var pending = true
        var following: Job? = null
            private set
        var onFollowed: () -> Unit = {}

        /** Runs as soon as `follow` returns, before anything else runs on the dispatcher. */
        var onReturn: () -> Unit = {}
        val measure = PendingMeasure(isPending = { pending }, onConfirmed = { confirmed += it })

        fun run(sessionShows: AppliedDocument? = null): Unit = runBlocking(context = Dispatchers.Main) {
            withDesktopScene(context = coroutineContext) { scene ->
                drawFrame = { launch { scene.render().close() } }
                scene.compose()
                beforeFollow()
                val job = launch {
                    measure.follow(next = cardDocument(), shown = sessionShows)
                    onReturn()
                }
                following = job
                job.join()
                onFollowed()
            }
        }

        private fun ImageComposeScene.compose() {
            val rendering = ScreenRendering(
                components = AppComponents(
                    bindings = ComponentBindings { bind(CARD) { placed -> card(placed) } },
                    fonts = DocumentFonts { null },
                ),
                reports = ScreenReports(onReport = { _, components -> reported += components }),
                shownSizes = MeasuredSizes(),
                stateLed = null,
                unsettled = UnsettledComponents(),
            )
            setContent { host { PendingHost(measure = measure, shown = null, rendering = rendering) } }
            render().close()
        }
    }
}

@Composable
private fun FittingBox(modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    Box(modifier = modifier.size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp)) { content() }
}

private fun cardDocument(revision: Long = REVISION, name: String = CARD): PendingDocument = pendingFrame(
    revision = revision,
    document = documentOf(
        componentNode(id = CARD_ID, name = name).copy(width = WIDTH_DP, height = HEIGHT_DP, measured = false),
    ),
)

@Composable
private fun CountedBox(onPass: () -> Unit, modifier: Modifier = Modifier) {
    FittingBox(
        modifier = modifier.layout { measurable, constraints ->
            onPass()
            val placeable = measurable.measure(constraints = constraints)
            layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
        },
    )
}

/** Keeps its content composed, and measures it only while [measures] holds, as a view that is gone does. */
@Composable
private fun OnlyWhile(measures: () -> Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        if (!measures()) return@Layout layout(width = 0, height = 0) {}
        val placeables = measurables.map { measurable -> measurable.measure(constraints = constraints) }
        layout(width = constraints.maxWidth, height = constraints.maxHeight) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }
}

/** Runs an effect when the component starts, and counts how often it was disposed. */
private class EffectLife {
    private var disposed = 0
    var disposedAfterFollow = 0

    @Composable
    fun Track(effect: () -> Unit) {
        DisposableEffect(Unit) { onDispose { disposed++ } }
        LaunchedEffect(Unit) { effect() }
    }

    fun snapshot() {
        disposedAfterFollow = disposed
    }
}

/** Grows from a coroutine of its own node, and writes no state. */
private data object GrowingElement : ModifierNodeElement<GrowingNode>() {
    override fun create() = GrowingNode()

    override fun update(node: GrowingNode) = Unit
}

private class GrowingNode :
    Modifier.Node(),
    LayoutModifierNode {
    private var height = HEIGHT_DP

    override fun onAttach() {
        coroutineScope.launch {
            height = GROWN_DP
            invalidateMeasurement()
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult =
        layout(width = WIDTH_DP.dp.roundToPx(), height = height.dp.roundToPx()) {}
}
