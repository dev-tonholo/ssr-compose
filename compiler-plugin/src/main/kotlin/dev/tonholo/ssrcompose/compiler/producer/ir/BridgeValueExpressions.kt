@file:OptIn(UnsafeDuringIrConstructionAPI::class)

package dev.tonholo.ssrcompose.compiler.producer.ir

import dev.tonholo.ssrcompose.compiler.producer.BridgeParameterKind
import dev.tonholo.ssrcompose.compiler.producer.BridgeValueType
import dev.tonholo.ssrcompose.compiler.producer.ProducerNames
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.ir.builders.IrBuilderWithScope
import org.jetbrains.kotlin.ir.builders.irCall
import org.jetbrains.kotlin.ir.builders.irCallConstructor
import org.jetbrains.kotlin.ir.builders.irGet
import org.jetbrains.kotlin.ir.builders.irGetObject
import org.jetbrains.kotlin.ir.builders.irIfNull
import org.jetbrains.kotlin.ir.builders.irNull
import org.jetbrains.kotlin.ir.builders.typeOperator
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrTypeOperator
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrConstructorSymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.defaultType
import org.jetbrains.kotlin.ir.types.makeNotNull
import org.jetbrains.kotlin.ir.types.makeNullable

/** Builds the `DataValue` expressions a created bridge puts in the values of a component. */
internal class BridgeValueExpressions(context: IrPluginContext) {
    private val finder = context.finderForBuiltins()
    private val dataValue: IrClassSymbol by lazy { checkNotNull(finder.findClass(ProducerNames.dataValue)) }
    private val none: IrClassSymbol by lazy { checkNotNull(finder.findClass(ProducerNames.noneValue)) }
    private val constructors: Map<BridgeValueType, IrConstructorSymbol> by lazy {
        BridgeValueType.entries.associateWith { type ->
            finder.findConstructors(type.valueClassId()).single { it.owner.isPrimary }
        }
    }

    private val listHelpers: Map<BridgeValueType, IrSimpleFunctionSymbol> by lazy {
        BridgeValueType.entries.associateWith { type -> finder.findFunctions(type.listHelperId()).single() }
    }

    fun IrBuilderWithScope.valueOf(kind: BridgeParameterKind.Data, argument: IrExpression): IrExpression =
        when (kind) {
            is BridgeParameterKind.Value ->
                irCallConstructor(callee = constructors.getValue(kind.type), typeArguments = emptyList())
                    .apply { arguments[0] = argument }

            is BridgeParameterKind.ValueList ->
                irCall(listHelpers.getValue(kind.element)).apply { arguments[0] = argument }
        }

    /** A `null` [given] becomes `DataValue.None` when [sendsNullAsNone], and otherwise stays `null`. */
    fun IrBuilderWithScope.valueOrAbsent(
        kind: BridgeParameterKind.Data,
        given: IrValueParameter,
        sendsNullAsNone: Boolean,
    ): IrExpression {
        val givenType = given.type.makeNotNull()
        val unboxed = typeOperator(
            resultType = givenType,
            argument = irGet(given),
            typeOperator = IrTypeOperator.IMPLICIT_NOTNULL,
            typeOperand = givenType,
        )
        val resultType = dataValue.defaultType
        return irIfNull(
            type = if (sendsNullAsNone) resultType else resultType.makeNullable(),
            subject = irGet(given),
            thenPart = if (sendsNullAsNone) irGetObject(none) else irNull(),
            elsePart = valueOf(kind = kind, argument = unboxed),
        )
    }

    private fun BridgeValueType.valueClassId() = when (this) {
        BridgeValueType.Text -> ProducerNames.textValue
        BridgeValueType.Whole -> ProducerNames.wholeValue
        BridgeValueType.Decimal -> ProducerNames.decimalValue
        BridgeValueType.Flag -> ProducerNames.flagValue
    }

    private fun BridgeValueType.listHelperId() = when (this) {
        BridgeValueType.Text -> ProducerNames.textListValue
        BridgeValueType.Whole -> ProducerNames.wholeListValue
        BridgeValueType.Decimal -> ProducerNames.decimalListValue
        BridgeValueType.Flag -> ProducerNames.flagListValue
    }
}
