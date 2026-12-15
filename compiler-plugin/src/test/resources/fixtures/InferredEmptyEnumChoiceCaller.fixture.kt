package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.PlacedComponentScope

enum class EmptyLevel

fun readLevel(scope: PlacedComponentScope) {
    val level: EmptyLevel = scope.choice(name = "level")
}
