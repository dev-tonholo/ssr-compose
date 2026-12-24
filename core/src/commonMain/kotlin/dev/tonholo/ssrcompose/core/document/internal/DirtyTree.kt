package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * The nodes a patch builds again: the changed ones and their parents up to the root. [topDown] has each parent before
 * its children, [levels] says how deep the map of each of them is in a whole `Screen`, and [parentsOfDirty] has each
 * of them with a child among them.
 */
internal class DirtyTree(val topDown: List<Int>, val levels: Map<Int, Int>, val parentsOfDirty: Set<Int>)

internal fun dirtyTree(targets: PatchTargets, parents: Map<Int, Int>, rootId: Int): DirtyTree {
    val dirtyChildren = HashMap<Int, MutableList<Int>>()
    val dirty = HashSet<Int>()
    targets.changedIds().forEach { changed ->
        var id = changed
        while (dirty.add(element = id)) {
            val parent = parents[id] ?: break
            dirtyChildren.getOrPut(key = parent) { mutableListOf() }.add(element = id)
            id = parent
        }
    }
    val levels = HashMap<Int, Int>()
    val topDown = mutableListOf<Int>()
    if (dirty.isNotEmpty()) {
        topDown += rootId
        levels[rootId] = ROOT_LEVEL
    }
    var next = 0
    while (next < topDown.size) {
        val id = topDown[next++]
        val childLevel = levels.getValue(key = id) + childLevelOffset(parent = targets.base(id = id))
        dirtyChildren[id].orEmpty().forEach { child ->
            topDown += child
            levels[child] = childLevel
        }
    }
    return DirtyTree(topDown = topDown, levels = levels, parentsOfDirty = dirtyChildren.keys)
}
