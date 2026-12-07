package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.AbstractApplier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize

/** Runs Compose's installed measure and placement policies without an Android owner. */
internal class FakeLayoutApplier : AbstractApplier<Any>(root = Any()) {
    private val children = mutableMapOf<Any, MutableList<Any>>()
    private val scope = FakeMeasureScope(density = 1f)

    override fun insertTopDown(index: Int, instance: Any) = Unit

    override fun insertBottomUp(index: Int, instance: Any) {
        children.getOrPut(key = current) { mutableListOf() }.add(index = index, element = instance)
    }

    override fun remove(index: Int, count: Int) {
        repeat(times = count) { forget(node = children.getValue(key = current).removeAt(index = index)) }
    }

    override fun move(from: Int, to: Int, count: Int) {
        val siblings = children.getValue(key = current)
        val moved = siblings.subList(fromIndex = from, toIndex = from + count).toList()
        siblings.subList(fromIndex = from, toIndex = from + count).clear()
        siblings.addAll(index = if (from < to) to - count else to, elements = moved)
    }

    override fun onClear() = children.clear()

    fun measureAndPlace() {
        children[root].orEmpty().forEach { node ->
            val measured = measure(node = node, bounds = Constraints())
            measured.placeChildren()
        }
    }

    private fun forget(node: Any) {
        children.remove(key = node)?.forEach { child -> forget(node = child) }
    }

    private fun measure(node: Any, bounds: Constraints) =
        with(node.javaClass.getMethod("getMeasurePolicy").invoke(node) as MeasurePolicy) {
            scope.measure(measurables = children[node].orEmpty().map(transform = ::measurable), constraints = bounds)
        }

    private fun measurable(node: Any): Measurable = object : Measurable by FakeMeasurable(sizeFor = { IntSize.Zero }) {
        override fun measure(constraints: Constraints): Placeable {
            val measured = measure(node = node, bounds = constraints)
            return FakePlaceable(width = measured.width, height = measured.height, onPlaced = measured::placeChildren)
        }
    }
}
