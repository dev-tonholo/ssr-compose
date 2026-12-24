package dev.tonholo.ssrcompose.consumer.internal.document

/** Summary of what changed between a held [AppliedDocument] and the next one. */
internal data class DocumentChanges(
    val changedNodes: Set<Int>,
    val changedComponentIds: Set<Int>,
    val leftComponentIds: Set<Int>,
) {
    /** Joins this step with [other] so pending updates accumulate into one change set for the next show. */
    operator fun plus(other: DocumentChanges): DocumentChanges = DocumentChanges(
        changedNodes = changedNodes + other.changedNodes,
        changedComponentIds = changedComponentIds + other.changedComponentIds,
        leftComponentIds = (leftComponentIds - other.changedComponentIds) + other.leftComponentIds,
    )
}
