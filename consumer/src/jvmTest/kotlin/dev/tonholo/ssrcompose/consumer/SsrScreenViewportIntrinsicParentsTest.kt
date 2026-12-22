package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.device.MeasuredScreenSpace
import dev.tonholo.ssrcompose.consumer.internal.device.ShownContent
import dev.tonholo.ssrcompose.consumer.internal.device.recordingSpace
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.Viewport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope

private const val SIDE = ROOT_SIDE_DP
private const val SHORT_DP = 70
private const val CAPPED_PARENT_HEIGHT_DP = 250
private const val NOT_SAMPLED = -1
private const val TALL_PANE_DP = 300
private const val SHORT_PANE_DP = 200
private const val TALL_WINDOW_PX = 600
private const val SHORT_WINDOW_PX = 500
private const val OPENING_REVISION = 1L
private const val SHRUNK_REVISION = 2L
private const val QUIET_MS = 150L
private const val ITEM_ID = 7
private const val ITEM_HEIGHT_DP = 40f
private const val END_ITEM = "end"
private val NEW_HEIGHT_ROOM = Viewport(width = SIDE, height = NEW_HEIGHT_DP.toFloat())

class SsrScreenViewportIntrinsicParentsTest {
    @Test
    fun `given a parent that asks for intrinsic sizes, when the screen opens, then the viewport is the space given`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        val opened = openedViewports(screen = screen) {
            Column(
                modifier = Modifier.width(width = PARENT_WIDTH_DP.dp).height(intrinsicSize = IntrinsicSize.Min),
            ) {
                screen.Content(modifier = Modifier.height(height = SHORT_DP.dp))
            }
        }

        // Assert
        assertEquals(
            expected = listOf(Viewport(width = PARENT_WIDTH_DP.toFloat(), height = SHORT_DP.toFloat())),
            actual = opened,
        )
    }

    @Test
    fun `given an intrinsic query but no room for the screen, when shown, then it does not connect`() {
        // Arrange
        val noConnections = IntrinsicQuery.entries.associateWith { 0 }

        // Act
        val connections = IntrinsicQuery.entries.associateWith { query -> connectionsWithoutRoom(query = query) }

        // Assert
        assertEquals(expected = noConnections, actual = connections)
    }

    @Test
    fun `given a minimum or maximum height parent, when the screen loads, then it opens with the room given`() {
        // Arrange
        val sizes = listOf(IntrinsicSize.Min, IntrinsicSize.Max)

        // Act
        val opened = sizes.associateWith { size ->
            val screen = ViewportScreenUnderTest()
            openedViewports(screen = screen) {
                Box(modifier = Modifier.width(width = PARENT_WIDTH_DP.dp)) {
                    screen.Content(modifier = Modifier.height(intrinsicSize = size))
                }
            }
        }

        // Assert
        assertEquals(expected = sizes.associateWith { listOf(LOADING_ROOM) }, actual = opened)
    }

    @Test
    fun `given a parent smaller than the window, when the screen loads by height, then the parent caps it`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        val opened = openedViewports(screen = screen) {
            Box(modifier = Modifier.height(height = CAPPED_PARENT_HEIGHT_DP.dp)) {
                screen.Content(modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min))
            }
        }

        // Assert
        assertEquals(
            expected = listOf(Viewport(width = SIDE, height = CAPPED_PARENT_HEIGHT_DP.toFloat())),
            actual = opened,
        )
    }

    @Test
    fun `given a minimum or maximum width parent, when the screen loads, then it opens with the room given`() {
        // Arrange
        val sizes = listOf(IntrinsicSize.Min, IntrinsicSize.Max)

        // Act
        val opened = sizes.associateWith { size ->
            val screen = ViewportScreenUnderTest()
            openedViewports(screen = screen) {
                Box(modifier = Modifier.height(height = NEW_HEIGHT_DP.dp)) {
                    screen.Content(modifier = Modifier.width(intrinsicSize = size))
                }
            }
        }

        // Assert
        assertEquals(expected = sizes.associateWith { listOf(NEW_HEIGHT_ROOM) }, actual = opened)
    }

    @Test
    fun `given a shown document, when a parent asks for each intrinsic size, then the answer is the window's side`() {
        // Arrange
        val expected = mapOf(
            IntrinsicQuery.MIN_WIDTH to TALL_WINDOW_PX,
            IntrinsicQuery.MAX_WIDTH to TALL_WINDOW_PX,
            IntrinsicQuery.MIN_HEIGHT to SHORT_WINDOW_PX,
            IntrinsicQuery.MAX_HEIGHT to SHORT_WINDOW_PX,
        )

        // Act
        val answers = IntrinsicQuery.entries.associateWith { query -> answerWithDocument(query = query) }

        // Assert
        assertEquals(expected = expected, actual = answers)
    }

    @Test
    fun `given a minimum height screen that shrank, when its parent grows back, then it has the full height`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var paneHeight by mutableStateOf(value = TALL_PANE_DP.dp)
        var screenHeight = NOT_SAMPLED

        // Act
        runControlledScene(
            content = {
                Box(modifier = Modifier.width(width = PARENT_WIDTH_DP.dp).height(height = paneHeight)) {
                    screen.Content(
                        modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min)
                            .onSizeChanged { screenHeight = it.height },
                    )
                }
            },
        ) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            show(scene = scene, screen = screen, height = TALL_PANE_DP)
            paneHeight = SHORT_PANE_DP.dp
            drawAndRun(scene = scene)
            show(scene = scene, screen = screen, height = SHORT_PANE_DP, revision = SHRUNK_REVISION)
            paneHeight = TALL_PANE_DP.dp
            drawAndRun(scene = scene)
        }

        // Assert
        assertEquals(expected = TALL_PANE_DP, actual = screenHeight)
    }

    @Test
    fun `given a minimum height screen in a scroll, when the window shortens, then it is as tall as the window`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        val window = FakeWindowInfo(width = PARENT_WIDTH_DP, height = TALL_WINDOW_PX)
        var screenHeight = NOT_SAMPLED

        // Act
        runControlledScene(
            content = {
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    Box(
                        modifier = Modifier.width(width = PARENT_WIDTH_DP.dp)
                            .verticalScroll(state = rememberScrollState()),
                    ) {
                        screen.Content(
                            modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min)
                                .onSizeChanged { screenHeight = it.height },
                        )
                    }
                }
            },
        ) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            show(scene = scene, screen = screen, height = TALL_WINDOW_PX)
            window.containerSize = IntSize(width = PARENT_WIDTH_DP, height = SHORT_WINDOW_PX)
            drawAndRun(scene = scene)
        }

        // Assert
        assertEquals(expected = SHORT_WINDOW_PX, actual = screenHeight)
    }

    @Test
    fun `given a minimum height screen in a scroll, when the window gets shorter, then the end can be reached`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        val window = FakeWindowInfo(width = PARENT_WIDTH_DP, height = TALL_WINDOW_PX)
        val scroll = ScrollState(initial = 0)
        var itemBottom = Float.NaN

        // Act
        runControlledScene(
            content = {
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    Box(modifier = Modifier.width(width = PARENT_WIDTH_DP.dp).verticalScroll(state = scroll)) {
                        screen.Content(modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min))
                    }
                }
            },
        ) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            val tall = documentWithItemAtItsEnd(height = TALL_WINDOW_PX.toFloat())
            showDocument(scene = scene, screen = screen, document = tall)
            window.containerSize = IntSize(width = PARENT_WIDTH_DP, height = SHORT_WINDOW_PX)
            drawAndRun(scene = scene)
            testScheduler.advanceTimeBy(delayTimeMillis = QUIET_MS)
            awaitControlled(scene = scene) { screen.sentViewports().isNotEmpty() }
            val told = screen.sentViewports().lastOrNull() ?: screen.openedViewports().last()
            val next = documentWithItemAtItsEnd(height = told.height)
            showDocument(scene = scene, screen = screen, document = next, revision = SHRUNK_REVISION)
            itemBottom = scene.bottomOf(description = END_ITEM)
        }

        // Assert
        val reachable = scroll.maxValue + ROOT_SIDE_DP
        assertTrue(actual = itemBottom <= reachable, message = "The item ends at $itemBottom, reach is $reachable")
        val shorter = Viewport(width = PARENT_WIDTH_DP.toFloat(), height = SHORT_WINDOW_PX.toFloat())
        assertEquals(expected = listOf(shorter), actual = screen.sentViewports())
    }
}

private suspend fun TestScope.show(
    scene: ImageComposeScene,
    screen: ViewportScreenUnderTest,
    height: Int,
    revision: Long = OPENING_REVISION,
) {
    val document = ScreenDocument(root = SHORT_DOCUMENT.root.copy(height = height.toFloat()))
    showDocument(scene = scene, screen = screen, document = document, revision = revision)
}

private fun documentWithItemAtItsEnd(height: Float) = ScreenDocument(
    root = SHORT_DOCUMENT.root.copy(
        height = height,
        children = listOf(
            DocumentNode.Box(
                id = ITEM_ID,
                x = 0f,
                y = height - ITEM_HEIGHT_DP,
                width = ITEM_HEIGHT_DP,
                height = ITEM_HEIGHT_DP,
                semantics = NodeSemantics(description = END_ITEM),
            ),
        ),
    ),
)

private fun ImageComposeScene.bottomOf(description: String): Float =
    semanticsOwners.flatMap { owner -> owner.getAllSemanticsNodes(mergingEnabled = false) }
        .single { node -> node.config.getOrNull(key = SemanticsProperties.ContentDescription) == listOf(description) }
        .let { node -> node.positionInRoot.y + node.size.height }

private enum class IntrinsicQuery { MIN_WIDTH, MAX_WIDTH, MIN_HEIGHT, MAX_HEIGHT }

private fun answerWithDocument(query: IntrinsicQuery): Int {
    val space = MeasuredScreenSpace()
    val window = IntSize(width = TALL_WINDOW_PX, height = SHORT_WINDOW_PX)
    var answer = NOT_SAMPLED
    runControlledScene(
        content = {
            Layout(
                content = {
                    Box(
                        modifier = Modifier
                            .recordingSpace(space = space, windowSize = window, content = ShownContent.Document)
                            .size(size = SHORT_DP.dp),
                    )
                },
            ) { measurables, constraints ->
                answer = query.askIntrinsic(measurable = measurables.single(), constraints = constraints)
                layout(width = 0, height = 0) { }
            }
        },
    ) { scene -> drawAndRun(scene = scene) }
    return answer
}

private fun connectionsWithoutRoom(query: IntrinsicQuery): Int {
    val screen = ViewportScreenUnderTest()
    var roomHeight by mutableIntStateOf(value = 0)
    var connectionsWithoutRoom = NOT_SAMPLED
    runControlledScene(
        content = { IntrinsicThenRoom(query = query, height = roomHeight) { screen.Content() } },
    ) { scene ->
        drawAndRun(scene = scene)
        connectionsWithoutRoom = screen.connectionsOpened
        roomHeight = SHORT_DP
        check(awaitControlled(scene = scene) { screen.connectionsOpened > 0 }) {
            "The screen never connected once it had room after the $query query"
        }
    }
    return connectionsWithoutRoom
}

@Composable
private fun IntrinsicThenRoom(query: IntrinsicQuery, height: Int, content: @Composable () -> Unit) {
    Layout(content = content) { measurables, constraints ->
        val width = constraints.maxWidth
        val placeables = measurables.map { measurable ->
            query.askIntrinsic(measurable = measurable, constraints = constraints)
            measurable.measure(constraints = Constraints.fixed(width = width, height = height))
        }
        layout(width = width, height = height) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }
}

private fun IntrinsicQuery.askIntrinsic(measurable: IntrinsicMeasurable, constraints: Constraints): Int =
    when (this) {
        IntrinsicQuery.MIN_WIDTH -> measurable.minIntrinsicWidth(height = constraints.maxHeight)
        IntrinsicQuery.MAX_WIDTH -> measurable.maxIntrinsicWidth(height = constraints.maxHeight)
        IntrinsicQuery.MIN_HEIGHT -> measurable.minIntrinsicHeight(width = constraints.maxWidth)
        IntrinsicQuery.MAX_HEIGHT -> measurable.maxIntrinsicHeight(width = constraints.maxWidth)
    }
