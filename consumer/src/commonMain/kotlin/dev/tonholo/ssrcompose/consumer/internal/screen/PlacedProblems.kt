package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.mutableStateMapOf
import dev.tonholo.ssrcompose.consumer.internal.document.depthFirst
import dev.tonholo.ssrcompose.consumer.internal.document.toComponentCall
import dev.tonholo.ssrcompose.consumer.internal.read.ComponentCall
import dev.tonholo.ssrcompose.consumer.internal.read.PlacedProblemReporter
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/**
 * The app components of a shown screen that could not be drawn, by node id.
 * A report is a snapshot write made during composition. The runtime applies it with that composition, also when the
 * composition then throws, so a read that reports just before it throws is still seen.
 */
internal class PlacedProblems {
    private val failed = mutableStateMapOf<Int, ComponentCall>()

    /**
     * The name of the first component of [document], in the order it is drawn, with a problem, or null when all of
     * them can be drawn.
     */
    fun firstComponent(document: ScreenDocument): String? {
        if (failed.isEmpty()) return null
        return document.root.depthFirst { node -> node.drawnChildrenWithSlots }
            .filterIsInstance<DocumentNode.Component>()
            .firstOrNull { node -> failed[node.id] == node.toComponentCall() }
            ?.name
    }

    fun reporterFor(id: Int) = PlacedProblemReporter { call -> failed[id] = call }
}

internal val DocumentNode.drawnChildren: List<DocumentNode>
    get() = when (this) {
        is DocumentNode.Box -> children
        is DocumentNode.Scroll -> children
        is DocumentNode.Switcher -> variants[selected]
        is DocumentNode.Text, is DocumentNode.Component -> emptyList()
    }

internal val DocumentNode.drawnChildrenWithSlots: List<DocumentNode>
    get() = drawnChildren + (this as? DocumentNode.Component)?.slots?.values?.flatMap { slot -> slot.nodes }.orEmpty()
