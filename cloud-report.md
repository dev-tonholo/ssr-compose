PASS

# Review of 386-load-arrivals

Head 15e3e973, base fb75ea90. No critical, major or medium finding.

## Findings

1. Minor, `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/Arrivals.kt:11`: the 95th and 99th percentile of the arrival line are not tested. With `HIGH = 0.5`, and again with `HIGHEST = 0.5`, all harness tests pass, because every wait in the arrival tests is the same. A swapped or wrong percentile would reach the figures that are recorded. Fix: one test with different waits that reads both.
2. Nit, `Arrivals.kt:22`: "screens a second" is count divided by the span from the first planned time to the last screen. When the rate is held, it reads above the rate by about n/(n-1). A probe with 3 immediate screens at rate 2 printed `3.0 screens a second`. The real run at rate 20 printed 20.2. Small at the default counts. Fix: say so in the KDoc, or add one planned gap to the span.
3. Nit, `Arrivals.kt:14`: SC-005 says "under 1 second". A first screen of exactly 1000 ms is counted as met (probe).
4. Nit, `specs/001-consumer-catalog-bridge/tasks.md:136`: a comma is missing in "for each stage first screen times". `quickstart.md:213` reads "first screen times from those times".
5. Nit, `LoadRun.kt:17` and the `loadTest` task description in `producer/build.gradle.kts`: both still say the run is about stages and memory only.
6. Nit, `LoadSettings.kt:20`: `arrivals` without `rate` is ignored with no word, while an unknown key is refused.

## The five points

1. Both parts were read commit by commit. Part 1 (fb75ea90..4fd89db9) is 378 changed lines and part 2 (4fd89db9..15e3e973) is 281. Both are under 500.
2. `check` depends on `loadHarnessTest`. The old tests of `LoadRunTest` changed only by the new `write` argument, and they use the empty screen, so they check the same things. The new tests run on virtual time. With 4 busy loops on the 4 cores, 5 runs with `--rerun` all passed: 29 tests, 4.2 to 4.6 s of test time each.
3. The time counts from the planned time. A break that counts from the real start fails `given a session that opened late`. A server that falls behind shows in the figures (see the run at rate 200 with 2000 arrivals). By hand, for waits 10, 20, 30, 40 ms the line must give median 20, 95th 40, 99th 40, longest 40, and it does. The nearest rank in floating point matches the exact rank for shares 0.5, 0.95 and 0.99 for every size from 1 to 100,000.
4. A session with no screen ends the run after 1 minute from the last opening, with `LOAD PROBLEM: session N got no screen within 1m` and exit status 1. No arrival line and no state write line are printed then. Covered by `given an arrival that gets no screen`, which fails when the limit is removed.
5. Long runs on this machine (4 cores, 2 GB heap), all exit 0:

| Arguments | First screen median / 95th / 99th / longest | Over 1 s | Screens a second | State write, last after | Held |
|---|---|---|---|---|---|
| sessions=60 stage=20 rate=20 arrivals=100 | 12 / 14 / 16 / 17 ms | 0 | 20.2 | 95.2 ms | 160 of 160 |
| sessions=60 stage=20 rate=200 arrivals=100 | 224 / 374 / 440 / 445 ms | 0 | 106.3 | 79.9 ms | 160 of 160 |
| sessions=1000 stage=500 rate=100 | 328 / 1114 / 1145 / 1219 ms | 94 | 89.2 | 948.2 ms | 2000 of 2000 |
| sessions=1 stage=1 rate=200 | 3904 / 8572 / 9286 / 9412 ms | 1853 | 103.1 | 956.0 ms | 2001 of 2001 |

The first two agree with the worker's report (16 and 320 ms median, 92.6 screens a second, about 100 and 121 ms to the last session), within what two machines differ. The worker's figure for the fake apps' part of a state write was not measured again.

## The checks of the task

- Item brief: every line is done. The third commit in part 1 is explained. Nothing outside the load test, `Latencies` and the two spec files changed.
- Callers and readers: `countUp` now returns the count and its two users take it. `latencies()` gives the same values through `percentile`. A problem releases both waits (screen and count). No fault found.
- Breaks, each made once on the head and undone:

| Break | Result |
|---|---|
| wait for the screen before | `next one opens on time`, `expected: <[500, 500]> but was: <[5000, 5000]>` |
| count from the real start | `counts from its planned time` fails |
| not met is a problem | `not met and still passes`, `expected: <0> but was: <1>` |
| always run arrivals | 8 tests fail; one older test hangs under this break, and I stopped that test worker |
| never say met | `says SC-005 is met` fails |
| wait without a limit | the three "gets no screen" and "never gets it" tests fail |
| count the warm-up writes | `warm-up writes` fails, line says 25 writes |
| SC-005 limit of 2 s | `not met and still passes` fails |
| one second of arrivals by default | `expected: <200> but was: <20>` |
| a problem does not end the wait | `breaks at a write` fails |
| write on the empty screen | `empty screen` and others fail |
| held line without arrivals | `not met and still passes` and `arrival with no screen` fail |
| span up to the last planned time | `screens a second` fails |
| 95th, 99th read as the median | nothing fails (finding 1) |

- Commits: `./gradlew :producer:loadHarnessTest :producer:detekt` exit 0 on b7eb97bb, 57db5fd0, 4fd89db9, 8c781c3e and 15e3e973. `./gradlew :producer:test --tests '*LatenciesTest'` exit 0 on b7eb97bb.
- Rules: the five messages are one line with no trailer, author and committer are the owner. No `!!`, wildcard import, `java.util.concurrent` or new comment in the diff.
- Documents: `quickstart.md` and T129 match the behaviour, apart from findings 4 and 5. No other text in `specs/`, `docs/` or `.ai/` became wrong.

## Commands

- `./gradlew build -x functionalTest --continue --configuration-cache` on 15e3e973: exit 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache".
- `python3 .ai/scripts/check-links.py`: exit 0. `python3 .ai/scripts/sync-agents.py --check`: exit 0.
- Every Gradle command had an init script outside the repository that adds the Google mirror of Maven Central. The first try without it failed to resolve two Kotlin artifacts.

## Skipped

The run with 10,000 sessions and anything on a device or emulator.
