package dev.tonholo.ssrcompose.producer.scene

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.font.bundledRobotoFamily
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.firstText
import kotlin.test.Test
import kotlin.test.assertEquals

private const val TABLET_DENSITY = 1.5f
private const val TABLET_WIDTH_PX = 1200
private const val TABLET_HEIGHT_PX = 2000
private const val NARROW_BOX_PX = 221 + 32 * 3 / 2
private const val TITLE_SIZE_SP = 24
private const val PADDING_DP = 16
private const val SPACING_DP = 12
private const val EXPECTED_ONE_LINE_WIDTH_DP = 148f
private const val SAMPLE_TITLE = "Sample home"
private const val ONE_LINE_CONTROL = "Sample"
private const val TWO_LINE_CONTROL = "Line one\nLine two"

class SampleHomeTitleTest {
    @Test
    fun `given the sample home title at 24 sp on the tablet, when the screen is read, then the title is 222 px wide and one line tall`() {
        // Arrange
        val spec = SceneSpec(
            widthPx = TABLET_WIDTH_PX,
            heightPx = TABLET_HEIGHT_PX,
            density = Density(density = TABLET_DENSITY, fontScale = 1f),
        )
        val style = TextStyle(fontFamily = bundledRobotoFamily(), fontSize = TITLE_SIZE_SP.sp)

        // Act
        val title = documentOf(spec = spec) {
            Column(
                modifier = Modifier.padding(all = PADDING_DP.dp),
                verticalArrangement = Arrangement.spacedBy(space = SPACING_DP.dp),
            ) {
                ScaledBasicText(text = SAMPLE_TITLE, style = style)
            }
        }.root.firstText()
        val oneLineControl = documentOf(spec = spec) {
            ScaledBasicText(text = ONE_LINE_CONTROL, style = style)
        }.root.firstText()

        // Assert
        assertEquals(expected = EXPECTED_ONE_LINE_WIDTH_DP, actual = title.width)
        assertEquals(expected = oneLineControl.height, actual = title.height)
    }

    @Test
    fun `given the sample home title in a 221 px box on the tablet, when the screen is read, then it wraps to two lines`() {
        // Arrange
        val spec = SceneSpec(
            widthPx = NARROW_BOX_PX,
            heightPx = TABLET_HEIGHT_PX,
            density = Density(density = TABLET_DENSITY, fontScale = 1f),
        )
        val style = TextStyle(fontFamily = bundledRobotoFamily(), fontSize = TITLE_SIZE_SP.sp)

        // Act
        val title = documentOf(spec = spec) {
            Column(
                modifier = Modifier.padding(all = PADDING_DP.dp),
                verticalArrangement = Arrangement.spacedBy(space = SPACING_DP.dp),
            ) {
                ScaledBasicText(text = SAMPLE_TITLE, style = style)
            }
        }.root.firstText()
        val twoLineControl = documentOf(spec = spec) {
            ScaledBasicText(text = TWO_LINE_CONTROL, style = style)
        }.root.firstText()

        // Assert
        assertEquals(expected = twoLineControl.height, actual = title.height)
    }
}
