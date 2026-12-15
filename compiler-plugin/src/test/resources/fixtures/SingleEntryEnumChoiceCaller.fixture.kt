package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.choiceOrNull

enum class OnlyLevel { Only }

fun readLevel(scope: PlacedComponentScope): OnlyLevel = scope.choice<OnlyLevel>(name = "level")

fun readLevelOrNull(scope: PlacedComponentScope): OnlyLevel? = scope.choiceOrNull<OnlyLevel>(name = "level")
