Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 2: three comments on pull request #488)

# Goal and why

A review bot found three faults in the slow connection and in the memory reading of the sample tools. All three are real. Fix them, so that the phone runs for SC-018 can trust the tools.

# Size

Medium: one class of the sample server, the memory reading of the benchmark app, the script's columns, and their tests.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `test/372/slow-network-and-peaks`, head `b50e54b3`, five commits on `main` at `0704249c`. Your branch: `crew/372-measurement-2-bot`, made from that head. Fold each fix into the commit it belongs to, with `git commit --fixup=<sha>` and `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 0704249c`. It ends with the same five commits and messages, and each one builds.

# Findings

1. `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/DelayedConnection.kt`: a refused app never sees why. `ProducerSession.sendRefusal()` is done when `send()` returns, and the server then closes the connection. With a delay, the refusal still waits at that moment and is dropped. A real slow network delivers what was sent before the close. So `close()` lets the frames that were already accepted go out, each at its time, and then closes the real connection. A frame that comes after `close()` is refused, as today. If the real connection is already closed or a send fails, the waiting frames are dropped and `close()` still ends. `close()` must never wait longer than the delay plus the time of the sends. The test "still waiting when closed", which expects that nothing goes out, changes its expected result, because the rule changed. Read how the producer and `Main.kt` call `close()`, also when a session is cancelled: a cancelled session must not hang, and must not lose the close of the real connection.
2. The benchmark app reads the memory of the whole process once, after each phase. A peak in the middle of the phase is missed. SC-018 allows at most 16 MB more. `Debug.getMemoryInfo` is too slow to call in the sampling loop on an old phone. Read `VmRSS` from `/proc/self/status` at the same times as the two heaps, which is cheap, and give its peak as one more figure, `rssPeakMb`, at the end of the result line and of the script's table. Keep `totalPssMb` as it is. Parse the file in a function that a JVM test can call with a text. Reading it must make as little garbage as possible, because it runs during the measured phase.
3. `DelayedConnection.kt`: each direction can hold 1,024 frames, and a frame may be up to 8 MiB, so one session could hold 8 GiB. Limit what waits by its size, not only by its number: at most 16 MiB of waiting frames in each direction, and a frame larger than that may wait alone. The writer waits when the limit is reached. Order and delay stay as they are.

# Tests first

- Finding 1: a frame sent right before `close()` arrives after the delay, and the real connection is closed after it. A second test with the sample server as a whole, if the existing tests make that possible: an app with a catalog version that the server does not hold gets `Refused` with a delay of 150 ms. A third: the real connection fails while frames wait, and `close()` ends.
- Finding 2: the parser with a real text, with a text that has no `VmRSS`, and the peak over several readings.
- Finding 3: two large frames do not wait together, the second one waits for its turn, and a frame above the limit passes alone.

Break the code for each one and see it fail.

# Commands

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server build`
- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench`
- `bash -n samples/scripts/run-update-matrix.sh`
- The full check of the common rules is not needed: only samples change.

# Report

As in `common.md`. Give the exact phone commands of the earlier report again (`crew/report-372-measurement-2-repair`, section "Commands for the phone"), with the new figure where it helps.

# Out of scope

Library code, `ProbeScreens.kt`, `ProbeScreensTest.kt`, any Markdown file.

# When stuck

If letting frames go out at the close makes a session hang in a case you cannot fix inside `DelayedConnection`, stop and describe the case.
