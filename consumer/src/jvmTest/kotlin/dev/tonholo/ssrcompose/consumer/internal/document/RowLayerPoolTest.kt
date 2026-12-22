package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.approachLayout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val DRAWN = "drawn"
private const val PANEL = "panel"
private const val CONTENT = "content"
private const val INSERTED_ROWS = 20
private const val KEPT_ROWS = 3
private const val TEXT_ROWS = 200
private const val NEAR_ROW = 26
private const val OFFSET = 500f
private const val PAST_OFFSET = 2 * OFFSET
private const val CHANGED_TEXT = "changed"
private const val CARD_ID = 9_000
private const val CARD_LABEL = "card"
private const val CELLS = 600
private const val CELL_COLUMNS = 30
private const val CELL_WIDTH = 3f
private const val CELL_HEIGHT = 5f
private const val LAYER_LIMIT = 480
private const val INNER_SCROLL_ID = 3
private const val SLOT_SCROLL_ID = 4
private const val PANEL_ID = 5
private const val PLAIN_ROW = 20
private const val PLAIN_ROW_TOP = 2 * ROW_SIDE
private const val IDS_PER_SCROLL = 100
private const val OUTER_ROWS = 3
private const val MIDDLE = 5_000
private const val END = 9_900
private const val FIRST_JUMP = 200
private const val SECOND_JUMP = 100
private const val MOST_NEAR_ROWS = 30
private const val BAR_LENGTHS = 97
private const val BAR_HEIGHT_SHARE = 0.5f

class RowLayerPoolTest {
    @Test
    fun `given a thousand rows, when scrolled to the end and back twice, then layers match the rows near at once`() {
        // Arrange
        val rows = drawnRows(indexes = 0 until THOUSAND_ROWS)
        val scroll = stacked(rows = rows).root.children.single() as DocumentNode.Scroll
        val state = ScrollState(initial = 0)

        withDesktopScene { scene ->
            val counts = scene.showJumpable(scroll = scroll, state = state)

            // Act
            listOf(MIDDLE, END, 0, END, 0).forEach { offset -> scene.jumpTo(state = state, offset = offset) }

            // Assert
            assertEquals(expected = MOST_NEAR_ROWS, actual = counts.created)
            assertEquals(expected = MOST_NEAR_ROWS, actual = counts.live)
        }
    }

    @Test
    fun `given a jump that some or all rows leave in, when they come back, then they look like new`() {
        // Arrange
        val rows = drawnRows(indexes = 0 until THOUSAND_ROWS)
        val scroll = stacked(rows = rows).root.children.single() as DocumentNode.Scroll
        val expected = withDesktopScene { scene ->
            val state = ScrollState(initial = 0)
            scene.showJumpable(scroll = scroll, state = state)
            scene.jumpTo(state = state, offset = FIRST_JUMP)
            scene.pixels()
        }
        val state = ScrollState(initial = 0)

        withDesktopScene { scene ->
            scene.showJumpable(scroll = scroll, state = state)

            // Act
            val actual = listOf(SECOND_JUMP, MIDDLE).map { away ->
                listOf(FIRST_JUMP, away, FIRST_JUMP).forEach { offset -> scene.jumpTo(state = state, offset = offset) }
                scene.pixels()
            }

            // Assert
            assertTrue(actual = expected.any { color -> color != 0 })
            actual.forEach { pixels -> assertContentEquals(expected = expected, actual = pixels) }
        }
    }

    @Test
    fun `given a list that loses most rows, when they come back, then idle layers were empty and rows look like new`() {
        // Arrange
        val all = textRowsDocument(rows = TEXT_ROWS)
        val few = textRowsDocument(rows = KEPT_ROWS)
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = all))

        withDesktopScene { scene ->
            val counts = scene.showCounted(shown = shown)
            val expected = scene.pixels()
            val nearRows = counts.live

            // Act
            shown.value = shownFrame(revision = SECOND_REVISION, document = few, held = shown.value.applied)
            scene.settle()
            val whileFew = counts.live to counts.withDrawing
            shown.value = shownFrame(revision = THIRD_REVISION, document = all, held = shown.value.applied)
            scene.settle()

            // Assert
            assertTrue(actual = nearRows > KEPT_ROWS)
            assertEquals(expected = nearRows to KEPT_ROWS, actual = whileFew)
            assertEquals(expected = nearRows, actual = counts.created)
            assertTrue(actual = expected.any { color -> color != 0 })
            assertContentEquals(expected = expected, actual = scene.pixels())
        }
    }

    @Test
    fun `given near rows, when a row is inserted above them, then the rows that stay near are not drawn again`() {
        // Arrange
        val draws = mutableListOf<String>()
        val rows = drawnRows(indexes = 0 until INSERTED_ROWS)
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = stacked(rows = rows)))
        val inserted = drawnRows(indexes = INSERTED_ROWS..INSERTED_ROWS)

        withDesktopScene { scene ->
            scene.showCounted(shown = shown, components = drawing(draws = draws))
            draws.clear()

            // Act
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = stacked(rows = inserted + rows),
                held = shown.value.applied,
            )
            scene.settle()
        }

        // Assert
        assertEquals(expected = listOf(rowLabel(index = INSERTED_ROWS)), actual = draws)
    }

    @Test
    fun `given a screen in a lookahead scope, when a row is inserted above, then rows keep their layers`() {
        // Arrange
        val draws = mutableListOf<String>()
        val rows = drawnRows(indexes = 0 until INSERTED_ROWS)
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = stacked(rows = rows)))
        val inserted = drawnRows(indexes = INSERTED_ROWS..INSERTED_ROWS)

        withDesktopScene { scene ->
            scene.showCounted(shown = shown, components = drawing(draws = draws)) { content ->
                LookaheadScope { content() }
            }
            draws.clear()

            // Act
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = stacked(rows = inserted + rows),
                held = shown.value.applied,
            )
            scene.settle()
        }

        // Assert
        assertEquals(expected = listOf(rowLabel(index = INSERTED_ROWS)), actual = draws)
    }

    @Test
    fun `given a scrolled list hidden by a problem, when the next revision clears it, then it looks like new`() {
        // Arrange
        val changed = mapOf(NEAR_ROW to CHANGED_TEXT)
        val cleared = textsAndCard(changed = changed)
        val expected = withDesktopScene { scene ->
            scene.showCounted(shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = cleared)))
            scene.scrollBy(delta = OFFSET)
            scene.pixels()
        }
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = textsAndCard()))

        withDesktopScene { scene ->
            scene.showCounted(shown = shown)
            scene.scrollBy(delta = PAST_OFFSET)
            scene.scrollBy(delta = -OFFSET)
            val before = scene.pixels()
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = textsAndCard(changed = changed, cardValues = emptyMap()),
                held = shown.value.applied,
            )
            scene.settle()
            assertTrue(actual = scene.pixels().none { color -> color != 0 }, message = "the list is not hidden")
            assertTrue(actual = before.any { color -> color != 0 })

            // Act
            shown.value = shownFrame(revision = THIRD_REVISION, document = cleared, held = shown.value.applied)
            scene.settle()
            val actual = scene.pixels()

            // Assert
            assertTrue(actual = scene.hasText(text = CHANGED_TEXT))
            assertContentEquals(expected = expected, actual = actual)
        }
    }

    @Test
    fun `given six hundred rows near at once, when shown, then 480 layers exist and every row is drawn`() {
        // Arrange
        val draws = mutableListOf<String>()
        val cells = List(size = CELLS) { index ->
            rowNode(
                index = index,
                x = index % CELL_COLUMNS * CELL_WIDTH,
                y = index / CELL_COLUMNS * CELL_HEIGHT,
                width = CELL_WIDTH,
                height = CELL_HEIGHT,
            ).copy(name = DRAWN)
        }
        val document = scrollOf(
            children = cells,
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            content = VIEWPORT_SIDE,
        )
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = document))

        withDesktopScene { scene ->
            // Act
            val counts = scene.showCounted(shown = shown, components = drawing(draws = draws))

            // Assert
            assertEquals(expected = LAYER_LIMIT, actual = counts.created)
            assertEquals(expected = LAYER_LIMIT, actual = counts.live)
            assertEquals(expected = CELLS, actual = draws.toSet().size)
        }
    }

    @Test
    fun `given a screen placed only by a lookahead pass, when shown, then no layer is made`() {
        // Arrange
        val shown = mutableStateOf(
            value = shownFrame(revision = FIRST_REVISION, document = textRowsDocument(rows = TEXT_ROWS)),
        )

        withDesktopScene { scene ->
            // Act
            val counts = scene.showCounted(shown = shown) { content -> PlacedInLookaheadOnly(content = content) }

            // Assert
            assertEquals(expected = 0, actual = counts.created)
        }
    }

    @Test
    fun `given a shown scroll, when the screen no longer has it, then every layer is released`() {
        // Arrange
        val shown = mutableStateOf(
            value = shownFrame(revision = FIRST_REVISION, document = textRowsDocument(rows = TEXT_ROWS)),
        )

        withDesktopScene { scene ->
            val counts = scene.showCounted(shown = shown)
            assertTrue(actual = counts.live > 0, message = "no layer was made")

            // Act
            shown.value = shownFrame(revision = SECOND_REVISION, document = documentOf(), held = shown.value.applied)
            scene.settle()

            // Assert
            assertEquals(expected = 0, actual = counts.live)
        }
    }

    @Test
    fun `given a scroll in a scroll and a scroll in a slot, when shown, then only the outer rows have layers`() {
        // Arrange
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = nestedScrolls()))
        val draws = mutableListOf<String>()

        withDesktopScene { scene ->
            // Act
            val counts = scene.showCounted(shown = shown, components = drawing(draws = draws))

            // Assert
            assertEquals(expected = OUTER_ROWS, actual = counts.created)
            assertTrue(actual = rowLabel(index = 0) in draws, message = "the inner rows are not drawn")
        }
    }

    @Test
    fun `given a host that asks for a baseline and does not place, when shown, then no layer is made`() {
        // Arrange
        val shown = mutableStateOf(
            value = shownFrame(revision = FIRST_REVISION, document = textRowsDocument(rows = TEXT_ROWS)),
        )
        val query = BaselineQuery()

        withDesktopScene { scene ->
            // Act
            val counts = scene.showCounted(shown = shown) { content ->
                BaselineHost(query = query, places = false, content = content)
            }

            // Assert
            assertNotEquals(illegal = AlignmentLine.Unspecified, actual = query.baseline)
            assertEquals(expected = 0, actual = counts.created)
        }
    }

    @Test
    fun `given a host that asks for a baseline and places, when scrolled, then near rows have layers`() {
        // Arrange
        val shown = mutableStateOf(
            value = shownFrame(revision = FIRST_REVISION, document = textRowsDocument(rows = TEXT_ROWS)),
        )
        val (expectedLayers, expectedPixels) = withDesktopScene { scene ->
            val counts = scene.showCounted(shown = shown) { content ->
                BaselineHost(query = null, places = true, content = content)
            }
            scene.scrollBy(delta = OFFSET)
            counts.live to scene.pixels()
        }
        val query = BaselineQuery()

        withDesktopScene { scene ->
            val counts = scene.showCounted(shown = shown) { content ->
                BaselineHost(query = query, places = true, content = content)
            }

            // Act
            scene.scrollBy(delta = OFFSET)

            // Assert
            assertNotEquals(illegal = AlignmentLine.Unspecified, actual = query.baseline)
            assertTrue(actual = expectedLayers > 0, message = "no layer was made without the query")
            assertEquals(expected = expectedLayers, actual = counts.live)
            assertTrue(actual = expectedPixels.any { color -> color != 0 })
            assertContentEquals(expected = expectedPixels, actual = scene.pixels())
        }
    }

    @Test
    fun `given a host that asks for a baseline later, when a row is inserted, then near rows are not drawn again`() {
        // Arrange
        val draws = mutableListOf<String>()
        val rows = drawnRows(indexes = 0 until INSERTED_ROWS)
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = stacked(rows = rows)))
        val inserted = drawnRows(indexes = INSERTED_ROWS..INSERTED_ROWS)
        val query = BaselineQuery(asksAtFirst = false)

        withDesktopScene { scene ->
            scene.showCounted(shown = shown, components = drawing(draws = draws)) { content ->
                BaselineHost(query = query, places = true, content = content)
            }
            draws.clear()

            // Act
            query.asks.value = true
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = stacked(rows = inserted + rows),
                held = shown.value.applied,
            )
            scene.settle()

            // Assert
            assertTrue(actual = query.count > 0, message = "the baseline was not asked")
            assertEquals(expected = listOf(rowLabel(index = INSERTED_ROWS)), actual = draws)
        }
    }
}

private fun ImageComposeScene.showCounted(
    shown: State<SessionState.Showing>,
    components: AppComponents = drawing(draws = mutableListOf()),
    parent: @Composable (@Composable () -> Unit) -> Unit = { content -> content() },
): LayerCounts {
    val counts = LayerCounts()
    val reports = ScreenReports()
    setContent {
        CountingLayers(counts = counts) {
            parent { ScreenContent(shown = shown.value, pending = null, components = components, reports = reports) }
        }
    }
    settle()
    return counts
}

@Composable
private fun BaselineHost(query: BaselineQuery?, places: Boolean, content: @Composable () -> Unit) {
    Layout(content = { Box { content() } }) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints = constraints)
        if (query?.asks?.value == true) query.record(value = placeable[FirstBaseline])
        layout(width = placeable.width, height = placeable.height) {
            if (places) placeable.place(x = 0, y = 0)
        }
    }
}

private class BaselineQuery(asksAtFirst: Boolean = true) {
    val asks = mutableStateOf(value = asksAtFirst)
    var count = 0
        private set
    var baseline = AlignmentLine.Unspecified
        private set

    fun record(value: Int) {
        count += 1
        baseline = value
    }
}

@Composable
private fun PlacedInLookaheadOnly(content: @Composable () -> Unit) {
    LookaheadScope {
        Box(
            modifier = Modifier.approachLayout(isMeasurementApproachInProgress = { true }) { measurable, constraints ->
                val placeable = measurable.measure(constraints = constraints)
                layout(width = placeable.width, height = placeable.height) {}
            },
        ) { content() }
    }
}

private fun ImageComposeScene.showJumpable(scroll: DocumentNode.Scroll, state: ScrollState): LayerCounts {
    val counts = LayerCounts()
    setContent {
        CountingLayers(counts = counts) {
            val index = remember(key1 = scroll) { ScrollIndex.of(scroll = scroll) }
            PlacedNodes(
                nodes = scroll.children,
                width = scroll.contentWidth,
                height = scroll.contentHeight,
                modifier = Modifier
                    .size(width = scroll.width.dp, height = scroll.height.dp)
                    .verticalScroll(state = state),
                window = ScrollWindow(
                    state = state,
                    orientation = scroll.orientation,
                    index = index,
                    layers = rememberRowLayers(),
                ),
                drawing = BarDrawing,
            )
        }
    }
    settle()
    return counts
}

private fun ImageComposeScene.jumpTo(state: ScrollState, offset: Int) {
    state.dispatchRawDelta(delta = (offset - state.value).toFloat())
    settle()
    assertEquals(expected = offset, actual = state.value)
}

private object BarDrawing : NodeDrawing {
    @Composable
    override fun Draw(node: DocumentNode) {
        NodeBox {
            Box(
                modifier = Modifier.fillMaxSize().drawBehind {
                    val length = (node.id % BAR_LENGTHS + 1).dp.toPx()
                    drawRect(color = Color.Red, size = Size(width = length, height = size.height * BAR_HEIGHT_SHARE))
                },
            )
        }
    }
}

private fun drawing(draws: MutableList<String>) = AppComponents(
    fonts = DocumentFonts { FontFamily.SansSerif },
    bindings = ComponentBindings {
        bind(name = DRAWN) { scope ->
            val label = scope.text(name = LABEL)
            Box(modifier = Modifier.fillMaxSize().drawBehind { draws += label })
        }
        bind(name = PANEL) { scope -> scope.slot(name = CONTENT)() }
    },
)

private fun drawnRows(indexes: IntRange): List<DocumentNode.Component> = indexes.map { index ->
    rowNode(index = index, x = 0f, y = 0f, width = VIEWPORT_SIDE, height = ROW_SIDE).copy(name = DRAWN)
}

private fun stacked(rows: List<DocumentNode.Component>): ScreenDocument = scrollOf(
    children = rows.mapIndexed { position, row -> row.copy(y = position * ROW_SIDE) },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = rows.size * ROW_SIDE,
)

private fun textsAndCard(
    changed: Map<Int, String> = emptyMap(),
    cardValues: Map<String, DataValue> = mapOf(LABEL to DataValue.Text(value = CARD_LABEL)),
): ScreenDocument {
    val texts = textRowsDocument(rows = TEXT_ROWS, changed = changed).root.children.single() as DocumentNode.Scroll
    val card = componentNode(id = CARD_ID, name = DRAWN, values = cardValues).copy(
        y = TEXT_ROWS * TEXT_ROW_SIDE,
        width = VIEWPORT_SIDE,
        height = TEXT_ROW_SIDE,
    )
    return scrollOf(
        children = texts.children + card,
        orientation = texts.orientation,
        content = texts.contentHeight + TEXT_ROW_SIDE,
    )
}

private fun scrollOfDrawnRows(id: Int, y: Float) = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = y,
    width = VIEWPORT_SIDE,
    height = ROW_SIDE,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = VIEWPORT_SIDE,
    contentHeight = ROW_SIDE,
    children = drawnRows(indexes = 0..0).map { row -> row.copy(id = id * IDS_PER_SCROLL + row.id) },
)

private fun nestedScrolls(): ScreenDocument {
    val panel = componentNode(id = PANEL_ID, name = PANEL).copy(
        y = ROW_SIDE,
        width = VIEWPORT_SIDE,
        height = ROW_SIDE,
        slots = mapOf(
            CONTENT to SlotContent(
                width = VIEWPORT_SIDE,
                height = ROW_SIDE,
                nodes = listOf(scrollOfDrawnRows(id = SLOT_SCROLL_ID, y = 0f)),
            ),
        ),
    )
    val plain = drawnRows(indexes = PLAIN_ROW..PLAIN_ROW).single().copy(y = PLAIN_ROW_TOP)
    return scrollOf(
        children = listOf(scrollOfDrawnRows(id = INNER_SCROLL_ID, y = 0f), panel, plain),
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        content = OUTER_ROWS * ROW_SIDE,
    )
}
