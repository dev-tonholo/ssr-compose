package dev.tonholo.ssrcompose.samples.server.bridge.v1

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.ConsumerComponent

/** The app catalog these hand-written bridges target. */
internal const val CATALOG_VERSION = "1"
private val catalog = CatalogVersion(value = CATALOG_VERSION)

/** Places the app's expandable panel and fills its content slot. */
@OptIn(InternalSsrComposeApi::class)
@Composable
internal fun ExpandablePanel(title: String, content: @Composable () -> Unit) {
    ConsumerComponent(
        catalogVersion = catalog,
        name = "ExpandablePanel",
        values = mapOf("title" to DataValue.Text(value = title)),
        slots = mapOf("content" to content),
    )
}

/** Places the app's ticker with the current count. */
@OptIn(InternalSsrComposeApi::class)
@Composable
internal fun Ticker(count: Long) {
    ConsumerComponent(
        catalogVersion = catalog,
        name = "Ticker",
        values = mapOf("count" to DataValue.WholeNumber(value = count)),
    )
}
