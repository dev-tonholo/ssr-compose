CHANGES REQUESTED

Review of `test/386/state-write` at `7d30a03b` against `b44f0996`, with `test/386/arrivals` (`6c514a13`) judged alone too.

The program does what the item asks. Every command ran. No line I found can say that SC-005 or SC-011 holds when the run did not show it. What blocks is that several printed figures can be broken with every test green, and one new test is flaky.

Paths below are under `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/`.

## Medium findings

### 1. The test of "most waiting at once" passes when nothing ever stops waiting

Branch `test/386/arrivals`. `HeldSessions.kt`, the `invokeOnCompletion` line in `arrive`; `ArrivalsTest.kt`, "when counted, then the most waiting is given".

- Case: delete `session.answered.invokeOnCompletion { waiting.update { it - 1 } }`. The figure then prints the number of sessions opened (100 or 1,000) as "most waiting at once".
- Proof: with that line deleted, `:producer:loadHarnessTest` exits 0. The test serves all three sessions so slowly that the right answer equals the number opened.
- Fix: add a case where each session is answered before the next is due (pause 10 ms at rate 20) and expect 1.

### 2. "Times not valid" is not tested on the state write lines

Branch `test/386/state-write`. `StateWritePhase.kt`, the two `report.time` calls; `LoadRunArrivalTest.kt`, "given a machine that is not idle".

- Case: change both calls to `report.line`. A busy machine then prints write times with no warning.
- Proof: exit 0. The fixture uses the empty screen, so no write line exists, and the `"got the new value"` entry in the test's filter matches nothing.
- Fix: run that test with `screen = Rows`, and assert that at least one write line was seen.

### 3. No test checks which percentile SC-005 is judged on

Branch `test/386/arrivals`. `ArrivalPhases.kt`, `Arrivals.text()`.

- Case: judge `waits.percentile(share = MEDIAN)` instead of the 99th. A stage with a median of 100 ms and a 99th percentile of 5 s then says "SC-005 not ruled out".
- Proof: exit 0. `FirstScreenVerdictTest` tests only the comparison, and `LoadRunArrivalTest` accepts any line with `"SC-005 "`.
- Fix: a test of `ArrivalPhases.openStage` with a fake clock where the median is under 1 s and the 99th percentile is over it, expecting "cannot hold".

### 4. "The held sessions leave" is not checked

Branch `test/386/arrivals`. `LoadRunArrivalTest.kt`, "then the held sessions leave and as many arrive at once"; `ArrivalPhases.kt`, `held.close(count = leaving)`.

- Case: delete that call. The burst then adds up to 300 sessions on top of the held ones. At 10,000 it measures new screens on 10,300 sessions, in a heap sized for 10,000.
- Proof: exit 0. The "held 20 of 20" that the test reads is counted before the timed phases.
- Fix: assert the number held after `newScreens`, for example through the next "hold" or write line ("20 of 20 sessions got the new value").

### 5. A PhaseMeter test is flaky

Branch `test/386/arrivals`. `PhaseMeterTest.kt`, "given work on the scene thread, when a phase is metered, then its time includes that".

- Seen: it failed once (`AssertionFailedError at PhaseMeterTest.kt:44`) in a run whose only change was `clients = Duration.ZERO` in `PhaseMeter.kt`, which this test does not read. About 30 full harness runs in all.
- Likely cause (inferred, the message of that run was overwritten): the test before it names its thread `metered-scene` too, and `use` closes it without waiting. `PhaseMeter` adds up all live threads of that name and subtracts, so a thread that ends during the phase takes its time out of the result. The assertion needs `>= 300 ms` with no margin.
- Proof of the mechanism: a probe with two threads of one name, where the old one had used 20 ms and ended during the phase, read `277.6 ms` for 300 ms of work. 40 repeats of the two real tests did not reproduce the failure.
- Fix: give each test its own thread name. The product has one scene thread that never ends, so `PhaseMeter` itself is right.

## Minor findings

1. `LoadClient.kt`, `send`: the brief asks for the time of a screen before decoding. Taking `timeSource.markNow()` after the decode passes every test (exit 0).
2. `PhaseMeter.kt`, `metered`: with `sceneThread = after.sceneThread` or `process = after.process` (totals, not differences) every test passes. The printed times would then be cumulative.
3. `HoldPhase.kt` and `StateWritePhase.kt`: removing `if (problems.first != null) return` from the hold, or `&& problems.first == null` from the write loop, passes every test. Removing `held.checkedCount()` after `timedPhases` in `LoadRun.kt` also passes (a session that ends early is still reported by `HeldSession.ended`, so this one may be redundant).
4. `LoadRunArrivalTest.kt`, "then its stages print their memory and no time": it passes with `report.stage(reading)` removed. Other tests catch that break, so only the name claims too much. The brief asked for "its memory lines are the same as before".
5. `ArrivalPhases.newScreens`: if `mayOpenAfter` refuses during the burst, the run goes on and exits 0. Probe (refuse from 5 held, after the hold): `new screens: 5 of 20 sessions arrived`, then `write 1: 5 of 5 sessions got the new value`, then `held 20 of 20 sessions ... the ramp did not stop early`. Only 5 were held at the end. In a full run SC-011 would still say "met", which the ramp did show, but the write times would be for fewer sessions with no reason given. Fix: a line that says the burst was refused.
6. `ArrivalPhases.openStage`: a stage line does not say how many sessions it covers, and a stage that a refusal cut short still judges SC-005. Probe: stage 2 opened 1 of 3 sessions and printed `p99 6 ms ... SC-005 not ruled out`. The next memory line gives the total held, so a reader can work it out.
7. `design/T129-load-test.md`: "every line with a time says that the times are not valid" is false for `stage N: ... read in 2708 ms` and `hold: 300 sessions for 1m ...`. Say "every line with a measured duration of a phase", or mark the memory line.
8. `LoadClient.introduce` encodes the introduction outside `ClientWork`, so the fake apps' share leaves it out, while the design says the time spent in the client is added up. The share is also of the whole process, with garbage collection and the compiler threads in it: it was 1% to 4% in arrival phases and 8% to 19% in the writes.

## Nits

- `Host.kt`: one more callback (`loadAverage`) in a data class that already bundled them.
- `hold=0` prints `0 frames sent` and passes although nothing was watched.

## The figures (point 1)

- First screen: from the due time (`start + index / rate`) to the entry of `LoadClient.send` for the first `Screen`. Right. "The server's share only" also holds the fake app's own work (the introduction, decoding `Accepted`, encoding `OpenScreen`) and the decoding of other fake apps that keeps threads busy. It can only make the time longer, so the verdict stays safe.
- Scene thread time: the difference of the thread's processor time over the phase. Right. The phase ends at the last answer, so the last acknowledgements may fall in the next one.
- Fake apps' share: see minor 8.
- Most waiting at once: sessions opened and not yet answered, sampled when one is opened. A probe with a slow producer and a fake clock gave the expected 2.
- State write: from just before `countUp` to the entry of the last `send` with a higher count. Right. In all my runs with rows, several writes said that the clients disturbed the times, so "last" and "sessions a second" are upper and lower bounds there.
- Load average: the value printed at the end of a phase is a one minute average, so it includes earlier phases. Only the value at the start decides "not valid". One run started at 0.85, reached 1.08 and marked nothing before its last lines. The brief asked for this.

## SC-005 and SC-011 (point 2)

`firstScreenVerdict` never says "met". A session that does not answer fails the run and prints no percentiles. A refused app, a problem in any phase and a timeout give status 1 and no SC-011 verdict. Lines printed before the problem stay, followed by `PROBLEM:`. A rate that the harness cannot keep still counts from the due time. The gaps are minor 5 and 6, and the start-only load average.

## Ten thousand sessions (point 3, read only, not run)

I found nothing quadratic. `HeldSessions.count` walks the list, but only once or twice for each stage. Lists, `joinAll`, `awaitAll` and the percentile sorts are linear or `n log n`.

Questions, not findings:

- A write makes all 10,000 fake apps decode and check a document on `Dispatchers.Default`, which also runs `SnapshotNotifier` and the sessions. I expect the "disturbed" line, so the write times are then not the server's alone.
- The stop rule keeps the heap under 85% during the ramp only. The writes allocate 10,000 documents on top of it, and I do not know if the collector then takes a large part of "last". The line prints the collection time.
- The documented full run has no `rate`, and now also holds for 60 s and writes three times.

## The hold (point 4)

I found no other frame that can still be on its way. Each open waits for the first screen, `Answered` comes before it, a frame is counted before it is answered, and a screen with no new document sends nothing. All holds in my runs counted 0.

## Real time and real threads (point 5)

- `:producer:loadHarnessTest --rerun` 10 times beside a loop of `:producer:check --rerun-tasks` (load 5 to 8): 10 of 10 exit 0, and 6 of 6 checks exit 0.
- 5 more times beside 12 busy processes (load 10 to 14): 5 of 5 exit 0.
- The one failure seen is medium 5.
- "Given a frame during the hold" gives the frames 1 s to arrive. It never failed here.

## Breaks (point 6)

Each break was applied in a second worktree, the harness tests were run, and the file was restored.

| Break | Result |
|---|---|
| `report.stage(reading)` removed | exit 1, 5 tests |
| `held.close(count = leaving)` removed | exit 0 |
| waiting count never goes down | exit 0 |
| write lines use `report.line` | exit 0 |
| verdict judged on the median | exit 0 |
| screen time taken after decoding | exit 0 |
| `clients = Duration.ZERO` in the meter | exit 1, only the flaky test above |
| scene thread total, not difference | exit 0 |
| hold runs after a problem | exit 0 |
| no `checkedCount` after timed phases | exit 0 |
| writes go on after a problem | exit 0 |
| process total, not difference | exit 0 |

The break of `clients = Duration.ZERO` also shows that no test checks that the meter passes the fake apps' time on.

## Design notes and commands (point 7)

The design text matches the code except minor 7 and 8. The design paragraph at `6c514a1` fits `test/386/arrivals` alone. All on `7d30a03b`, all exit 0:

| Command | What it printed |
|---|---|
| `:producer:loadTest -PloadArgs="sessions=300 stage=100 rate=10"` | stages p99 19 to 23 ms, hold 0 frames, burst 300 of 300 at 101 a second, three writes to 300 of 300 |
| the same with `screen=empty` | the same phases, `state write skipped: the empty screen has no counter` |
| `:producer:loadTest` | no times for stages, no burst, hold 1m with 0 frames, three writes, SC-005 named as not checked |
| `:producer:loadTest -PloadArgs="rate=10 hold=5"` | hold 5s, burst, three writes |
| `:producer:loadTestArgs`, then `java -Xms2g -Xmx2g @producer/build/load-test/java.args sessions=200 ... hold=2` | hold 2s, three writes to 200 of 200 |

These runs are no result: the machine is a 4 core cloud container.

## Rules (point 8)

The diff has no `java.util.concurrent`, `synchronized`, `!!` or `@Suppress`. The only import from `producer.internal` is `SCENE_THREAD_NAME`. detekt passes. The 8 commits have one line messages with no trailer, by the repository owner.

## Checks

- Item brief: both parts and the named tests are there, and `producer/src/main` did not change. The cap of 300 on the burst has no test, as the worker says.
- Callers and second time: the burst and the writes use new session numbers and a counter that only goes up. I found nothing that breaks on the second write or stage.
- Proofs: probes and breaks as above, all removed. No file of the branch was changed.
- New tests: see the breaks table.
- Commits: see below.
- Rules: see point 8.
- Documents: `quickstart.md` and the design were updated. `git merge-tree --write-tree origin/main 7d30a03b` reports no conflict.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:loadHarnessTest` on the head | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on the head | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew :producer:check --rerun-tasks --no-build-cache --configuration-cache` on each of `687850e`, `104ac4a`, `b76e1e7`, `8f5a9f0`, `36598a2`, `b047d96`, one by one | 0 for all six |

The two documentation commits change only files under `specs/`, so the link check covers them.

## Skipped

Anything on a device, and a run with 10,000 sessions.

## Open questions

- Is a refused burst (minor 5) meant to leave the run passing? Choice taken: minor, because SC-011 counts the ramp.

