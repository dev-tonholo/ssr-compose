package dev.tonholo.ssrcompose.producer.load

/** A host that answers as each test sets it. It never says what is available or resident. */
internal class FakeHost(
    private val mayOpen: (held: Int) -> Boolean,
    private val swapped: () -> Long?,
    override val heapMaxKb: Long,
) : Host {
    override fun mayOpenAfter(held: Int): Boolean = mayOpen(held)

    override fun availableKb(): Long? = null

    override fun swappedKb(): Long? = swapped()

    override fun residentKb(): Long = 0
}
