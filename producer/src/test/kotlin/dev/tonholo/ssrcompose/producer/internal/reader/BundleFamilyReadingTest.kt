package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.font.RobotoFace
import dev.tonholo.ssrcompose.producer.testing.OPEN_SANS_FILE
import dev.tonholo.ssrcompose.producer.testing.ROBOTO_REGULAR_FILE
import dev.tonholo.ssrcompose.producer.testing.TestFace
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testConsumerFonts
import dev.tonholo.ssrcompose.producer.testing.testFamily
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private const val TEXT = "text"
private const val TEXT_SIZE_SP = 14
private const val VERSION = "1"
private const val FIRST = "zulu"
private const val SECOND = "alpha"

class BundleFamilyReadingTest {
    @Test
    fun `given two names with the same files, when a text uses the second, then the first name is written`() {
        // Arrange
        val fonts = testConsumerFonts(
            version = VERSION,
            FIRST to testFamily(TestFace(file = OPEN_SANS_FILE)),
            SECOND to testFamily(TestFace(file = OPEN_SANS_FILE)),
        )

        // Act
        val actual = readText(fonts = fonts, style = styleOf(family = fonts.family(name = SECOND)))

        // Assert
        assertEquals(expected = FIRST, actual = actual.family)
    }

    @Test
    fun `given a text in the bundled Roboto and a session with a bundle, when read, then it names no family`() {
        // Arrange
        val roboto = FontFamily(fonts = RobotoFace.entries.map { face -> face.toFont() })
        val fonts = testConsumerFonts(version = VERSION, FIRST to roboto)

        // Act
        val actual = readText(fonts = fonts, style = robotoStyle(sizeSp = TEXT_SIZE_SP))

        // Assert
        assertNull(actual = actual.family)
    }

    @Test
    fun `given a family with weights 400 and 700, when a text asks for 500, then the refusal names that face`() {
        // Arrange
        val family = testFamily(
            TestFace(file = ROBOTO_REGULAR_FILE),
            TestFace(file = OPEN_SANS_FILE, weight = FontWeight.Bold),
        )
        val fonts = testConsumerFonts(version = VERSION, FIRST to family)
        val style = styleOf(family = family, weight = FontWeight.Medium)

        // Act
        val actual = readSceneOf(fonts = fonts) { ScaledBasicText(text = TEXT, style = style) }

        // Assert
        val expected = ScreenRead.NotSendable(
            reason = NotSendableReason.UnavailableFontFace,
            detail = "$FIRST, weight 500",
        )
        assertEquals(expected = expected, actual = actual)
    }

    private fun styleOf(family: FontFamily, weight: FontWeight = FontWeight.Normal): TextStyle =
        TextStyle(fontFamily = family, fontSize = TEXT_SIZE_SP.sp, fontWeight = weight)

    private fun readText(fonts: ConsumerFonts, style: TextStyle) =
        assertIs<ScreenRead.Document>(
            value = readSceneOf(fonts = fonts) { ScaledBasicText(text = TEXT, style = style) },
        ).document.root.children.single().let { node -> assertIs<DocumentNode.Text>(value = node).style }
}
