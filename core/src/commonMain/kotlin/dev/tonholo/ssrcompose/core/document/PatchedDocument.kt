package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/**
 * A document after a patch. [changedNodes] are its nodes that are not the same object as before, [leftIds] the ids
 * it no longer has. [changesOrder] is true when a component was added, removed or put in another place among the
 * others, or when a switcher's selected variant or number of variants, or a component's slots or their order, changed.
 */
@InternalSsrComposeApi
public class PatchedDocument(
    public val indexed: IndexedDocument,
    public val changedNodes: Map<Int, DocumentNode>,
    public val leftIds: Set<Int>,
    public val changesOrder: Boolean,
)
