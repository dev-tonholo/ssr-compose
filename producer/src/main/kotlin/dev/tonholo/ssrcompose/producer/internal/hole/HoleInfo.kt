package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.ui.semantics.SemanticsPropertyKey
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.RemoteAction1

/**
 * Metadata attached to a [HoleLayout] semantics node so the reader can emit a component node and track its [hole].
 */
internal data class HoleInfo(
    val name: String,
    val catalogVersion: CatalogVersion,
    val values: Map<String, DataValue>,
    val actions: Map<String, RemoteAction1<String>>,
    val hole: ComponentHole,
)

internal val ComponentHoleKey: SemanticsPropertyKey<HoleInfo> =
    SemanticsPropertyKey(name = "ComponentHole")

internal val SlotKey: SemanticsPropertyKey<String> =
    SemanticsPropertyKey(name = "Slot")
