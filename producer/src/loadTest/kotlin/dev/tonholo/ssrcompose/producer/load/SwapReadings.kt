package dev.tonholo.ssrcompose.producer.load

/** Reads the swap this process uses, and remembers what all the readings of a run showed. */
internal class SwapReadings(private val readKb: () -> Long?) {
    /** The worst of the readings so far. */
    var worst = SwapUse.None
        private set

    fun read(): Long? = readKb().also { swappedKb -> worst = maxOf(worst, SwapUse.of(swappedKb = swappedKb)) }
}

/** What the swap readings showed, from the best to the worst. */
internal enum class SwapUse {
    None,
    Unknown,
    Used,
    ;

    companion object {
        fun of(swappedKb: Long?): SwapUse = when {
            swappedKb == null -> Unknown
            swappedKb > 0 -> Used
            else -> None
        }
    }
}
