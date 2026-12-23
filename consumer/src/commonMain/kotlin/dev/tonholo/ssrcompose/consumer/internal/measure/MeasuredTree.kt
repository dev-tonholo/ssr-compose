package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.internal.document.BoundComponent
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnNode
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.internal.document.SlotHost
import dev.tonholo.ssrcompose.consumer.internal.document.SlotSpaceReporter
import dev.tonholo.ssrcompose.consumer.internal.document.appFonts
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.core.document.DocumentNode

/** Bindings and fonts used to render app components. */
internal class AppComponents(val bindings: ComponentBindings, val fonts: DocumentFonts) {
    /** The same bindings, with text drawn in the families of [documentFonts] too, when it has any. */
    fun drawnWith(documentFonts: AppFonts?): AppComponents = when (documentFonts) {
        null -> this
        else -> AppComponents(bindings = bindings, fonts = appFonts(bundled = fonts, families = documentFonts.families))
    }
}

/** The [components] that one tree draws its document with, the same ones for as long as its [fonts] are. */
@Composable
internal fun rememberDocumentComponents(components: AppComponents, fonts: AppFonts?): AppComponents =
    remember(components, fonts) { components.drawnWith(documentFonts = fonts) }

/** Draws the app components of one document tree, those in slots too, and measures them into [sizes]. */
internal class MeasuredTree(
    private val components: AppComponents,
    private val problems: PlacedProblems,
    private val sizes: MeasuredSizes,
    private val owns: (Int) -> Boolean,
) : SlotHost, SlotSpaceReporter by sizes {
    @Composable
    fun Component(node: DocumentNode.Component, modifier: Modifier = Modifier) {
        val reporter = remember(problems, node.id) { problems.reporterFor(id = node.id) }
        MeasuredComponent(node = node, sizes = sizes, modifier = modifier) {
            BoundComponent(node = node, bindings = components.bindings, reporter = reporter, host = this)
        }
    }

    override fun slotLocalsChanged(copy: SlotCopy, context: CompositionLocalContext) {
        sizes.slotLocals.record(copy = copy, context = context)
    }

    @Composable
    override fun SlotNode(node: DocumentNode) {
        DrawnNode(
            node = node,
            fonts = components.fonts,
            component = { nested -> if (owns(nested.id)) Component(node = nested) },
        )
    }
}

@Composable
internal fun rememberMeasuredTree(
    components: AppComponents,
    problems: PlacedProblems,
    sizes: MeasuredSizes,
    owns: (Int) -> Boolean = { true },
): MeasuredTree = remember(components, problems, sizes, owns) {
    MeasuredTree(components = components, problems = problems, sizes = sizes, owns = owns)
}
