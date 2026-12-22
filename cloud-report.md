PASS

Review of `test/372/slow-network-and-peaks`, head `79204510`, base `32636dd5`. No critical, major or medium finding. No phone or emulator was here, so nothing ran on a device.

## Findings

All are minor or nits. None blocks.

1. Minor. `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/DelayedConnection.kt:70-76`. With a delay, a `send` that throws `CancellationException` ends the sender without closing anything. Proof: a probe with a real Netty server, the real producer and a delegate whose `send` throws it. With 150 ms the client got nothing for 8 s and `close` was never called (`closes=0`), until the server stopped. With no delay the client got close 1000 at once. An `IOException` with a delay does end the session, but the sample logs `WebSocket session ended` instead of `failed (java.io.IOException)`, because the failure stays in the sender. The producer's `send` never sees either one. The delegate in the probe is made up: I did not find a case where the real socket throws from `send` and `incoming` stays open. The server went on serving in every case. Suggested fix: call `close()` in a `finally` around the loop in `sendWhenDue`.

2. Minor. Same file, lines 73-75. No test covers the `ClosedSendChannelException` branch. Proof: I replaced the catch with an empty `finally` and all `DelayedConnectionTest` and `SampleNetworkDelayTest` tests passed. Fix: one test with a delegate whose `send` throws it, which asserts that `incoming` ends and the delegate is closed. It can also cover finding 1.

3. Minor. `samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/BenchmarkRun.kt:72`. The process total of the still phase is read before the status changes to `scroll`. The script measures server CPU from status `still` to status `scroll` (`samples/scripts/run-update-matrix.sh`, `run_phases`). So the old column `serverCpuMs/shown` now also counts the server's work while `getMemoryInfo` runs, and `shown` does not. This is from reading the code. The size on a phone is not measured. I expect under 1% on a 60 s phase. Fix: let the app write a status right after the phase ends, and end the CPU window there.

4. Minor. Worker's report, "SC-018, memory and no crash". It compares `heapPeakMb` and `nativePeakMb` to the 16 MB limit one at a time. The criterion has one memory peak. Differences of 10 MB and 10 MB would pass each one and fail together. Fix: the person who runs it adds the two differences, or compares both that sum and `totalPssMb`. `totalPssMb` is one reading at the end of the phase, not a peak.

5. Nit. Same section and the rate section. "Never hangs" and "shows the newest state it can" have no column named. `frameMax` and `changeP95` in the `still` table are the ones to read. Neither is a full proof.

6. Nit. `DelayedConnection.kt:63-68`. With a delay, a refused app gets no reason. Proof: with 150 ms the probe client got only close 1000. With no delay it got the `Refused` frame first. The brief asks that closing drops what waits, and the worker reported this.

## The five points

1. A dropped socket (abort) and a client close while frames waited both ended the session and ran `close`, with and without the delay. The sender is a child of the WebSocket session scope (`Main.kt:37`, the receiver of `delayedBy`). It ends when `serveSampleConnection` calls `close` through `use`, or when the session is cancelled. A second `close` does nothing new: every step in it is safe to repeat, and the probes ran `close` on paths where the socket was already closed. A phone that vanishes without a TCP close was not simulated. No ping is set, so the server keeps such a session as long as it did before this change. A throwing `send` did not crash the server (findings 1 and 2).

2. With no delay, `delayedBy` returns the same object, and the old columns keep their names and order. Keeping the screen on can change an old figure only on a phone whose screen turned off during a run. The still phase has no touches and comes after about 5 s of warm up, so a screen timeout under about 65 s would have stopped frames and lowered `frames` and `shown` in old runs. Such an old figure was wrong, and the new one is right. If the old runs had the screen on the whole time, nothing changes. Screen settings of old runs are not recorded in what I searched. The other change to an old figure is finding 3.

3. The Java heap is read at the same moments as before. The native read adds no Java allocation. `processTotalKilobytes` runs after the frame statistics, latencies, wire totals, GC counts and heap end of its phase are taken, and `frames.clear()` runs after it for the next phase. So it is outside the measured time, except for the server CPU window (finding 3). The harness keeps one record per frame and per tick, so the 16 ms case carries a few MB more than the 1 s case. That is an estimate, and it can only push the result toward a fail. The worker reported it.

4. The clock starts when `SsrScreen` first calls the `connection` factory, before the socket opens. It stops at the first draw of any ticker. A pending document is measured off screen, so the first draw is the first document shown, after its measuring round trip. This matches "accepted and shows its first screen". Process start is not in it. There is no automatic reconnect. A retry tap would not reset the clock. If no ticker is drawn, the run stays in `warming` and the script ends it with a timeout, as before. `checkNotNull` cannot fail, because a ticker is only drawn after a connection. The end is when the draw is recorded, not when it is on the glass.

5. The rate commands answer their part: `shown` of 300 or more, or 60 or more, over 60 s. The SC-005 command answers its part with `firstScreenMs` under 1000. Both run over `adb reverse`, not local Wi-Fi, and the report says so. The memory command needs finding 4. `rows-16` exists on `origin/test/372/probe-screens` as a 1,000-row screen changing every 16 ms, and `rows-1000` is the same screen every 1 s. It must be merged first. Nothing I found stops a 600 s phase: no cap in `BenchmarkPlan`, no time limit in `ProducerLimits`, and the script's wait limit grows with `STILL_SECONDS`.

## The checks of the brief

1. Every item is done. The waiting-update tests named by the worker are at the lines given (I read them, I did not run them on their own). Nothing outside the scope changed. `b0127c6` (screen on) is one commit beyond the four items and is justified. `ProbeScreens.kt` and its test are untouched.

2. Callers and readers followed: `serveSampleConnection`, `ProducerSession`, `Conversation.send`, the script's status polling and table. Findings 1, 3 and 6 come from this.

3. Probes: a temporary `ZzProbeTest.kt` in the server tests, run with `./gradlew -p samples/server test --tests '*ZzProbeTest' -i --rerun-tasks`, exit 0. Its first two runs failed to compile (a missing import, then finding in "Noticed" below). It was removed.

4. Breaks, each undone. Red, on the test named for the reason: delay inside `send`; `close` without `sender.cancel()`, without `delegate.close()`, without `closed.complete()`; wrapper for zero; negative value accepted; native peak as last reading; no native read at the end; last connect counts; last draw counts; an old column removed. Green: the closed channel catch removed (finding 2). I did not repeat the worker's "one coroutine per message" and incoming stamp breaks.

5. Each commit: `./gradlew -p samples/server build` on `795176c`, exit 0. `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` on `736b7a0`, `ee2e92e` and `b0127c6`, exit 0. `7920451` changes only the script: `bash -n`, exit 0.

6. Names, imports, comments, coroutines and one line commit messages with no trailer are in order. No `!!` added. detekt ran inside the builds above.

7. I found no document, ADR, KDoc or task that the change makes wrong. No Markdown file names `HeapSampler`.

## Other commands on the head

| Command | Exit |
|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 |
| `./gradlew -p samples/server build installDist` | 0 |
| `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` | 0 |
| `bash -n samples/scripts/run-update-matrix.sh` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| built server with `SSRCOMPOSE_SAMPLE_DELAY_MS=-1` | 1, with the clear message |

`shellcheck` is not on this machine, so the worker's SC2015 result is not checked. The full library check was not needed.

## Noticed, outside this delivery

A local function declared inside a function in the sample server's test sources made `compileTestKotlin` fail with `IrFunctionImpl ... has no callableId`. A function value in its place compiled. It looks like a fault in the compiler plugin. I did not reduce it or run it on the base.

## Open questions

None that blocks. Choice taken on the lost refusal (finding 6): it follows the brief, so it is a nit.
