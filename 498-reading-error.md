Crew role: worker · Dispatched by: engineering-manager · Item: #372, pull request #498, two comments of a review bot

# Goal and why

`samples/scripts/run-update-matrix.sh` prints `SC-018 memory: PASS` or `FAIL`, and that line goes into the record of the acceptance test. A review bot found two ways in which it can still say too much:

1. It gives a verdict for any phone. SC-018 is about one reference phone.
2. It treats the peak that Linux reports (`VmHWM`) as exact. The kernel keeps part of that count per thread and adds it up late, so the number can be off, and a result near the limit can then print `PASS` by mistake.

Make the verdict right in both cases.

# Size and reason

Small. One script, one new figure in the benchmark app, and its tests.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Fetch `test/372/benchmark-peaks`, head `df993c47`. Make your branch `crew/498-reading-error` from it. Its four commits sit on `925cd124`, which belongs to another pull request: do not change that one. Fold each fix into the commit it belongs to, so that the branch ends with the same four commits and subjects, each one green. Force pushes are blocked: arrange the commits locally and push once in the final form. Until then push to `crew/498-reading-error-draft-1`, `-2` and so on.

# Facts

- SC-018, `specs/001-consumer-catalog-bridge/spec.md:371`: "On the reference device, with a 1,000-row screen changing for 10 minutes, the app does not crash, at most one update waits on the device at any time, and its memory peak stays within 16 MB of the same screen changing once a second." Line 378 names the reference device: a Moto G6 with Android 9.
- On that phone `getprop ro.product.model` prints `moto g(6)` and `getprop ro.build.version.release` prints `9`.
- `reasons_against_a_verdict` in the script lists why a run does not qualify, joined with `; `. `print_memory_verdict` prints the line.
- `ResidentMemory.kt` (`samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/`) reads `VmHWM` from `/proc/self/status`. `BenchmarkRun.kt` reads it at the start and at the end of a phase. `PhaseMeasurement.kt` turns it into the result line.
- `VmRSS` in `/proc/self/status` comes from the same counters as `VmHWM`. The `Rss:` lines of `/proc/self/smaps` are counted page by page when the file is read, so their sum is exact at that moment. The distance between the two is what the counters are off by. The phone has kernel 3.18, which has no `smaps_rollup`.
- The text of the test for `ResidentMemory.kt` already holds a `VmRSS` line.

# What to do

1. Device. Read the model and the Android version of the phone once, at the start. Print them in one line above the tables, for every run. Add a reason to `reasons_against_a_verdict` when they are not the reference ones, for example `the device is Pixel 7 Pro, Android 16, not moto g(6), Android 9`. The two reference values are `readonly` at the top of the script. A model name can hold spaces and brackets: quote it and compare it as plain text, not as a pattern.
2. Reading error. After the end mark of a phase is read, the app reads `VmRSS` and then the sum of `Rss:` in `smaps`, and reports the distance between them, always 0 or more, as `rssErrorKiB` in the result line, after `rssHighWaterKiB`. Read the file line by line, not as one text: it is several megabytes long. Make two small pure functions for the parsing, next to `highWaterKilobytes`, and share the code that finds a `key: number kB` line.
3. Verdict. The error of a case is the largest `rssErrorKiB` of its still runs. The margin is the error of the fast case plus the error of the baseline case.
   - `PASS` when the difference plus the margin is at most the limit, and the old condition on the early peak holds.
   - `FAIL` when the difference minus the margin is above the limit, and its old condition on the early peak holds.
   - `NOT PROVEN` otherwise. When the margin is the cause, print `The limit is within the reading error of <margin> KiB`. When the early peak is the cause, keep the line that is there. When both are, print both.
   - A run with no `rssErrorKiB` gives `not measured`.
4. Keep the shape of the line, and add the margin: `SC-018 memory: PASS, 10000 KiB more, at most 16384 allowed, reading error 900 KiB`.
5. Correct the header of the script and the sentence about `rssHighWaterMb` at the end of `main`.

# Tests

Tests first, in `ResidentMemoryTest.kt` and `PhaseMeasurementTest.kt`: several `Rss:` lines are added up, `Rss` lines are not mixed up with `Pss:` or `Shared_Clean:`, no line gives null, a counter below and above the exact sum gives the same positive distance.

Check the verdict with made-up result files, sourced from a copy of the script without the `main` call, as before. One set for each of these: PASS with a margin, exactly at the limit with the margin, one KiB over it, FAIL with a margin, a difference above the limit by less than the margin, an early peak with no margin problem, both problems at once, another phone, the right model with another Android version, a model name with spaces and brackets, no error figure. Paste the output of all of them in the report. Do not commit the made-up files.

# Commands

- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` on each of the four commits
- `bash -n samples/scripts/run-update-matrix.sh`, and `shellcheck` on it if the machine has it
- The full check of the common rules is not needed, because only the samples change.

# Done

- The script prints `PASS` or `FAIL` only on the reference phone and only when the reading error cannot change the answer.
- Four commits with the old subjects on `925cd124`, each green alone.
- `git diff --shortstat 925cd124..HEAD` is at most 1,190 lines, added plus removed. It is 1,083 now. If you cannot stay below, stop and say what is left.

# What could go stale

`git grep -n "SC-018\|VmHWM\|high water" -- samples specs/001-consumer-catalog-bridge/quickstart.md`, and the fake constructor calls of `PhaseMeasurement` in the tests.

# Out of scope

The other success criteria, the server of the samples, a run on a phone, and new screens.

# When stuck

If the script cannot run because it needs `adb`, source its functions from a copy with `main` taken out, and say so in the report.

# Report

The list of the common rules, and the outputs of the made-up sets. Report branch: `crew/report-498-reading-error`.
