package dev.tonholo.ssrcompose.samples.app

import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.samples.app.components.ExpandablePanel
import dev.tonholo.ssrcompose.samples.app.components.Ticker

/** Renders the app components in the version 1 home screen. */
internal val HomeBindings = ComponentBindings {
    bind(name = "ExpandablePanel") { placed ->
        ExpandablePanel(title = placed.text(name = "title"), content = placed.slot(name = "content"))
    }
    bind(name = "Ticker") { placed ->
        Ticker(count = placed.whole(name = "count"))
    }
}
