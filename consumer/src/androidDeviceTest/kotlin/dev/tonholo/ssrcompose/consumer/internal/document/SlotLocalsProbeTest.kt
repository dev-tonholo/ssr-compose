package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.internal.measure.WithSlotLocals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test

private const val DEFAULT_FONT_SIZE = 12
private const val INITIAL_FONT_SIZE = 18
private const val UPDATED_FONT_SIZE = 26
private const val SLOT_DENSITY = 2f
private const val DENSITY_ONE = 1f
private const val FONT_SCALE = 1f
private val SlotDensity = Density(density = SLOT_DENSITY, fontScale = FONT_SCALE)
private val DensityOne = Density(density = DENSITY_ONE, fontScale = FONT_SCALE)
private val DefaultStyle = TextStyle(fontSize = DEFAULT_FONT_SIZE.sp)
private val InitialStyle = TextStyle(fontSize = INITIAL_FONT_SIZE.sp)
private val UpdatedStyle = TextStyle(fontSize = UPDATED_FONT_SIZE.sp)
private val LocalProbeTextStyle = staticCompositionLocalOf { DefaultStyle }

class SlotLocalsProbeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_slot_locals__when_replayed__then_match_and_differ_from_density_one_baseline() {
        // Arrange
        val style = mutableStateOf(value = InitialStyle)
        val captured = mutableStateOf<CompositionLocalContext?>(value = null)
        var shown: IntSize? = null
        var replayed: IntSize? = null
        var densityOneDefaultStyleSize: IntSize? = null

        // Act
        composeRule.setContent {
            Box {
                CompositionLocalProvider(LocalDensity provides DensityOne, LocalProbeTextStyle provides DefaultStyle) {
                    ProbeText { densityOneDefaultStyleSize = it }
                }
                CompositionLocalProvider(LocalDensity provides SlotDensity, LocalProbeTextStyle provides style.value) {
                    CaptureSlotLocalsEffect(onCaptured = { captured.value = it })
                    ProbeText { shown = it }
                }
                ReplaySlotLocals(context = captured.value) { replayed = it }
            }
        }
        val initial = composeRule.runOnIdle { Triple(shown, replayed, densityOneDefaultStyleSize) }
        composeRule.runOnIdle { style.value = UpdatedStyle }
        val updated = composeRule.runOnIdle { shown to replayed }

        // Assert
        assertEquals(expected = assertNotNull(actual = initial.first), actual = initial.second)
        assertNotEquals(
            illegal = assertNotNull(actual = initial.third),
            actual = initial.first,
            message = "Density-one default-style text should differ from the slot-local text.",
        )
        assertNotEquals(illegal = initial.first, actual = assertNotNull(actual = updated.first))
        assertEquals(expected = updated.first, actual = updated.second)
    }
}

@Composable
private fun ReplaySlotLocals(context: CompositionLocalContext?, onMeasured: (IntSize) -> Unit) {
    context?.let { slotContext ->
        WithSlotLocals(context = slotContext) { ProbeText(onMeasured = onMeasured) }
    }
}

@Composable
private fun CaptureSlotLocalsEffect(onCaptured: (CompositionLocalContext) -> Unit) {
    val context = currentCompositionLocalContext
    SideEffect { onCaptured(context) }
}

@Composable
private fun ProbeText(onMeasured: (IntSize) -> Unit) {
    BasicText(text = "Slot text", style = LocalProbeTextStyle.current, onTextLayout = { onMeasured(it.size) })
}
