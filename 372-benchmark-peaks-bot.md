Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 2: comments on pull request #498)

# Goal and why

The benchmark app will be used to decide whether two success criteria pass on the reference phone, a Moto G6 with Android 9 and an old kernel. A review bot found three places where its numbers could say "pass" when the truth is "fail". Fix them before the phone runs, because each run takes ten minutes or more.

The criteria, word for word:

- SC-005: "An app is accepted and shows its first screen in under 1 second on a local network."
- SC-018, the part that matters here: "On the reference device, with a 1,000-row screen changing for 10 minutes, the app does not crash, at most one update waits on the device at any time, and its memory peak stays within 16 MB of the same screen changing once a second."

# Size

Medium: the benchmark harness of the sample app, the matrix script and their tests. No library code.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `test/372/benchmark-peaks`, head `a52623dd`, which is five commits on `main` at `51f0fcba`. The first one, `5aa887e7`, belongs to another pull request: do not change it. The other four are `bb438945` (memory peaks), `aea5c327` (first screen time), `4863ba28` (screen stays on) and `a52623dd` (the script).

Your branch: `crew/372-benchmark-peaks-bot`, made from `a52623dd`. Fold each fix into the commit it belongs to, with `git commit --fixup=<sha>` and `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 5aa887e7`. It ends with the same four commits and messages, and each one builds.

# Where things are

All below `samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/`:

- `BenchmarkActivity.kt` creates the tools. The `tickerModifier` calls `ticks.onDrawn` and `firstScreen.onDrawn` right after `drawContent()` of the ticker.
- `harness/BenchmarkRun.kt` runs the phases and builds `PhaseMeasurement`.
- `harness/FirstScreenTimer.kt`, `harness/FrameRecorder.kt`, `harness/FrameStatistics.kt` (`FrameTiming`), `harness/TickLatencies.kt`.
- `harness/ResidentMemory.kt`, `harness/MemoryReaders.kt`, `harness/MemorySampler.kt`, `harness/MemoryPeaks.kt`.
- `harness/BenchmarkPlan.kt` reads the extras of the launch, `harness/PhaseMeasurement.kt` writes the numbers.

The tests are in `samples/app/src/bench/test/kotlin/dev/tonholo/ssrcompose/samples/app/harness/`. The script is `samples/scripts/run-update-matrix.sh`.

# Findings and what to build

## 1. The first screen is timed too early

`firstScreenMs` ends when the ticker has drawn. The ticker is near the top of the screen, so the rest of that frame is still to be drawn, and the frame has not reached the display. The number can be below one second when the truth is above.

Keep the ticker's draw as the sign that this frame holds server content. End the time when that same frame is done. `FrameMetrics` gives `INTENDED_VSYNC_TIMESTAMP` and `TOTAL_DURATION`, both from API 26 on, on the same clock as `System.nanoTime()`. The frame that holds the draw is the first one with `intendedVsync <= drawn <= intendedVsync + total`, and its end is `intendedVsync + total`.

- The listener gets the frame after it ended, on another thread, so the time is not there yet when the ticker draws.
- If the platform dropped the report of that frame, there is no right number. Write no number then, not a wrong one. The script must print something that is clearly not a number for it, and one missing number must not end the run.
- Frames before the first server content (the loading screen) must not end the timer.
- Put the choice of the frame in a plain function or class that a JVM test can call with made-up times. Tests: the drawing frame among others, a loading frame before it, a long frame whose work goes on after the draw, and a missing report.

## 2. The memory peak is a sample

`rssPeakMb` is the highest of the readings of `VmRSS` taken every half second. A short peak between two readings is lost. The kernel keeps the true peak of a process in `VmHWM`, in the same file `/proc/self/status`. Resetting it needs a newer kernel than the phone may have, so do not reset it.

- Read `VmHWM` once when a phase starts and once when it ends. Write both, as `rssHighWaterStartMb` and `rssHighWaterMb`. If the second is higher than the first, it is the peak of this phase. If they are equal, the phase stayed at or below it. Both cases are enough for the criterion.
- Take out `rssPeakMb` and the sampling of `VmRSS`. What only served it goes too: the reader that keeps the file open and its buffer, if one plain reading of the file does the job now.
- `heapPeakMb` and `nativePeakMb` stay sampled. The table must say that those two are sampled every half second.
- Tests: the parser with a real status text, and with a text without the line.

## 3. The recorder's own memory counts too

`FrameRecorder` keeps one entry for each frame and `TickLatencies` one for each tick shown, for the whole phase. In ten minutes a fast screen makes up to 36,000 of each and a slow one 600. That difference is the tool's, not the library's, and it goes into the 16 MB.

- Add a run that only measures memory: `MEMORY_ONLY=1` for the script, a boolean extra `memoryOnly` for the activity, false by default. `BenchmarkPlan` reads it.
- In such a run nothing is kept per frame or per tick. The number of frames and of shown updates may still be counted. The first draw must still be seen, because `BenchmarkRun` waits for it.
- The figures that such a run cannot give (frame times, latencies) must not look like a result. Do not print 0 for them.
- A normal run gives the same numbers as today, and the old columns keep their names and their order.
- Test: after many frames and ticks in a memory-only run, nothing was kept, and the counts are right.

## 4. The script does not say how to do the comparison

Add to the header of the script, in at most four lines, how to run the ten-minute comparison for SC-018: the two cases `rows-16` and `rows-1000`, `STILL_SECONDS=600`, `MEMORY_ONLY=1`, and which two columns to compare. `rows-16` comes with pull request #479, which is not in your base. Do not add it to `ProbeScreens.kt`.

# Tests first

For each finding write the failing test before the code. After it passes, break the code once and see it fail.

# Commands

- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench`, on each of the four commits
- `bash -n samples/scripts/run-update-matrix.sh`
- Check the tables with made-up result files: a normal run, a memory-only run, and a run with no first screen time. Paste the output in the report.
- The full check of the common rules is not needed, because only the samples change.

# Done

- Four commits with the old messages on top of `5aa887e7`, each green on its own.
- `git diff --shortstat 5aa887e7..HEAD` is below 1,000 lines.
- No figure in a result line can be read as a pass when it was not measured.

# What could go stale

`git grep -n "rssPeak\|VmRSS\|firstScreenMs" -- samples specs docs`: no hit may describe the old meaning.

# Out of scope

Library code, `samples/server`, `ProbeScreens.kt`, every Markdown file, `java.util.concurrent` in the old `TickLatencies` unless your change replaces that map anyway.

# When stuck

If the clock of `INTENDED_VSYNC_TIMESTAMP` or the availability on API 28 is not what this brief says, write down the source you read and take the choice that can only make the number larger, never smaller.

# Report

The list of the common rules, and the exact commands for the phone: one normal run and the ten-minute pair for SC-018, with what to compare. Use `<serial>` for the device.
