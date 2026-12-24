CHANGES REQUESTED

UNFINISHED

Review of 387-read-remote-clicks at dd0199e9. One medium finding so far: with two clickable modifiers on one node the producer sends and runs the outer lambda, while a tap in plain Compose runs the inner one (producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ClickReading.kt:15). The full check still runs.
