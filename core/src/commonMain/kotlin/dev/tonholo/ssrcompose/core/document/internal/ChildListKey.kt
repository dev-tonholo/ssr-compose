package dev.tonholo.ssrcompose.core.document.internal

/**
 * Which child list of a node: its children when both are null, else a slot or a variant.
 *
 * A sender chooses slot names and variants, so it can give many keys one hash. The order lets a hash map search those
 * keys as a tree in place of one after the other.
 */
internal data class ChildListKey(val slot: String? = null, val variant: Int? = null) : Comparable<ChildListKey> {
    override fun compareTo(other: ChildListKey): Int = compareValuesBy(a = this, b = other, { it.slot }, { it.variant })
}
