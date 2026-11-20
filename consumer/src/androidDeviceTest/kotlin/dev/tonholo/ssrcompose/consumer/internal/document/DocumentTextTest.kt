package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.textLayoutOf
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test

private const val TEXT_ID = 2
private const val TEXT_X = 10f
private const val TEXT_Y = 10f
private const val TEXT_WIDTH = 300f
private const val TEXT_HEIGHT = 24f
private const val ROBOTO_TEXT = "Measured with Roboto"
private const val APP_FAMILY_TEXT = "Measured with the app's font"
private const val APP_FAMILY = "brand"
private const val MEDIUM_WEIGHT = 500

private fun textNode(text: String, family: String? = null, weight: Int = MEDIUM_WEIGHT) = DocumentNode.Text(
    id = TEXT_ID,
    x = TEXT_X,
    y = TEXT_Y,
    width = TEXT_WIDTH,
    height = TEXT_HEIGHT,
    text = text,
    style = plainStyle(family = family, weight = weight),
)

class DocumentTextTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_text_with_no_family__when_drawn__then_its_string_is_laid_out_in_the_bundled_roboto_at_its_weight() {
        // Arrange
        var bundledRoboto: FontFamily? = null

        // Act
        composeRule.setContent {
            bundledRoboto = rememberBundledFonts().familyOf(name = null)
            DrawnTestDocument(document = documentOf(textNode(text = ROBOTO_TEXT)))
        }
        val style = composeRule.textLayoutOf(text = ROBOTO_TEXT).layoutInput.style

        // Assert
        assertEquals(expected = assertNotNull(actual = bundledRoboto), actual = style.fontFamily)
        assertEquals(expected = FontWeight(weight = MEDIUM_WEIGHT), actual = style.fontWeight)
    }

    @Test
    fun given_a_text_naming_a_family_the_app_lacks__when_drawn__then_nothing_is_drawn_for_it() {
        // Arrange
        val document = documentOf(textNode(text = APP_FAMILY_TEXT, family = APP_FAMILY))

        // Act
        composeRule.setContent { DrawnTestDocument(document = document) }

        // Assert
        composeRule.onNodeWithText(text = APP_FAMILY_TEXT).assertDoesNotExist()
    }
}
