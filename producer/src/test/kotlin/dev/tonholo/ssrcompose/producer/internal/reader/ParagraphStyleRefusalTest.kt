package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.testing.firstText
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val TEXT = "text"
private const val SIZE_SP = 16
private val UNSUPPORTED_STYLE = ScreenRead.NotSendable(reason = NotSendableReason.UnsupportedTextStyle)

class ParagraphStyleRefusalTest {
    @Test
    fun `given a text with explicit RTL direction, when read, then its style is refused`() {
        // Arrange
        val style = robotoStyle(sizeSp = SIZE_SP).copy(textDirection = TextDirection.Rtl)

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertEquals(expected = UNSUPPORTED_STYLE, actual = actual)
    }

    @Test
    fun `given a text with an untrimmed line height style, when read, then its style is refused`() {
        // Arrange
        val lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        )
        val style = robotoStyle(sizeSp = SIZE_SP).copy(lineHeightStyle = lineHeightStyle)

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertEquals(expected = UNSUPPORTED_STYLE, actual = actual)
    }

    @Test
    fun `given a text with paragraph line breaks, when read, then its style is refused`() {
        // Arrange
        val style = robotoStyle(sizeSp = SIZE_SP).copy(lineBreak = LineBreak.Paragraph)

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertEquals(expected = UNSUPPORTED_STYLE, actual = actual)
    }

    @Test
    fun `given a text with automatic hyphenation, when read, then its style is refused`() {
        // Arrange
        val style = robotoStyle(sizeSp = SIZE_SP).copy(hyphens = Hyphens.Auto)

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertEquals(expected = UNSUPPORTED_STYLE, actual = actual)
    }

    @Test
    fun `given implicit and explicit default paragraph styles, when read, then both texts are sent`() {
        // Arrange
        val implicit = robotoStyle(sizeSp = SIZE_SP)
        val explicit = implicit.copy(
            textDirection = TextDirection.Unspecified,
            lineHeightStyle = LineHeightStyle.Default,
            lineBreak = LineBreak.Simple,
            hyphens = Hyphens.None,
        )

        // Act
        val actual = readSceneOf {
            Column {
                ScaledBasicText(text = TEXT, style = implicit)
                ScaledBasicText(text = TEXT, style = explicit)
            }
        }

        // Assert
        val document = assertIs<ScreenRead.Document>(value = actual).document
        assertEquals(expected = listOf(TEXT, TEXT), actual = document.root.children.map { it.firstText().text })
    }
}
