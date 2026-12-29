package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import kotlinx.serialization.Serializable

/**
 * What accessibility services read for a node, from the producer's semantics.
 */
@InternalSsrComposeApi
@Serializable
public data class NodeSemantics(
    val description: String? = null,
    val heading: Boolean = false,
    val role: NodeRole? = null,
    /** Whether the node is the chosen one of a set (a tab, a radio option), or null when it is not selectable. */
    val selected: Boolean? = null,
    /** On/off state of a switch or checkbox, or null when the node is not toggleable. */
    val toggleState: NodeToggleState? = null,
)

/** The on/off state accessibility services announce for a toggleable node. */
@InternalSsrComposeApi
@Serializable
public enum class NodeToggleState {
    On,
    Off,
    Indeterminate,
}
