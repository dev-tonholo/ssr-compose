package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_CURVE
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.LARGE_SIZE_SP
import dev.tonholo.ssrcompose.producer.testing.SAMPLE_TEXT
import dev.tonholo.ssrcompose.producer.testing.SMALL_SIZE_SP
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.TEST_DENSITY
import dev.tonholo.ssrcompose.producer.testing.WIDE_SCENE_PX
import dev.tonholo.ssrcompose.producer.testing.assertHeights
import dev.tonholo.ssrcompose.producer.testing.bareHeightOf
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.emulatorSpec
import dev.tonholo.ssrcompose.producer.testing.firstText
import dev.tonholo.ssrcompose.producer.testing.heightOf
import dev.tonholo.ssrcompose.producer.testing.linearCurve
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val STRAIGHT_HEIGHT_16_SP = 61f
private const val STRAIGHT_HEIGHT_24_SP = 91f

class ScaledBasicTextSizeTest {
    private val sizes = listOf(SMALL_SIZE_SP, LARGE_SIZE_SP)
    private val unitScaleSpec = SceneSpec(widthPx = WIDE_SCENE_PX, density = Density(density = TEST_DENSITY, fontScale = 1f))
    private val straightScaleSpec = SceneSpec(
        widthPx = WIDE_SCENE_PX,
        density = Density(density = TEST_DENSITY, fontScale = EMULATOR_FONT_SCALE),
        fontScaleCurve = { linearCurve(scale = EMULATOR_FONT_SCALE) },
    )

    @Test
    fun `given 16 and 24 sp text on the emulator curve, when laid out, then each matches its converted dp size`() {
        // Arrange
        val expected = sizes.map { size ->
            val convertedDp = EMULATOR_CURVE.spToDp(sp = size.toFloat())
            heightOf(spec = unitScaleSpec, text = SAMPLE_TEXT, style = robotoStyle(sizeSp = size).copy(fontSize = convertedDp.sp))
        }
        val straight = sizes.map { size -> heightOf(spec = straightScaleSpec, sizeSp = size) }

        // Act
        val actual = sizes.map { size -> heightOf(spec = emulatorSpec(), sizeSp = size) }

        // Assert
        assertEquals(expected = expected, actual = actual)
        sizes.indices.forEach { index ->
            assertTrue(actual = actual[index] < straight[index], message = "Expected curve ${actual[index]} < straight ${straight[index]}")
        }
    }

    @Test
    fun `given 16 and 24 sp text, when read, then the document keeps the size in sp`() {
        // Arrange
        val expected = sizes.map { size -> size.toFloat() }

        // Act
        val actual = sizes.map { size ->
            documentOf(spec = emulatorSpec()) {
                ScaledBasicText(text = SAMPLE_TEXT, style = robotoStyle(sizeSp = size))
            }.root.firstText().style.size
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given no producer screen, when laid out, then it is as high as BasicText on a straight font scale`() {
        // Arrange
        val expected = listOf(STRAIGHT_HEIGHT_16_SP, STRAIGHT_HEIGHT_24_SP)

        // Act
        val actual = sizes.map { size -> bareHeightOf(spec = emulatorSpec(), sizeSp = size) }

        // Assert
        assertHeights(expected = expected, actual = actual)
    }

    @Test
    fun `given a curve that changes, when the scene renders again, then the text takes the new size`() {
        // Arrange
        var curve: FontScaleCurve by mutableStateOf(value = EMULATOR_CURVE)
        val expectedBefore = heightOf(spec = emulatorSpec(), sizeSp = LARGE_SIZE_SP)
        val expectedAfter = heightOf(spec = straightScaleSpec, sizeSp = LARGE_SIZE_SP)

        // Act
        val actual = openTestScene(spec = emulatorSpec().copy(fontScaleCurve = { curve })) {
            ScaledBasicText(text = SAMPLE_TEXT, style = robotoStyle(sizeSp = LARGE_SIZE_SP))
        }.use { scene ->
            scene.render()
            val first = scene.read { roots -> roots.single().children.single().boundsInRoot.height.toInt() }
            curve = linearCurve(scale = EMULATOR_FONT_SCALE)
            scene.render()
            val second = scene.read { roots -> roots.single().children.single().boundsInRoot.height.toInt() }
            listOf(first, second)
        }

        // Assert
        assertEquals(expected = listOf(expectedBefore, expectedAfter), actual = actual)
    }
}
