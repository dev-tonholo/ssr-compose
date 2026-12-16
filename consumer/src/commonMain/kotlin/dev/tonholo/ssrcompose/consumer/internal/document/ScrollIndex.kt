package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * Where each child of one [DocumentNode.Scroll] starts and ends along the scroll axis, in dp, in document order.
 * The reconciler builds it off the main thread, so that placing the children near the viewport finds them by
 * position and never visits all of them.
 *
 * @property ordered whether the starts and the ends never go down, so that [firstEndingAfter] can search them.
 */
internal class ScrollIndex private constructor(
    private val starts: FloatArray,
    private val ends: FloatArray,
    val ordered: Boolean,
) {
    val size: Int get() = starts.size

    fun startOf(child: Int): Float = starts[child]

    fun endOf(child: Int): Float = ends[child]

    /** The first child that ends after [position], or [size] when none does. Only meaningful when [ordered]. */
    fun firstEndingAfter(position: Float): Int {
        var low = 0
        var high = ends.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (ends[middle] > position) high = middle else low = middle + 1
        }
        return low
    }

    companion object {
        fun of(scroll: DocumentNode.Scroll): ScrollIndex {
            val children = scroll.children
            val horizontal = scroll.orientation == DocumentNode.Scroll.Orientation.Horizontal
            val starts = FloatArray(size = children.size)
            val ends = FloatArray(size = children.size)
            var ordered = true
            for (position in children.indices) {
                val child = children[position]
                starts[position] = if (horizontal) child.x else child.y
                ends[position] = starts[position] + if (horizontal) child.width else child.height
                if (position > 0 && (starts[position] < starts[position - 1] || ends[position] < ends[position - 1])) {
                    ordered = false
                }
            }
            return ScrollIndex(starts = starts, ends = ends, ordered = ordered)
        }
    }
}
