CHANGES REQUESTED

# Review of `test/386/load-sessions` at 4fd8d59, base b233fb2

All paths below are under `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/` unless they say otherwise.

## Findings

1. Major. `LoadRunTest.kt:46` fails at times, so `check` and `build` fail at times. `./gradlew --no-daemon :producer:check` on the head exited 1. `loadHarnessTest --rerun` then failed 2 of 8 times. The client reports "was refused" and the events collector reports "the producer reported Refused(...)". The first one wins. The second text has no lower case "refused", so the assertion fails. Fix: assert on `CatalogVersionNotSupported`, which both cases must name, or make one source report first. The client text already names the kind.

2. Major. `SessionsVerdict.kt:7`, `LoadRun.kt:105`. The verdict ignores the screen. `./gradlew :producer:loadTest -PloadArgs="sessions=10000 stage=2500 screen=empty"` printed `LOAD held 10000 of 10000 sessions with the empty screen` and `LOAD SC-011 met for one catalog version`, exit 0, on this 16 GB machine. An empty screen has no text that carries the session number, so "without mixing up any two apps" is not checked. It costs 54 KB of heap per session against 814 KB for `rows`, so it says nothing about the screen the design measures. Fix: say "SC-011 not checked" for any screen but `rows`, with a test.

3. Medium. `LoadRun.kt:106`. A run that fails SC-011 exits 0. `./gradlew :producer:loadTest -PloadHeap=256m -PloadArgs="sessions=10000 stage=100"` printed `held 200 of 10000`, `the ramp stopped for heap` and `SC-011 not met on this run`, and ended `BUILD SUCCESSFUL`. A throwaway test with a host that refuses after 50 gave `status=0` too. Design section 2 says 1 when a check failed, and section 7 makes SC-011 a checked row. The full run uses `set -o pipefail`, which then sees success. Fix: return 1 when the verdict is "not met". Keep 0 for "not checked".

4. Medium. `HeldSession.kt:46`. A session that ends with a `CancellationException` which the harness did not cause is counted as held. Probe: a `Producer` that wraps `serve` of one session in `withTimeout(2.seconds)` ran with `sessions=30 stage=10`. The session ended during the ramp, and the run printed `held 30 of 30`, no `PROBLEM`, `status=0`. With 10,000 asked this prints "SC-011 met". The stage figure also divides by the dead session. The real producer is not known to throw this today, so this is a hole in the check, not a seen failure. Fix: ignore the end only when `closing` is set or the run's scope is no longer active.

5. Medium. No test guards two things the verdict rests on. I replaced the early-end check in `HeldSession.ended` so that it never reports: all harness tests passed. I replaced `&& !swapped` in `SessionsVerdict.kt:9` with a condition that is always true: all passed. Fix: one test for a session that ends early, one for a swapped run.

6. Minor. The report does not name the client's share of the memory figure, and neither does the landed text in `research.md`. Figures are under point 2 below.

7. Minor. Design section 7 says memory per session is "reported beside the budget" of 2,867 KB in use after a collection. The program prints no budget and no per-session "in use after a collection". It also does not say which limits are not checked (the budget, SC-005, SC-010, idle frames). The only verdict line is about SC-011, and it names the ten versions only when 10,000 were asked.

8. Minor. `HeldSessions.kt:30`. An ended session stays in `held`. After a problem, the `held N of M` line and any stage read at that moment still count it. The run does exit 1. Seen in the probe of finding 4 for the count; for the problem path this is from reading the code.

9. Minor. `specs/001-consumer-catalog-bridge/quickstart.md` section 8. Merged with `origin/main` (8cc24ef), the text keeps "Not built yet (T103): there is no `loadTest` task." above the new paragraph. Checked with `git merge-tree`. Delete that line on rebase. `main` now has one `HOME` again. I did not build the merged tree.

## The seven points

1. Can it pass without the sessions. Yes: findings 2, 3 and 4. These cases are handled, each shown by a run:
   - A client that never gets its first document: `status=1`, "1 session did not answer within 1m".
   - A screen the producer lacks: `status=1`, `ScreenNotRegistered`.
   - A `serve` that returns early: `status=1`, "session 1 ended early".
   - A heap that runs out: `-PloadHeap=96m ... stage=500`, java exit 3, Gradle exit 1, no verdict line.
   - The host guard: `floor=100000`, `MEMORY STOPPED`, java exit 3, Gradle exit 1, no verdict line.
   - A kill by the system's OOM killer was not tried.
2. Memory. Each stage is read after 10 collections. Only the warm-up sessions are closed, and they are gone before the base. Dead sessions can be counted (findings 4 and 8). The client's memory is not taken out and not named. By hand: a `LoadClient`, its own codec with its own `Json`, an unlimited channel with one segment, a flow, a `HeldSession`, a state flow, a deferred and a pair come to about 1 to 2 KB. A probe that kept 4,000 clients after they decoded and answered real frames measured 1,477 bytes each (`rows`) and 1,304 (`empty`), without `HeldSession`. So about 0.2% of 814 KB and about 3% of 54 KB. Decoded documents are garbage and are collected. The design's "under 2 KB" holds.
3. Verdict. It compares the sessions held with 10,000, and swap with zero. A problem replaces the verdict with `PROBLEM` and status 1. It compares no memory figure with any limit (finding 7).
4. Clients. The consumer library sends `Introduce`, `OpenScreen` and `ScreenApplied` for these screens. It sends `ComponentMeasured` only for app components, which neither screen has, and `DeviceChanged` only on a change. The fake client matches, so it does not make a session cheaper in messages. It acknowledges at once, which the design names.
5. A stopped run. Server and clients live in one JVM, so ending it ends them. In the harness, `supervisorScope` cancels the sessions when `run` throws. I stopped a `./gradlew :producer:loadTest` with `timeout`, and `pgrep -af SessionLoadKt` then found no process. Ctrl-C on a plain `java` run was not tried.
6. Gradle. `check --dry-run` and `build --dry-run` list `loadHarnessTest` and not `loadTest`. `loadTest` has no outputs, so it runs each time. `loadHeap` reached the JVM as `-Xms96m -Xmx96m`, and `loadArgs` with a double space worked. `loadTestArgs --configuration-cache` wrote the flags, class path and main class with no heap size, and was up to date on the second run, which is right for a file writer.
7. Production code. Nothing under `producer/src/main`, `core` or `consumer` changed. In `producer/src/test` only visibility and `ProcessMemory.swappedKb()`.

## The review checklist

- Scope: slice 1 is built. The missing part is in finding 7.
- Breaks: each of the eight design tests and the four extra tests failed under a break of the code it protects. The refused-app test also failed once under an unrelated break, which is finding 1.
- Commits: `:producer:check --continue` exited 0 on d1bb26b, 22057de, 586ad9d, c1c8525 and 2abf3c4, one by one. The head adds docs only. The refused-app test passed these times by chance.
- Rules: commit messages are one line with no trailer, author and committer are the owner. No `!!`, `@Suppress` or `java.util.concurrent` in the new source set.
- Documents: finding 9. `research.md` does not give the command of the full run (design section 9), which is a nit.

## Commands

| Command | Exit |
|---|---|
| `./gradlew --no-daemon :producer:check` on the head | 1, finding 1 |
| `./gradlew :producer:loadHarnessTest --rerun`, 8 times | 0 six times, 1 twice |
| `./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100"` | 0, held 300, 814 KB heap and 307 KB native per session, SC-011 not checked |
| the 10,000 `empty` run of finding 2 | 0 |
| the heap stop, OOM and guard runs above | 0, 1, 1 |
| `-PloadArgs="sessions=20 rate=1"` | 1, "Unknown argument 'rate'" |
| `./gradlew build -x functionalTest --continue --configuration-cache` on the head | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

All probes and breaks were removed, and `git status` was clean after them. Nothing that needs a device was run. No claim is made about SC-011.

## Open questions

- Should a heap or memory stop in a run that asked for fewer than 10,000 sessions exit 0? Choice taken: yes, as the design says, since no limit is checked.
