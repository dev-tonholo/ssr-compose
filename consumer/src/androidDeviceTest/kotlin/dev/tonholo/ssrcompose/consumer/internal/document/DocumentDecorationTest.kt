package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.rootColorAt
import dev.tonholo.ssrcompose.consumer.testing.rootPixels
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

private const val BOX_ID = 2
private const val BOX_X = 20f
private const val BOX_Y = 20f
private const val BOX_SIDE = 100f
private const val BORDER_WIDTH = 8f
private const val HALF = 2f
private const val BACKGROUND_ARGB = 0xFFFF0000u
private const val BORDER_ARGB = 0xFF0000FFu

class DocumentDecorationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_box_with_a_background_and_a_border__when_drawn__then_the_border_edges_the_filled_box() {
        // Arrange
        val box = DocumentNode.Box(
            id = BOX_ID,
            x = BOX_X,
            y = BOX_Y,
            width = BOX_SIDE,
            height = BOX_SIDE,
            decoration = Decoration(
                background = DocumentColor(argb = BACKGROUND_ARGB),
                border = Decoration.Border(width = BORDER_WIDTH, color = DocumentColor(argb = BORDER_ARGB)),
            ),
        )

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(box)) }
        val pixels = composeRule.rootPixels()

        // Assert
        val middleOfLeftBorder = composeRule.rootColorAt(
            pixels = pixels,
            xDp = BOX_X + BORDER_WIDTH / HALF,
            yDp = BOX_Y + BOX_SIDE / HALF,
        )
        val center = composeRule.rootColorAt(
            pixels = pixels,
            xDp = BOX_X + BOX_SIDE / HALF,
            yDp = BOX_Y + BOX_SIDE / HALF,
        )
        assertEquals(expected = Color(color = BORDER_ARGB.toInt()), actual = middleOfLeftBorder)
        assertEquals(expected = Color(color = BACKGROUND_ARGB.toInt()), actual = center)
    }
}
