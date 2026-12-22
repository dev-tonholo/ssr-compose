Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 2: two small findings of the review)

# Goal and why

The review of your branch passed, with small findings. Two of them are about the delayed connection of the sample server and are quick to fix.

# Size

Small: one source file and its test file.

# Skills

`build-and-verify`, before the first Gradle command. `rafaeltonholo-skills:kotlin-coroutines-guidance` for the first finding, if you have it.

# Base

Branch `test/372/slow-network-and-peaks`, head `79204510`, five commits on `main` at `32636dd5`. Your branch: the same one. Fold the fix into commit `795176c6`, with `git commit --fixup=<sha>` and `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 32636dd5`, and push with `--force-with-lease`. It ends with the same five commits and messages, and each one builds.

# Findings

The review is in the branch `crew/report-372-measurement-2-review`, file `cloud-report.md`.

1. `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/DelayedConnection.kt`, `sendWhenDue`, commit `795176c6`: when the delegate's `send` throws a `CancellationException` that does not come from the sender's own cancel, the sender ends and nothing is closed. The app then waits without an answer. Close the connection however the loop ends. `close()` can run twice, and that is safe.
2. The same function: no test covers a delegate that is already closed. Add tests with a delegate whose `send` throws `ClosedSendChannelException`, and one whose `send` throws `CancellationException`. Each asserts that `incoming` ends and that the delegate was closed. Both must fail when the closing is taken away.

The review's third finding, the memory read inside the server's CPU window, stays as it is: the script looks at the status once per second, so its own error is much larger.

# Commands

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server build`
- The sample app and the full check of the common rules are not needed: only the sample server changes.

# Report

As before, and keep the section with the exact commands for the phone, corrected in two points that the review found: the memory limit of SC-018 is one figure, so add the differences of `heapPeakMb` and `nativePeakMb` before comparing with 16 MB, and compare `totalPssMb` too. Name the columns that show "never hangs" and "shows the newest state it can": `frameMax` and `changeP95` of the `still` table.

# Out of scope

A refusal that is lost with a delay, the sample app, the script, library code, `ProbeScreens.kt`, any Markdown file.

# When stuck

If closing in every case breaks one of the existing tests, stop and describe which one and why.
