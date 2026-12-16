package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.text.scaledTextMark
import dev.tonholo.ssrcompose.producer.internal.text.textLayoutCallbackMark
import dev.tonholo.ssrcompose.producer.testing.SAMPLE_TEXT
import dev.tonholo.ssrcompose.producer.testing.SMALL_SIZE_SP
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.emulatorSpec
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.withBareScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val TABLET_DENSITY = 1.5f
private const val NARROW_WIDTH_PX = 221
private const val WIDE_WIDTH_PX = 222
private const val SCREEN_HEIGHT_PX = 200
private const val TITLE_SIZE_SP = 24
private const val SAMPLE_TITLE = "Sample home"
private const val AUTO_SIZE_MIN_SP = 8
private const val BOX_WIDTH_DP = 120
private const val BOX_HEIGHT_DP = 40

class TextLayoutCallbackRefusalTest {
    @Test
    fun `given sample home with onTextLayout at 221 and 222 px, when read, then it is refused as TextLayoutCallback with Skia result`() {
        // Arrange
        val density = Density(density = TABLET_DENSITY, fontScale = 1f)
        val style = robotoStyle(sizeSp = TITLE_SIZE_SP)
        val widths = listOf(NARROW_WIDTH_PX, WIDE_WIDTH_PX)
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.TextLayoutCallback)

        // Act & Assert
        for (widthPx in widths) {
            val spec = SceneSpec(widthPx = widthPx, heightPx = SCREEN_HEIGHT_PX, density = density)
            val referenceResults = mutableListOf<TextLayoutResult>()
            readSceneOf(spec = spec) {
                BasicText(
                    text = SAMPLE_TITLE,
                    style = style,
                    onTextLayout = { referenceResults += it },
                )
            }
            val actualResults = mutableListOf<TextLayoutResult>()
            val actual = readSceneOf(spec = spec) {
                ScaledBasicText(
                    text = SAMPLE_TITLE,
                    style = style,
                    onTextLayout = { actualResults += it },
                )
            }

            val widthMessage = "width $widthPx px"
            assertEquals(expected = expected, actual = actual, message = widthMessage)
            assertEquals(expected = 1, actual = actualResults.size, message = widthMessage)
            val reference = referenceResults.single()
            val actualResult = actualResults.single()
            assertEquals(expected = reference.size, actual = actualResult.size, message = widthMessage)
            assertEquals(expected = reference.lineCount, actual = actualResult.lineCount, message = widthMessage)
        }
    }

    @Test
    fun `given an AnnotatedString with onTextLayout, when read, then it is refused as TextLayoutCallback`() {
        // Arrange
        val spec = emulatorSpec()
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.TextLayoutCallback)
        var callbackCount = 0

        // Act
        val actual = readSceneOf(spec = spec) {
            ScaledBasicText(
                text = AnnotatedString(text = SAMPLE_TEXT),
                style = robotoStyle(sizeSp = SMALL_SIZE_SP),
                onTextLayout = { callbackCount++ },
            )
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
        assertEquals(expected = 1, actual = callbackCount)
    }

    @Test
    fun `given a text with autoSize and onTextLayout, when read, then it is refused as UnscaledText`() {
        // Arrange
        val spec = emulatorSpec()
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.UnscaledText)

        // Act
        val actual = readSceneOf(spec = spec) {
            ScaledBasicText(
                text = SAMPLE_TEXT,
                modifier = Modifier.size(width = BOX_WIDTH_DP.dp, height = BOX_HEIGHT_DP.dp),
                style = robotoStyle(sizeSp = SMALL_SIZE_SP),
                onTextLayout = {},
                autoSize = TextAutoSize.StepBased(minFontSize = AUTO_SIZE_MIN_SP.sp),
            )
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a text with onTextLayout outside a producer screen, when composed, then it has no mark`() {
        // Arrange
        val spec = emulatorSpec()
        var callbackCount = 0

        // Act
        val semantics = withBareScene(
            spec = spec,
            content = {
                ScaledBasicText(
                    text = SAMPLE_TEXT,
                    style = robotoStyle(sizeSp = SMALL_SIZE_SP),
                    onTextLayout = { callbackCount++ },
                )
            },
            read = { roots ->
                fun findText(node: SemanticsNode): SemanticsNode? =
                    if (SemanticsProperties.Text in node.config) node else node.children.firstNotNullOfOrNull(::findText)
                roots.firstNotNullOfOrNull(::findText)
            },
        )

        // Assert
        val textNode = assertNotNull(actual = semantics)
        assertEquals(expected = 1, actual = callbackCount)
        assertNull(actual = textNode.config.getOrNull(scaledTextMark))
        assertNull(actual = textNode.config.getOrNull(textLayoutCallbackMark))
    }
}
