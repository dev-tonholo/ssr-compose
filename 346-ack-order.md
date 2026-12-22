Crew role: worker · Dispatched by: engineering-manager · Item: #346, pull request #515

# Goal and why

The producer takes messages from the device on one thread and applies them on another. `MeasuringEventQueue` holds them in between. It used to hand `ScreenApplied` over last, after every size report, also after reports that arrived later. A device can confirm a document and report a newer size right after it. When the producer took the three messages together, the newer size came before `ScreenApplied`, so `ReportApplier` did not count the document as shown.

The visible effect: `MeasuringRounds.onFrameShown` did not run, so the next change could reach the round limit too early. The producer then reported `LayoutNotSettled` and held the reports for one second.

# Size

Small: one class in `producer`, two tests.

# Skills

`build-and-verify`, `system-architecture`.

# Facts and decisions

- The queue remembers how many events came before the acknowledgement (`eventsBeforeApplied`) and puts it back at that place in `takeAll`.
- When a context change clears the queue, or `compact` merges reports, the acknowledgement goes after the events that are left. This is a decision: a merge can mix the confirming size with a newer one, and the path that then sends a corrected document is safe.
- Only the latest acknowledgement is kept. One frame is in flight at a time (`FRAMES_IN_FLIGHT = 1`, rule 14 of `contracts/messages.md`), so two that matter cannot wait together.
- The device sends a report before the `ScreenApplied` of the same document (rules 3f and 13 of `contracts/messages.md`).

# Files changed

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueue.kt`
- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueueTest.kt`: the test that asked for the old order is replaced.
- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/LiveScreenConfirmedShowTest.kt`: a new test runs a whole screen through the case.

# Commands

`./gradlew --no-daemon :producer:test :contract-tests:jvmTest :producer:detekt` passes with 618 and 11 tests.

# Done

The two new tests fail when `takeAll` adds the acknowledgement at the end again, and pass with the change.

# Out of scope

The consumer, the wire format, `SendWindow`, the round limit itself.
