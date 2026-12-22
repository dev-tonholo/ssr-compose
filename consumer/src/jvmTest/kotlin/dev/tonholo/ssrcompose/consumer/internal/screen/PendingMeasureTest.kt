package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

private const val REVISION = 1L
private const val CARD_ID = 2
private const val CARD = "Card"
private const val MISSING = "missing"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val GROWN_DP = 60f
private const val LATER_FRAMES = 3

class PendingMeasureTest {
    @Test
    fun `given a component with an unreadable value, when its box matches, then it is not confirmed`() {
        // Arrange
        var composed = 0
        val arrival = Arrival(
            card = { scope ->
                remember { composed++ }
                FittingBox { BasicText(text = scope.text(name = MISSING)) }
            },
        )

        // Act
        arrival.run()

        // Assert
        assertEquals(expected = 1, actual = composed)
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
        assertNotNull(actual = arrival.measure.held)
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

    /** Composes the host in a scene on a dispatcher that posts, and hands it one pending document. */
    private class Arrival(private val card: @Composable (scope: PlacedComponentScope) -> Unit) {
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
                scene.compose()
                val job = launch {
                    measure.follow(next = cardDocument(), shown = sessionShows)
                    onReturn()
                }
                following = job
                job.join()
                onFollowed()
                repeat(times = LATER_FRAMES) {
                    scene.render().close()
                    yield()
                }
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
            setContent { PendingHost(measure = measure, shown = null, rendering = rendering) }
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
