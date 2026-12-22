PASS

Review of `fix/346/acknowledgement-order` at `2ab1bccb`, base `8cc24efb`. One commit. No critical, major or medium finding.

## Findings

### Minor: an over-limit report released after the acknowledgement now costs one extra `Screen`

Place: `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueue.kt:68`, with `internal/session/Measurements.kt:40` and `internal/session/ReportLimiter.kt:92`.

Case: the screen holds pending revision 3 and the device measures exactly what it says. The confirming report is over `measurementsPerSecond`, so `ReportLimiter` holds it. `ScreenApplied(3, shown = true)` does not pass through the limiter and reaches the queue first. The limiter releases the report before the scene thread drains the queue.

- Before: `takeAll` gave `[report, report, applied]`. The frame counted as shown and no frame was sent. This was right only because the acknowledgement was always put last.
- After: `takeAll` gives `[report, applied, report]`. The component is still unconfirmed when the acknowledgement is applied, so the show is declined and a correction is sent: revision 4, `pending = false`.

Proof: a throwaway test ran a whole `Producer.serve` session with `measurementsPerSecond = 1`, an empty report to use the budget, the real report, then `ScreenApplied`, with the scene dispatcher gated shut across the limiter's release.

| Scene thread while the limiter releases | Base | Head |
|---|---|---|
| Does not drain | no extra frame | revision 4, `pending = false` |
| Drains the acknowledgement first | revision 4, `pending = true` | revision 4, `pending = true` |

So the old code already sent a correction whenever the scene drained in time. The change adds the case where it did not drain. It needs a device over the report limit and a scene thread that does not drain for the rest of the window, up to one second (a busy shared scene thread, or possibly the 16 ms frame pause). The cost is one extra `Screen`. Nothing is lost and the screen recovers by itself. The item brief accepts the correction path as safe.

Suggested fix: none for this change. Releasing the held reports before the acknowledgement would let acknowledgements get around the rate limit, so it is a separate decision.

## The points to look at first

1. Order of messages: the only path where the acknowledgement can now come before a report it needs is the limiter's hold, described above. All other reports reach the queue in the order the device sent them, and the device reports before it acknowledges (rules 3f and 13). Compaction only moves the acknowledgement later.
2. `eventsBeforeApplied`: never larger than the queue while an acknowledgement waits. It is stale when none waits, but it is not read then, and each new acknowledgement writes it again. All reads and writes are under the lock. A throwaway fuzz ran 200,000 random sequences (small bounds, so compaction and collapse happened, plus default bounds compared with a model of the exact order; 749,532 drains, 187,448 exact comparisons) and two writer threads of 300,000 events each against a reader thread (972,818 drains). No exception, never more than one acknowledgement, and the latest one in every sequential drain.
3. Second acknowledgement: it replaces the first and takes the new place. If it named an old revision it would replace the one that matters, and that was the same on the base. The session cannot do it: `Measurements.applied` passes only the revision that is waiting, once, and one frame is in flight. A duplicate cannot move the place for the same reason.
4. `SendWindow`: the window opens at the same moment. `ReportApplier.apply` handles the whole batch, and `LiveScreen.awaitWork` reads `window.hasRoom` only after it returns (`LiveScreen.kt:236-237`). Checked by reading.
5. New test in `LiveScreenConfirmedShowTest`: it fails on the base for the reason in its name, `assertEquals(expected = 0, actual = observer.layoutNotSettled)` with actual `1`.

## The checks of the brief

1. Item brief: done. Only the three files it names changed. There is no worker report.
2. What the change makes wrong: only the minor finding above.
3. Proofs: see the finding. All probes were removed.
4. New tests and breaks:
   - Queue file of the base: 28 tests ran, 2 failed. The new live screen test (`layoutNotSettled` was `1`) and `given reports before and after an acknowledgement, when drained, then the arrival order is kept` (expected `listOf(before, acknowledgement, after)`, the acknowledgement came last).
   - Without `eventsBeforeApplied = events.size` in the context change branch: `given an acknowledgement waiting, when the context changes, then the acknowledgement is kept` failed (`MeasuringEventQueueTest.kt:359`).
   - Without it in the `Applied` branch: the order test, the new live screen test and other window and confirmed show tests failed, one with `IndexOutOfBoundsException`.
   - Without it in `compact`: `given an acknowledgement and reports over the bound, when compacted, then the acknowledgement is kept` failed (`MeasuringEventQueueTest.kt:342`).
5. Commits: there is one, the head, so the commands below cover it.
6. Rules: one line Conventional Commit, no trailer, no new comment in tests, no `!!`, no new import of `java.util.concurrent`, detekt passes. No finding.
7. Documents: a search of `docs/`, `specs/` and `.ai/` for the old order found nothing that is now wrong. The KDoc of the queue was updated.

## Commands

| Command | Exit |
|---|---|
| `./gradlew --no-daemon :producer:test :contract-tests:jvmTest :producer:detekt` (618 and 11 tests, 0 failures) | 0 |
| `./gradlew --no-daemon build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the run is root |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew --no-daemon :producer:test --tests '*LiveScreenConfirmedShowTest' --tests '*MeasuringEventQueueTest'` with the base queue file | 1, expected |
| `./gradlew --no-daemon :producer:test`, once for each of the three removed lines | 1 each, expected |

## Skipped and open questions

Nothing needed a device. No open question.
