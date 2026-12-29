package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.semantics
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.core.document.NodeToggleState

/** Gives accessibility services what the producer read from the node, without merging or clearing other semantics. */
internal fun Modifier.nodeSemantics(semantics: NodeSemantics?): Modifier {
    if (semantics == null) return this
    return semantics {
        semantics.description?.let { description -> contentDescription = description }
        if (semantics.heading) heading()
        semantics.role?.let { nodeRole -> role = nodeRole.toRole() }
        semantics.selected?.let { isSelected -> selected = isSelected }
        semantics.toggleState?.let { state -> toggleableState = state.toToggleableState() }
    }
}

internal fun NodeToggleState.toToggleableState(): ToggleableState = when (this) {
    NodeToggleState.On -> ToggleableState.On
    NodeToggleState.Off -> ToggleableState.Off
    NodeToggleState.Indeterminate -> ToggleableState.Indeterminate
}

internal fun NodeRole.toRole(): Role = when (this) {
    NodeRole.Button -> Role.Button
    NodeRole.Checkbox -> Role.Checkbox
    NodeRole.Switch -> Role.Switch
    NodeRole.RadioButton -> Role.RadioButton
    NodeRole.Tab -> Role.Tab
    NodeRole.Image -> Role.Image
    NodeRole.DropdownList -> Role.DropdownList
    NodeRole.ValuePicker -> Role.ValuePicker
    NodeRole.Carousel -> Role.Carousel
}
