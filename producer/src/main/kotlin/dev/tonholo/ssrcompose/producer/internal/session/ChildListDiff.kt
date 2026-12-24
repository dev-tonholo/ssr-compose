package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Places
import dev.tonholo.ssrcompose.core.document.Splice

/** One child list of a node: its children, or the [slot] of a component, or the [variant] of a switcher. */
internal data class ChildList(val nodes: List<DocumentNode>, val slot: String? = null, val variant: Int? = null)

/** A child that stays in its list, at [position] in the new one. */
internal data class ChildPair(val old: DocumentNode, val new: DocumentNode, val position: Int)

/** The children that stay, in order, and the pieces cut out and put in around them. */
internal data class ListPairing(val kept: List<ChildPair>, val splices: List<Splice>)

internal fun DocumentNode.childLists(): List<ChildList> = when (this) {
    is DocumentNode.Box -> listOf(ChildList(nodes = children))
    is DocumentNode.Scroll -> listOf(ChildList(nodes = children))
    is DocumentNode.Switcher -> variants.mapIndexed { index, nodes -> ChildList(nodes = nodes, variant = index) }
    is DocumentNode.Component -> slots.map { [name, slot] -> ChildList(nodes = slot.nodes, slot = name) }
    is DocumentNode.Text -> emptyList()
}

/** The nodes of one child list, empty for a slot or a variant this node does not have. */
internal fun DocumentNode.childrenIn(slot: String?, variant: Int?): List<DocumentNode> = when (this) {
    is DocumentNode.Box -> children
    is DocumentNode.Scroll -> children
    is DocumentNode.Switcher -> variant?.let(variants::getOrNull).orEmpty()
    is DocumentNode.Component -> slot?.let(slots::get)?.nodes.orEmpty()
    is DocumentNode.Text -> emptyList()
}

/**
 * Pairs the common start and the common end of the two lists, and in the middle the longest run of children that is in
 * the same order in both.
 */
internal fun pairingOf(old: List<DocumentNode>, new: List<DocumentNode>): ListPairing {
    val shortest = minOf(a = old.size, b = new.size)
    var start = 0
    while (start < shortest && matches(old = old[start], new = new[start])) start++
    var end = 0
    while (end < shortest - start && matches(old = old[old.lastIndex - end], new = new[new.lastIndex - end])) end++
    val middleStart = Match(oldAt = start, newAt = start)
    val middleEnd = Match(oldAt = old.size - end, newAt = new.size - end)
    val matches = middleMatches(old = old, new = new, start = middleStart, end = middleEnd)
    val middle = longestRising(matches = matches)
    val head = List(size = start) { Match(oldAt = it, newAt = it) }
    val tail = List(size = end) { Match(oldAt = middleEnd.oldAt + it, newAt = middleEnd.newAt + it) }
    return ListPairing(
        kept = (head + middle + tail).map { ChildPair(old = old[it.oldAt], new = new[it.newAt], position = it.newAt) },
        splices = splicesBetween(kept = middle, start = middleStart, end = middleEnd, new = new),
    )
}

/** Runs of children next to each other that only moved. An axis that no child of a run changes is absent. */
internal fun placesOf(moved: List<ChildPair>): List<Places> {
    val runs = mutableListOf<MutableList<ChildPair>>()
    moved.forEach { pair ->
        val run = runs.lastOrNull()?.takeIf { it.last().position + 1 == pair.position }
        if (run == null) runs.add(element = mutableListOf(pair)) else run.add(element = pair)
    }
    return runs.map { run ->
        Places(
            from = run.first().position,
            x = if (run.any { !it.new.x.equals(other = it.old.x) }) run.map { it.new.x } else null,
            y = if (run.any { !it.new.y.equals(other = it.old.y) }) run.map { it.new.y } else null,
        )
    }
}

private fun matches(old: DocumentNode, new: DocumentNode): Boolean =
    old.id == new.id && old.javaClass == new.javaClass

private data class Match(val oldAt: Int, val newAt: Int)

private fun middleMatches(
    old: List<DocumentNode>,
    new: List<DocumentNode>,
    start: Match,
    end: Match,
): List<Match> {
    val newPositions = (start.newAt until end.newAt).associateBy { new[it].id }
    return (start.oldAt until end.oldAt).mapNotNull { oldAt ->
        val node = old[oldAt]
        val newAt = newPositions[node.id]?.takeIf { matches(old = node, new = new[it]) }
        newAt?.let { Match(oldAt = oldAt, newAt = it) }
    }
}

/** The longest increasing subsequence of the new positions, in k log k for k matches. */
private fun longestRising(matches: List<Match>): List<Match> {
    val lastOfLength = mutableListOf<Int>()
    val previous = IntArray(size = matches.size)
    matches.forEachIndexed { index, match ->
        val length = -lastOfLength.binarySearchBy(key = match.newAt) { matches[it].newAt } - 1
        previous[index] = lastOfLength.getOrElse(index = length - 1) { -1 }
        if (length == lastOfLength.size) lastOfLength.add(element = index) else lastOfLength[length] = index
    }
    return generateSequence(seed = lastOfLength.lastOrNull()) { previous[it].takeIf { at -> at >= 0 } }
        .map(matches::get)
        .toList()
        .asReversed()
}

private fun splicesBetween(kept: List<Match>, start: Match, end: Match, new: List<DocumentNode>): List<Splice> {
    var next = start
    return (kept + end).mapNotNull { match ->
        val at = next.oldAt
        val remove = match.oldAt - at
        val insert = new.subList(fromIndex = next.newAt, toIndex = match.newAt).toList()
        next = Match(oldAt = match.oldAt + 1, newAt = match.newAt + 1)
        if (remove == 0 && insert.isEmpty()) null else Splice(at = at, remove = remove, insert = insert)
    }
}
