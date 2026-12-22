Crew role: worker · Dispatched by: engineering-manager · Item: #346, pull request #515

# Goal and why

A device confirms a pending document with a size report and `ScreenApplied(shown = true)`. It can report a newer size for the same component right after that. `MeasuringEventQueue` hands `ScreenApplied` over after every report of the same batch. So when the scene thread takes the three messages together, the newer size came before `ScreenApplied`, and `ReportApplier.applyOne` put the component back into `unconfirmed`. The producer did not count the document as shown.

The visible effect: `MeasuringRounds.onFrameShown` did not run, so the next change could reach the round limit too early. The producer then reported `LayoutNotSettled` and held the reports for one second.

# Size

Small: one condition in one class of `producer`, three tests, one sentence in the message contract.

# Skills

`build-and-verify`, `system-architecture`.

# Facts and decisions

- A component that confirmed a frame once stays confirmed for that frame. A later report with another size is laid out as before, so the read after it differs from the confirmed document and the producer sends the next document.
- The queue keeps its old order on purpose. A confirming report can wait in `ReportLimiter` while `ScreenApplied` passes it. When both are taken in one batch, `ScreenApplied` last still finds the document confirmed.
- `unconfirmed` starts with the components that the frame marks `measured = false`. The old code also added a component that the frame marks measured when it reported another size before `ScreenApplied`. The new code does not. Rule 3f of `contracts/messages.md` names only the components marked `measured = false`.
- `ScreenApplied` is untrusted (rule 14).

# Files changed

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/ReportApplier.kt`
- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/LiveScreenConfirmedShowTest.kt`
- `specs/001-consumer-catalog-bridge/contracts/messages.md`, rule 3f

# Commands

`./gradlew --no-daemon :producer:test :contract-tests:jvmTest :producer:detekt` passes with 620 and 11 tests.

# Done

The test "given a measuring round, when a later size arrives with the confirmation, then the next update starts fresh" fails with the old condition and passes with the change. The two other new tests pass on both: they keep what worked.

# Out of scope

The consumer, the wire format, `MeasuringEventQueue`, `ReportLimiter`, the round limit itself.
