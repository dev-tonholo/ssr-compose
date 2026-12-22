package dev.tonholo.ssrcompose.producer.load

private const val PERCENT = 100

/** Asked before each stage, so that the run stops while it can still report. */
internal class StopRule(
    private val stages: MemoryStages,
    private val heapMaxKb: Long,
    private val hasRoom: () -> Boolean,
    private val swap: SwapReadings,
) {
    fun stopBefore(nextStage: Int): StopReason? = when {
        !hasRoom() -> StopReason.MachineMemory
        hasUsedSwap() -> StopReason.Swap
        wouldOverfillHeap(nextStage = nextStage) -> StopReason.Heap
        else -> null
    }

    private fun hasUsedSwap(): Boolean {
        swap.read()
        return swap.worst == SwapUse.Used
    }

    private fun wouldOverfillHeap(nextStage: Int): Boolean {
        val current = stages.latest ?: stages.base ?: return false
        val sessionHeapKb = if (stages.count == 0) 0L else stages.slope().heapKb.coerceAtLeast(minimumValue = 0)
        return current.heapUsedKb + nextStage * sessionHeapKb > heapMaxKb * HEAP_FILL_PERCENT / PERCENT
    }
}
