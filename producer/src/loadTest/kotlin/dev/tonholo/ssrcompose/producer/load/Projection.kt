package dev.tonholo.ssrcompose.producer.load

/** How many sessions the machine can hold and the heap the next run needs for them. It is not measured. */
internal data class Projection(val sessionsFit: Long, val heapSessions: Long, val heapMb: Long)
