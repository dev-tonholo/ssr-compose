@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val DENSITY = 1f
private const val COMPONENT_NAME = "Card"
private const val FIRST_ID = 2
private const val SECOND_ID = 3
private const val DIFFERING_WIDTH_PX = 50
private const val DIFFERING_HEIGHT_PX = 60

private fun TestScope.startCollector(): RecordingCollector {
    val nodes = listOf(FIRST_ID, SECOND_ID).map { id ->
        componentNode(id = id, name = COMPONENT_NAME).copy(measured = false)
    }
    return RecordingCollector(scope = this, nodes = nodes, density = DENSITY)
}

private val DIFFERING_SIZE = IntSize(width = DIFFERING_WIDTH_PX, height = DIFFERING_HEIGHT_PX)

private fun RecordingCollector.measureFirstComponent() {
    componentMeasured(id = FIRST_ID, size = DIFFERING_SIZE)
}

private fun RecordingCollector.measureSecondComponent() {
    componentMeasured(id = SECOND_ID, size = DIFFERING_SIZE)
}

class MeasureCollectorFirstFlushTest {
    @Test
    fun `given a document that measures nothing, when one frame runs, then the first flush is called`() = runTest {
        // Arrange
        val recording = startCollector()

        // Act
        recording.sendFrame()

        // Assert
        assertEquals(expected = listOf(0), actual = recording.batchesAtFirstFlush)
    }

    @Test
    fun `given a collector, when no frame runs, then the first flush is not called`() = runTest {
        // Arrange
        val recording = startCollector()

        // Act
        recording.measureFirstComponent()
        testScheduler.runCurrent()

        // Assert
        assertEquals(expected = emptyList(), actual = recording.batchesAtFirstFlush)
    }

    @Test
    fun `given a measured component, when the first frame runs, then its report is sent before the first flush`() =
        runTest {
            // Arrange
            val recording = startCollector()
            recording.measureFirstComponent()

            // Act
            recording.sendFrame()

            // Assert
            assertEquals(expected = listOf(1), actual = recording.batchesAtFirstFlush)
        }

    @Test
    fun `given a first flush, when a later frame reports another component, then it is not called again`() = runTest {
        // Arrange
        val recording = startCollector()
        recording.sendFrame()

        // Act
        recording.measureSecondComponent()
        recording.sendFrame()

        // Assert
        assertEquals(expected = 1, actual = recording.batches.size)
        assertEquals(expected = listOf(0), actual = recording.batchesAtFirstFlush)
    }
}
