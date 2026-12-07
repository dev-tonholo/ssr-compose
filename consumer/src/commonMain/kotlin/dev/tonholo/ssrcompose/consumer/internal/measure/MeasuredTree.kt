package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.remember
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.internal.document.BoundComponent
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnNode
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.internal.document.SlotHost
import dev.tonholo.ssrcompose.consumer.internal.document.SlotSpaceReporter
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.core.document.DocumentNode

/** Draws the app components of one document tree, those in slots too, and measures them into [sizes]. */
internal class MeasuredTree(
    private val bindings: ComponentBindings,
    private val problems: PlacedProblems,
    private val sizes: MeasuredSizes,
    private val fonts: DocumentFonts,
) : SlotHost, SlotSpaceReporter by sizes {
    @Composable
    fun Component(node: DocumentNode.Component) {
        val reporter = remember(problems, node.id) { problems.reporterFor(id = node.id) }
        MeasuredComponent(node = node, sizes = sizes) {
            BoundComponent(node = node, bindings = bindings, reporter = reporter, host = this)
        }
    }

    override fun slotLocalsChanged(copy: SlotCopy, context: CompositionLocalContext) {
        sizes.slotLocals.record(copy = copy, context = context)
    }

    @Composable
    override fun SlotNode(node: DocumentNode) {
        DrawnNode(node = node, fonts = fonts, component = { nested -> Component(node = nested) })
    }
}

@Composable
internal fun rememberMeasuredTree(
    bindings: ComponentBindings,
    problems: PlacedProblems,
    sizes: MeasuredSizes,
    fonts: DocumentFonts,
): MeasuredTree = remember(bindings, problems, sizes, fonts) {
    MeasuredTree(bindings = bindings, problems = problems, sizes = sizes, fonts = fonts)
}
