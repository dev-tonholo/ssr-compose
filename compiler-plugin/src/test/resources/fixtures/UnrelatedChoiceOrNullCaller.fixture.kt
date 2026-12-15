package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.choiceOrNull

fun readLabel(scope: PlacedComponentScope): String? = scope.choiceOrNull(name = "level")
