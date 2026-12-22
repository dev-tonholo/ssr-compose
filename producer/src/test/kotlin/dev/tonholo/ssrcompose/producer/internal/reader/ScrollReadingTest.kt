package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.withoutIds
import kotlin.test.Test
import kotlin.test.assertEquals

private const val VIEWPORT_DP = 50
private const val ROW_DP = 40
private const val BOX_DP = 10
private const val LARGE_DP = 80
private const val SMALL_DP = 20
private const val LARGE_START_DP = (VIEWPORT_DP - LARGE_DP) / 2f
private const val SMALL_START_DP = (VIEWPORT_DP - SMALL_DP) / 2f
private const val ROWS = 3
private const val MOVED_PX = 100
private const val SHORT_LENGTH_DP = 120f
private const val LONG_LENGTH_DP = 240f
private val ROW_COLOR = DocumentColor(argb = 0xFFFF0000u)

class ScrollReadingTest {
    @Test
    fun `given a scroll of content required wider than its viewport, when read, then it stays centered`() {
        // Arrange
        val expected = listOf<DocumentNode>(scrollOfRows(x = LARGE_START_DP, width = LARGE_DP.toFloat()))

        // Act
        val actual = documentOf { RequiredWidthRows(width = LARGE_DP, state = rememberScrollState()) }
            .root.children.map { it.withoutIds() }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a moved scroll of content required wider than its viewport, when read, then it stays centered`() {
        // Arrange
        val expected = listOf<DocumentNode>(scrollOfRows(x = LARGE_START_DP, width = LARGE_DP.toFloat()))

        // Act
        val actual = documentOf {
            RequiredWidthRows(width = LARGE_DP, state = rememberScrollState(initial = MOVED_PX))
        }.root.children.map { it.withoutIds() }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a scroll of content required narrower than its viewport, when read, then it stays centered`() {
        // Arrange
        val expected = listOf<DocumentNode>(scrollOfRows(x = SMALL_START_DP, width = SMALL_DP.toFloat()))

        // Act
        val actual = documentOf { RequiredWidthRows(width = SMALL_DP, state = rememberScrollState()) }
            .root.children.map { it.withoutIds() }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a scroll of content shorter than its viewport, when read, then the content stays centered`() {
        // Arrange
        val expected = listOf<DocumentNode>(
            verticalScroll(
                contentHeight = VIEWPORT_DP.toFloat(),
                children = listOf(row(x = 0f, y = SMALL_START_DP, width = BOX_DP.toFloat(), height = BOX_DP.toFloat())),
            ),
        )

        // Act
        val actual = documentOf {
            Column(
                Modifier
                    .size(VIEWPORT_DP.dp)
                    .verticalScroll(rememberScrollState())
                    .requiredHeight(SMALL_DP.dp),
            ) {
                Box(Modifier.size(BOX_DP.dp).background(Color.Red))
            }
        }.root.children.map { it.withoutIds() }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a sideways scroll of content narrower than its viewport, when read, then it stays centered`() {
        // Arrange
        val expected = listOf<DocumentNode>(
            horizontalScroll(
                contentWidth = VIEWPORT_DP.toFloat(),
                children = listOf(
                    row(x = SMALL_START_DP, y = 0f, width = BOX_DP.toFloat(), height = BOX_DP.toFloat()),
                ),
            ),
        )

        // Act
        val actual = documentOf {
            Row(
                Modifier
                    .size(VIEWPORT_DP.dp)
                    .horizontalScroll(rememberScrollState())
                    .requiredWidth(SMALL_DP.dp),
            ) {
                Box(Modifier.size(BOX_DP.dp).background(Color.Red))
            }
        }.root.children.map { it.withoutIds() }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a sideways scroll of content required taller than its viewport, when read, then it stays centered`() {
        // Arrange
        val expected = listOf<DocumentNode>(
            horizontalScroll(
                contentWidth = SHORT_LENGTH_DP,
                children = List(ROWS) { index ->
                    row(
                        x = index * ROW_DP.toFloat(),
                        y = LARGE_START_DP,
                        width = ROW_DP.toFloat(),
                        height = ROW_DP.toFloat(),
                    )
                },
            ),
        )

        // Act
        val actual = documentOf {
            Row(
                Modifier
                    .size(VIEWPORT_DP.dp)
                    .horizontalScroll(rememberScrollState())
                    .requiredHeight(LARGE_DP.dp),
            ) {
                repeat(ROWS) { Box(Modifier.size(ROW_DP.dp).background(Color.Red)) }
            }
        }.root.children.map { it.withoutIds() }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a short and then a long scroll sharing a state, when read, then each has its own length`() {
        // Arrange
        val expected = listOf(SHORT_LENGTH_DP, LONG_LENGTH_DP)

        // Act
        val actual = contentHeightsOfSharedScrolls(rows = listOf(ROWS, 2 * ROWS))

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a long and then a short scroll sharing a state, when read, then each has its own length`() {
        // Arrange
        val expected = listOf(LONG_LENGTH_DP, SHORT_LENGTH_DP)

        // Act
        val actual = contentHeightsOfSharedScrolls(rows = listOf(2 * ROWS, ROWS))

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    private fun contentHeightsOfSharedScrolls(rows: List<Int>): List<Float> = documentOf {
        val state = rememberScrollState()
        Row {
            rows.forEach { count ->
                Column(Modifier.size(VIEWPORT_DP.dp).verticalScroll(state)) {
                    repeat(count) { Box(Modifier.size(ROW_DP.dp).background(Color.Red)) }
                }
            }
        }
    }.root.children.map { (it as DocumentNode.Scroll).contentHeight }

    @Composable
    private fun RequiredWidthRows(width: Int, state: ScrollState) {
        Column(Modifier.size(VIEWPORT_DP.dp).verticalScroll(state).requiredWidth(width.dp)) {
            repeat(ROWS) { Box(Modifier.size(ROW_DP.dp).background(Color.Red)) }
        }
    }

    private fun scrollOfRows(x: Float, width: Float) = verticalScroll(
        contentHeight = ROWS * ROW_DP.toFloat(),
        children = List(ROWS) { index ->
            row(x = x, y = index * ROW_DP.toFloat(), width = minOf(width, ROW_DP.toFloat()), height = ROW_DP.toFloat())
        },
    )

    private fun verticalScroll(contentHeight: Float, children: List<DocumentNode>) = scroll(
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        contentHeight = contentHeight,
        children = children,
    )

    private fun horizontalScroll(contentWidth: Float, children: List<DocumentNode>) = scroll(
        orientation = DocumentNode.Scroll.Orientation.Horizontal,
        contentWidth = contentWidth,
        children = children,
    )

    private fun scroll(
        orientation: DocumentNode.Scroll.Orientation,
        contentWidth: Float = VIEWPORT_DP.toFloat(),
        contentHeight: Float = VIEWPORT_DP.toFloat(),
        children: List<DocumentNode>,
    ) = DocumentNode.Scroll(
        id = 0,
        x = 0f,
        y = 0f,
        width = VIEWPORT_DP.toFloat(),
        height = VIEWPORT_DP.toFloat(),
        orientation = orientation,
        contentWidth = contentWidth,
        contentHeight = contentHeight,
        children = children,
    )

    private fun row(x: Float, y: Float, width: Float, height: Float) = DocumentNode.Box(
        id = 0,
        x = x,
        y = y,
        width = width,
        height = height,
        decoration = Decoration(background = ROW_COLOR),
    )
}
