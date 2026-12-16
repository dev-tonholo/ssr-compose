package dev.tonholo.ssrcompose.consumer.internal.measure

/**
 * Screen-wide set of component ids whose live measurement differed from the held document.
 * Shared between the shown collector and every pending collector on the main thread.
 */
internal class UnsettledComponents {
    private val ids = HashSet<Int>()

    fun snapshot(): Set<Int> = ids.toSet()

    fun add(id: Int) {
        ids.add(element = id)
    }

    fun remove(id: Int) {
        ids.remove(element = id)
    }

    fun forget(leftIds: Collection<Int>) {
        ids.removeAll(elements = leftIds.toSet())
    }
}
