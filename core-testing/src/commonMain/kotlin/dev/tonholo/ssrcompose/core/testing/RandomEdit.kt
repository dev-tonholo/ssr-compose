package dev.tonholo.ssrcompose.core.testing

/** One kind of random edit of the tree under a root. It returns false when the tree has nothing it applies to. */
internal typealias RandomEdit = (root: EditableNode) -> Boolean

internal interface RandomEditGroup {
    val all: List<RandomEdit>
}
