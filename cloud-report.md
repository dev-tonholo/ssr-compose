PASS

# Review of `test/386/load-run` at 953c0e14, base 8cc24ef

The nine findings of the first review are repaired. I found no critical, major or medium fault. I did not find a way for a run with the real producer to say "SC-011 met" or exit 0 when it should not. The findings below are minor or nits and do not block.

All paths are under `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/` unless they say otherwise.

## Findings

1. Minor. `LoadRun.kt:65`, `HeldSessions.kt:31`. `count` drops a session when its job stops being active. The problem is reported only when the job completes. If a session ends slowly in that window, the ramp opens one more in its place, and the summary can be read before the problem. Probe: I cancelled session 22 after the second stage, with a `finally` that takes 3 seconds. A third stage opened, the run printed `held 6 of 6`, no `PROBLEM`, `status=0`. With 10,000 asked and `rows` that would print "SC-011 met". Only an external cancel of the session's job gives this state. By reading `ProducerSession` and `Conversation`, the real producer does not do that, and only the harness holds the job. Fix: in `conclude`, fail the run when `held.size` and `held.count` differ and the harness did not close the difference.

2. Minor. `specs/001-consumer-catalog-bridge/research.md:4385`. "0.2% of a `rows` session and 3% of an `empty` one" holds only for live heap (814 KB and 55 KB). The program prints 1,099 KB and 324 KB per session, heap and native together, so the share of an `empty` session is about 0.5%. The sentence does not say it means heap. Fix: say "of the live heap of".

3. Nit. `research.md:4393`. "A run that asked for 10,000 sessions and did not meet SC-011 ends with status 1." A run with `screen=empty` that stops short ends with 0, because it is "not checked". Seen: `sessions=10000 screen=empty` with a 96 MB heap held 1,000 and exited 0. The sentence before it names the `rows` screen, so a careful reader gets it right.

4. Nit. `research.md:4387`. The list of reasons for a ramp stop leaves out the resident limit (`resident=`, 22,000 MB by default, 40,000 in the full run command). Seen: `resident=1` held 0 of 200 with "stopped for the memory of the machine".

5. Nit. `LoadRun.kt:56`. `held.close(count = held.count)` closes the newest sessions. If one session ends during the warm up, the oldest one stays open and is counted. Probe: session 10 ended in the warm up, and the run printed `held 1 of 6` although no stage ran. It exits 1, so nothing passes by it. Fix: close `held.size`.

6. Nit. `HeldSessions.kt:31`. `held N of M` counts a session that never answered, since it is still active. Probe: `held 2 of 6` with session 22 silent. It exits 1.

7. Nit. `LoadRun.kt:40`. If the events collector stops, nothing notices. A fake `events` flow that completes, or that throws, gave `status=0`. The real flow is a `SharedFlow`, which never completes.

8. Nit. `LoadRun.kt:100`. `swapped` is set only at stage readings. Swap that starts after the last reading shows in the summary's environment line and does not change the verdict. Probe with a fake host: summary "swap in use by this process 5 KB", verdict unchanged.

One point from reading only, not run: the default floor is 6,000 MB plus a 500 MB margin. On a machine with less free memory, the small run of `quickstart.md` section 8 stops short of 300 sessions, or the guard ends it with status 3.

## The nine findings of the first review

| # | Verdict | My proof |
|---|---|---|
| 1 | Repaired | With the client's report removed, all harness tests passed. With the events report removed, they passed too. So either text alone satisfies the assertion. 20 quiet and 20 busy runs, 0 failures |
| 2 | Repaired | Real run `sessions=10000 stage=2500 screen=empty floor=1500 margin=1500`: held 10000, "SC-011 not checked", exit 0. Ignoring the screen in the verdict fails its test |
| 3 | Repaired | `-PloadHeap=256m sessions=10000`: held 200, "SC-011 not met", `BUILD FAILED`. Plain `java` exited 1. "Never fail" and "fail on any stop" each fail one test |
| 4 | Repaired | My probe, `withTimeout(2.seconds)` around one `serve` with a slow memory read: `PROBLEM: session 22 ended early: TimeoutCancellationException`, held 2 of 6, status 1. Ignoring `CancellationException` again fails the self-cancel test |
| 5 | Repaired | "`ended` never reports" fails three tests. "Swap condition always true" fails the swap test |
| 6 | Repaired, see finding 2 | The sentence is in `research.md`. I did not measure the 1.5 KB again |
| 7 | Repaired | The 300 run prints the per session line beside 2867 KB and the "not checked by this run" line. Taking the figure from the slope fails its test |
| 8 | Repaired, see findings 1, 5 and 6 | Probes printed `held 5 of 6` and `held 2 of 6` after an end. `count = held.size` fails its test |
| 9 | Repaired | The line is gone from `quickstart.md`. `check-links.py` passes |

## The points to look at first

1. See the table above.
2. A session that ends while a stage's memory is read: status 1. One that ends after the last stage and before the summary: status 1, and only the slow end of finding 1 gets through. A stopped events collector: finding 7. A screen replaced after the last session answered (a real `ScreenStopped`): status 1. A session that never answers, in a stage or in the warm up: status 1 after 1 minute.
3. `held.size` is used for the guard's "every 25 sessions" check and for nothing that changes a verdict. The warm up case is finding 5. `close` cannot take more than `held` holds, since `count` is never above `size`.
4. I found no hang or flake. `FakeEndingProducer` ends its session only when a later one is asked for, so the ending number must stay inside a stage, which it does. `loadHarnessTest --rerun` failed 0 of 20 times quiet, and 0 of 20 times while the full check ran in the same machine (load average up to 13). The longest harness test took under 2 seconds in the quiet runs.
5. Heap and arguments reach the JVM: the printed flags showed `-Xms2g -Xmx2g` and `-Xms256m -Xmx256m`. `check` and `build` with `--dry-run` list `loadHarnessTest` and neither `loadTest` nor `loadTestArgs`. `loadTest` stored and reused the configuration cache. `loadTestArgs` with the configuration cache was up to date and reused it on the second call. The `java @producer/build/load-test/java.args` command ran, with exit 0 and exit 1 as expected.
6. Findings 2, 3 and 4. The other sentences match the code and the runs, apart from one detail: with `screen=empty` the client opens the `empty` screen, which carries no number. The full run itself has not happened, and the text says so.

## The review checklist

1. The repair brief is done. Moving the two tasks was not needed, since `4f265db9` never had them. Nothing outside the scope changed. The first three commits end at `1b114428`, as the prompt says.
2. Callers and readers of the changed functions are covered by the probes above.
3. Each probe was a throwaway test file, run once and removed.
4. Each break was made alone, with `loadHarnessTest --rerun`, and undone. All failed the test named for it, except the two breaks of finding 1, which are meant to pass.
5. `:producer:check`, with detekt, exited 0 on each of the five commits.
6. No `!!`, wildcard import, `java.util.concurrent`, `synchronized`, `@Suppress`, em dash or long line in the change. Commit messages are one line with no trailer.
7. `plan.md`, `quickstart.md`, `research.md` and `tasks.md` were searched for "loadTest" and "SC-011". I found nothing stale beyond the findings.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:check --continue --configuration-cache` on `4f265db9`, `1f1ad3ea`, `1b114428`, `167a69c0`, `953c0e14` | 0 each |
| `./gradlew :producer:loadHarnessTest --rerun`, 20 times quiet | 0 each |
| the same, 20 times beside the full check, from a second worktree | 0 each |
| `./gradlew build -x functionalTest --continue --configuration-cache` on the head | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root) |
| `./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100"` | 0, held 300, 1186 KB in use per session, SC-011 not checked |
| `./gradlew :producer:loadTest -PloadHeap=256m -PloadArgs="sessions=10000 stage=100"` | 1, build failed, held 200, SC-011 not met |
| `./gradlew :producer:loadTest -PloadArgs="sessions=10000 stage=2500 screen=empty floor=1500 margin=1500"` | 0, held 10000, SC-011 not checked, 647 s |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Nothing that needs a device was run. A 10,000 run with `rows` does not fit this machine, so the "met" line was checked only through `sessionsVerdict`. No claim is made about SC-011.

## Open questions

- Should finding 1 be repaired before the pull request? Choice taken: it does not block, because the real producer cannot reach it as far as I read.
