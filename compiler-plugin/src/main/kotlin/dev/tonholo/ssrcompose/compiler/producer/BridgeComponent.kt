package dev.tonholo.ssrcompose.compiler.producer

/** A component of a held catalog, in the shape a created bridge function can take. */
internal data class BridgeComponent(
    val name: String,
    val parameters: List<BridgeParameter>,
)

internal data class BridgeParameter(
    val name: String,
    val kind: BridgeParameterKind,
    val isRequired: Boolean,
    val sendsNullAsNone: Boolean = false,
)

/** The parameter shapes the plugin can create so far. Every other shape in a catalog is a compile error. */
internal sealed interface BridgeParameterKind {
    sealed interface Data : BridgeParameterKind
    data class Value(val type: BridgeValueType) : Data
    data class ValueList(val element: BridgeValueType) : Data
    data object ActionOfText : BridgeParameterKind
    data object Slot : BridgeParameterKind
    data class SlotWithArguments(val arguments: List<Data>) : BridgeParameterKind
}

internal enum class BridgeValueType {
    Text,
    Whole,
    Decimal,
    Flag,
}
