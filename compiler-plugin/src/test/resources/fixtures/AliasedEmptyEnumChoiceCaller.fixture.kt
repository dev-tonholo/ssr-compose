package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.PlacedComponentScope

enum class EmptyLevel

typealias Level = EmptyLevel

fun readLevel(scope: PlacedComponentScope): Level =
    scope.choice<Level>(name = "level")
