package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.EmptyOverload
import dev.tonholo.ssrcompose.consumer.OVERLOAD_NAME
import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.choiceOrNull

fun readChoiceOrNull(scope: PlacedComponentScope): EmptyOverload? = scope.choiceOrNull(name = OVERLOAD_NAME)
