UNFINISHED

CHANGES REQUESTED

First result, the full review is still running.

## Finding

Medium, `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/DeviceChangeTest.kt:161`: the new test "given the limit is reached, when the device changes twice, then the last applies next window" is flaky. On the head, `./gradlew :producer:test detekt` failed with `expected: <1000> but was: <1016>`. With the test repeated 500 times it failed once.
