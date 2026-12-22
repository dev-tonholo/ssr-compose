package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StopRuleTest {
    @Test
    fun `given a heap the next stage would overfill, when asked, then the ramp stops for the heap`() {
        // Arrange
        val stages = stagesReading(memory(heapUsedKb = 100_000), memory(heapUsedKb = 200_000))
        stages.readBase()
        stages.readStage(sessions = 100)
        val swap = SwapReadings(readKb = { 0 })
        val rule = StopRule(stages = stages, heapMaxKb = 300_000, hasRoom = { true }, swap = swap)

        // Act
        val reason = rule.stopBefore(nextStage = 100)

        // Assert
        assertEquals(expected = StopReason.Heap, actual = reason)
    }

    @Test
    fun `given a base that fills the heap and no stage, when asked, then the ramp stops for the heap`() {
        // Arrange
        val stages = stagesReading(memory(heapUsedKb = 260_000))
        stages.readBase()
        val swap = SwapReadings(readKb = { 0 })
        val rule = StopRule(stages = stages, heapMaxKb = 300_000, hasRoom = { true }, swap = swap)

        // Act
        val reason = rule.stopBefore(nextStage = 100)

        // Assert
        assertEquals(expected = StopReason.Heap, actual = reason)
    }

    @Test
    fun `given a base with room on the heap and no stage, when asked, then the ramp goes on`() {
        // Arrange
        val stages = stagesReading(memory(heapUsedKb = 100_000))
        stages.readBase()
        val swap = SwapReadings(readKb = { 0 })
        val rule = StopRule(stages = stages, heapMaxKb = 300_000, hasRoom = { true }, swap = swap)

        // Act
        val reason = rule.stopBefore(nextStage = 100)

        // Assert
        assertNull(actual = reason)
    }

    @Test
    fun `given a heap past its share that shrank since the first stage, when asked, then the ramp stops for it`() {
        // Arrange
        val stages = stagesReading(
            memory(heapUsedKb = 100_000),
            memory(heapUsedKb = 280_000),
            memory(heapUsedKb = 260_000),
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)
        val swap = SwapReadings(readKb = { 0 })
        val rule = StopRule(stages = stages, heapMaxKb = 300_000, hasRoom = { true }, swap = swap)

        // Act
        val reason = rule.stopBefore(nextStage = 100)

        // Assert
        assertEquals(expected = StopReason.Heap, actual = reason)
    }
}
