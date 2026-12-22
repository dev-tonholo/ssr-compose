CHANGES REQUESTED

UNFINISHED

## Findings so far

1. Major. The race is not removed. `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt:103`. If another thread takes the pending apply notification for `held` and has not delivered it when the frame reaches layout, the host is not measured and the collector confirms a stale size. Forced on `6d4a512`: `shown=true` with a report of 40 dp for a card that grew to 60 dp. The contract test still failed 1 time in 220 idle runs.
2. Medium. `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md:5`. The new paragraph landed between the Status and Date lines of the header, not under Decision.
