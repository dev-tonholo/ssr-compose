package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.EmptyOverload
import dev.tonholo.ssrcompose.consumer.OVERLOAD_NAME

fun readChoice(scope: PlacedComponentScope): EmptyOverload = scope.choice(name = OVERLOAD_NAME)
