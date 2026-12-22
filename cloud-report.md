UNFINISHED

CHANGES REQUESTED

1. Major: `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/LoadRunTest.kt:46` fails at times. `./gradlew --no-daemon :producer:check` on 4fd8d59 exited 1. The producer event "Refused(...)" can be reported before the client's "was refused", and the assertion looks for lower case "refused".
