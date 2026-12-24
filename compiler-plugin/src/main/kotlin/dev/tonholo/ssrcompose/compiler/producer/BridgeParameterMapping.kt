package dev.tonholo.ssrcompose.compiler.producer

import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.core.data.ValueKind

private val TEXT_ONLY = listOf(ValueKind.Text)

/** Returns the shape a bridge function gives this parameter, or null when the plugin cannot create it yet. */
internal fun Parameter.toBridgeParameter(): BridgeParameter? =
    bridgeKind()?.let { kind ->
        BridgeParameter(name = name, kind = kind, isRequired = required, sendsNullAsNone = sendsNullAsNone())
    }

private fun Parameter.sendsNullAsNone(): Boolean = this is Parameter.Value && required && nullable

private fun Parameter.bridgeKind(): BridgeParameterKind? = when (this) {
    is Parameter.Value -> kind.dataKind()
    is Parameter.Callback -> BridgeParameterKind.ActionOfText.takeIf { required && arguments == TEXT_ONLY }
    is Parameter.Slot -> when {
        arguments.isEmpty() -> BridgeParameterKind.Slot
        required && arguments == TEXT_ONLY -> BridgeParameterKind.SlotOfText
        else -> null
    }
}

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
