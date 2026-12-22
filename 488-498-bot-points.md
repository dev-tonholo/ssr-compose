Crew role: worker · Dispatched by: engineering-manager · Item: #372, pull requests #488 and #498, four points of a review bot

# Goal and why

The sample server can now add a network delay (#488), and the benchmark app and its script print new figures (#498). Both pull requests wait for a review bot. It found one test that can pass for the wrong reason, one dump taken too late, one figure that is wrong for some screens, and one note that is no longer true.

# Size

Small, under 80 changed lines.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `test/372/benchmark-peaks`, commit `c278ba54` (`git fetch origin test/372/benchmark-peaks`), five commits on `9aaa610a`: `8e89b47c` test(samples): add a delay to the sample server's connection, which is pull request #488, then `9b0524a6` test(samples): record the native and process memory peaks in the benchmark app, `c28ff62d` test(samples): time the first screen from the start of the connection, `4a543c5a` test(samples): keep the screen on during a benchmark run, `c278ba54` test(samples): pass a network delay on and print the new figures in the matrix, which are #498. Your branch: `crew/488-498-bot-points`.

Each repair is a commit made with `git commit --fixup=<sha of the commit it repairs>`, and is not folded.

# Point 1: the test of an answer on its way, repairs `8e89b47c`

File: `samples/server/src/test/kotlin/dev/tonholo/ssrcompose/samples/server/SampleSessionRouteTest.kt`, test `given an answer on its way, when the session ended and the app still sends, then the answer arrives`.

The handler completes `answered` before it sends the answer and returns. The client may then send its extra frame while the session is still open, so the test can pass although the wrapper stopped reading as soon as the session closed.

Use two signals. `answered` still makes the clock hold the answer back. A new one tells the client that the wrapper has begun to close: the handler sends the answer, calls `connection.close()`, and only then completes the new signal. The client waits for the new signal before it sends the extra frame. Name it for what it means, for example `closing`. Keep the assertion.

Break: in `DelayedConnection.close()` in `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/DelayedConnection.kt` add `reading.cancel()`, so that nothing is read after a close. Run the test 20 times with the break: it must fail each time. Undo the break and run it 20 times: it must pass each time. Also run the old test 20 times with the break and give the count, for the report only.

# Point 2: the still dump, repairs `c278ba54`

File: `samples/scripts/run-update-matrix.sh`.

After the still phase the app waits three seconds and goes on drawing. `run_scroll_phase` saves `<label>.still.gfxinfo` only when the app reports `scroll`. `framestats` keeps only the latest frames, so frames of the pause push out frames of the still phase.

- Take the dump in `run_still_phase` when the phase `still-ended` is seen, right after the reading of the server CPU.
- The dump is optional. When `still-ended` was missed or the dump fails, delete a partial file, print `Could not save the still frame times of <label>` to stderr, and keep the still record.
- `run_scroll_phase` no longer takes this dump. Its `gfxinfo reset` before the swipes stays.

Check it with a fake `adb` and a fake server process in a throwaway folder outside the repository, not committed. The fake device walks through the phases, answers `framestats` with a number that goes up all the time, and logs each command with its phase. Show four cases: the normal order, a missed `still-ended`, a dump that fails, and the whole script with one case and one run that ends with exit code 0 and prints both tables.

# Point 3: the longest gap of a screen without a clock, repairs the commit that added `longestGapMs` (`git log -S longestGapMillis --oneline`)

Files: `TickLatencies.kt` and `PhaseMeasurement.kt` in `samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/`.

`TickLatencies` sees a change only when a count is the server's clock in milliseconds. `single-row-1000` changes a text once a second and its tickers have fixed small numbers (`ProbeScreens.kt`, `SingleRowScreen`). `longestGapMs` then prints the length of the whole phase, although every change was drawn.

- When no clock count was drawn since the app started, the phase has no gap to report: `longestGapMillis` is null and the report prints `n/a`.
- When a clock count was drawn before the phase and none in it, the gap is the whole phase, as today. That is a real stall.
- The first screen of a ticking probe can hold the count 0 for up to one period, before the first tick. Check in `BenchmarkRun.kt` that the warm-up before the still phase is longer than one period of the slowest screen, and say what you found.
- `shown` and the latencies stay as they are.

Tests first, in `TickLatenciesTest` and `PhaseMeasurementTest`, in both modes (`keepsEach` true and false):
1. Given only fixed counts, when reading the longest gap, then there is none. Red before the repair.
2. Given a clock tick before the phase and none in it, when reading the longest gap, then it is the whole phase. Today's test `given no tick in the phase, when reading the longest gap, then it is the whole phase` draws no tick at all. Change it to draw one before the phase starts, with the `before` parameter of the helper.
3. Given no gap, when printing the report, then `longestGapMs=n/a`. Red before the repair.

# Point 4: a note that is not true, repairs `c278ba54`

`samples/scripts/run-update-matrix.sh`, header. Remove the line `# The server does not register rows-16 yet, so add that screen before this run.` The server registers it since `main` has the frame-paced screens (`ProbeScreens.kt`, `ProbeShape.Rows` with `FrameTick`).

# Commands

- `bash -n samples/scripts/run-update-matrix.sh` and `shellcheck samples/scripts/run-update-matrix.sh`, if shellcheck is there
- on `8e89b47c` with its repair folded in: `./gradlew -p samples/server check`
- on each of the four commits of #498 with its repairs folded in: `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench`. Use a throwaway worktree and `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 9aaa610a`. Say which test task runs `TickLatenciesTest` and that it ran.
- on the folded head also `./gradlew -p samples/server check`
- `git range-diff 9aaa610a..c278ba54 9aaa610a..<folded head>`

If Maven Central answers 429, wait two minutes and run the same command again. The full check of the common rules is not needed: nothing outside `samples/` changes.

# Done

The new tests were red first, the five folded commits build, the four cases of the fake device are in the report with the order of the commands, and the added plus removed lines of #498 (`<first commit>..<head>`) stay under 1,200.

# What could go stale

Texts that describe the still dump, `rows-16` or the longest gap: `git grep -n "rows-16\|longestGap\|still.gfxinfo" -- samples docs specs`.

# Out of scope

A run on a phone, the memory figures, the delay itself.

# When stuck

If `assembleCurrentBench` cannot run on this machine, say why, and run the rest.

# Report

`crew/report-488-498-bot-points`.
