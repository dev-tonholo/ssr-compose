package dev.tonholo.ssrcompose.producer

import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.testing.LINE_HEIGHT_EM
import dev.tonholo.ssrcompose.producer.testing.LINE_HEIGHT_SP
import dev.tonholo.ssrcompose.producer.testing.SMALL_SIZE_SP
import dev.tonholo.ssrcompose.producer.testing.bareMarkOf
import dev.tonholo.ssrcompose.producer.testing.emulatorSpec
import dev.tonholo.ssrcompose.producer.testing.markOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ScaledBasicTextMarkTest {
    @Test
    fun `given no producer screen, when composed, then the text has no mark`() {
        // Arrange
        val spec = emulatorSpec()

        // Act
        val actual = bareMarkOf(spec = spec)

        // Assert
        assertNull(actual = actual)
    }

    @Test
    fun `given a curve, when composed, then the text is marked with its size and line height in sp`() {
        // Arrange
        val style = robotoStyle(sizeSp = SMALL_SIZE_SP).copy(lineHeight = LINE_HEIGHT_SP.sp)

        // Act
        val actual = markOf(spec = emulatorSpec(), style = style)

        // Assert
        assertNotNull(actual = actual)
        assertEquals(expected = SMALL_SIZE_SP.toFloat(), actual = actual.sizeSp)
        assertEquals(expected = LINE_HEIGHT_SP.toFloat(), actual = actual.lineHeightSp)
    }

    @Test
    fun `given a line height in em, when composed, then the mark holds no line height`() {
        // Arrange
        val style = robotoStyle(sizeSp = SMALL_SIZE_SP).copy(lineHeight = LINE_HEIGHT_EM.em)

        // Act
        val actual = markOf(spec = emulatorSpec(), style = style)

        // Assert
        assertNotNull(actual = actual)
        assertEquals(expected = SMALL_SIZE_SP.toFloat(), actual = actual.sizeSp)
        assertNull(actual = actual.lineHeightSp)
    }
}
