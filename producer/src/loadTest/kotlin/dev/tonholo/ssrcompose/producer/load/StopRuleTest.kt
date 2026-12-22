package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertEquals

class StopRuleTest {
    @Test
    fun `given a heap the next stage would overfill, when asked, then the ramp stops for the heap`() {
        // Arrange
        val stages = stagesReading(memory(heapUsedKb = 100_000), memory(heapUsedKb = 200_000))
        stages.readBase()
        stages.readStage(sessions = 100)
        val rule = StopRule(stages = stages, heapMaxKb = 300_000, hasRoom = { true }, swappedKb = { 0 })

        // Act
        val reason = rule.stopBefore(nextStage = 100)

        // Assert
        assertEquals(expected = StopReason.Heap, actual = reason)
    }
}
