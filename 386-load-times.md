Crew role: worker · Dispatched by: engineering-manager · Item: #386 (T129, load test, slices 2 and 3: arrivals, hold and one state write)

# Goal and why

The load test can hold 10,000 sessions and read their memory. It measures no time yet. The specification asks for a first screen in under one second (SC-005), and the library needs to know how long a state change takes to reach every open screen. Add those two measurements to the program. The owner approved the design, the use of the 99th percentile for the first screen, and reporting the time of one state write.

# Size

Large, in two parts of about 500 and 350 lines. Each part is a branch of its own, so that each one can be reviewed alone.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the module boundaries. For the coroutine part follow the rules in `common.md`.

# Base

Branch `crew/386-load-base`, commit `b44f0996`. It is `main` plus open pull requests with slice 1. Your branches: `test/386/arrivals` from that commit, and `test/386/state-write` from the last commit of `test/386/arrivals`.

# Facts and decisions

- The design is `git show origin/crew/cloud-briefs:386/design.md`. Read "3. The fake app", "4. Data flow and phases", "7. Pass and fail", "10. Invariants", "Slice 2", "Slice 3" and "14. Validation checklist". It was written before slice 1 was built. Where the code differs, the code is right.
- All code is in `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/`. The source set sees the classes of `producer/src/test`. Do not copy a class from there. From `producer.internal` it may use only `SCENE_THREAD_NAME` (`internal/scene/SceneThread.kt`).
- `producer/src/test/.../animation/Latencies.kt` already has the nearest rank for the median, the 95th percentile and the maximum of a `List<Duration>`. The first screen needs the 99th percentile too. Extend that file (a `percentile(share)` that both use) and build no second one.
- `HeldSessions.openOneByOne` opens each session after the one before has its screen. Keep it: the warm up and the ramp of a memory run use it. Add `openAtRate(count, rate)` and `openAtOnce(count)` next to it. All three keep the rule that no session opens after a problem or when `mayOpenAfter` refuses.
- `LoadClient.send` decodes the frame and then tells its listener. The time of a screen must be taken before the decoding, so `ShownScreen` gets the mark, taken as the first thing in `send`.
- The time to the first screen starts when the session was due, not when the harness got to it. With `rate=20`, session n of a stage is due n/20 seconds after the stage starts. The clock starts again at each stage.
- A new setting `rate` (sessions per second). Without it the ramp stays as it is, one by one, and prints no times. With it each stage opens at that rate and prints the median, 95th and 99th percentile, the maximum and the largest number of sessions that were waiting at once.
- SC-005 has two possible lines and never says "met": with a 99th percentile of 1 second or more "SC-005 cannot hold at this rate", below it "SC-005 not ruled out". The number is only the server's share.
- When the load average at the start is above 1, or cannot be read, each line with a time says "machine not idle, times not valid". Find out where the program reads the load average today (`LoadEnvironment.kt`) and use that one reading.
- After the ramp, and only with `rate`: 300 held sessions, or all when fewer are held, disconnect, and the same number arrives at once. Print the number divided by the time to the last first screen, and the scene thread's processor time for each new screen.
- `PhaseMeter` prints, for each phase: wall time, processor time of the scene thread (from its own thread clock, `ThreadMXBean`), processor time of the process, time in garbage collection, the fake apps' share, and the load average at its end. The fake apps' share is the thread time spent in `LoadClient.send`. Above 10% the line says that the clients disturbed the times.
- State write: `LoadProducer.countUp()` writes the counter that the first row of every rows screen shows, and `String.shownCount()` reads it back from a frame. One write, three times. The time starts just before the write and ends for a session when its client gets the new value. Print the time to the first, the median, the 95th percentile and the last session, the sessions per second and the scene thread's time for each session. The limit of a round is 30 seconds plus 20 ms for each session. A session that did not answer is counted and named.
- The hold is 60 seconds with nothing to do, with a setting `hold` in seconds so that a test can use less. It must send no frame. A frame in it fails the run with status 1.
- With the `empty` screen there is no counter. Then the state write is skipped with a line that says so.
- Every wait has a limit and says how many sessions are missing.
- The run is one JVM for both sides, with up to 10,000 sessions. Keep one `LongArray` or one list per timed phase, and no frame or document.
- Slice 4 (animating screens) was measured in another way and is on `main` (`producer/src/test/.../animation/`). Do not build it.

# Files to change

The load test source set, its tests in the same folder, and `producer/src/test/.../animation/Latencies.kt` with its test. `producer/build.gradle.kts` only if a property must be passed.

Docs, each with the part that makes it true: `specs/001-consumer-catalog-bridge/design/T129-load-test.md` (the paragraph "Time to first screen is not measured yet", and how the hold and the write are measured), `specs/001-consumer-catalog-bridge/quickstart.md` section 8 (the new settings), and the line `not checked by this run` in `LoadReport.notChecked`. No results table: your machine is not a quiet laptop.

# Proof

The four tests of slice 2 and the three of slice 3, each red first, and red again under its own break. Also:

| Test | Break |
|---|---|
| given a rate, when a stage starts, then its first session is due at once and not after the time of the last stage | Count from the start of the run |
| given one session that never answers, when sessions arrive at a rate, then the stage ends at its limit and says one is missing | Wait with no limit |
| given a frame during the hold, when the hold ends, then the run fails | Only print the count |
| given a machine that is not idle, when a time is printed, then the line says it is not valid | Print the bare time |
| given no rate, when the program runs, then its memory lines are the same as before | Open at a rate always |

Then two runs on your machine, only to show that the program works: `sessions=300 stage=100 rate=10`, and the same with `screen=empty`. Copy the printed lines into the report. They are no result.

# Commands

- `./gradlew :producer:loadHarnessTest`
- `./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100 rate=10"`
- `./gradlew :producer:check`, on each code commit
- The full check of the common rules, once for each branch

# Out of scope

Slices 4 to 6, code in `producer/src/main`, a run with 10,000 sessions, any claim about SC-005 or SC-011 from your machine, the ten catalog versions (T103).

# When stuck

If the scene thread's processor time cannot be read on your machine, print "unknown" and say so. If a part grows over 1,000 changed lines, split it into one more branch and name it in the report.
