package dev.tonholo.ssrcompose.producer.internal.text

import dev.tonholo.ssrcompose.producer.testing.EMULATOR_CURVE
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.linearCurve
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BELOW_FIRST_DP = 5.2f
private const val BELOW_FIRST_SP = 4f
private const val AT_POINT_DP = 20.2f
private const val AT_POINT_SP = 16f
private const val BETWEEN_POINTS_SP = 17f
private const val ABOVE_LAST_DP = 220f
private const val ABOVE_LAST_SP = 200f
private const val LINEAR_SCALE = 1.5f
private const val LINEAR_SP = 18f
private const val LINEAR_DP = 27f
private const val TOLERANCE = 0.001f

class FontScaleCurveDpToSpTest {
    @Test
    fun `given a dp below the first curve point, when dpToSp is called, then it uses the first point ratio`() {
        // Arrange
        val curve = EMULATOR_CURVE

        // Act
        val actual = curve.dpToSp(dp = BELOW_FIRST_DP)

        // Assert
        assertEquals(expected = BELOW_FIRST_SP, actual = actual, absoluteTolerance = TOLERANCE)
    }

    @Test
    fun `given a dp at a curve point, when dpToSp is called, then it returns that point's sp`() {
        // Arrange
        val curve = EMULATOR_CURVE

        // Act
        val actual = curve.dpToSp(dp = AT_POINT_DP)

        // Assert
        assertEquals(expected = AT_POINT_SP, actual = actual, absoluteTolerance = TOLERANCE)
    }

    @Test
    fun `given a dp between two curve points, when dpToSp is called, then it inverts spToDp linearly`() {
        // Arrange
        val curve = EMULATOR_CURVE
        val dp = curve.spToDp(sp = BETWEEN_POINTS_SP)

        // Act
        val actual = curve.dpToSp(dp = dp)

        // Assert
        assertEquals(expected = BETWEEN_POINTS_SP, actual = actual, absoluteTolerance = TOLERANCE)
    }

    @Test
    fun `given a dp above the last curve point, when dpToSp is called, then it uses the last point ratio`() {
        // Arrange
        val curve = EMULATOR_CURVE

        // Act
        val actual = curve.dpToSp(dp = ABOVE_LAST_DP)

        // Assert
        assertEquals(expected = ABOVE_LAST_SP, actual = actual, absoluteTolerance = TOLERANCE)
    }

    @Test
    fun `given a linear curve, when dpToSp is called, then it divides by the scale`() {
        // Arrange
        val curve = linearCurve(scale = LINEAR_SCALE)

        // Act
        val actual = curve.dpToSp(dp = LINEAR_DP)

        // Assert
        assertEquals(expected = LINEAR_SP, actual = actual, absoluteTolerance = TOLERANCE)
    }

    @Test
    fun `given sampled sizes on the emulator curve, when converted with spToDp and back, then dpToSp recovers each sp`() {
        // Arrange
        val curve = EMULATOR_CURVE
        val sizes = listOf(8f, 10f, 12f, 14f, 16f, 18f, 20f, 24f, 30f, 100f)

        // Act
        val actual = sizes.map { sp -> curve.dpToSp(dp = curve.spToDp(sp = sp)) }

        // Assert
        sizes.zip(actual).forEach { (expected, got) ->
            assertEquals(expected = expected, actual = got, absoluteTolerance = TOLERANCE)
        }
        assertEquals(expected = 8f * EMULATOR_FONT_SCALE, actual = curve.spToDp(sp = 8f), absoluteTolerance = TOLERANCE)
    }
}
