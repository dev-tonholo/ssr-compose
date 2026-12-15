package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.choiceOrNull

enum class EmptyLevel

fun readLevel(scope: PlacedComponentScope): EmptyLevel? =
    scope.choiceOrNull<EmptyLevel>(name = "level")
