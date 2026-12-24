package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.math.max
import kotlin.math.min

private const val TOUCH_SLACK_DP = 0.01f

/** The switchers of a document and their ways up to its root, in numbers only, so it holds no node. */
internal class SwitcherDescription private constructor(
    /** The ids of the switchers at every depth, also inside variants that are not selected. */
    val switcherIds: Set<Int>,
    private val waysById: Map<Int, List<SwitcherWay>>,
) {
    /** The ids of the nodes that some choice of variants can raise. */
    val raisableIds: Set<Int> get() = waysById.keys

    /** Whether the node [id] is raised while each switcher shows the variant [shown] answers for it. */
    fun raises(id: Int, shown: (SwitcherKey) -> Int): Boolean =
        waysById[id].orEmpty().any { way -> way.raises(target = id, shown = shown) }

    /** How many siblings come after the node [id], or 0 when no choice of variants can raise it. */
    fun laterSiblingsOf(id: Int): Int = waysById[id]?.firstOrNull()?.laterSiblingsOf(target = id) ?: 0

    companion object {
        fun of(root: DocumentNode): SwitcherDescription {
            val walk = SwitcherWalk(root = root)
            return SwitcherDescription(switcherIds = walk.switcherIds, waysById = walk.waysById)
        }
    }
}

/** What picks the variant that the switcher [id] shows. */
internal data class SwitcherKey(val id: Int, val selected: Int, val variantCount: Int)

/** Where a node is, from the corner of its parent. */
private class Area(val x: Float, val y: Float, val width: Float, val height: Float)

private class ShownIn(val switcher: SwitcherKey, val variant: Int)

/** A node on the way to the root. [later] holds the areas of the siblings after it, and the root has no [parent]. */
private class Step(
    val id: Int,
    val area: Area,
    val later: List<Area>,
    val parent: Step?,
    val clips: Boolean,
    val shownIn: ShownIn?,
) {
    /** Whether [inner] lies inside this node, when [inner] is moved by [dx] and [dy] from the corner of this node. */
    fun holds(inner: Area, dx: Float, dy: Float): Boolean = holds(
        left = inner.x + dx,
        top = inner.y + dy,
        right = inner.x + dx + inner.width,
        bottom = inner.y + dy + inner.height,
    )

    /** Whether [areas], moved as in [holds], go on to the parent: out of this node, and neither clipped nor done. */
    fun isPassedBy(areas: List<Area>, dx: Float, dy: Float): Boolean =
        parent != null && !clips && !areas.all { holds(inner = it, dx = dx, dy = dy) }

    /** Whether [inner], moved as in [holds], covers a part of a later sibling that is outside this node. */
    fun meetsLater(inner: Area, dx: Float, dy: Float): Boolean = later.any { sibling ->
        val left = max(inner.x + dx, sibling.x - area.x)
        val top = max(inner.y + dy, sibling.y - area.y)
        val right = min(inner.x + dx + inner.width, sibling.x - area.x + sibling.width)
        val bottom = min(inner.y + dy + inner.height, sibling.y - area.y + sibling.height)
        right - left > TOUCH_SLACK_DP && bottom - top > TOUCH_SLACK_DP &&
            !holds(left = left, top = top, right = right, bottom = bottom)
    }

    private fun holds(left: Float, top: Float, right: Float, bottom: Float): Boolean =
        left >= -TOUCH_SLACK_DP && top >= -TOUCH_SLACK_DP &&
            right <= area.width + TOUCH_SLACK_DP && bottom <= area.height + TOUCH_SLACK_DP
}

private class SwitcherWay(val key: SwitcherKey, val variants: List<List<Area>>, val step: Step) {
    val passesItsBox: Boolean get() = variants.any { areas -> areas.any { !step.holds(inner = it, dx = 0f, dy = 0f) } }

    /** The steps from the switcher up to the last one below the root or a scroll. */
    fun raisableSteps(): Sequence<Step> =
        generateSequence(seed = step) { it.parent }.takeWhile { it.parent != null && !it.clips }

    fun laterSiblingsOf(target: Int): Int = raisableSteps().first { it.id == target }.later.size

    fun raises(target: Int, shown: (SwitcherKey) -> Int): Boolean =
        isShown(shown = shown) && meetsLaterAt(target = target, areas = variants[shown(key)])

    private fun meetsLaterAt(target: Int, areas: List<Area>): Boolean {
        var current: Step? = step
        var dx = 0f
        var dy = 0f
        while (current != null && current.id != target && current.isPassedBy(areas = areas, dx = dx, dy = dy)) {
            dx += current.area.x
            dy += current.area.y
            current = current.parent
        }
        return current != null && current.id == target && current.isPassedBy(areas = areas, dx = dx, dy = dy) &&
            areas.any { current.meetsLater(inner = it, dx = dx, dy = dy) }
    }

    private fun isShown(shown: (SwitcherKey) -> Int): Boolean = generateSequence(seed = step) { it.parent }
        .all { current -> current.shownIn?.let { shown(it.switcher) == it.variant } ?: true }
}

private class PendingStep(val node: DocumentNode, val step: Step)

private class SwitcherWalk(root: DocumentNode) {
    val switcherIds = HashSet<Int>()
    val waysById = HashMap<Int, MutableList<SwitcherWay>>()
    private val pending = ArrayDeque<PendingStep>()

    init {
        val step = Step(
            id = root.id,
            area = areaOf(root),
            later = emptyList(),
            parent = null,
            clips = false,
            shownIn = null,
        )
        pending.addLast(element = PendingStep(node = root, step = step))
        while (pending.isNotEmpty()) {
            visit(next = pending.removeLast())
        }
    }

    private fun visit(next: PendingStep) {
        when (val node = next.node) {
            is DocumentNode.Text -> Unit
            is DocumentNode.Box -> enter(nodes = node.children, parent = next.step)
            is DocumentNode.Scroll -> enter(nodes = node.children, parent = next.step)
            is DocumentNode.Component -> node.slots.values.forEach { enter(nodes = it.nodes, parent = next.step) }
            is DocumentNode.Switcher -> visitSwitcher(node = node, step = next.step)
        }
    }

    private fun visitSwitcher(node: DocumentNode.Switcher, step: Step) {
        val key = SwitcherKey(id = node.id, selected = node.selected, variantCount = node.variants.size)
        switcherIds.add(element = node.id)
        val variants = node.variants.mapIndexed { index, nodes ->
            enter(nodes = nodes, parent = step, shownIn = ShownIn(switcher = key, variant = index))
        }
        record(way = SwitcherWay(key = key, variants = variants, step = step))
    }

    private fun record(way: SwitcherWay) {
        if (!way.passesItsBox) return
        way.raisableSteps()
            .filter { it.later.isNotEmpty() }
            .forEach { waysById.getOrPut(key = it.id) { ArrayList() }.add(element = way) }
    }

    private fun enter(nodes: List<DocumentNode>, parent: Step, shownIn: ShownIn? = null): List<Area> {
        val areas = nodes.map(::areaOf)
        nodes.forEachIndexed { index, node ->
            val step = Step(
                id = node.id,
                area = areas[index],
                later = areas.subList(fromIndex = index + 1, toIndex = areas.size),
                parent = parent,
                clips = node is DocumentNode.Scroll,
                shownIn = shownIn,
            )
            pending.addLast(element = PendingStep(node = node, step = step))
        }
        return areas
    }
}

private fun areaOf(node: DocumentNode): Area = Area(x = node.x, y = node.y, width = node.width, height = node.height)
