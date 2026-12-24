package dev.tonholo.ssrcompose.compiler.consumer.slot

import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.catalog.model.SlotAccepts
import dev.tonholo.ssrcompose.compiler.SsrNames
import dev.tonholo.ssrcompose.core.data.ValueKind
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.FirValueParameter
import org.jetbrains.kotlin.fir.declarations.toAnnotationClassId
import org.jetbrains.kotlin.fir.resolve.toSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirTypeAliasSymbol
import org.jetbrains.kotlin.fir.types.ConeClassLikeType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.abbreviatedType
import org.jetbrains.kotlin.fir.types.coneType
import org.jetbrains.kotlin.fir.types.customAnnotations
import org.jetbrains.kotlin.fir.types.hasContextParameters
import org.jetbrains.kotlin.fir.types.isExtensionFunctionType
import org.jetbrains.kotlin.fir.types.isMarkedNullable
import org.jetbrains.kotlin.fir.types.isSomeFunctionType
import org.jetbrains.kotlin.fir.types.isUnit
import org.jetbrains.kotlin.fir.types.type
import org.jetbrains.kotlin.name.ClassId

/**
 * Maps a composable slot parameter, such as `@Composable (A, B) -> Unit`, to [Parameter.Slot], reading
 * `@ConsumerComposable` and `@ProducerComposable` from the slot's type.
 */
internal object SlotParameterMapper {
    fun isSlot(parameter: FirValueParameter, session: FirSession): Boolean =
        parameter.returnTypeRef.coneType.let { type ->
            !type.isMarkedNullable &&
                type.isSomeFunctionType(session = session) &&
                !type.isExtensionFunctionType &&
                !type.hasContextParameters &&
                type.returnsUnit() &&
                SsrNames.composable in type.annotationClassIds(session = session)
        }

    fun hasConflictingAnnotations(parameter: FirValueParameter, session: FirSession): Boolean {
        if (!isSlot(parameter = parameter, session = session)) return false
        val annotations = parameter.returnTypeRef.coneType.annotationClassIds(session = session)
        return SsrNames.consumerComposable in annotations && SsrNames.producerComposable in annotations
    }

    /** The types that the slot passes to its content, in order. A star projection is null. */
    fun passedTypes(parameter: FirValueParameter): List<ConeKotlinType?> =
        parameter.returnTypeRef.coneType.typeArguments.dropLast(n = 1).map { it.type }

    fun toSlot(
        parameter: FirValueParameter,
        session: FirSession,
        hasDefault: Boolean,
        arguments: List<ValueKind>,
    ): Parameter.Slot {
        val annotations = parameter.returnTypeRef.coneType.annotationClassIds(session = session)
        val accepts = when {
            SsrNames.consumerComposable in annotations -> SlotAccepts.Consumer
            SsrNames.producerComposable in annotations -> SlotAccepts.Producer
            else -> SlotAccepts.Any
        }
        return Parameter.Slot(
            name = parameter.name.asString(),
            accepts = accepts,
            arguments = arguments,
            required = !hasDefault,
        )
    }

    private fun ConeKotlinType.returnsUnit(): Boolean = typeArguments.lastOrNull()?.type?.isUnit == true

    private fun ConeKotlinType.annotationClassIds(session: FirSession): Set<ClassId> {
        val collected = mutableSetOf<ClassId>()
        val visited = mutableSetOf<FirTypeAliasSymbol>()
        var current: ConeKotlinType? = this
        while (current != null) {
            current.customAnnotations.mapNotNullTo(collected) { it.toAnnotationClassId(session = session) }
            val abbreviated = current.attributes.abbreviatedType?.coneType as? ConeClassLikeType
            val aliasSymbol = abbreviated?.lookupTag?.toSymbol(useSiteSession = session) as? FirTypeAliasSymbol
            if (aliasSymbol == null || !visited.add(aliasSymbol)) {
                current = null
            } else {
                aliasSymbol.resolvedAnnotationsWithClassIds.mapNotNullTo(collected) {
                    it.toAnnotationClassId(session = session)
                }
                current = aliasSymbol.resolvedExpandedTypeRef.coneType
            }
        }
        return collected
    }
}
