Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 2: three small findings of the review)

# Goal and why

The review of your branch passed, with three small findings that are quick to fix. Two are about the delayed connection of the sample server and one makes the server's CPU figure count a little too much.

# Size

Small: two source files, one test file, perhaps one line of the script.

# Skills

`build-and-verify`, before the first Gradle command. `rafaeltonholo-skills:kotlin-coroutines-guidance` for the first finding, if you have it.

# Base

Branch `test/372/slow-network-and-peaks`, head `79204510`, five commits on `main` at `32636dd5`. Your branch: the same one. Fold each fix into the commit that wrote the code, with `git commit --fixup=<sha>` and `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 32636dd5`, and push with `--force-with-lease`. It ends with the same five commits and messages, and each one builds.

# Findings

The review is in the branch `crew/report-372-measurement-2-review`, file `cloud-report.md`.

1. `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/DelayedConnection.kt`, `sendWhenDue`, commit `795176c6`: when the delegate's `send` throws a `CancellationException` that does not come from the sender's own cancel, the sender ends and nothing is closed. The app then waits without an answer. Close the connection however the loop ends. `close()` can run twice, and that is safe.
2. The same function: no test covers a delegate that is already closed. Add tests with a delegate whose `send` throws `ClosedSendChannelException`, and one whose `send` throws `CancellationException`. Each asserts that `incoming` ends and that the delegate was closed. Both must fail when the closing is taken away.
3. `samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/BenchmarkRun.kt`, `measure`, commit `736b7a00`: the script `samples/scripts/run-update-matrix.sh` measures the server's CPU time from the status `still` to the status `scroll`. The app now reads the process memory between the two, so the server's work during that read is counted too. End the CPU window at the end of the phase: the app writes a status as soon as the phase is over, before it reads and calculates anything, and the script stops the clock there. Look at every place in the script that waits for a status, also in the case where the script polls too slowly to see the short one, and show with a made-up status file that it still ends.

# Commands

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server build`
- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench`
- `bash -n samples/scripts/run-update-matrix.sh`
- The full check of the common rules is not needed.

# Report

As before, and keep the section with the exact commands for the phone, corrected in two points that the review found: the memory limit of SC-018 is one figure, so add the differences of `heapPeakMb` and `nativePeakMb` before comparing with 16 MB, and compare `totalPssMb` too. Name the columns that show "never hangs" and "shows the newest state it can": `frameMax` and `changeP95` of the `still` table.

# Out of scope

A refusal that is lost with a delay, library code, `ProbeScreens.kt`, any Markdown file.

# When stuck

If the third finding needs more than one new status, stop there, keep the first two, and describe the problem.
