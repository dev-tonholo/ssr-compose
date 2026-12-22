package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/** The first family in draw order that a text of this document names and [families] lacks. */
internal fun ScreenDocument.firstFamilyMissingFrom(families: Set<String>): String? =
    root.depthFirst { node -> node.allChildren }
        .filterIsInstance<DocumentNode.Text>()
        .mapNotNull { text -> text.style.family }
        .firstOrNull { family -> family !in families }
