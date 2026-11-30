package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout

/**
 * Places one component of a catalog. A bridge function calls this with its own catalog version.
 *
 * Each map keeps its parameters in the order given. A `null` entry is a parameter that was not given, and nothing is
 * placed for it. A required nullable value given `null` is passed as [DataValue.None] and is placed.
 *
 * @param catalogVersion the version of the catalog whose bridge places the component.
 * @param name the component's name in that catalog.
 * @param values the value parameters by name.
 * @param actions the callback parameters by name.
 * @param slots the slot parameters by name.
 */
@InternalSsrComposeApi
@Composable
public fun ConsumerComponent(
    catalogVersion: CatalogVersion,
    name: String,
    values: Map<String, DataValue?> = emptyMap(),
    actions: Map<String, RemoteAction1<String>?> = emptyMap(),
    slots: Map<String, (@Composable () -> Unit)?> = emptyMap(),
) {
    HoleLayout(
        catalogVersion = catalogVersion,
        name = name,
        values = values,
        actions = actions,
        slots = slots,
    )
}
