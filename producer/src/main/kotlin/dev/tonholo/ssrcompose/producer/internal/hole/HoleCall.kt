package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.RemoteAction1

/**
 * One component hole found in the semantics tree, with its [name], [catalogVersion], [values], [actions], and nested
 * [slots] in document order. [markedHole] is the hole itself when a layout asked for its intrinsic size, else null; two
 * calls are equal only when they share the same [markedHole] object.
 */
internal data class HoleCall(
    val name: String,
    val catalogVersion: CatalogVersion,
    val values: Map<String, DataValue>,
    val actions: Map<String, RemoteAction1<String>>,
    val slots: Map<String, List<HoleCall>>,
    val markedHole: ComponentHole? = null,
)

/**
 * Collects every [HoleCall] under [roots] in document order.
 */
internal fun holeCalls(roots: List<SemanticsNode>): List<HoleCall> =
    roots.flatMap { root -> root.collectHoleCalls() }

private fun SemanticsNode.collectHoleCalls(): List<HoleCall> {
    val info = config.getOrNull(key = ComponentHoleKey)
    if (info != null) {
        return listOf(
            HoleCall(
                name = info.name,
                catalogVersion = info.catalogVersion,
                values = info.values,
                actions = info.actions,
                slots = collectSlotHoleCalls(),
                markedHole = info.hole.takeIf { it.intrinsicsAsked },
            ),
        )
    }
    return children.flatMap { child -> child.collectHoleCalls() }
}

private fun SemanticsNode.collectSlotHoleCalls(): Map<String, List<HoleCall>> = buildMap {
    children.forEach { child ->
        val slotName = child.config.getOrNull(key = SlotKey) ?: return@forEach
        put(key = slotName, value = holeCalls(roots = child.children))
    }
}
