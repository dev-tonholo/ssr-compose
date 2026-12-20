package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test

private val StageLabels = persistentListOf("Preparing", "Picked up", "On the way", "Delivered")
private val NarrowPhone = 320.dp
private val NormalPhone = 360.dp
private const val LARGE_TEXT = 2f
private const val NORMAL_TEXT = 1f
private const val SECOND_STEP = 2
private const val ONE_ROW = 1
private const val WORD_BREAK = ' '

class DeliveryStepsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun given_narrow_phone_and_large_text__when_steps_are_shown__then_every_label_is_whole_and_no_word_is_split() {
        // Arrange
        compose.showSteps(width = NarrowPhone, fontScale = LARGE_TEXT)

        // Act
        val layouts = StageLabels.associateWith { label -> compose.onNodeWithText(label).textLayout() }

        // Assert
        layouts.forEach { (label, layout) ->
            assertFalse(actual = layout.didOverflowWidth, message = "$label overflows its width")
            assertFalse(actual = layout.didOverflowHeight, message = "$label is cut off")
            val lastLine = layout.lineCount - 1
            assertEquals(expected = label.length, actual = layout.getLineEnd(lineIndex = lastLine, visibleEnd = true))
            assertTrue(actual = layout.breaksOnlyBetweenWords(text = label), message = "$label is split inside a word")
        }
    }

    @Test
    fun given_narrow_phone_and_large_text__when_steps_are_shown__then_labels_follow_the_stage_order_downwards() {
        // Arrange
        compose.showSteps(width = NarrowPhone, fontScale = LARGE_TEXT)

        // Act
        val tops = StageLabels.map { compose.onNodeWithText(it).getBoundsInRoot().top }

        // Assert
        assertEquals(expected = tops.sorted(), actual = tops)
        assertEquals(expected = StageLabels.size, actual = tops.distinct().size)
    }

    @Test
    fun given_normal_phone_and_normal_text__when_steps_are_shown__then_the_labels_share_one_row() {
        // Arrange
        compose.showSteps(width = NormalPhone, fontScale = NORMAL_TEXT)

        // Act
        val tops = StageLabels.map { compose.onNodeWithText(it).getBoundsInRoot().top }

        // Assert
        assertEquals(expected = ONE_ROW, actual = tops.distinct().size)
    }

    private fun ComposeContentTestRule.showSteps(width: Dp, fontScale: Float) {
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = density.density, fontScale = fontScale)) {
                Box(modifier = Modifier.width(width = width)) {
                    DeliverySteps(labels = StageLabels, step = SECOND_STEP)
                }
            }
        }
    }
}

private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
    return results.single()
}

private fun TextLayoutResult.breaksOnlyBetweenWords(text: String): Boolean =
    (0 until lineCount - 1).all { line -> text[getLineEnd(lineIndex = line) - 1] == WORD_BREAK }
