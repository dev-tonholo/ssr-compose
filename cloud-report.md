# Run report: report-queue-flake (item #35)

## Result

The test is wrong and the producer is right. A real app could never have seen an extra frame here: the second frame is the correct answer to a report that measured the Card, and only the test's made-up "unknown" ids named it by accident.

Work branch: `crew/report-queue-flake`, from `9aaa610acb795737d6fe3f8f685c1998ca2d1c37`.
Commit and last code commit: `test(producer): keep the unknown report ids apart from the ids Compose gives`.
Only `LiveScreenReportQueueTest.kt` changed. No producer code changed.

## Cause

- `LiveScreenReportQueueTest.kt`, line 53 on the base, had `UNKNOWN_ID_OFFSET = 1_000`. Line 223 gave the 10,000 filler measurements the ids 1000 to 10999.
- A node id in the document is the Compose semantics id (`ScreenReader.kt` sends it as the component id). Compose 1.13.0 takes it from one counter for the whole process: `SemanticsModifierKt.generateSemanticsId` is `AtomicInteger.addAndGet(1)` on a static field (read with `javap -c`).
- Each screen of earlier tests moves the counter. Once the Card's id is 1000 or more, one filler measurement names the Card. The producer applies it, as `messages.md` rule 5a asks, and sends the Card as measured.
- The test's observer count stayed 31, because the other 9,999 ids are still unknown. So only the frame check failed.

Printed proof, first and second frame of one failing run (root id 1009):

```
FIRST Sent(revision=1, ... Component(id=1011, width=0.0, height=0.0, name=Card, measured=false) ... pending=true)
NEXT  Sent(revision=2, ... Component(id=1011, width=120.0, height=40.0, name=Card, measured=true) ... pending=false) unknown=31
```

The differing fields are `width`, `height`, `measured` and `pending`. 120 by 40 is `CARD_WIDTH_DP` by `BASE_HEIGHT_DP`, the size of the filler measurements. In the later failures the Card id was 1025, 1039 and 1053.

This also explains why the class alone in a fresh JVM passes (the counter is still low). That full builds mostly pass because the counter is often past 10999 by then is my inference. I did not measure it.

## Repair

The filler ids are now -1 to -10000. The counter starts at 0 and adds 1, so it gives positive ids only. Other tests here already use negative ids for absent components. No assertion changed.

This is a repair of the test setup, so there is no new test. The loop below is its red and green proof.

## Loop and filter

The loop was a throwaway test that called the four tests of the class 200 times in one JVM. It is not committed.

- Before: 129 of 200 runs failed, all in "given a held scene thread, when unknown-id reports force compaction, then observer fires per call". The first failure was at run 71 (counting from 0), and every later run failed. The message was `app.cash.turbine.TurbineAssertionError: Unconsumed events found`.
- After: 0 failures in 200 runs.
- Filter `--tests '*FrameNumbering*' --tests '*LiveScreen*' --tests '*ProducerSession*' --rerun` after the change: 8 of 8 runs exited 0.

## Break

In `ReportApplier.notifyObservers` I replaced `repeat(times = 1 + extra)` with `repeat(times = 1)` for unknown components. The repaired test failed, then I undid the change with the reverse edit.

```
assertEquals(expected = OVER_BOUND_CALLS, actual = observer.unknownComponents)
expected 31, actual 1
```

## Commands

All Gradle commands ran with `--configuration-cache` and `LANG` and `LC_ALL` set to `C.UTF-8`.

| Command | Exit code |
|---|---|
| `./gradlew :producer:test --tests '*LiveScreenReportQueueTest' --rerun`, first tries | 1, Maven Central answered 429 (three times) |
| the same, after waiting | 0 |
| `./gradlew :producer:test --tests '*ZzLoopTest' --rerun` before the change | 1 (the expected red) |
| the same after the change | 0 |
| the filter, 8 times | 0 each |
| the class with the break | 1 (the expected red) |
| `./gradlew :producer:check :contract-tests:check` | 0 |
| `./gradlew build -x functionalTest --continue` | 1, only the known failure below |
| the same, earlier tries | 1, Maven Central answered 429 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the run is root.

## Other tests with the same weakness

None found. I searched `producer/src/test` and `contract-tests` for hand-picked measurement ids. The other absent ids are negative. `ProducerSessionTest` sends id 1, but it opens no screen. `MeasuringEventQueueTest` has no scene.

## Skipped

Nothing that needs a device applies to this change.

## Noticed and not changed

- `testLiveScreen` takes its frame time from the real clock. It did not cause this failure.

## Open questions

None.
