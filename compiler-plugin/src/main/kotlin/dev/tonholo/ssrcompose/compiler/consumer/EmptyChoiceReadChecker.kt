package dev.tonholo.ssrcompose.compiler.consumer

import dev.tonholo.ssrcompose.compiler.consumer.renderer.RendererNames
import dev.tonholo.ssrcompose.compiler.consumer.renderer.diagnostic.RendererDiagnostics
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.expression.FirFunctionCallChecker
import org.jetbrains.kotlin.fir.declarations.collectEnumEntries
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.references.toResolvedCallableSymbol
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.resolve.toRegularClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirFunctionSymbol
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.isMarkedNullable
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.name.StandardClassIds

/**
 * Rejects `choice` and `choiceOrNull` calls when the resolved enum has no entries to supply a choice entry. Calls
 * through a type parameter are not checked because the enum is not known at the call site.
 */
internal class EmptyChoiceReadChecker : FirFunctionCallChecker(MppCheckerKind.Platform) {
    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(expression: FirFunctionCall) {
        val symbol = expression.calleeReference.toResolvedCallableSymbol() as? FirFunctionSymbol<*> ?: return
        val enum = expression.emptyEnumFor(symbol = symbol) ?: return
        reporter.reportOn(
            source = expression.source,
            factory = RendererDiagnostics.EMPTY_ENUM_CHOICE_READ,
            a = message(call = symbol.callableId.callableName.asString(), enumName = enum.name.asString()),
        )
    }

    context(context: CheckerContext)
    private fun FirFunctionCall.emptyEnumFor(symbol: FirFunctionSymbol<*>) =
        symbol.takeIf { candidate -> candidate.isConsumerChoice() }
            ?.let { resolvedType }
            ?.fullyExpandedType()
            ?.toRegularClassSymbol()
            ?.takeIf { enum -> enum.classKind == ClassKind.ENUM_CLASS }
            ?.takeIf { enum -> enum.collectEnumEntries(session = context.session).isEmpty() }

    private fun FirFunctionSymbol<*>.isConsumerChoice(): Boolean =
        when (callableId) {
            RendererNames.choice -> dispatchReceiverType?.classId == RendererNames.placedComponentScope &&
                hasSingleStringParameter()
            RendererNames.choiceOrNull -> resolvedReceiverType?.classId == RendererNames.placedComponentScope &&
                hasSingleStringParameter()
            else -> false
        }

    private fun FirFunctionSymbol<*>.hasSingleStringParameter(): Boolean =
        valueParameterSymbols.singleOrNull()?.let { parameter ->
            !parameter.isVararg &&
                !parameter.resolvedReturnType.isMarkedNullable &&
                parameter.resolvedReturnType.classId == StandardClassIds.String
        } == true

    private fun message(call: String, enumName: String): String =
        "The enum $enumName has no entries to supply a choice entry for $call<$enumName>(). Add an entry to $enumName."
}
