package dev.tonholo.ssrcompose.consumer.internal.document

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test

private const val REGULAR = 400
private const val MEDIUM = 500
private const val BOLD = 700
private const val ASSET_FOLDER = "ssrcompose/fonts"
private const val SAMPLE = "Served by the producer, measured with Roboto"
private const val SAMPLE_TEXT_SIZE_PX = 100f

private data class Face(val weight: FontWeight, val style: FontStyle, val fileName: String)

private val ADR_0020_FACES = listOf(
    Face(weight = FontWeight(weight = REGULAR), style = FontStyle.Normal, fileName = "Roboto-Regular.ttf"),
    Face(weight = FontWeight(weight = MEDIUM), style = FontStyle.Normal, fileName = "Roboto-Medium.ttf"),
    Face(weight = FontWeight(weight = BOLD), style = FontStyle.Normal, fileName = "Roboto-Bold.ttf"),
    Face(weight = FontWeight(weight = REGULAR), style = FontStyle.Italic, fileName = "Roboto-Italic.ttf"),
)

private fun widthOfSample(typeface: Typeface): Float =
    Paint().apply {
        this.typeface = typeface
        textSize = SAMPLE_TEXT_SIZE_PX
    }.measureText(SAMPLE)

class BundledFontsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_the_bundled_roboto__when_each_adr_0020_face_is_resolved__then_it_measures_like_its_own_file() {
        // Arrange
        var family: FontFamily? = null
        var resolver: FontFamily.Resolver? = null
        composeRule.setContent {
            family = rememberBundledFonts().familyOf(name = null)
            resolver = createFontFamilyResolver(context = LocalContext.current)
        }
        composeRule.waitForIdle()
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val expected = ADR_0020_FACES.map { face ->
            widthOfSample(typeface = Typeface.createFromAsset(assets, "$ASSET_FOLDER/${face.fileName}"))
        }

        // Act
        val actual = ADR_0020_FACES.map { face ->
            val resolved = assertNotNull(actual = resolver).resolve(
                fontFamily = assertNotNull(actual = family),
                fontWeight = face.weight,
                fontStyle = face.style,
                fontSynthesis = FontSynthesis.None,
            ).value
            widthOfSample(typeface = assertIs<Typeface>(value = resolved))
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }
}
