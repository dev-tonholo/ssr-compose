package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * The reconciled [nodes] of one list, which differ from the list [previous] at the [changed] positions only.
 * It recognises [previous] by an identity object, so it keeps no older list in memory.
 */
internal class ReconciledNodes(
    private val nodes: List<DocumentNode>,
    previous: List<DocumentNode>,
    private val changed: IntArray,
) : AbstractList<DocumentNode>(),
    RandomAccess {
    private val identity = Any()
    private val previousIdentity: Any? = (previous as? ReconciledNodes)?.identity

    override val size: Int get() = nodes.size

    override fun get(index: Int): DocumentNode = nodes[index]

    /** The positions that changed since [list], or null when this list was not made from it. */
    fun changesSince(list: List<DocumentNode>): IntArray? =
        changed.takeIf { list is ReconciledNodes && list.identity === previousIdentity }
}
