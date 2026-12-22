package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
        val expected = Projection(sessionsFit = 941, heapSessions = 941, heapMb = 1_034)
        assertEquals(expected = expected, actual = projection)
    }

    @Test
    fun `given measured stages, when projected, then the suggested run fits beside the reserve`() {
        // Arrange
        val stages = stagesReading(
            memory(heapUsedKb = 100_000, residentKb = 1_248_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 185_000, residentKb = 1_348_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 270_000, residentKb = 1_448_576, heapCommittedKb = 1_048_576),
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)
        val hostKbLessReserve = 1_451_424L + 1_248_576L - 500_000L
        val heapRoundingUpToOneMbKb = 1_024L
        val baseNativeKb = 200_000L
        val nativeKbPerSession = 1_000L

        // Act
        val projection = assertNotNull(stages.projection(hostAvailableKb = 1_451_424, reserveKb = 500_000))

        // Assert
        val runKb = projection.heapMb * 1_024 + baseNativeKb + projection.heapSessions * nativeKbPerSession
        val limitKb = hostKbLessReserve + heapRoundingUpToOneMbKb
        assertTrue(actual = runKb <= limitKb, message = "The run takes $runKb KB of $limitKb KB")
    }

    @Test
    fun `given a one-off cost in the first stage, when projected, then the run has room for it`() {
        // Arrange
        val stages = stagesReading(
            memory(heapUsedKb = 100_000, residentKb = 1_248_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 287_000, residentKb = 1_398_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 372_000, residentKb = 1_498_576, heapCommittedKb = 1_048_576),
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)

        // Act
        val projection = stages.projection(hostAvailableKb = 1_451_424, reserveKb = 500_000)

        // Assert
        val expected = Projection(sessionsFit = 855, heapSessions = 855, heapMb = 1_068)
        assertEquals(expected = expected, actual = projection)
    }

    @Test
    fun `given a heap that shrank between stages, when projected, then there is no projection`() {
        // Arrange
        val stages = stagesReading(
            memory(heapUsedKb = 100_000, residentKb = 1_248_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 280_000, residentKb = 1_348_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 260_000, residentKb = 1_448_576, heapCommittedKb = 1_048_576),
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)

        // Act
        val projection = stages.projection(hostAvailableKb = 1_451_424, reserveKb = 500_000)

        // Assert
        assertNull(actual = projection)
    }

    @Test
    fun `given a heap that was smaller at the first stage, when projected, then there is no projection`() {
        // Arrange
        val stages = stagesReading(
            memory(heapUsedKb = 100_000, residentKb = 1_248_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 185_000, residentKb = 1_148_576, heapCommittedKb = 848_576),
            memory(heapUsedKb = 270_000, residentKb = 1_448_576, heapCommittedKb = 1_048_576),
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)

        // Act
        val projection = stages.projection(hostAvailableKb = 1_451_424, reserveKb = 500_000)

        // Assert
        assertNull(actual = projection)
    }

    @Test
    fun `given a heap that was not touched up front, when projected, then there is no projection`() {
        // Arrange
        val stages = stagesReading(
            memory(heapUsedKb = 100_000, residentKb = 1_248_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 185_000, residentKb = 1_348_576, heapCommittedKb = 1_048_576),
            memory(heapUsedKb = 270_000, residentKb = 1_448_576, heapCommittedKb = 1_048_576),
            isHeapTouched = false,
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)

        // Act
        val projection = stages.projection(hostAvailableKb = 1_451_424, reserveKb = 500_000)

        // Assert
        assertNull(actual = projection)
    }
}
