package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val TEXT = "text"
private const val TEXT_SIZE_SP = 14
private const val LIGHT = 300
private const val TOO_FAR_DP = 100_001
private const val TABULAR_NUMBERS = "tnum"
private const val LANGUAGE = "ja-JP"

class TextLocaleAndFeatureRefusalTest {
    @Test
    fun `given a text with font features, when read, then the refusal names that field`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(fontFeatureSettings = TABULAR_NUMBERS)

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertEquals(expected = unsupportedStyle(detail = "fontFeatureSettings"), actual = actual)
    }

    @Test
    fun `given a text with its own locale, when read, then the refusal names that field`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(localeList = LocaleList(LANGUAGE))

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertEquals(expected = unsupportedStyle(detail = "localeList"), actual = actual)
    }

    @Test
    fun `given null font feature settings, when read, then the text is sent`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(fontFeatureSettings = null)

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertIs<ScreenRead.Document>(value = actual)
    }

    @Test
    fun `given empty font feature settings, when read, then the text is sent`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(fontFeatureSettings = "")

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertIs<ScreenRead.Document>(value = actual)
    }

    @Test
    fun `given no locale list, when read, then the text is sent`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(localeList = null)

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertIs<ScreenRead.Document>(value = actual)
    }

    @Test
    fun `given an empty locale list, when read, then the text is sent`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(localeList = LocaleList.Empty)

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertIs<ScreenRead.Document>(value = actual)
    }

    @Test
    fun `given a face with no file and its own locale, when read, then the refusal is for the face`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP, weight = FontWeight(LIGHT))
            .copy(localeList = LocaleList(LANGUAGE))
        val expected = ScreenRead.NotSendable(
            reason = NotSendableReason.UnavailableFontFace,
            detail = "Roboto, weight 300",
        )

        // Act
        val actual = readSceneOf { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a text placed too far away with its own locale, when read, then the refusal is for the place`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(localeList = LocaleList(LANGUAGE))

        // Act
        val actual = readSceneOf {
            ScaledBasicText(text = TEXT, modifier = Modifier.offset(x = TOO_FAR_DP.dp), style = style)
        }

        // Assert
        assertEquals(expected = ScreenRead.NotSendable(reason = NotSendableReason.OutOfBounds), actual = actual)
    }
}

private fun unsupportedStyle(detail: String) =
    ScreenRead.NotSendable(reason = NotSendableReason.UnsupportedTextStyle, detail = detail)
