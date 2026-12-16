package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextMark
import dev.tonholo.ssrcompose.producer.internal.text.scaledTextMark
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.firstText
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.withBareScene
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BOX_DP = 10
private const val BOX_WIDTH_DP = 80
private const val BOX_HEIGHT_DP = 32
private const val TEXT = "text"
private const val FONT_SIZE_SP = 16
private const val LINE_HEIGHT_SP = 24
private const val MIN_LINES = 3

class TextMarkReadingTest {
    @Test
    fun `given a single line with minLines three, when read, then its box is three lines high`() {
        // Arrange
        val style = robotoStyle(sizeSp = FONT_SIZE_SP).copy(lineHeight = LINE_HEIGHT_SP.sp)
        val spec = SceneSpec()
        val threeLines = List(size = MIN_LINES) { TEXT }.joinToString(separator = "\n")
        var referenceHeightPx = 0
        withBareScene(
            spec = spec,
            content = {
                BasicText(text = threeLines, style = style, onTextLayout = { referenceHeightPx = it.size.height })
            },
            read = {},
        )
        val expectedHeightDp = referenceHeightPx / spec.density.density

        // Act
        val actual = documentOf(spec = spec) {
            ScaledBasicText(text = TEXT, style = style, minLines = MIN_LINES)
        }.root.firstText()

        // Assert
        assertEquals(expected = expectedHeightDp, actual = actual.height)
    }

    @Test
    fun `given a node with text semantics and no mark, when read, then it is refused as unscaled`() {
        // Arrange
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.UnscaledText)

        // Act
        val actual = readSceneOf {
            Box(modifier = Modifier.size(size = BOX_DP.dp).semantics { text = AnnotatedString(text = TEXT) })
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a marked text without a text layout action, when read, then it is sent with its box`() {
        // Arrange
        val spec = SceneSpec()
        val style = robotoStyle(sizeSp = FONT_SIZE_SP).copy(lineHeight = LINE_HEIGHT_SP.sp)

        // Act
        val actual = documentOf(spec = spec) {
            Box(
                modifier = Modifier
                    .size(width = BOX_WIDTH_DP.dp, height = BOX_HEIGHT_DP.dp)
                    .semantics {
                        text = AnnotatedString(text = TEXT)
                        this[scaledTextMark] = ScaledTextMark(style = style)
                    },
            )
        }.root.firstText()

        // Assert
        assertEquals(expected = TEXT, actual = actual.text)
        assertEquals(expected = BOX_WIDTH_DP.toFloat(), actual = actual.width)
        assertEquals(expected = BOX_HEIGHT_DP.toFloat(), actual = actual.height)
    }
}
