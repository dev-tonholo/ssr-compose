package dev.tonholo.ssrcompose.compiler.producer

import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.core.data.ValueKind

private val TEXT_ONLY = listOf(ValueKind.Text)

/** Compose has no composable function type for more arguments than this. */
private const val MAX_SLOT_ARGUMENTS = 22

/** What a bridge function does with one parameter of a component. */
internal sealed interface ParameterMapping {
    data class Made(val parameter: BridgeParameter) : ParameterMapping

    /** The bridge function leaves the parameter out, so the app uses its own default. */
    data object Skipped : ParameterMapping

    /** The plugin cannot create it yet, so the component gets no bridge. */
    data object Refused : ParameterMapping
}

internal fun Parameter.toBridgeMapping(): ParameterMapping =
    if (isOptionalSlotWithArguments()) ParameterMapping.Skipped else madeOrRefused()

private fun Parameter.madeOrRefused(): ParameterMapping {
    val kind = bridgeKind() ?: return ParameterMapping.Refused
    return ParameterMapping.Made(
        parameter = BridgeParameter(
            name = name,
            kind = kind,
            isRequired = required,
            sendsNullAsNone = sendsNullAsNone(),
        ),
    )
}

private fun Parameter.isOptionalSlotWithArguments(): Boolean =
    this is Parameter.Slot && !required && arguments.isNotEmpty()

private fun Parameter.sendsNullAsNone(): Boolean = this is Parameter.Value && required && nullable

private fun Parameter.bridgeKind(): BridgeParameterKind? = when (this) {
    is Parameter.Value -> kind.dataKind()
    is Parameter.Callback -> BridgeParameterKind.ActionOfText.takeIf { required && arguments == TEXT_ONLY }
    is Parameter.Slot -> if (arguments.isEmpty()) BridgeParameterKind.Slot else slotWithArguments(arguments)
}

private fun slotWithArguments(arguments: List<ValueKind>): BridgeParameterKind.SlotWithArguments? =
    arguments.takeIf { it.size <= MAX_SLOT_ARGUMENTS }
        ?.mapNotNull { it.dataKind() }
        ?.takeIf { kinds -> kinds.size == arguments.size }
        ?.let(BridgeParameterKind::SlotWithArguments)

private fun ValueKind.dataKind(): BridgeParameterKind.Data? = when (this) {
    is ValueKind.ListOf -> element.valueType()?.let(BridgeParameterKind::ValueList)
    else -> valueType()?.let(BridgeParameterKind::Value)
}

private fun ValueKind.valueType(): BridgeValueType? = when (this) {
    ValueKind.Text -> BridgeValueType.Text
    ValueKind.Whole -> BridgeValueType.Whole
    ValueKind.Decimal -> BridgeValueType.Decimal
    ValueKind.Flag -> BridgeValueType.Flag
    ValueKind.Bytes, is ValueKind.Choice, is ValueKind.ListOf -> null
}
