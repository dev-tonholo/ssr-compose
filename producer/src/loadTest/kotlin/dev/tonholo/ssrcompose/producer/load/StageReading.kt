package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.ProcessMemory
import dev.tonholo.ssrcompose.producer.memory.ScreenCost
import kotlin.time.Duration

/** What was read after one stage, with [sessions] held. */
internal data class StageReading(
    val number: Int,
    val sessions: Int,
    val residentBeforeKb: Long,
    val memory: ProcessMemory,
    val took: Duration,
    val swappedKb: Long?,
    val availableKb: Long?,
    val slope: ScreenCost,
    val inUsePerSessionKb: Long,
    val projection: Projection?,
)

/** Live heap and native memory, without the part of the heap that holds nothing. */
internal val ProcessMemory.inUseKb: Long get() = heapUsedKb + residentKb - heapCommittedKb
