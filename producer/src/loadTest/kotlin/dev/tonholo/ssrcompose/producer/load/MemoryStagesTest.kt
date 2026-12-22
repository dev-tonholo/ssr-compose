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

    @Test
    fun `given measured stages, when projected, then the sessions fit beside the reserve and a fuller heap`() {
        // Arrange
        val stages = stagesReading(
            memory(heapUsedKb = 100_000, residentKb = 1_248_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 185_000, residentKb = 1_348_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 270_000, residentKb = 1_448_576, heapCommittedKb = 1_048_576),
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)

        // Act
        val projection = stages.projection(hostAvailableKb = 1_451_424, reserveKb = 500_000)

        // Assert
        val expected = Projection(sessionsFit = 1_000, heapSessions = 1_000, heapMb = 1_092)
        assertEquals(expected = expected, actual = projection)
    }
}
