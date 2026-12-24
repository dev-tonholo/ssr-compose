package dev.tonholo.ssrcompose.producer.internal.switcher

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene

/**
 * Selects the variant [switches] has for each switcher node id, on the scene thread. A node that is gone, or a variant
 * its switcher no longer has, is left alone.
 */
internal fun ScreenScene.selectSwitches(switches: Map<Int, Int>) {
    if (switches.isEmpty()) return
    val found = read { roots -> switchersOf(roots = roots, switches = switches) }
    Snapshot.withMutableSnapshot {
        found.forEach { [switcher, variant] -> switcher.select(variant) }
    }
}

private fun switchersOf(roots: List<SemanticsNode>, switches: Map<Int, Int>): List<Pair<SwitcherSemantics, Int>> {
    val found = mutableListOf<Pair<SwitcherSemantics, Int>>()
    val remaining = ArrayDeque(elements = roots)
    while (remaining.isNotEmpty()) {
        val node = remaining.removeLast()
        remaining.addAll(elements = node.children)
        node.selection(switches = switches)?.let { selection -> found.add(element = selection) }
    }
    return found
}

private fun SemanticsNode.selection(switches: Map<Int, Int>): Pair<SwitcherSemantics, Int>? {
    val variant = switches[id] ?: return null
    return config.getOrNull(SwitcherKey)
        ?.takeIf { switcher -> variant in 0 until switcher.variants }
        ?.let { switcher -> switcher to variant }
}
