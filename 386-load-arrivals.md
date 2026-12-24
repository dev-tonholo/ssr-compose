Crew role: worker · Dispatched by: engineering-manager · Item: #386 (T129: how fast first screens come, and what one state write costs)

# Goal and why

User Story 1 needs numbers for a server with many open screens. The load test in `producer/src/loadTest` can hold 10,000 sessions and read their memory. Two things that T129 asks for are missing: the time to the first screen when apps arrive at a given rate (SC-005: at most 1 second), with the new screens and frames per second the scene thread holds, and the cost of one state write that every open screen reads. Add both, small.

# Size

Medium, in two parts that go to `main` as two pull requests. Each at most 500 changed lines. Push after part 1 and go on with part 2 on top of it.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code. Follow the coroutine rules in `common.md`.

# Base

`main`. Your prompt names the exact commit. Your branches: `test/386/first-screen-times`, and `test/386/state-write-cost` on top of it.

# Facts and decisions

- Both were built once, on an older and much larger form of the load test: branch `crew/386-times-folded`, the eight commits from `be2f4a01` to `1eac5328` (`git log 22808b9a..1eac5328`). They were reviewed, and what they measure is right. The owner then had the load test cut down, and `main` has the short form. Take the measuring ideas and the good tests from the old commits. Do not bring back `LoadReport`, `LoadEnvironment`, `Host`, `LoadRunFixture`, `HoldPhase` or anything else that only served the large form.
- The short form: `LoadRun.kt` opens sessions in stages and prints one line for each, `HeldSessions.kt` opens each session after the one before has its screen, `HeldSession.kt` is one fake app with what it tells the run, `LoadSettings.kt` reads `key=value` arguments, `LoadClient.kt` answers the producer inside `send`. The task is `./gradlew :producer:loadTest -PloadArgs="..."` and `quickstart.md`, section 8, describes it. The tests of the load test are in the same source set and run with `:producer:loadHarnessTest`.
- `Latencies` in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/animation/` gives percentiles. The old commit `be2f4a01` made it read any percentile by the nearest rank. Use what is there, and take that commit only if you need it.

Part 1, first screens at a rate:

- A new argument `rate=<sessions per second>`. After the stages, the run opens another block of sessions (`arrivals=<count>`, with a default of ten seconds of arrivals) at that rate, each at its planned time even when the one before has no screen yet. The time of a session counts from its planned time to the moment the app has the frame of its first screen. That way a server that falls behind shows it, and a slow start is not hidden.
- One line in the output: the rate, median, 95th and 99th percentile and the longest time, how many took more than 1 second, and how many screens per second the producer made while they arrived.
- The run reports SC-005 as met or not met at that rate. Not met is a result, not a failure of the run: the exit status stays about sessions that broke.
- Without `rate`, nothing changes.

Part 2, one state write that every screen reads:

- `RowsScreen` has a `counter` slot (`LoadScreens.kt`). Give the screens of the run one shared state that the counter shows. After the stages and arrivals, the run writes it once, waits until every held session has the frame with the new count, and does so 20 times after 5 writes that do not count.
- One line: the time until the first session has it, until half of them and until the last one, as medians over the writes, the time for each session (last one divided by the number of sessions), and the frames per second while they went out.
- A session that gets no frame within a limit is a problem, as `HeldSessions` reports one today.
- The wait must not depend on the fake apps being faster than the producer: they answer on the thread that sends. Say in the report what part of the time is theirs, with one number.

# Proof

Tests in the load test's own source set, with a fake producer and a clock they control, as `LoadRunTest` and `LoadClientTest` do:

| Test | Break |
|---|---|
| given a producer that answers late, when sessions arrive at a rate, then the next one opens on time | Wait for the screen before |
| given a session that opened late, when its time is read, then it counts from its planned time | Count from its real start |
| given a rate the producer cannot hold, when the run ends, then it says SC-005 is not met and still passes | Make it a problem |
| given no rate, when the run ends, then there is no arrival line | Always run it |
| given a state write, when one session never gets it, then the run fails and names it | Wait without a limit |
| given warm-up writes, when the cost is read, then they are not in it | Count all |

Then two real runs on your machine, each at most about a minute: `sessions=60 stage=20 rate=20 arrivals=100`, and the same with `rate=200`. Give their output. The run with 10,000 sessions needs a larger machine and is not yours.

# Texts

`quickstart.md`, section 8: the new arguments in one or two sentences, with the command. T129 in `tasks.md`: "Built: ..., Still open: ..." at its end, not ticked. Its contract tests for the three examples exist (`FirstScreenContractTest`), so say that too.

# Commits

Part 1: about two, `test(producer): open load test sessions at a rate and time their first screens` and `docs(spec): describe the arrival rate of the load test`. Part 2 the same way. Each one green alone.

# Commands

- `./gradlew :producer:loadHarnessTest :producer:detekt` on each commit
- the full check of the common rules on the last one of each part

# Done

Both lines come out of a real run, every row of the table was red under its break, and each part is under 500 lines.

# Out of scope

Memory readings, invalid clients and ten catalog versions (T103), the emulator, product code of the producer. If a run shows a fault in the producer, report it with the output and do not fix it.

# When stuck

If a part does not fit in 500 lines, stop at the smaller useful piece and say what is left.
