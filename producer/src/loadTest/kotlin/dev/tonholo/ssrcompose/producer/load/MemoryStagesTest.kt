package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertEquals

class MemoryStagesTest {
    @Test
    fun `given stages where the first one has a one-off cost, when the slope is taken, then that cost is not in it`() {
        // Arrange
        val stages = stagesReading(
            memory(heapUsedKb = 50_000, residentKb = 200_000),
            memory(heapUsedKb = 155_000, residentKb = 407_000),
            memory(heapUsedKb = 255_000, residentKb = 607_000),
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)

        // Act
        val slope = stages.slope()

        // Assert
        assertEquals(expected = 1_000, actual = slope.heapKb)
        assertEquals(expected = 2_000, actual = slope.nativeKb)
    }
}
