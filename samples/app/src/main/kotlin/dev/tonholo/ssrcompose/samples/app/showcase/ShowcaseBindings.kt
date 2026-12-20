package dev.tonholo.ssrcompose.samples.app.showcase

import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.core.data.DataValue
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** Renders the components of the `showcase` catalog. */
internal val ShowcaseBindings = ComponentBindings {
    bind(name = "CourierMap") { placed -> CourierMap(progress = placed.whole(name = "progress").toInt()) }
    bind(name = "DeliverySteps") { placed ->
        DeliverySteps(labels = placed.texts(name = "labels"), step = placed.whole(name = "step").toInt())
    }
    bind(name = "OrderCard") { placed ->
        OrderCard(
            title = placed.text(name = "title"),
            subtitle = placed.text(name = "subtitle"),
            content = placed.slot(name = "content"),
        )
    }
}

private fun PlacedComponentScope.texts(name: String): ImmutableList<String> =
    list(name = name).filterIsInstance<DataValue.Text>().map { it.value }.toImmutableList()
