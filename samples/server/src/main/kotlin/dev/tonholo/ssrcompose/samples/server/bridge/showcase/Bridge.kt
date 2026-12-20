package dev.tonholo.ssrcompose.samples.server.bridge.showcase

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import kotlinx.collections.immutable.ImmutableList

/** The app catalog the showcase bridges target. */
internal const val SHOWCASE_CATALOG_VERSION = "showcase"
private val catalog = CatalogVersion(value = SHOWCASE_CATALOG_VERSION)

/** Places the app's courier map with the courier's progress along the route, from 0 to 100. */
@OptIn(InternalSsrComposeApi::class)
@Composable
internal fun CourierMap(progress: Int) {
    ConsumerComponent(
        catalogVersion = catalog,
        name = "CourierMap",
        values = mapOf("progress" to DataValue.WholeNumber(value = progress.toLong())),
    )
}

/** Places the app's delivery steps: one segment for each of [labels], with [step] of them reached. */
@OptIn(InternalSsrComposeApi::class)
@Composable
internal fun DeliverySteps(labels: ImmutableList<String>, step: Int) {
    ConsumerComponent(
        catalogVersion = catalog,
        name = "DeliverySteps",
        values = mapOf(
            "labels" to DataValue.ListValue(items = labels.map { DataValue.Text(value = it) }),
            "step" to DataValue.WholeNumber(value = step.toLong()),
        ),
    )
}

/** Places the app's order card and fills the content it shows when open. */
@OptIn(InternalSsrComposeApi::class)
@Composable
internal fun OrderCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    ConsumerComponent(
        catalogVersion = catalog,
        name = "OrderCard",
        values = mapOf("title" to DataValue.Text(value = title), "subtitle" to DataValue.Text(value = subtitle)),
        slots = mapOf("content" to content),
    )
}
