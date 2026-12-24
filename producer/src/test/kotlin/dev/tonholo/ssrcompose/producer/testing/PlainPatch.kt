package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.assertIs

/** Builds the whole tree again from this base, slowly and node by node. */
internal fun ScreenDocument.withPatch(patch: DocumentPatch): ScreenDocument =
    ScreenDocument(root = assertIs<DocumentNode.Box>(value = root.withPatch(patch = patch)))

private fun DocumentNode.withPatch(patch: DocumentPatch): DocumentNode =
    when (val fields = patch.nodes.singleOrNull { it.id == id } ?: this) {
        is DocumentNode.Box -> fields.copy(
            children = patch.listOf(parent = id, base = (this as DocumentNode.Box).children),
        )
        is DocumentNode.Scroll -> fields.copy(
            children = patch.listOf(parent = id, base = (this as DocumentNode.Scroll).children),
        )
        is DocumentNode.Switcher -> fields.copy(
            variants = fields.variants.indices.map { index ->
                val base = (this as DocumentNode.Switcher).variants.getOrNull(index = index).orEmpty()
                patch.listOf(parent = id, base = base, variant = index)
            },
        )
        is DocumentNode.Component -> fields.copy(
            slots = fields.slots.mapValues { [name, slot] ->
                val base = (this as DocumentNode.Component).slots[name]?.nodes.orEmpty()
                slot.copy(nodes = patch.listOf(parent = id, base = base, slot = name))
            },
        )
        is DocumentNode.Text -> fields
    }

private fun DocumentPatch.listOf(
    parent: Int,
    base: List<DocumentNode>,
    slot: String? = null,
    variant: Int? = null,
): List<DocumentNode> {
    val children = base.map { it.withPatch(patch = this) }.toMutableList()
    val changes = lists.singleOrNull { it.parent == parent && it.slot == slot && it.variant == variant }
    changes?.applyTo(children = children)
    return children
}

private fun ChildListPatch.applyTo(children: MutableList<DocumentNode>) {
    splices.asReversed().forEach { splice ->
        children.subList(fromIndex = splice.at, toIndex = splice.at + splice.remove).clear()
        children.addAll(index = splice.at, elements = splice.insert)
    }
    places.forEach { run ->
        repeat(times = run.x?.size ?: run.y?.size ?: 0) { offset ->
            val index = run.from + offset
            val child = children[index]
            children[index] = child.movedTo(x = run.x?.get(offset) ?: child.x, y = run.y?.get(offset) ?: child.y)
        }
    }
}

private fun DocumentNode.movedTo(x: Float, y: Float): DocumentNode = when (this) {
    is DocumentNode.Box -> copy(x = x, y = y)
    is DocumentNode.Text -> copy(x = x, y = y)
    is DocumentNode.Scroll -> copy(x = x, y = y)
    is DocumentNode.Switcher -> copy(x = x, y = y)
    is DocumentNode.Component -> copy(x = x, y = y)
}
