package dev.tonholo.ssrcompose.consumer.internal.device

import android.content.res.Configuration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.assertEquals
import org.junit.Test

private const val TOLERANCE_DP = 0.01f
private const val LARGE_FONT_SCALE = 1.3f
private const val FONT_SCALE_BETWEEN_ANDROID_TABLES = 1.04f
private const val LARGEST_FONT_SCALE = 2f

private val SIZES_BETWEEN_SAMPLED_POINTS = listOf(9f, 11f, 13f, 16f, 19f, 22f, 27f, 50f)
private val SIZES_BEYOND_SAMPLED_POINTS = listOf(4f, 6f, 120f, 200f)

class FontScaleCurveDeviceTest {
    @Test
    fun given_font_scale_1_3__when_sizes_between_the_sampled_points_are_converted__then_the_curve_matches_the_device() {
        // Arrange
        val density = deviceDensity(fontScale = LARGE_FONT_SCALE)
        val curve = density.fontScaleCurve()

        // Act
        val converted = SIZES_BETWEEN_SAMPLED_POINTS.associateWith { size -> curve.spToDp(sp = size) }

        // Assert
        density.assertConvertsTheSame(converted = converted)
    }

    @Test
    fun given_font_scale_1_3__when_sizes_beyond_the_sampled_points_are_converted__then_the_curve_matches_the_device() {
        // Arrange
        val density = deviceDensity(fontScale = LARGE_FONT_SCALE)
        val curve = density.fontScaleCurve()

        // Act
        val converted = SIZES_BEYOND_SAMPLED_POINTS.associateWith { size -> curve.spToDp(sp = size) }

        // Assert
        density.assertConvertsTheSame(converted = converted)
    }

    @Test
    fun given_font_scale_1_04__when_sizes_between_sampled_points_are_converted__then_the_curve_matches_the_device() {
        // Arrange
        val density = deviceDensity(fontScale = FONT_SCALE_BETWEEN_ANDROID_TABLES)
        val curve = density.fontScaleCurve()

        // Act
        val converted = SIZES_BETWEEN_SAMPLED_POINTS.associateWith { size -> curve.spToDp(sp = size) }

        // Assert
        density.assertConvertsTheSame(converted = converted)
    }

    @Test
    fun given_font_scale_2__when_sizes_within_and_beyond_samples_are_converted__then_the_curve_matches_the_device() {
        // Arrange
        val density = deviceDensity(fontScale = LARGEST_FONT_SCALE)
        val curve = density.fontScaleCurve()

        // Act
        val converted = (SIZES_BETWEEN_SAMPLED_POINTS + SIZES_BEYOND_SAMPLED_POINTS)
            .associateWith { size -> curve.spToDp(sp = size) }

        // Assert
        density.assertConvertsTheSame(converted = converted)
    }
}

private fun deviceDensity(fontScale: Float): Density {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val configuration = Configuration(context.resources.configuration).apply { this.fontScale = fontScale }
    return Density(context = context.createConfigurationContext(configuration))
}

private fun Density.assertConvertsTheSame(converted: Map<Float, Float>) {
    converted.forEach { (size, dp) ->
        assertEquals(
            expected = size.sp.toDp().value,
            actual = dp,
            absoluteTolerance = TOLERANCE_DP,
            message = "$size sp",
        )
    }
}
