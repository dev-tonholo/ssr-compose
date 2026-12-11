package dev.tonholo.ssrcompose.samples.app

import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.samples.app.components.ExpandablePanel
import dev.tonholo.ssrcompose.samples.app.components.Ticker

/** Renders the app components in the version 1 home screen. */
internal val HomeBindings = homeBindings()

/** Renders the version 1 components. [tickerModifier] gives the modifier for the ticker that shows a count. */
internal fun homeBindings(tickerModifier: (count: Long) -> Modifier = { Modifier }) = ComponentBindings {
    bind(name = "ExpandablePanel") { placed ->
        ExpandablePanel(title = placed.text(name = "title"), content = placed.slot(name = "content"))
    }
    bind(name = "Ticker") { placed ->
        val count = placed.whole(name = "count")
        Ticker(count = count, modifier = tickerModifier(count))
    }
}
