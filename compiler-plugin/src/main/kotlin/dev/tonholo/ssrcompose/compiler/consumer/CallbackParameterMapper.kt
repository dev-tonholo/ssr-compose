package dev.tonholo.ssrcompose.compiler.consumer

import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.catalog.validation.CatalogLimits
import dev.tonholo.ssrcompose.core.data.ValueKind
import org.jetbrains.kotlin.builtins.functions.FunctionTypeKind
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.FirValueParameter
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.coneType
import org.jetbrains.kotlin.fir.types.functionTypeKind
import org.jetbrains.kotlin.fir.types.hasContextParameters
import org.jetbrains.kotlin.fir.types.isExtensionFunctionType
import org.jetbrains.kotlin.fir.types.isMarkedNullable
import org.jetbrains.kotlin.fir.types.isUnit
import org.jetbrains.kotlin.fir.types.type
import org.jetbrains.kotlin.name.StandardClassIds

/**
 * Maps a callback parameter, such as `(A, B) -> Unit`, to [Parameter.Callback].
 */
internal object CallbackParameterMapper {
    private const val TOO_MANY_ARGUMENTS_REASON =
        "a callback has at most ${CatalogLimits.MAX_CALLBACK_ARGUMENTS} arguments"
    private const val RESULT_REASON = "a callback must return Unit"
    private val byteArray = StandardClassIds.primitiveArrayTypeByElementType[StandardClassIds.Byte]

    fun isCallback(parameter: FirValueParameter, session: FirSession): Boolean =
        parameter.returnTypeRef.coneType.fullyExpandedType(useSiteSession = session).let { type ->
            !type.isMarkedNullable &&
                !type.isExtensionFunctionType &&
                !type.hasContextParameters &&
                type.functionTypeKind(session = session) == FunctionTypeKind.Function
        }

    /** [valueKindOf] maps an argument that a value parameter could also have. */
    fun map(
        parameter: FirValueParameter,
        session: FirSession,
        hasDefault: Boolean,
        valueKindOf: (ConeKotlinType?) -> ValueKindMapping,
    ): ParameterMappingResult {
        val types = parameter.returnTypeRef.coneType.fullyExpandedType(useSiteSession = session)
            .typeArguments
            .map { it.type }
        val argumentTypes = types.dropLast(n = 1)
        return when {
            argumentTypes.size > CatalogLimits.MAX_CALLBACK_ARGUMENTS ->
                ParameterMappingResult.Unsupported(reason = TOO_MANY_ARGUMENTS_REASON)
            types.last()?.fullyExpandedType(useSiteSession = session)?.isUnit != true ->
                ParameterMappingResult.Unsupported(reason = RESULT_REASON)
            else -> callbackOf(
                name = parameter.name.asString(),
                required = !hasDefault,
                arguments = argumentTypes.map { type ->
                    argumentKindOf(type = type, session = session, valueKindOf = valueKindOf)
                },
            )
        }
    }

    private fun argumentKindOf(
        type: ConeKotlinType?,
        session: FirSession,
        valueKindOf: (ConeKotlinType?) -> ValueKindMapping,
    ): ValueKindMapping {
        val expandedType = type?.fullyExpandedType(useSiteSession = session)
        val isByteArray = expandedType != null && !expandedType.isMarkedNullable && expandedType.classId == byteArray
        return if (isByteArray) ValueKindMapping.Supported(kind = ValueKind.Bytes) else valueKindOf(expandedType)
    }

    private fun callbackOf(
        name: String,
        required: Boolean,
        arguments: List<ValueKindMapping>,
    ): ParameterMappingResult {
        val unsupported = arguments.indexOfFirst { it is ValueKindMapping.Unsupported }
        if (unsupported >= 0) {
            return ParameterMappingResult.Unsupported(
                reason = "its callback argument ${unsupported + 1} is not text, a whole number, a decimal number, " +
                    "a flag, a choice, a list or a byte array, or is nullable",
            )
        }
        val supported = arguments.filterIsInstance<ValueKindMapping.Supported>()
        return ParameterMappingResult.Supported(
            parameter = Parameter.Callback(name = name, arguments = supported.map { it.kind }, required = required),
            choices = supported.mapNotNull { it.choice },
        )
    }
}
