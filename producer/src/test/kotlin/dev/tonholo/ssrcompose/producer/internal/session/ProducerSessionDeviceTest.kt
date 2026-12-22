package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_CURVE
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.LIVE_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

private const val HOME = "home"
private const val DEVICE_DENSITY = 5f
private const val ONE_LINE = "text"
private const val TWO_LINES = "text\ntext"
private const val TEXT_SIZE_SP = 16
private const val LINE_HEIGHT_SP = 2 * TEXT_SIZE_SP

private const val EMULATOR_CURVE_TEXT_SIZE_DP = 20.2f
private const val SCALED_LINE_HEIGHT_DP = 2 * EMULATOR_CURVE_TEXT_SIZE_DP
private const val FIRST_WIDTH_DP = 30
private const val SECOND_WIDTH_DP = 50
private const val ROW_HEIGHT_DP = 10
private const val TOLERANCE_DP = 0.01f

class ProducerSessionDeviceTest {
    @Test
    fun `given a device at font scale 1_3, when opened, then a text is larger as its size curve says`() = runTest {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(lineHeight = LINE_HEIGHT_SP.sp)
        val producer = screenProducer(
            HOME to {
                Column {
                    ScaledBasicText(text = ONE_LINE, style = style)
                    ScaledBasicText(text = TWO_LINES, style = style)
                }
            },
        )
        val device = testDevice(
            density = DEVICE_DENSITY,
            fontScale = EMULATOR_FONT_SCALE,
            fontScaleCurve = EMULATOR_CURVE,
        )

        withClient(producer = producer, introduction = introductionOf(device = device)) { client ->
            // Act
            val screen = client.open(screen = HOME)

            // Assert
            [val oneLine, val twoLines] = screen.content.root.children
            assertEquals(
                expected = SCALED_LINE_HEIGHT_DP,
                actual = twoLines.height - oneLine.height,
                absoluteTolerance = TOLERANCE_DP,
            )
        }
    }

    @Test
    fun `given a right to left device, when a row is opened, then its first item is at the right`() = runTest {
        // Arrange
        val producer = screenProducer(
            HOME to {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(width = FIRST_WIDTH_DP.dp, height = ROW_HEIGHT_DP.dp).background(Color.Red))
                    Box(Modifier.size(width = SECOND_WIDTH_DP.dp, height = ROW_HEIGHT_DP.dp).background(Color.Blue))
                }
            },
        )
        val device = testDevice(
            density = DEVICE_DENSITY,
            fontScale = LIVE_FONT_SCALE,
            layoutDirection = LayoutDirection.Rtl,
        )
        val firstX = VIEWPORT.width - FIRST_WIDTH_DP

        withClient(producer = producer, introduction = introductionOf(device = device)) { client ->
            // Act
            val screen = client.open(screen = HOME)

            // Assert
            [val first, val second] = screen.content.root.children
            assertEquals(expected = firstX, actual = first.x, absoluteTolerance = TOLERANCE_DP)
            assertEquals(expected = firstX - SECOND_WIDTH_DP, actual = second.x, absoluteTolerance = TOLERANCE_DP)
        }
    }

    private fun introductionOf(device: DeviceContext) = screenIntroduction().copy(device = device)
}
