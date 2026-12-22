package dev.tonholo.ssrcompose.producer.load

/** Why the ramp opens no more sessions. */
internal enum class StopReason(val label: String) {
    MachineMemory(label = "the memory of the machine"),
    Swap(label = "swap"),
    Heap(label = "heap"),
}
