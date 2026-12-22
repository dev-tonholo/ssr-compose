package dev.tonholo.ssrcompose.producer.load

/** What a run asks of the machine it is on. */
internal interface Host {
    val heapMaxKb: Long

    /** Whether the machine has room for one more session beside the [held] ones. */
    fun mayOpenAfter(held: Int): Boolean

    fun availableKb(): Long?

    fun swappedKb(): Long?

    fun residentKb(): Long

    /** The load average of the machine, below 0 where it cannot be read. */
    fun loadAverage(): Double
}
