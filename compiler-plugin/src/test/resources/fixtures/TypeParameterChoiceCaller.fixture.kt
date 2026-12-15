package fixtures.consumer.choice

import dev.tonholo.ssrcompose.consumer.PlacedComponentScope

inline fun <reified E : Enum<E>> readAny(scope: PlacedComponentScope): E = scope.choice<E>(name = "level")
