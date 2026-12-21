package dev.tonholo.ssrcompose.producer.internal.reader

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole

/**
 * One app component hole read from a scene, with its [input], its [hole], its slot nesting [level] (1 when in no
 * slot), and whether it sits inside a slot with no reported space ([inUnspacedSlot]).
 */
internal data class ReadComponent(
    val id: Int,
    val input: ComponentInput,
    val hole: ComponentHole,
    val level: Int,
    val inUnspacedSlot: Boolean,
)

/**
 * One read of a screen: its [outcome] and, whatever that is, every hole a layout asked for its intrinsic size.
 */
internal data class ScreenReading(
    val outcome: ScreenRead,
    val markedHoles: List<ComponentHole>,
)

/**
 * What the reader made of a screen: the positioned document with its [components], why it cannot be sent, or a
 * [component][OtherCatalog.component] placed by the bridge of another catalog version.
 */
internal sealed interface ScreenRead {
    data class Document(
        val document: ScreenDocument,
        val components: List<ReadComponent> = emptyList(),
    ) : ScreenRead

    data class NotSendable(val reason: NotSendableReason, val detail: String? = null) : ScreenRead

    data class OtherCatalog(val component: String, val bridge: CatalogVersion) : ScreenRead
}
