package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput

/** What a screen holds about one component its document shows, for as long as its [input] stays the same. */
internal class ComponentRecord(val input: ComponentInput, val hole: ComponentHole) {
    var isMeasured: Boolean = false
}
