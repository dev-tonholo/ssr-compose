package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.random.Random

private const val MAX_EDITS = 4

/** Makes random documents, and random changes to them, from one seed. */
@InternalSsrComposeApi
public class RandomDocuments(seed: Int) {
    private val random = Random(seed = seed)
    private val nodes = RandomNodes(random = random)
    private val edits = listOf(
        FieldEdits(random = random),
        ShapeEdits(random = random, nodes = nodes),
        ListEdits(random = random, nodes = nodes),
    ).flatMap { group -> group.all }

    public fun document(): ScreenDocument = nodes.document()

    /**
     * A document that shares nodes and ids with [base] after a few random edits. [base] comes from [document] or from
     * an earlier change, of any seed.
     */
    public fun changed(base: ScreenDocument): RandomChange {
        val root = EditableNode.of(node = base.root, origin = null, isFromBase = true)
        nodes.continueAfter(id = root.subtree().maxOf { node -> node.own.id })
        var left = random.nextInt(from = 1, until = MAX_EDITS + 1)
        while (left > 0) {
            if (edits.random(random = random).invoke(root)) left--
        }
        repairClicks(root = root)
        val result = requireNotNull(value = root.toDocumentNode() as? DocumentNode.Box)
        return RandomChange(patch = recordedPatch(root = root), result = ScreenDocument(root = result))
    }
}

/** [result] is [patch] put on the base, built node by node from the edits and not through `core`. */
@InternalSsrComposeApi
public class RandomChange(public val patch: DocumentPatch, public val result: ScreenDocument)
