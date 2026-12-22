package dev.tonholo.ssrcompose.producer.load

private const val PERCENT = 100

/** Asked before each stage, so that the run stops while it can still report. */
internal class StopRule(
    private val stages: MemoryStages,
    private val heapMaxKb: Long,
    private val hasRoom: () -> Boolean,
    private val swappedKb: () -> Long?,
) {
    fun stopBefore(nextStage: Int): StopReason? = when {
        !hasRoom() -> StopReason.MachineMemory
        (swappedKb() ?: 0) > 0 -> StopReason.Swap
        wouldOverfillHeap(nextStage = nextStage) -> StopReason.Heap
        else -> null
    }

    private fun wouldOverfillHeap(nextStage: Int): Boolean {
        val latest = stages.latest ?: return false
        val heapAfterKb = latest.heapUsedKb + nextStage * stages.slope().heapKb
        return heapAfterKb > heapMaxKb * HEAP_FILL_PERCENT / PERCENT
    }
}
