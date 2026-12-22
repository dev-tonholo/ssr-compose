package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val CHANGED_ROW = 0
private const val DRAWN = "drawn"
private const val OVERFLOW = "overflow"
private const val INITIAL_TEXT = "first"
private const val CHANGED_TEXT = "changed"
private const val COMPONENT_ROWS = 20
private const val TEXT_ROWS = 1_000
private const val OVERFLOW_TOP_DP = 12f
private const val OVERFLOW_HEIGHT_DP = 6f
private const val BELOW_BOX_PIXEL = 14
private const val PROBE_X = 50
private const val SCROLLED_DOWN = 3 * VIEWPORT_SIDE
private const val MOVED_ROW = 2
private const val MOVE_DP = 10f
private const val NEAR_ROWS = 5
private const val RED_LEVEL = 200
private const val DARK_LEVEL = 100
private const val CHANNEL_MASK = 0xFF
private const val ALPHA_SHIFT = 24
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8

class RowLayersTest {
    @Test
    fun `given rows in a scroll, when one text changes, then the row draws new pixels and no others do`() {
        // Arrange
        val draws = mutableListOf<String>()
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = textThenComponents()))
        val expectedRow = independentlyRenderedRowPixels(text = CHANGED_TEXT)
        val components = counting(draws = draws)
        val reports = ScreenReports()

        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(
                    shown = shown.value,
                    pending = null,
                    components = components,
                    reports = reports,
                )
            }
            scene.settle()
            val before = scene.pixels()
            draws.clear()

            // Act
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = textThenComponents(text = CHANGED_TEXT),
                held = shown.value.applied,
            )
            val after = scene.pixels()

            // Assert
            val actualRow = rowPixels(pixels = after, row = CHANGED_ROW)
            assertTrue(actual = scene.hasText(text = CHANGED_TEXT))
            assertNotEquals(
                illegal = rowPixels(pixels = before, row = CHANGED_ROW),
                actual = actualRow,
            )
            assertEquals(expected = expectedRow, actual = actualRow)
            assertEquals(expected = emptyList(), actual = draws)
        }
    }

    @Test
    fun `given a row that draws below its box, when another row changes, then the overflow still shows`() {
        // Arrange
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = overflowThenText()))
        val components = counting(draws = mutableListOf())
        val reports = ScreenReports()

        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(
                    shown = shown.value,
                    pending = null,
                    components = components,
                    reports = reports,
                )
            }
            scene.settle()
            val before = scene.pixels().isRedAt(x = PROBE_X, y = BELOW_BOX_PIXEL)

            // Act
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = overflowThenText(text = CHANGED_TEXT),
                held = shown.value.applied,
            )
            scene.settle()
            val after = scene.pixels().isRedAt(x = PROBE_X, y = BELOW_BOX_PIXEL)

            // Assert
            assertTrue(actual = before, message = "the overflow is not drawn when first shown")
            assertTrue(actual = after, message = "the overflow is gone after another row changed")
        }
    }

    @Test
    fun `given a thousand rows scrolled away and back, when a row moves, then every row sits at its box`() {
        // Arrange
        val first = textRowsDocument(rows = TEXT_ROWS)
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = first))
        val components = counting(draws = mutableListOf())
        val reports = ScreenReports()

        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(
                    shown = shown.value,
                    pending = null,
                    components = components,
                    reports = reports,
                )
            }
            scene.settle()
            scene.scrollBy(delta = SCROLLED_DOWN)
            assertEquals(expected = SCROLLED_DOWN.roundToInt(), actual = scene.scrollPosition().offset)
            scene.scrollBy(delta = -SCROLLED_DOWN)
            assertEquals(expected = 0, actual = scene.scrollPosition().offset)

            // Act
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = textRowsDocument(rows = TEXT_ROWS).withRowMoved(index = MOVED_ROW, by = MOVE_DP),
                held = shown.value.applied,
            )
            scene.settle()

            // Assert
            val tops = scene.textTops()
            repeat(times = NEAR_ROWS) { index ->
                val expected = index * TEXT_ROW_SIDE + if (index == MOVED_ROW) MOVE_DP else 0f
                assertEquals(expected = expected.roundToInt(), actual = tops.getValue(textRowLabel(index = index)))
            }
            val pixels = scene.pixels()
            val oldPlace = MOVED_ROW * TEXT_ROW_SIDE.roundToInt()
            val newPlace = oldPlace + MOVE_DP.roundToInt()
            assertTrue(actual = pixels.hasDarkIn(from = oldPlace, until = newPlace).not(), message = "left behind")
            assertTrue(actual = pixels.hasDarkIn(from = newPlace, until = newPlace + MOVE_DP.roundToInt()))
        }
    }
}

private fun counting(draws: MutableList<String>) = AppComponents(
    fonts = DocumentFonts { FontFamily.SansSerif },
    bindings = ComponentBindings {
        bind(name = DRAWN) { scope ->
            val label = scope.text(name = LABEL)
            Box(modifier = Modifier.fillMaxSize().drawBehind { draws += label })
        }
        bind(name = OVERFLOW) {
            Box(
                modifier = Modifier.fillMaxSize().drawBehind {
                    drawRect(
                        color = Color.Red,
                        topLeft = Offset(x = 0f, y = OVERFLOW_TOP_DP.dp.toPx()),
                        size = Size(width = size.width, height = OVERFLOW_HEIGHT_DP.dp.toPx()),
                    )
                },
            )
        }
    },
)

private fun textRow(text: String) = DocumentNode.Text(
    id = textRowId(index = 0),
    x = 0f,
    y = 0f,
    width = VIEWPORT_SIDE,
    height = ROW_SIDE,
    text = text,
    style = plainStyle(),
)

private fun independentlyRenderedRowPixels(text: String): List<Int> = withDesktopScene { scene ->
    scene.setContent {
        ScreenContent(
            shown = shownFrame(revision = FIRST_REVISION, document = textThenComponents(text = text)),
            pending = null,
            components = counting(draws = mutableListOf()),
            reports = ScreenReports(),
        )
    }
    scene.settle()
    rowPixels(pixels = scene.pixels(), row = CHANGED_ROW)
}

private fun textThenComponents(text: String = INITIAL_TEXT): ScreenDocument = scrollOf(
    children = listOf(textRow(text = text)) + rowsOf(count = COMPONENT_ROWS).drop(n = 1).map { row ->
        row.copy(name = DRAWN)
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = COMPONENT_ROWS * ROW_SIDE,
)

private fun overflowThenText(text: String = INITIAL_TEXT): ScreenDocument = scrollOf(
    children = listOf(
        rowNode(index = 0, x = 0f, y = 0f, width = VIEWPORT_SIDE, height = ROW_SIDE).copy(name = OVERFLOW),
        textRow(text = text).copy(y = ROW_SIDE, id = FIRST_ROW_NODE_ID + 1),
    ),
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = 2 * ROW_SIDE,
)

private fun ScreenDocument.withRowMoved(index: Int, by: Float): ScreenDocument {
    val scroll = root.children.filterIsInstance<DocumentNode.Scroll>().single()
    val moved = scroll.children.mapIndexed { position, child ->
        if (position == index && child is DocumentNode.Text) child.copy(y = child.y + by) else child
    }
    return copy(root = root.copy(children = listOf(scroll.copy(children = moved))))
}

private fun ImageComposeScene.textTops(): Map<String, Int> {
    val tops = mutableMapOf<String, Int>()
    fun visit(node: SemanticsNode) {
        node.config.getOrNull(key = SemanticsProperties.Text)?.firstOrNull()?.let { text ->
            if (node.layoutInfo.isPlaced) tops[text.text] = node.positionInRoot.y.roundToInt()
        }
        node.children.forEach(::visit)
    }
    semanticsOwners.forEach { owner -> visit(owner.unmergedRootSemanticsNode) }
    return tops
}

private fun rowPixels(pixels: IntArray, row: Int): List<Int> {
    val width = ROOT_SIDE_DP.toInt()
    val first = (row * ROW_SIDE).toInt() * width
    return pixels.slice(indices = first until first + ROW_SIDE.toInt() * width)
}

private fun IntArray.isRedAt(x: Int, y: Int): Boolean {
    val color = colorAt(x = x, y = y)
    return (color shr RED_SHIFT and CHANNEL_MASK) > RED_LEVEL && (color shr GREEN_SHIFT and CHANNEL_MASK) < DARK_LEVEL
}

private fun IntArray.colorAt(x: Int, y: Int): Int = this[y * ROOT_SIDE_DP.roundToInt() + x]

private fun IntArray.hasDarkIn(from: Int, until: Int): Boolean =
    (from until until).any { y ->
        (0 until VIEWPORT_SIDE.roundToInt()).any { x ->
            val color = colorAt(x = x, y = y)
            (color ushr ALPHA_SHIFT) > RED_LEVEL && (color shr RED_SHIFT and CHANNEL_MASK) < DARK_LEVEL
        }
    }
