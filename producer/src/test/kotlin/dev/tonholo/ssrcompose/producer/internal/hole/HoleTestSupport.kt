package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion

internal const val HOLE_NAME = "TestCard"
internal val TEST_CATALOG = CatalogVersion(value = "1.0.0")

internal fun findHoleNode(roots: List<SemanticsNode>): SemanticsNode =
    findNode(roots = roots) { it.config.getOrNull(key = ComponentHoleKey) != null }

internal fun findByDescription(roots: List<SemanticsNode>, description: String): SemanticsNode =
    findNode(roots = roots) {
        it.config.getOrNull(key = SemanticsProperties.ContentDescription) == listOf(description)
    }

internal fun findNode(roots: List<SemanticsNode>, predicate: (SemanticsNode) -> Boolean): SemanticsNode =
    roots.firstNotNullOf { root -> findNodeOrNull(node = root, predicate = predicate) }

private fun findNodeOrNull(node: SemanticsNode, predicate: (SemanticsNode) -> Boolean): SemanticsNode? {
    if (predicate(node)) return node
    return node.children.firstNotNullOfOrNull { child -> findNodeOrNull(node = child, predicate = predicate) }
}
