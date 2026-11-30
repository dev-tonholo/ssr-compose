package dev.tonholo.ssrcompose.producer.internal.reader

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.message.MAX_MEASUREMENTS
import dev.tonholo.ssrcompose.core.message.MAX_SLOT_SPACES
import dev.tonholo.ssrcompose.producer.internal.hole.HoleCall

/** Every hole of these calls and of their slots, at any depth, in document order. */
internal fun List<HoleCall>.withNestedCalls(): Sequence<HoleCall> = asSequence().flatMap { call ->
    sequenceOf(call) + call.slots.values.flatten().withNestedCalls()
}

/** The first hole placed by the bridge of a catalog version other than [session], or null when there is none. */
internal fun List<HoleCall>.findOtherCatalog(session: CatalogVersion): ScreenRead.OtherCatalog? =
    firstOrNull { call -> call.catalogVersion != session }
        ?.let { call -> ScreenRead.OtherCatalog(component = call.name, bridge = call.catalogVersion) }

/**
 * Stops the read when these calls, nested ones included, are too many for one `ComponentMeasured` to report.
 *
 * @throws NotSendableException with [NotSendableReason.TooManyComponents].
 */
internal fun List<HoleCall>.refuseTooManyComponents() {
    if (size > MAX_MEASUREMENTS || sumOf { call -> call.slots.size } > MAX_SLOT_SPACES) {
        refuse(reason = NotSendableReason.TooManyComponents)
    }
}
