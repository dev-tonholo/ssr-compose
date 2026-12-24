package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.Places
import dev.tonholo.ssrcompose.core.document.Splice

internal fun requirePatchEntries(patch: DocumentPatch) {
    val ids = HashSet<Int>()
    patch.nodes.forEach { node ->
        require(ids.add(element = node.id)) { "The patch has two entries for the node ${node.id}" }
        node.forEachChild { _ -> requireNoChild(parent = node) }
    }
    val lists = HashMap<Int, HashSet<ChildListKey>>()
    patch.lists.forEach { entry ->
        val ofParent = lists.getOrPut(key = entry.parent) { HashSet() }
        require(ofParent.add(element = ChildListKey(slot = entry.slot, variant = entry.variant))) {
            "The patch has two entries for one child list of the node ${entry.parent}"
        }
    }
}

private fun requireNoChild(parent: DocumentNode): Nothing =
    throw IllegalArgumentException("The node ${parent.id} of a patch has children")

internal fun requireListChanges(entry: ChildListPatch) {
    require(entry.slot == null || entry.variant == null) { "A child list is a slot or a variant, not both" }
    require(entry.splices.isNotEmpty() || entry.places.isNotEmpty()) { "A child list entry changes nothing" }
    var end = 0L
    entry.splices.forEach { splice ->
        require(splice.at >= end) { "The splice at ${splice.at} starts before the end of the one before it" }
        end = splice.at.toLong() + splice.remove
    }
    var runEnd = 0L
    entry.places.forEach { run ->
        require(run.from >= runEnd) { "The run at ${run.from} starts before the end of the one before it" }
        runEnd = run.from.toLong() + run.count
    }
}

/** How many children a run gives a position. */
internal val Places.count: Int get() = (x ?: y).orEmpty().size

internal fun requireCut(splice: Splice) {
    require(splice.at >= 0) { "A splice starts at a position that is not negative, was ${splice.at}" }
    require(splice.remove >= 0) { "A splice removes a count that is not negative, was ${splice.remove}" }
    require(splice.remove > 0 || splice.insert.isNotEmpty()) { "A splice removes or inserts something" }
}

internal fun requireRun(run: Places) {
    require(run.from >= 0) { "A run starts at a position that is not negative, was ${run.from}" }
    require(run.x != null || run.y != null) { "A run gives x, y or both" }
    require(run.x?.isEmpty() != true && run.y?.isEmpty() != true) { "A run has at least one number" }
    require(run.x == null || run.y == null || run.x.size == run.y.size) { "The x and y of a run differ in length" }
    run.x?.forEach { number -> requirePosition(value = number, what = "x") }
    run.y?.forEach { number -> requirePosition(value = number, what = "y") }
}
