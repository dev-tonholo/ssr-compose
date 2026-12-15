package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.PlacedComponentScope

enum class EmptyLevel

fun readLevel(scope: PlacedComponentScope): EmptyLevel =
    scope.choice<EmptyLevel>(name = "level")
