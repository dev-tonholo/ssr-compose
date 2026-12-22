PASS
# Review of 346-confirmed-size

Head `3d439bb861d3b17ed677f19cd4d39f80388a91b1`, base `8cc24efba374f674a23462d8fe6ca5203e241a6f`, one commit. No critical, major or medium finding. Two minor findings and one older behaviour.

## Findings

Minor, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/ReportApplier.kt:211`: in a parent and child loop, one order of reports no longer reaches the round limit.

- Case: a parent with a slot holds a child. Each round the device sends the child (marked `measured = true`) with a new size, then the parent with exactly the frame's size and space, then `shown = true`. The base added the child to `unconfirmed`, so the show did not count. The head counts it and resets the rounds.
- Proof: probe with 100 such rounds. Base: 103 documents, `layoutNotSettled` 14 times, first in the 6th round. Head: 103 documents, 0 times. The same result with and without a server state change per round.
- Weight: an honest consumer does not produce this order, because a child that differs before the decision gives `shown = false`. The base had the same hole with the other order (parent first, then child: 0 times on both). The loop runs one document per acknowledgement and touches only its own screen.
- Fix: none needed. If it matters, it needs its own item about the round limit.

Minor, `specs/001-consumer-catalog-bridge/contracts/messages.md:99`: the new sentence says the producer "sends the next `Screen`". It sends one only when the document changes.

- Case: a component marked `measured = true` sits in a box of at most 40 dp. The frame is pending for another component. The device reports the other one as laid out, this one at 60 dp, then `shown = true`. The head sends nothing. The base sent the confirmed document again.
- Proof: probe. New frames after the three messages: head 0, base 1. A second, honest screen on the same observer got no new frame on either.
- The same words matter for the next bullet of rule 3f ("another size or none, which gets a corrected `Screen`") and for invariant 3 in `specs/001-consumer-catalog-bridge/research.md:3750`, for such a component. An honest device cannot measure past the node's constraints, so only a faulty one sees this.
- Fix: write "and sends the next `Screen` if the document changes".

Older behaviour, not changed by this delivery: a device that answers a pending `Screen` with `shown = true` and no report gets the same document again with a new revision, each time it acknowledges. The random probes showed the same frames on base and head. It costs that session only, one document per acknowledgement.

## The points to look at first

1. A random model with 1 to 3 components, with and without a slot on the first one, 1500 seeds each, 40 steps each: reports of equal, larger and smaller sizes and slot spaces, also for components marked measured, `ScreenApplied` true and false, server state changes, messages drained together or one by one. To settle, the device reported only the components marked `measured = false`, with their last size, and acknowledged. Result: 0 cases on base and head where the last document did not hold the last reported size and space.
2. The head counts the show. If the new size changes the layout, the next document is sent, as on the base. If not, nothing is sent (finding 2). This is right by the third bullet of rule 3f, which asks only about components marked `measured = false`.
3. The lie (matching report, another size, `shown = true`) only reaches its own `ReportApplier`, `MeasuringRounds` and `FrameNumbering`, which `LiveScreen` creates per collection. The round limit: see finding 1.
4. No new way around the limit for a single component. Documents for 100 rounds are the same on base and head: match then differ, no state change 101; match then match, no state change 1; with a state change each round 101 for both orders. `layoutNotSettled` 0 everywhere. After its first report a component is not pending, so size changes are never counted as rounds.
5. Same with a slot: 101, 3, 101, 101 on both. The nested case is finding 1.
6. The test "given a measuring round, when a later size arrives with the confirmation" is the only new one that fails on the base: `expected = 0, actual = observer.layoutNotSettled` was 1. The other two pass on the base and do protect something:
   - "given a confirmed size, when a later size comes before the shown answer": removing `confirmedMeasurement = null` from the applied branch of `ComponentRecord.report` turns it red (`No item was found`).
   - "given a shown answer, when the confirming report arrives late with it": queueing `Applied` in arrival order in `MeasuringEventQueue.offer` turns it red (`Expected no events but found Item`).

Two more breaks: deleting the `unconfirmed` removal turns six tests red, also the measuring round one. Counting every `shown = true` turns two older tests red.

## Check

1. The item brief is done. The diff is one condition, three tests, one sentence and a small helper in the test. Nothing outside the scope.
2. Callers followed: `Held`, `Stale` and too large outcomes no longer add to `unconfirmed`. A component marked `measured = false` stays there until a `Confirmed` report. `Confirmed` implies a node in the frame, so dropping `node != null` changes nothing. A show counted during a hold does not reset the rounds (`onFrameShown` checks `isHolding`); read, not probed.
3. Probes are described above. They were deleted and the tree is clean apart from this report.
4. See point 6.
5. There is one commit. On it, `./gradlew --no-daemon :producer:test :contract-tests:jvmTest :producer:detekt` exit 0, 620 and 11 tests, 0 failures.
6. Names, imports, comments and the one line commit message follow the rules. No `!!`, no new concurrency.
7. Searched `specs/`, `docs/` and `.ai/` for the confirmed show. Only finding 2.

## Commands

- `./gradlew --no-daemon :producer:test :contract-tests:jvmTest :producer:detekt`: exit 0.
- `./gradlew --no-daemon :producer:test --tests '*ZzProbeTest' -i` on the head, and with `producer/src/main` from the base: exit 0 for the final runs.
- `./gradlew --no-daemon :producer:test --tests '*LiveScreenConfirmedShowTest'` for the base code and four breaks: exit 1 each, as expected.
- `python3 .ai/scripts/check-links.py`: exit 0. `python3 .ai/scripts/sync-agents.py --check`: exit 0.
- `./gradlew build -x functionalTest --continue --configuration-cache`: exit 1, two failing tests.
  - `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache": the known failure when run as root.
  - `SsrScreenViewportTest`, "given a later error with the same reason, when retried, then it opens again", in `:consumer`: `IllegalStateException` at `TestMainDispatcher.kt:72`. The delivery does not change `consumer` or `core`. `./gradlew :consumer:jvmTest --rerun --tests '*SsrScreenViewportTest'` passed 3 times of 3 (exit 0). It looks flaky and may deserve an item.

## Skipped and open

Nothing on a device. No open questions. There is no worker report for this item.
