package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.Splice
import kotlin.test.assertEquals

internal const val PATCH_ROW_HEIGHT_DP = 24f
internal const val PLAIN_DENSITY = 1f

internal fun text(id: Int, text: String = "Text $id", y: Float = 0f) = DocumentNode.Text(
    id = id,
    x = 0f,
    y = y,
    width = ROOT_SIDE_DP,
    height = PATCH_ROW_HEIGHT_DP,
    text = text,
    style = plainStyle(),
)

internal fun box(id: Int, vararg children: DocumentNode) = DocumentNode.Box(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = ROOT_SIDE_DP,
    children = children.toList(),
)

internal fun scroll(id: Int, vararg children: DocumentNode) = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = ROOT_SIDE_DP,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = ROOT_SIDE_DP,
    contentHeight = ROOT_SIDE_DP,
    children = children.toList(),
)

internal fun card(id: Int, vararg slots: Pair<String, List<DocumentNode>>, measured: Boolean = true) =
    componentNode(id = id, name = "Card").copy(
        measured = measured,
        slots = slots.associate { [name, nodes] ->
            name to SlotContent(width = ROOT_SIDE_DP, height = ROOT_SIDE_DP, nodes = nodes)
        },
    )

/** The entry a patch carries for this component: every slot without its nodes. */
internal fun DocumentNode.Component.asEntry() =
    copy(slots = slots.mapValues { [_, slot] -> slot.copy(nodes = emptyList()) })

internal fun cut(parent: Int, count: Int = 1, slot: String? = null) =
    ChildListPatch(parent = parent, slot = slot, splices = listOf(Splice(at = 0, remove = count)))

internal fun insert(parent: Int, node: DocumentNode, slot: String? = null) =
    ChildListPatch(parent = parent, slot = slot, splices = listOf(Splice(at = 0, insert = listOf(node))))

internal fun held(document: ScreenDocument): AppliedDocument =
    DocumentReconciler.reconcile(held = null, received = document, density = PLAIN_DENSITY).applied

/** Everything a caller reads from a result. A scroll index is compared by what it finds for its scroll. */
internal fun assertSameResult(expected: ReconcileResult, actual: ReconcileResult, case: String) {
    assertSameApplied(expected = expected.applied, actual = actual.applied, case = case)
    assertEquals(expected = expected.changes, actual = actual.changes, message = "changes, $case")
    assertEquals(expected = expected.confirmed == null, actual = actual.confirmed == null, message = "form, $case")
    val confirmed = expected.confirmed ?: return
    val actualConfirmed = requireNotNull(actual.confirmed)
    assertSameApplied(expected = confirmed, actual = actualConfirmed, case = "confirmed, $case")
}

private fun assertSameApplied(expected: AppliedDocument, actual: AppliedDocument, case: String) {
    assertEquals(expected = expected.document, actual = actual.document, message = "document, $case")
    assertEquals(expected = expected.nodesById, actual = actual.nodesById, message = "nodesById, $case")
    assertEquals(
        expected = expected.indexed.parentsById,
        actual = actual.indexed.parentsById,
        message = "parentsById, $case",
    )
    assertEquals(expected = expected.componentsById, actual = actual.componentsById, message = "components, $case")
    assertEquals(expected = expected.slotNames(), actual = actual.slotNames(), message = "slot order, $case")
    assertEquals(expected = expected.slotParents, actual = actual.slotParents, message = "slotParents, $case")
    assertEquals(expected = expected.askedIds.sorted(), actual = actual.askedIds.sorted(), message = "asked, $case")
    assertEquals(
        expected = expected.drawOrder.toList(),
        actual = actual.drawOrder.toList(),
        message = "drawOrder, $case",
    )
    assertEquals(expected = expected.measurable, actual = actual.measurable, message = "measurable, $case")
    assertEquals(
        expected = expected.scrollIndexes.keys,
        actual = actual.scrollIndexes.keys,
        message = "scroll indexes, $case",
    )
    actual.scrollIndexes.forEach { [id, index] ->
        val node = expected.nodesById.getValue(key = id) as DocumentNode.Scroll
        assertEquals(expected = true, actual = index.matches(scroll = node), message = "scroll $id, $case")
    }
    assertSameSwitchers(
        expected = expected.switchers,
        actual = actual.switchers,
        nodes = expected.nodesById,
        case = case,
    )
}

private fun assertSameSwitchers(
    expected: SwitcherDescription?,
    actual: SwitcherDescription?,
    nodes: Map<Int, DocumentNode>,
    case: String,
) {
    assertEquals(expected = expected == null, actual = actual == null, message = "switchers present, $case")
    if (expected == null || actual == null) return
    assertEquals(expected = expected.switcherIds, actual = actual.switcherIds, message = "switcherIds, $case")
    assertEquals(expected = expected.raisableIds, actual = actual.raisableIds, message = "raisableIds, $case")
    val switchers = expected.switcherIds.map { id -> nodes.getValue(key = id) as DocumentNode.Switcher }
    val choices: List<(SwitcherKey) -> Int> = listOf(
        { key -> key.selected },
        { key -> (key.selected + 1) % key.variantCount },
    )
    choices.forEachIndexed { index, shown ->
        expected.raisableIds.forEach { id ->
            assertEquals(
                expected = expected.raises(id = id, shown = shown),
                actual = actual.raises(id = id, shown = shown),
                message = "raises $id choice $index, $case",
            )
        }
    }
    switchers.forEach { switcher ->
        repeat(times = switcher.variants.size) { variant ->
            val shown: (SwitcherKey) -> Int = { key -> if (key.id == switcher.id) variant else key.selected }
            expected.raisableIds.forEach { id ->
                assertEquals(
                    expected = expected.raises(id = id, shown = shown),
                    actual = actual.raises(id = id, shown = shown),
                    message = "raises $id switcher ${switcher.id}=$variant, $case",
                )
            }
        }
    }
}

private fun AppliedDocument.slotNames() = componentsById.mapValues { [_, component] -> component.slots.keys.toList() }
