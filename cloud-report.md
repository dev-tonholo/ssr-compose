# Load test: first screens at a rate, and the cost of one state write

Both parts are built, pushed and checked. The full check of each part failed only the known root test.

## Commits

Base: fb75ea90. No pull request was opened.

test/386/first-screen-times, 378 changed lines, last code commit 57db5fd0:

- b7eb97bb test(producer): read any percentile of the waits by the nearest rank (cherry-pick of be2f4a01, needed for the 99th percentile)
- 57db5fd0 test(producer): open load test sessions at a rate and time their first screens
- 4fd89db9 docs(spec): describe the arrival rate of the load test

test/386/state-write-cost, on top, 281 changed lines, last code commit 8c781c3e:

- 8c781c3e test(producer): time one state write that every load test screen reads
- 15e3e973 docs(spec): describe the state write of the load test

## Commands

Every Gradle command had `-I <init script outside the repository>` for the Google mirror of Maven Central, after a 429. LANG and LC_ALL were C.UTF-8.

| Command | Where | Exit |
|---|---|---|
| `./gradlew :producer:loadHarnessTest` without the init script | fb75ea90 | 1, 429 from Maven Central |
| `./gradlew :producer:loadHarnessTest` | fb75ea90 | 0 |
| `./gradlew :producer:loadHarnessTest :producer:detekt` | b7eb97bb | 0 |
| `./gradlew :producer:test --tests '*LatenciesTest'` | b7eb97bb | 0, then 1 with its break |
| `./gradlew :producer:loadHarnessTest :producer:detekt` | before 57db5fd0 and before 8c781c3e | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 4fd89db9 | 1, only LayoutlibRuntimeUnpackTest "given a read-only home with no cache" |
| the same | 15e3e973 | 1, only that test |
| `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` | before each docs commit | 0 |

The two docs commits change only Markdown.

## Real runs on 15e3e973's code

`./gradlew :producer:loadTest -PloadArgs="sessions=60 stage=20 rate=20 arrivals=100"`, exit 0:

```
LOAD arrivals: 100 sessions at 20 a second, first screen median 16 ms, 95th 19 ms, 99th 22 ms, longest 24 ms, 0 over 1 second, 20.1 screens a second; SC-005 met at this rate (server's share only)
LOAD state write: 20 writes to 160 sessions, first session after 2.0 ms, half after 53.3 ms, last after 99.9 ms (medians), 0.62 ms for each session, 1450 frames a second
LOAD held 160 of 160 sessions
LOAD load average 0.94091796875
```

The same with `rate=200`, exit 0:

```
LOAD arrivals: 100 sessions at 200 a second, first screen median 320 ms, 95th 564 ms, 99th 579 ms, longest 585 ms, 0 over 1 second, 92.6 screens a second; SC-005 met at this rate (server's share only)
LOAD state write: 20 writes to 160 sessions, first session after 1.8 ms, half after 61.4 ms, last after 121.1 ms (medians), 0.76 ms for each session, 1329 frames a second
LOAD held 160 of 160 sessions
LOAD load average 1.8232421875
```

At rate=200 the producer made about 92 first screens a second, so it did not hold the rate. SC-005 is still met because only 100 sessions arrive.

## The fake apps' part of a state write

About 0.35 ms of thread time for each frame: 56 ms for one write to 160 sessions, against about 105 ms until the last session had it. It is spread over the 4 threads of `Dispatchers.Default`, not the scene thread, so it is not 56 ms of the elapsed time. Measured in two runs with a temporary patch that timed `LoadClient.send`, then reverted. The wait itself reads the state each session keeps, so it does not depend on who is faster.

## Red before the code

Part 1, 24 tests, 7 failed: the next one opens on time (assertion, line 24), counts from its planned time, not met and still passes, is met, screens a second (no arrival line), arrival with no screen (assertion), ten seconds of arrivals (IllegalArgumentException, unknown key). "given no rate" passed, as the feature did not exist. Its break below is its proof.

Part 2, 29 tests, 5 failed:

- line says when, and warm-up writes: `NoSuchElementException: Collection contains no element matching the predicate` (no state write line)
- never gets it, and breaks at a write: `expected: <1> but was: <0>` (the run passed)
- empty screen: the collection did not contain the skip line

## Breaks

Each was made once, run, and undone.

| Break | Failed test and assertion |
|---|---|
| wait for the screen before | next one opens on time: `expected: <[500, 500]> but was: <[5000, 5000]>` |
| count from the real start | counts from its planned time: line had `median 0 ms ... 1 over 1 second` |
| not met is a problem | not met and still passes: `expected: <0> but was: <1>` |
| always run arrivals | no arrival line: `expected: <1> but was: <2>` sessions |
| never say met | says SC-005 is met: line did not contain it |
| span up to the last planned time | screens a second: line did not contain `1.0 screens a second` |
| screen limit 1000 times longer | LoadRunTest, no screen in time: `expected: <1> but was: <0>` |
| one second of arrivals by default | ten seconds of sessions: `expected: <200> but was: <20>` |
| percentile one rank low | counts from its planned time: line had `median 2500 ms`; LatenciesTest: `expected: <99ms> but was: <98ms>` |
| wait without a limit | never gets it, and arrival with no screen: `UncompletedCoroutinesError` after 1m; LoadRunTest no screen: `expected: <1> but was: <0>` |
| count the warm-ups | warm-up writes: line said `25 writes` and not `400 frames a second` |
| a problem does not end the wait | breaks at a write: `expected: <true> but was: <false>` (waited the limit) |
| write on the empty screen | empty screen: `expected: <0> but was: <1>` writes |
| half is the last | line says when: `half after 40.0 ms` |
| first is the last | line says when: `first session after 40.0 ms` |
| not divided by the sessions | line says when: `40.00 ms for each session` |

## Skipped

The run with 10,000 sessions (needs a larger machine), anything on a device or emulator, and the out of scope items of the brief.

## Noticed, not changed

- T129 asks for its numbers in research.md R20. Nothing was recorded there, as these runs are small. The T129 line says it is still open.
- Every run of the `rows` screen now does the 25 writes, with or without `rate`.
- `arrivals` without `rate` is ignored.
- No fault in the producer showed up.

## Open questions

- When is SC-005 "not met"? Choice: when any first screen took more than 1 second. The old form used the 99th percentile.
- What are "screens a second"? Choice: the arrivals divided by the time from the first planned time to the last first screen.
- How long may a write take? Choice: the 60 seconds that a first screen has. It is not checked at 10,000 sessions.
- The brief names about two commits for part 1. It has three, because of the cherry-pick.
