Crew role: worker · Dispatched by: engineering-manager · Item: #386, pull requests #508 and #513, five points of a review bot on the load test

# Goal and why

The load test of the producer waits in two pull requests for a review bot. It found one wrong sum, one check that comes too late, one claim about a producer that was not measured, and two places that go against the owner's code style. The commits with the times of the load test stand on top and use the same code, so the repair must fold under them.

# Size

Small to medium, under 250 changed lines.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `crew/386-times-folded`, commit `1eac5328` (`git fetch origin crew/386-times-folded`). Its commits on `9aaa610a`, oldest first:

| Commit | Subject | Will be in |
|---|---|---|
| `c498c01e` | build(producer): add the load test source set and its settings | #508 |
| `7bda1044` | test(producer): add the fake app of the load test | #508 |
| `22808b9a` | test(producer): read the memory of the load test in stages | #508 |
| `c3061894` | test(producer): run the load test in stages and report each one | #513 |
| `e9cdbd1c` | docs(spec): describe the first load test slice | #513 |
| `be2f4a01` | test(producer): read any percentile of the waits by the nearest rank | arrivals |
| `53bee208` | test(producer): open load test sessions at a rate or all at once | arrivals |
| `0f192a19` | test(producer): measure what a phase of the load test takes | arrivals |
| `9f668c3b` | test(producer): time the first screens of the load test at an arrival rate | arrivals |
| `e58bb53d` | docs(spec): describe how the load test times first screens | arrivals |
| `e04a3ea7` | test(producer): hold the load test sessions and fail on any frame sent meanwhile | writes |
| `ab33395f` | test(producer): time one state write that every session of the load test reads | writes |
| `1eac5328` | docs(spec): describe the hold and the state write of the load test | writes |

Your branch: `crew/508-513-bot-points`. Each repair is a commit made with `git commit --fixup=<sha of the commit it repairs>`, and is not folded. When later commits use what you change, give each of them its own fixup, so that every folded commit builds.

File names below are under `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/`.

# Point 1: the sum that says how many sessions fit, `MemoryStages.projection`

It rounds the heap headroom down for each session when it works out how many fit. Then it takes the heap of all of them together and rounds that up to a whole MiB. Over many sessions the two differ, and the heap it recommends plus the native memory can go over the budget.

Example: 100,000 KB of fixed live heap, 200,000 KB of fixed native memory, 1,000 KB more of each for a session, and a net budget of 22,077,647 KB. The code answers 10,000 sessions with a heap of 11,604 MiB. That heap and the native memory take 22,082,496 KB, 4,849 KB over the budget.

Wanted: a number of sessions fits when the heap in whole MiB that these sessions need, plus their native memory, is within the budget. The number is the largest one for which that holds. Find it with a search by halves or with a direct sum and a small step down, and not by trying each number from zero. `heapSessions` keeps its limit of 10,000, `sessionsFit` has none. Zero stays zero when nothing fits.

Tests first: the example above, where the recommended heap plus the native memory of `heapSessions` must be within the budget, and one more session would not be. A case where the budget holds exactly. A case where nothing fits.

# Point 2: ask the machine before the warm up, `LoadRun.warmUp`

The warm up opens 20 sessions with `mayOpenAfter = { true }`. When the guard would refuse the first session, for example with a resident limit under what the JVM holds at the start, 20 screens are opened anyway.

Wanted: the warm up asks the host like the ramp does. When the host refuses during it, no session is opened after that, the run ends as a stop for the machine's memory (`StopReason.MachineMemory`), prints it, and holds zero sessions. Decide with the code what the base reading is in that case: no stage is read, so no projection is printed. A run that asked for 10,000 sessions then ends with status 1, like each run that does not meet SC-011.

Test first: a host that refuses from the start, and the producer served no session. Count at the producer or at the connection, not in the report text alone. A second test: a host that refuses after 5 sessions of the warm up.

# Point 3: what was measured, `specs/001-consumer-catalog-bridge/design/T129-load-test.md`

"Both runs held every session, so SC-011 is met for one catalog version" speaks of revision `28e8be35`. Since then each open screen of the producer also keeps a flow of the viewport and a coroutine that reads it. Say that the result holds for the producer at `28e8be35`, that a later producer was not measured with 10,000 sessions, and that the run is to be repeated. Look for the same claim in `quickstart.md` part 8, `research.md`, `tasks.md` and `measurements.md` (`git grep -n "10,000" -- specs`), and repair it where it speaks of today's producer. Do not guess a new figure.

# Point 4: a plain screen, `LoadScreens.RowsScreen`

It takes an `IntState`. The owner's rule: a composable takes plain values and slots, and the caller holds the state. Give it a slot for the text of the first row's counter, for example `counter: @Composable () -> Unit`, and read the state in the slot that `LoadProducer` passes. Only the text of the counter may compose again when the count changes, as today. The style of that text must stay the same: a small composable `CounterText(count: Int)` in `LoadScreens.kt` can hold it. The test for the state change stays green. Show with a throwaway count of compositions that the other 49 rows do not compose again.

# Point 5: `Host`

It is a data class with functions as properties, and the owner does not want functions in data classes. Make it an interface with named operations, `mayOpenAfter(held: Int)`, `availableKb()`, `swappedKb()`, `residentKb()` and `heapMaxKb`. One class implements it with `HostGuard` and `ProcessMemory`. The fixture gets a small fake written by hand, with what each test sets. No mocking library, and the tests that use the fixture keep what they check.

# The size of #513

A pull request here never has more than 1,200 added plus removed lines. #513 has 1,168 now, so points 2 and 5 may not fit. #508 has room for about 200 more. If #513 would pass 1,200, move one piece that stands alone from `c3061894` into `22808b9a`, for example `Host` with its implementation, or `SwapReadings` with its test. Every commit still builds alone and no commit adds a file that nothing uses without saying in its test what it is for. If nothing fits, say so and give the numbers.

# The folded branch

Push a second branch, `crew/508-513-folded`: the same 13 commits with all repairs folded in, on `9aaa610a`, with the subjects as they are now. Its last tree must equal the tree of `crew/508-513-bot-points`. The folding stopped with conflicts the last time, so you solve them, and nobody has to do it again after you.

# Commands

- `./gradlew :producer:loadHarnessTest --rerun`
- `./gradlew :producer:loadTest -PloadArgs="sessions=60 stage=20"`
- in a throwaway worktree, on each commit of the folded branch that touches code: `./gradlew :producer:check --configuration-cache`
- the full check of the common rules, once
- `python3 .ai/scripts/check-links.py`

If Maven Central answers 429, wait two minutes and run the same command again.

# Done

The tests of points 1 and 2 were red first, each new test has a break that turns it red, every folded commit builds, and the report gives the changed lines of each pull request after folding: #508 (the first three commits), #513 (the next two), and the parts on top. Each stays at 1,200 or less. Before your work they are 959 for #508, 1168 for #513, 1178 for the arrivals and 562 for the writes.

# What could go stale

The KDoc of `MemoryStages.projection`, `Projection`, `LoadRun` and `Host`, and the texts of point 3.

# Out of scope

`producer/src/main`, a run with 10,000 sessions, new figures.

# When stuck

If point 1 changes a figure that a test pins today, show the old and the new sum in the report and keep the one that stays within the budget.

# Report

`crew/report-508-513-bot-points`.
