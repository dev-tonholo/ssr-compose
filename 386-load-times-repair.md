Crew role: worker · Dispatched by: engineering-manager · Item: #386, the load test: three points of a bot on #513, and the review of the times

# Goal and why

The load test prints figures that decide whether SC-005 and SC-011 hold. A review broke several of those figures on purpose, and every test stayed green. A bot found three gaps in the part that is already in pull request #513. Repair both, so that a wrong figure turns a test red.

# Size

Medium: about ten tests, five small code changes, three texts. Under 400 changed lines.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `crew/386-times-ported`, commit `a808a027e325d900fac5697b2f84c7c10f2c0a36`. It is the old `test/386/state-write` moved onto the current head of #513, `de66d3b5`, with the same changes. Your branch: `crew/386-times-repair`.

Each repair is a commit with the message `fixup! <the full subject of the commit it repairs>` (`git commit --fixup=<sha>`). This is the one exception to the Conventional Commit rule. Do not fold them.

| Commit | Will be in | Subject |
|---|---|---|
| `59f6390d` | #513 | test(producer): run the load test in stages and report each one |
| `de66d3b5` | #513 | docs(spec): describe the first load test slice |
| `63d95d7f` | arrivals | test(producer): read any percentile of the waits by the nearest rank |
| `b4f13029` | arrivals | test(producer): open load test sessions at a rate or all at once |
| `28b0553c` | arrivals | test(producer): measure what a phase of the load test takes |
| `5cf3e4de` | arrivals | test(producer): time the first screens of the load test at an arrival rate |
| `44f0aed6` | arrivals | docs(spec): describe how the load test times first screens |
| `a3eca862` | writes | test(producer): hold the load test sessions and fail on any frame sent meanwhile |
| `dab0eefc` | writes | test(producer): time one state write that every session of the load test reads |
| `a808a027` | writes | docs(spec): describe the hold and the state write of the load test |

# Read

The review: `git fetch origin crew/report-386-load-times-review`, then `git show FETCH_HEAD:cloud-report.md`. It has the exact case, the proof and the wanted fix of each finding. File names below are under `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/`, and the tests are in the test source set of the load harness.

# What to do

Points for #513:

1. `LoadRun.kt`, `run` and `conclude`. The sessions are counted before the last readings of memory and swap. A session that starts to end during those readings is not seen, and the verdict can say 10,000 held. Take the last readings first, then count the sessions, then print the lines and the verdict, with nothing slow in between. Test first: a session is cancelled inside the last reading of the host, and the run ends with status 1. The commits on top of #513 changed the same lines, so check the order again on your head: the count that SC-011 uses comes from the ramp, and the last check of all sessions comes after the last readings.
2. `LoadRun.kt`, `ramp`, and `StopRule`. When the reading of a stage finds swap in use, and it is gone again before the next sample, the ramp opens more sessions. The rule must stop on the worst reading of the run, which `SwapReadings.worst` keeps. Test first: a reading with swap in the stage, zero after it, and no further session is opened.
3. `quickstart.md`, part 8. It says that the run with 10,000 sessions needs about 14 GB of free memory. That is the resident memory of the process, and the run keeps another 3,000 MiB free for the machine (`floor=1500 margin=1500`). Give both numbers apart, and name the revision that was measured, `28e8be35`, with the link to the table in `design/T129-load-test.md`. Take the exact figure from that table. Check that the design does not have the same sentence.

Points of the review, the five medium ones:

4. A test for the most waiting at once, where each session is answered before the next is due, so the answer is 1.
5. The test for a machine that is not idle must see a state write line. Use the screen with rows, and assert that at least one write line was read.
6. A test of the opening stage with a fake clock, a median under 1 second and a 99th percentile over it: SC-005 "cannot hold".
7. A test that the sessions that make room before the burst are really closed: the number held after the burst equals the number asked.
8. `PhaseMeterTest`: a thread name of its own for each test, and a wait until the thread of the test before has ended.

And of the minor ones:

9. The time of a first screen is taken before the document is decoded, and the meter gives differences and not totals: a test for each (minor 1 and 2). The time of the fake apps reaches the report: a test too.
10. After a problem no further phase runs: a test for the hold and one for the writes (minor 3).
11. The name of the test in minor 4 says only what it checks, or the test checks what the name says.
12. When the machine has no room for the whole burst, the run prints a line that says so and how many sessions the next lines cover (minor 5). The run still passes, because SC-011 counts the ramp. A stage line says how many sessions it covers, and a stage that was cut short gives no verdict on SC-005 (minor 6).
13. `design/T129-load-test.md`: the sentence about lines with a time (minor 7), what the share of the fake apps leaves out (minor 8), and that in a run with 10,000 sessions the fake apps decode a write on the same threads as the server, so a "disturbed" line is expected there and the write times are then an upper bound.
14. The nit about `hold=0`: it prints that nothing was watched.

# Proof

For each new or changed test: the red output or, when the code was already right, the break from the review that now turns it red, with the assertion that failed. Use the breaks of the table "Breaks (point 6)" of the review. Every row that says `exit 0` there must end with exit 1 now, or the report says why not.

# Commands

- `./gradlew :producer:loadHarnessTest --rerun`, and once 10 times in a row at the end
- `./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100 rate=10"` and the same with `sessions=60 stage=20 rate=10 hold=2`
- In a throwaway worktree: `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 43e06bd4`. It must apply, and its last tree must equal your head. On each folded commit that touches code: `./gradlew :producer:check --configuration-cache`.
- The added plus removed lines of the three parts after folding: #513 (`43e06bd4` to its second commit), arrivals, writes. Each must stay at 1,200 or less.
- The full check of the common rules, once

If Maven Central answers 429, wait two minutes and run the same command again.

# Done

The points 1 to 14 are done or refused with a proof, the breaks of the review turn tests red, the three parts fold and build.

# What could go stale

`design/T129-load-test.md`, `quickstart.md` part 8, and the KDoc of `LoadRun`, `StopRule` and `HeldSessions`.

# Out of scope

`producer/src/main`, a run with 10,000 sessions, the ten catalog versions and the hostile session (T103).

# When stuck

If point 1 or 2 needs a change in more than `LoadRun`, `StopRule` and `SwapReadings`, say why in the report and take the smallest one.
