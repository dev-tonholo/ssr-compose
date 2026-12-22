package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.testing.READ_DENSITY
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.firstText
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TEXT = "text"
private const val TEXT_SIZE_SP = 16

class TextStyleReadingTest {
    @Test
    fun `given a centered text, when read, then it is sent centered`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(textAlign = TextAlign.Center)

        // Act
        val actual = documentOf { ScaledBasicText(text = TEXT, style = style) }.root.firstText()

        // Assert
        assertEquals(expected = TextStyleSpec.Align.Center, actual = actual.style.align)
    }

    @Test
    fun `given an end aligned text, when read, then it is sent end aligned`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(textAlign = TextAlign.End)

        // Act
        val actual = documentOf { ScaledBasicText(text = TEXT, style = style) }.root.firstText()

        // Assert
        assertEquals(expected = TextStyleSpec.Align.End, actual = actual.style.align)
    }

    @Test
    fun `given a left aligned text in a right to left layout, when read, then it is sent end aligned`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(textAlign = TextAlign.Left)
        val spec = SceneSpec(density = Density(density = READ_DENSITY), layoutDirection = LayoutDirection.Rtl)

        // Act
        val actual = documentOf(spec = spec) { ScaledBasicText(text = TEXT, style = style) }.root.firstText()

        // Assert
        assertEquals(expected = TextStyleSpec.Align.End, actual = actual.style.align)
    }

    @Test
    fun `given an italic text, when read, then it is sent italic`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(fontStyle = FontStyle.Italic)

        // Act
        val actual = documentOf { ScaledBasicText(text = TEXT, style = style) }.root.firstText()

        // Assert
        assertTrue(actual = actual.style.italic)
    }

    @Test
    fun `given a bold text, when read, then it is sent in that weight`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP, weight = FontWeight.Bold)

        // Act
        val actual = documentOf { ScaledBasicText(text = TEXT, style = style) }.root.firstText()

        // Assert
        assertEquals(expected = FontWeight.Bold.weight, actual = actual.style.weight)
    }
}
