PASS

# Review: #223, animating screens (`32636dd5..d90e25d5`)

No critical, major or medium finding. The numbers mean what the table titles say, the run cleans up after a failure, and the new properties behave. Four minor points and nits follow.

## Findings

Paths start at `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/`.

1. Minor, `animation/LoadSession.kt:67`. `DocumentNode.texts()` is a line by line copy of the private function at `testing/ShownText.kt:40`. A change to the node types has to be made in both. Proof: the two bodies are the same. Fix: make the one in `ShownText.kt` internal and use it.
2. Nit, `animation/CaseRun.kt` `writeEveryInterval` and `openEveryInterval`. Both start at the same instant, with 200 ms and 1 s intervals, so every fifth write lands together with the composition of a new screen. This can add to the maximum and the 95th percentile of the write time when the thread is idle (that part is a reading of the code, not measured). At A = 64 it makes no visible difference: with no new sessions the median/p95 were 29/52 and 32/62 ms, with them 31/48 and 32/60. Fix, if wanted: start the opens 100 ms later.
3. Nit, `animation/Latencies.kt`. It has one reader, `CaseResult`, and could move into `CaseResult.kt`. The other new files are fine apart. `CaseRun.window()` is about 35 lines, above the "about 20" of `code-style.md` rule 7.
4. Nit, `internal/LiveScreenWindowTest.kt` new test. Both of the worker's breaks also fail older tests (for the first, many tests time out; for the second, `LiveScreenTest` "given a recomposition that shows the same content" among 12). So the test adds little protection for those two faults. The item brief asked for it, and it states the proven behaviour, so keep it.

## The points to look at first

1. Clocks. Write time starts just before the state write and stops when the client coroutine takes the frame from the channel, before decoding. First screen time starts before the client is built, covers the handshake, and stops the same way. The longest gap is per screen, counts the start and the end of the window, and takes the worst screen. Renders per second counts effect frames in the measured window length, and agrees with documents per second for `text`. Scene busy is the wall time of every task sent to the scene thread. I found no poll, shared buffer or wait that hides a number: with one frame in flight the client has no queue of documents. The waits inside the clocks are the ones production has (the 16 ms pause, the acknowledgement, `Dispatchers.Default` for the snapshot notifier and the session), plus the client's own turn on `Dispatchers.Default`. Times are cut to whole milliseconds, not rounded.
2. Client decoding. It can only take cores and cause garbage collection, or delay an acknowledgement, so in theory it makes waits longer and limits lower, and at saturation a late acknowledgement could make them a little shorter. I probed it: animating clients that read only the revision and reuse the first document. The gc share fell from 3 to 5% to 1 to 2%, but the waits did not move beyond the noise between runs. Write median/p95 in ms, two runs: A = 32 full 3/15 and 10/25, cheap 2/18 and 2/20; A = 64 full 31/48 and 32/60, cheap 45/66 and 32/59; A = 128 full 94/170 and 86/120, cheap 99/177 and 95/146. It does not change an answer. The producer's own encoding stayed in both.
3. Lost or merged writes. They cannot make a time shorter. Each write takes the arrival of the first document that shows it or a later one, and no earlier document can show it. A write that is skipped gets the time of the later document, which is longer. A lost last write ends in the 2 minute timeout.
4. Failed cases. They end cleanly. I injected a failure after the warm up, inside the window, in a new session, in a receiving loop, a `TimeoutCancellationException` in a new session, and a wrong row count at open. `measure()` threw each time, and in the next second the scene thread was busy for 0.2 to 4 ms in total (four live screens would be near 200 ms). All sessions are children of the case's scope. The one scene thread stays by design.
5. Gradle. The properties are set only in `tasks.named<Test>("scaleTest")`. The normal `test` results hold no scale test. With `--configuration-cache`, a changed property gave "cannot be reused because Gradle property 'animationCounts' has changed" and the new values reached the test; the same command again reused the entry.
6. The normal test. 25 reruns of `LiveScreenWindowTest`, 0 failures. It runs on virtual time: "real window" means the production `SendWindow`, not a real clock, so load cannot make it flaky.
7. Files and helpers. Nine new files (eight and the test class). Every helper is used. See findings 1 and 3.

## The checks of the brief

1. Every line of the item brief is done. The difference holds `producer/build.gradle.kts` and tests only, nothing in `producer/src/main`, `research.md` or `tasks.md`.
2. Nothing in production changed, so no caller or reader changes behaviour. `build.gradle.kts` leaves `memoryScreens` as it was.
3. The faults I suspected and probed are in the points above.
4. Break 1 (`awaitWork`, `(readOwed || hasOtherWork())` to `readOwed`): the new test fails at `LiveScreenWindowTest.kt:246` with `AssertionFailedError`; `./gradlew :producer:test --continue` exit 1, 80 of 590 failed. Break 2 (`FrameNumbering`, `!needsCorrection` to `needsCorrection`): it fails with `TurbineAssertionError`; exit 1, 12 of 590 failed. Both undone.
5. Each commit alone: `:producer:test :producer:detekt` exit 0 on `6a2cbf6` and on `d90e25d`.
6. Commit messages are one line with no trailer, author and committer match. I found no `!!`, wildcard import, `java.util.concurrent` or em dash in the new code.
7. No document, ADR or KDoc is made wrong, since behaviour did not change.

The worker's tables agree with the three answers and the sentences drawn from them. The line numbers in the list of fixes that I checked in `LiveScreen.kt` are right. I did not repeat the long matrix.

## Commands

`LANG` and `LC_ALL` were `C.UTF-8`. 4 cores, run as root.

| command | exit |
|---|---|
| `./gradlew :producer:test :producer:detekt --configuration-cache` on `d90e25d` | 0 |
| the short scale run of the prompt, with `--configuration-cache` | 0 |
| the same test with other properties, three runs | 0 |
| `./gradlew :producer:test --tests '*LiveScreenWindowTest' --rerun`, 25 times | 0 each |
| `./gradlew :producer:test --continue` with break 1, then break 2 | 1, 1 |
| `./gradlew :producer:test :producer:detekt` on `6a2cbf6` | 0 |
| probes for failure cleanup and client decoding (throwaway, removed) | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `d90e25d` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full check had one failure, the expected `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root). The `ConfirmedShowContractTest` failure in the worker's report did not come back.

The short scale run (A = 0 and 4, 3 s, 1 run):

| kind | A | ack ms | renders/s | longest gap ms | documents/s | write ms med/p95/max (n) | first screen ms med/p95/max (n) | busy % | gc % |
|---|---|---|---|---|---|---|---|---|---|
| none | 0 | 0 | - | - | 0.0 | 2/12/12 (15) | 12/13/13 (3) | 2 | 0 |
| none | 0 | 50 | - | - | 0.0 | 2/10/10 (15) | 11/16/16 (3) | 2 | 0 |
| text | 4 | 0 | 58.8 | 25 | 235.2 | 1/12/12 (15) | 11/12/12 (3) | 19 | 2 |
| text | 4 | 50 | 19.3 | 55 | 77.3 | 1/11/11 (15) | 11/12/12 (3) | 8 | 1 |
| unchanged | 4 | 0 | 60.6 | 24 | 0.0 | 1/9/9 (15) | 10/10/10 (3) | 8 | 1 |

## Skipped

Device and emulator steps. There is none, and nothing a consumer renders changed.

## Open questions

None.
