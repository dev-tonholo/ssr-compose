package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.ResourceFont
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SAMPLE = "Served by the producer, measured with Roboto"
private const val SAMPLE_FONT_SIZE_SP = 16
private const val APP_FAMILY = "App Body"
private const val ROBOTO_RESOURCE_DIRECTORY = "fonts/ttf/Roboto"

private enum class ReferenceFace(
    val weight: FontWeight = FontWeight.Normal,
    val style: FontStyle = FontStyle.Normal,
) {
    Regular,
    Medium(weight = FontWeight.Medium),
    Bold(weight = FontWeight.Bold),
    Italic(style = FontStyle.Italic),
    ;

    fun family() = FontFamily(
        ResourceFont(name = "$ROBOTO_RESOURCE_DIRECTORY/Roboto-$name.ttf", weight = weight, style = style),
    )

    fun textStyle(family: FontFamily?) = TextStyle(
        fontFamily = family,
        fontSize = SAMPLE_FONT_SIZE_SP.sp,
        fontWeight = weight,
        fontStyle = style,
        fontSynthesis = FontSynthesis.None,
    )
}

class DesktopBundledFontsTest {
    @Test
    fun `given no family name, when each face is measured, then it matches its Roboto file`() {
        // Arrange
        val referenceFamilies = ReferenceFace.entries.associateWith { face -> face.family() }
        var bundledWidths = emptyMap<ReferenceFace, Int>()
        var referenceWidths = emptyMap<ReferenceFace, Int>()
        var bundledFamily: FontFamily? = null

        // Act
        withDesktopScene { scene ->
            scene.setContent {
                val bundled = rememberBundledFonts().familyOf(name = null)
                bundledFamily = bundled
                val measurer = rememberTextMeasurer()
                SideEffect {
                    bundledWidths = ReferenceFace.entries.associateWith { face ->
                        measurer.measure(text = SAMPLE, style = face.textStyle(family = bundled)).size.width
                    }
                    referenceWidths = referenceFamilies.mapValues { (face, family) ->
                        measurer.measure(text = SAMPLE, style = face.textStyle(family = family)).size.width
                    }
                }
            }
            scene.render().close()
        }

        // Assert
        assertNotNull(actual = bundledFamily)
        ReferenceFace.entries.forEach { face ->
            val referenceWidth = referenceWidths.getValue(face)
            assertTrue(actual = referenceWidth > 0, message = face.name)
            assertEquals(expected = referenceWidth, actual = bundledWidths.getValue(face), message = face.name)
        }
    }

    @Test
    fun `given an app family name, when bundled fonts resolve it, then no family is returned`() {
        // Arrange
        var family: FontFamily? = FontFamily.Default

        // Act
        withDesktopScene { scene ->
            scene.setContent {
                val fonts = rememberBundledFonts()
                SideEffect { family = fonts.familyOf(name = APP_FAMILY) }
            }
            scene.render().close()
        }

        // Assert
        assertNull(actual = family)
    }
}
