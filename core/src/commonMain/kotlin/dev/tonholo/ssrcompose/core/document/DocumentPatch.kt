package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.internal.requireCut
import dev.tonholo.ssrcompose.core.document.internal.requireListChanges
import dev.tonholo.ssrcompose.core.document.internal.requirePatchEntries
import dev.tonholo.ssrcompose.core.document.internal.requireRun
import kotlinx.serialization.Serializable

/**
 * What changed between two documents. [nodes] are the nodes whose own fields changed, each with every child list
 * empty, and [lists] are the child lists that changed.
 *
 * @throws IllegalArgumentException when two [nodes] have one id, a node has a child, or two [lists] name one child
 * list.
 */
@InternalSsrComposeApi
@Serializable
public data class DocumentPatch(
    val nodes: List<DocumentNode> = emptyList(),
    val lists: List<ChildListPatch> = emptyList(),
) {
    init {
        requirePatchEntries(patch = this)
    }
}

/**
 * The changes to one child list of the node [parent]: its children, or the [slot] of a component, or the [variant] of
 * a switcher.
 *
 * @throws IllegalArgumentException when both [slot] and [variant] are given, there is no splice and no run of
 * [places], or a splice or a run starts before the end of the one before it.
 */
@InternalSsrComposeApi
@Serializable
public data class ChildListPatch(
    val parent: Int,
    val slot: String? = null,
    val variant: Int? = null,
    val splices: List<Splice> = emptyList(),
    val places: List<Places> = emptyList(),
) {
    init {
        requireListChanges(entry = this)
    }
}

/**
 * Takes [remove] nodes out of the list of the base, starting at [at], and puts [insert] there.
 *
 * @throws IllegalArgumentException when [at] or [remove] is negative, or nothing is removed or inserted.
 */
@InternalSsrComposeApi
@Serializable
public data class Splice(val at: Int, val remove: Int = 0, val insert: List<DocumentNode> = emptyList()) {
    init {
        requireCut(splice = this)
    }
}

/**
 * New positions for the children from [from] on, counted in the new list: one number of [x], [y] or both per child.
 * An absent axis stays.
 *
 * @throws IllegalArgumentException when [from] is negative, both axes are absent, an axis is empty, the two differ in
 * length, or a number is not a position a node can have.
 */
@InternalSsrComposeApi
@Serializable
public data class Places(val from: Int, val x: List<Float>? = null, val y: List<Float>? = null) {
    init {
        requireRun(run = this)
    }
}
