package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.device.MeasuredScreenSpace
import dev.tonholo.ssrcompose.consumer.internal.device.ShownContent
import dev.tonholo.ssrcompose.consumer.internal.device.recordingSpace
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.document.Viewport
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SIDE = ROOT_SIDE_DP
private const val SQUARE_DP = 100

class SsrScreenViewportLoadingMeasureTest {
    @Test
    fun `given a measure request, when layouts draw first not loading and then loading, then only loading answers`() {
        // Arrange
        val space = MeasuredScreenSpace()
        var content by mutableStateOf(value = ShownContent.Problem)
        var measured = emptyList<Boolean>()
        var recordedWhileShowing = emptyList<Viewport?>()

        // Act
        runControlledScene(content = { SpaceRecordingBox(space = space, content = content) }) { scene ->
            space.expectLoadingMeasure()
            listOf(ShownContent.Problem, ShownContent.Document).forEach { shown ->
                content = shown
                drawAndRun(scene = scene)
                recordedWhileShowing += space.current
                measured += space.loadingMeasured
            }
            content = ShownContent.Loading
            check(awaitControlled(scene = scene) { space.loadingMeasured }) { "The loading layout never measured" }
            measured += space.loadingMeasured
            space.expectLoadingMeasure()
            measured += space.loadingMeasured
            check(awaitControlled(scene = scene) { space.loadingMeasured }) { "The loading layout never measured" }
            measured += space.loadingMeasured
        }

        // Assert
        assertEquals(expected = listOf(null, null), actual = recordedWhileShowing)
        assertEquals(expected = listOf(false, false, true, false, true), actual = measured)
    }
}

private val WINDOW = IntSize(width = SIDE.toInt(), height = SIDE.toInt())

@Composable
private fun SpaceRecordingBox(space: MeasuredScreenSpace, content: ShownContent) {
    Box(
        modifier = Modifier.size(size = SQUARE_DP.dp)
            .recordingSpace(space = space, windowSize = WINDOW, content = content),
    )
}
