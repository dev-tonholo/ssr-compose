package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.internal.PatchApplication
import dev.tonholo.ssrcompose.core.document.internal.forEachChild

/** A document with the parent of each node, so a patch reaches a node without a walk. */
@InternalSsrComposeApi
public class IndexedDocument private constructor(
    public val document: ScreenDocument,
    public val nodesById: Map<Int, DocumentNode>,
    public val parentsById: Map<Int, Int>,
) {
    /** @throws PatchDoesNotFitException when [patch] does not fit this document. */
    public fun patched(patch: DocumentPatch): PatchedDocument {
        val application = PatchApplication(nodes = nodesById, parents = parentsById, rootId = document.root.id)
        val outcome = application.apply(patch = patch)
        return PatchedDocument(
            indexed = IndexedDocument(
                document = ScreenDocument.ofCheckedTree(root = outcome.root),
                nodesById = outcome.nodesById,
                parentsById = outcome.parentsById,
            ),
            changedNodes = outcome.changedNodes,
            leftIds = outcome.leftIds,
            changesOrder = outcome.changesOrder,
        )
    }

    public companion object {
        public fun of(document: ScreenDocument): IndexedDocument {
            val nodes = HashMap<Int, DocumentNode>()
            val parents = HashMap<Int, Int>()
            val pending = ArrayDeque<DocumentNode>(elements = listOf(document.root))
            while (pending.isNotEmpty()) {
                val node = pending.removeLast()
                nodes[node.id] = node
                node.forEachChild { child ->
                    parents[child.id] = node.id
                    pending.addLast(element = child)
                }
            }
            return IndexedDocument(document = document, nodesById = nodes, parentsById = parents)
        }
    }
}
