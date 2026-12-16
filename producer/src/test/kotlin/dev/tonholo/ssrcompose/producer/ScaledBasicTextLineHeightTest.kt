package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.testing.BAND_CURVE
import dev.tonholo.ssrcompose.producer.testing.BAND_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_CURVE
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.LINE_HEIGHT_SP
import dev.tonholo.ssrcompose.producer.testing.SMALL_SIZE_SP
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.TEST_DENSITY
import dev.tonholo.ssrcompose.producer.testing.TWO_LINES_TEXT
import dev.tonholo.ssrcompose.producer.testing.WIDE_SCENE_PX
import dev.tonholo.ssrcompose.producer.testing.bandSpec
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.emulatorSpec
import dev.tonholo.ssrcompose.producer.testing.firstText
import dev.tonholo.ssrcompose.producer.testing.heightOf
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import kotlin.test.Test
import kotlin.test.assertEquals

class ScaledBasicTextLineHeightTest {
    private val style = robotoStyle(sizeSp = SMALL_SIZE_SP).copy(lineHeight = LINE_HEIGHT_SP.sp)
    private val unitScaleSpec = SceneSpec(
        widthPx = WIDE_SCENE_PX,
        density = Density(density = TEST_DENSITY, fontScale = 1f),
    )

    @Test
    fun `given a 24 sp line height on 16 sp text, when laid out in two lines at font scale 1_3, then it scales proportionally`() {
        // Arrange
        val convertedSize = EMULATOR_CURVE.spToDp(sp = SMALL_SIZE_SP.toFloat())
        val proportionalLineHeight = LINE_HEIGHT_SP * convertedSize / SMALL_SIZE_SP
        val expected = heightOf(
            spec = unitScaleSpec,
            text = TWO_LINES_TEXT,
            style = style.copy(fontSize = convertedSize.sp, lineHeight = proportionalLineHeight.sp),
        )

        // Act
        val actual = heightOf(spec = emulatorSpec(), text = TWO_LINES_TEXT, style = style)

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a 24 sp line height at font scale 1_04, when laid out, then each line is curve of 24 dp high`() {
        // Arrange
        val convertedSize = BAND_CURVE.spToDp(sp = SMALL_SIZE_SP.toFloat())
        val convertedLineHeight = BAND_CURVE.spToDp(sp = LINE_HEIGHT_SP.toFloat())
        val expected = heightOf(
            spec = unitScaleSpec,
            text = TWO_LINES_TEXT,
            style = style.copy(fontSize = convertedSize.sp, lineHeight = convertedLineHeight.sp),
        )

        // Act
        val actual = heightOf(spec = bandSpec(), text = TWO_LINES_TEXT, style = style)

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a 24 sp line height at font scale 1_04, when read, then the document has a 24 sp line height`() {
        // Arrange
        val expected = LINE_HEIGHT_SP.toFloat()

        // Act
        val actual = documentOf(spec = bandSpec()) {
            ScaledBasicText(text = TWO_LINES_TEXT, style = style)
        }.root.firstText().style.lineHeight

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a font scale override of 1_04 on a scene at 1_3, when laid out, then the band rule is not applied`() {
        // Arrange
        val override = Density(density = TEST_DENSITY, fontScale = BAND_FONT_SCALE)
        val expected = heightOf(spec = emulatorSpec(), text = TWO_LINES_TEXT, style = style)

        // Act
        val laidOut = withRenderedScene(
            spec = emulatorSpec(),
            content = {
                CompositionLocalProvider(LocalDensity provides override) {
                    ScaledBasicText(text = TWO_LINES_TEXT, style = style)
                }
            },
            read = { scene ->
                scene.read { roots -> roots.single().children.single().boundsInRoot.height.toInt() }
            },
        )

        // Assert
        assertEquals(expected = expected, actual = laidOut)
    }

    @Test
    fun `given a font scale that moves into the band, when it renders again, then each line is curve of 24 dp high`() {
        // Arrange
        val curve = mutableStateOf(value = EMULATOR_CURVE)
        val fontScale = mutableStateOf(value = EMULATOR_FONT_SCALE)
        val spec = emulatorSpec().copy(fontScaleCurve = { curve.value }, fontScale = { fontScale.value })
        val expected = heightOf(spec = bandSpec(), text = TWO_LINES_TEXT, style = style)

        // Act
        val laidOut = openTestScene(spec = spec) {
            ScaledBasicText(text = TWO_LINES_TEXT, style = style)
        }.use { scene ->
            scene.render()
            curve.value = BAND_CURVE
            fontScale.value = BAND_FONT_SCALE
            scene.render()
            scene.read { roots -> roots.single().children.single().boundsInRoot.height.toInt() }
        }

        // Assert
        assertEquals(expected = expected, actual = laidOut)
    }
}
