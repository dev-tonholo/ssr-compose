package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.SnapshotNotifier
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.testing.ManualDispatcher
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.fakeServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.liveScaledTextScene
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.runUntilIdle
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.unboundedWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield

private const val CARD = "Card"
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 40f
private const val WIDTH_PX = 120
private const val HEIGHT_PX = 40
private val CATALOG = CatalogVersion(value = "1.0.0")

class LiveScreenReportThreadTest {
    @Test
    fun `given an idle scene thread, when a report is given, then it is applied only once that thread runs`() =
        runTest {
            // Arrange
            val sceneThread = ManualDispatcher()
            val notifierThread = ManualDispatcher()
            val hole = ComponentHole()
            var latest: ScreenFrame? = null
            val screen = LiveScreen(
                window = unboundedWindow(),
                content = { HoleLayout(catalogVersion = CATALOG, name = CARD, hole = hole) },
                setup = liveSetup(),
                textLayout = fakeServerTextLayout(),
                scaledTextScene = liveScaledTextScene(),
                catalogVersion = CATALOG,
                dispatcher = sceneThread,
                notifier = SnapshotNotifier(dispatcher = notifierThread),
                framePause = { yield() },
            )
            val collector = backgroundScope.launch(context = Dispatchers.Unconfined) {
                screen.frames().collect { frame -> latest = frame }
            }
            runUntilIdle(sceneThread, notifierThread)
            val first = checkNotNull(value = latest)

            // Act
            val report = Measurement(id = first.component(name = CARD).id, width = WIDTH_DP, height = HEIGHT_DP)
            screen.measured(revision = first.sent().revision, components = listOf(report))
            val beforeTheSceneThreadRuns = hole.measurement
            runUntilIdle(sceneThread, notifierThread)

            // Assert
            assertNull(actual = beforeTheSceneThreadRuns)
            assertEquals(expected = IntSize(width = WIDTH_PX, height = HEIGHT_PX), actual = hole.measurement?.size)
            collector.cancel()
            runUntilIdle(sceneThread, notifierThread)
        }
}
