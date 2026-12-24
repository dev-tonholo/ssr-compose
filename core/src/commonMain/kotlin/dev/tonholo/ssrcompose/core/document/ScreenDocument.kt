package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.internal.RootBoxSerializer
import dev.tonholo.ssrcompose.core.document.internal.requireValidTree
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * A screen the producer composed, measured and placed. [root] is the box the producer wraps around every screen,
 * with the size of the viewport.
 *
 * @throws IllegalArgumentException when an id is repeated, or a local click names a switcher or a variant the
 * document does not have.
 */
@InternalSsrComposeApi
@Serializable
public class ScreenDocument private constructor(
    @Serializable(with = RootBoxSerializer::class)
    public val root: DocumentNode.Box,
    @Transient private val isCheckedByCaller: Boolean = false,
) {
    public constructor(root: DocumentNode.Box) : this(root = root, isCheckedByCaller = false)

    init {
        if (!isCheckedByCaller) requireValidTree(root = root)
    }

    public fun copy(root: DocumentNode.Box = this.root): ScreenDocument = ScreenDocument(root = root)

    public operator fun component1(): DocumentNode.Box = root

    override fun equals(other: Any?): Boolean = other is ScreenDocument && root == other.root

    override fun hashCode(): Int = root.hashCode()

    override fun toString(): String = "ScreenDocument(root=$root)"

    public companion object {
        /** A document whose rules the caller already checked, so its tree is not walked. */
        internal fun ofCheckedTree(root: DocumentNode.Box): ScreenDocument =
            ScreenDocument(root = root, isCheckedByCaller = true)
    }
}
