Crew role: worker · Dispatched by: engineering-manager · Item: #372, pull request #498, comments of a review bot

# Goal and why

`samples/scripts/run-update-matrix.sh` prints `SC-018 memory: PASS` or `FAIL`. The owner of the project copies that line into the record of the acceptance test. Today it can print a clear verdict for a run that is not the SC-018 run: too short, with a dead run, or with a screen that stopped changing halfway. Make the verdict say so.

# Size and reason

Small to medium. One script, one figure in the benchmark app, and one flag on the window.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Fetch `test/372/benchmark-peaks`, head `7a45cd20`. Make your branch `crew/498-memory-verdict` from it. The four commits of this pull request sit on `925cd124`, which belongs to another one: do not change it. Fold each fix into the commit it belongs to, so that the branch ends with the same four commits and subjects, each one green. Force pushes are blocked: arrange the commits locally and push once in the final form. Until then push to `crew/498-memory-verdict-draft-1`, `-2` and so on.

# Facts

- SC-018, from `specs/001-consumer-catalog-bridge/spec.md:371`: "On the reference device, with a 1,000-row screen changing for 10 minutes, the app does not crash, at most one update waits on the device at any time, and its memory peak stays within 16 MB of the same screen changing once a second."
- The run for it: `CASES="rows-16 rows-1000" STILL_SECONDS=600 MEMORY_ONLY=1`, with `RUNS` at its default of 3 and no network delay. `rows-16` changes every 16 ms, `rows-1000` once a second.
- `print_memory_verdict` in the script looks only at the names of the two cases and at the memory marks.
- `run_once` deletes the files of a run that died and adds one to `dead_runs`. The verdict then uses the runs that are left.
- `BenchmarkRun.kt` waits for the first drawn tick, and then only for time. If the connection ends during the phase, both reports are still written.
- `TickLatencies.kt` sees every drawn tick. With `keepsEach = false` it only counts them.
- `BenchmarkActivity.kt` sets `FLAG_KEEP_SCREEN_ON` in `onCreate` and never clears it.

# What to do

1. The verdict line appears only for a run that qualifies: `STILL_SECONDS` is at least 600, `MEMORY_ONLY` is 1, `NETWORK_DELAY_MS` is 0, `RUNS` is at least 3, and no run died. In every other case print one line, `SC-018 memory: not a qualifying run (<reasons>), <n> KiB more`, with every reason that holds, in plain words. Name the limits as `readonly` values at the top of the script.
2. Add a figure for a screen that stopped changing. In each phase the app records the longest time between two drawn ticks, counting from the start of the phase to the first tick and from the last tick to the end of the phase too. Report it as `longestGapMs` in the result line. Work it out from the same `nanoTime` that `TickLatencies` has, without keeping anything per tick. The fixed small counts, which are not ticks, do not count as a change.
3. The verdict needs a `longestGapMs` of at most 10,000 in the still phase of every run of both cases. Otherwise the reason is that the screen stopped changing in that number of runs. Show the figure in the table, at the end of `ADDED_COLUMNS`.
4. Clear `FLAG_KEEP_SCREEN_ON` on the main thread when `BenchmarkRun.run()` ends, also when it fails or is cancelled while the Activity lives.
5. In `FrameLogTest.kt`, give the literal `20_000_000L` and the number of frames a name each.
6. The header of the script says what makes a run qualify, in two or three lines.

# Tests

Tests first for the gap: ticks at even times, a long gap in the middle, a stop before the end of the phase, no tick at all in the phase, a phase that starts long after the last tick of the phase before it, and both values of `keepsEach`. Break each boundary once.

Check the verdict with made-up result files, as the pull request did before, one set for each reason, one with two reasons at once, and the four old outcomes (`PASS`, `FAIL`, `NOT PROVEN`, `not measured`) for a run that qualifies. Paste the output of all of them in the report. Do not commit the made-up files.

# Commands

- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` on each of the four commits
- `bash -n samples/scripts/run-update-matrix.sh`, and `shellcheck` on it if the machine has it
- The full check of the common rules is not needed, because only the samples change.

# Done

- No combination of settings prints `PASS` or `FAIL` unless the run qualifies.
- Four commits with the old subjects on `925cd124`, each green alone.
- `git diff --shortstat 925cd124..HEAD` is below 1,150 lines, added plus removed.

# What could go stale

`git grep -n "SC-018" -- samples specs/001-consumer-catalog-bridge/quickstart.md` and the lines of the script header. If the quickstart describes the verdict, correct it.

# Out of scope

The other success criteria, the server of the samples, a run on a phone, and new screens.

# When stuck

If the script cannot run on the machine because it needs `adb`, source its functions from a copy with `main` taken out, and say so in the report.

# Report

The list of the common rules, and the outputs of the made-up sets. Report branch: `crew/report-498-memory-verdict`.
