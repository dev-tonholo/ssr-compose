# Run report: #372, benchmark peaks (bot findings)

## Result

All four findings are done. The work branch is `crew/372-benchmark-peaks-bot`. Its last code commit is `749e48e`, with four commits on top of `5aa887e7` and the old messages:

- `17c7b1a` test(samples): record the native and process memory peaks in the benchmark app
- `18febdb` test(samples): time the first screen from the start of the connection
- `c29499a` test(samples): keep the screen on during a benchmark run
- `749e48e` test(samples): pass a network delay on and print the new figures in the matrix

`git diff --shortstat 5aa887e7..HEAD`: 22 files changed, 797 insertions, 126 deletions.

Nothing ran on a device or an emulator.

## What changed

The first screen time now ends at `intendedVsync + total` of the first frame that reaches the ticker's draw. It is `n/a` when that frame does not hold the draw, or when reports were dropped just before it. It is also `n/a` below API 26, because the app supports API 24 and the vsync time starts at API 26.

`rssPeakMb` is replaced by `rssHighWaterStartMb` and `rssHighWaterMb`, read from `VmHWM` when a phase starts and ends.

`MEMORY_ONLY=1` (extra `memoryOnly`) keeps nothing per frame or per tick. Frame times, `over16`, `over33` and latencies print as `n/a`. `frames`, `shown`, `received` and `droppedReports` are still counted. The new `FrameLog` holds the frame list, so a JVM test can reach it.

The script header explains the SC-018 comparison. The script prints `n/a` for a column when any run of the case has `n/a`, so a median is never taken from only the runs that did report.

## Commands

| Command | Exit |
|---|---|
| `./gradlew -p samples/app testCurrentBenchUnitTest`, new tests for findings 2 and 3 | 1 (red) |
| `./gradlew -p samples/app testCurrentBenchUnitTest`, new tests for finding 1 | 1 (red) |
| `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` on `17c7b1a` | 0 |
| the same on `18febdb` | 0 |
| the same on `c29499a` | 0 |
| the same on `749e48e` | 0 |
| `bash -n samples/scripts/run-update-matrix.sh` | 0 |
| `MEMORY_ONLY=yes bash samples/scripts/run-update-matrix.sh` | 1, as wanted: "MEMORY_ONLY must be 0 or 1" |

The per commit builds were incremental. The log of each shows detekt and the bench unit tests; on `749e48e`, which differs from `c29499a` only in the script, they were up to date. A request to `repo.gradle.org` was refused by the network rules during a build, and the build passed without it.

## Red output

The first failing runs were compile failures, because the types and functions did not exist yet.

Findings 2 and 3:

```
e: BenchmarkPlanTest.kt:26:35 Unresolved reference 'memoryOnly' on receiver of type 'BenchmarkPlan'.
e: BenchmarkPlanTest.kt:32:22 Inapplicable candidate(s): constructor(strings: Map<String, String> = ..., ints: Map<String, Int> = ..., booleans: Map<String, Boolean> = ...): FakeExtras
e: BenchmarkPlanTest.kt:38:24 Cannot infer type for type parameter 'K'. Specify it explicitly.
e: BenchmarkPlanTest.kt:38:24 Cannot infer type for type parameter 'V'. Specify it explicitly.
e: BenchmarkPlanTest.kt:38:24 Inapplicable candidate(s): fun <K, V> mapOf(pair: Pair<K, V>): Map<K, V>
e: BenchmarkPlanTest.kt:38:44 Unresolved reference 'EXTRA_MEMORY_ONLY'.
e: BenchmarkPlanTest.kt:38:62 Cannot infer type for type parameter 'A'. Specify it explicitly.
e: BenchmarkPlanTest.kt:38:62 Cannot infer type for type parameter 'B'. Specify it explicitly.
e: BenchmarkPlanTest.kt:46:160 No parameter with name 'memoryOnly' found.
e: BenchmarkPlanTest.kt:61:5 'boolean' overrides nothing.
e: FrameLogTest.kt:15:19 Unresolved reference 'FrameLog'.
e: FrameLogTest.kt:31:19 Unresolved reference 'FrameLog'.
e: FrameLogTest.kt:46:19 Unresolved reference 'FrameLog'.
e: MemorySamplerTest.kt:32:23 No value passed for parameter 'resident'.
e: MemorySamplerTest.kt:57:27 No value passed for parameter 'resident'.
e: MemorySamplerTest.kt:105:23 No value passed for parameter 'resident'.
e: PhaseMeasurementTest.kt:79:22 Unresolved reference 'FrameFigures'.
e: PhaseMeasurementTest.kt:80:13 No parameter with name 'ticks' found.
e: PhaseMeasurementTest.kt:80:21 Unresolved reference 'TickFigures'.
e: PhaseMeasurementTest.kt:96:33 No value passed for parameter 'latenciesMillis'.
e: PhaseMeasurementTest.kt:96:33 No value passed for parameter 'rssPeakKilobytes'.
e: PhaseMeasurementTest.kt:97:18 Unresolved reference 'FrameFigures'.
e: PhaseMeasurementTest.kt:99:9 No parameter with name 'ticks' found.
e: PhaseMeasurementTest.kt:99:17 Unresolved reference 'TickFigures'.
e: PhaseMeasurementTest.kt:107:9 No parameter with name 'rssHighWaterStartKilobytes' found.
e: PhaseMeasurementTest.kt:108:9 No parameter with name 'rssHighWaterKilobytes' found.
e: ResidentMemoryTest.kt:28:25 Unresolved reference 'highWaterKilobytes'.
e: ResidentMemoryTest.kt:40:25 Unresolved reference 'highWaterKilobytes'.
e: TickLatenciesTest.kt:99:68 No parameter with name 'keepsEach' found.
e: TickLatenciesTest.kt:107:29 Unresolved reference 'figures' on receiver of type 'TickLatencies'.
e: TickLatenciesTest.kt:109:51 Unresolved reference 'keptCount' on receiver of type 'TickLatencies'.
e: TickLatenciesTest.kt:117:68 No parameter with name 'keepsEach' found.
e: TickLatenciesTest.kt:126:51 Unresolved reference 'figures' on receiver of type 'TickLatencies'.
```

Finding 1:

```
e: FirstScreenTimerTest.kt:138:75 Unresolved reference 'onFrame' on receiver of type 'FirstScreenTimer'.
e: PhaseMeasurementTest.kt:99:66 Null cannot be a value of a non-null type 'Double'.
```

## Breaks

Each break was made in the code, the tests ran, and the reverse edit undid it.

Findings 2 and 3:

```
== no trim: exit 1
   ResidentMemoryTest: given a process status, when parsed, then the high water mark is read in kilobytes
      java.lang.AssertionError: expected:<200000> but was:<null>
== missing line reads 0: exit 1
   ResidentMemoryTest: given a status with no high water mark, when parsed, then none is found
      java.lang.AssertionError: actual value is not null expected null, but was:<0>
== frames always kept: exit 1
   FrameLogTest: given a memory only run, when many frames are added, then none is kept and each is counted
      java.lang.AssertionError: expected:<0> but was:<36000>
== frames never kept: exit 1
   FrameLogTest: given a memory only run, when many frames are added, then none is kept and each is counted
      java.lang.AssertionError: expected:<0> but was:<36000>
   FrameLogTest: given a normal run, when frames are added, then their times are in the statistics
      java.lang.AssertionError: expected:<2> but was:<0>
== statistics in memory only: exit 1
   FrameLogTest: given a memory only run, when many frames are added, then none is kept and each is counted
      java.lang.AssertionError: actual value is not null expected null, but was:<FrameStatistics(frames=0, overOneFrame=0, overTwoFrames=0, totalP50Millis=0.0, totalP95Millis=0.0, totalMaxMillis=0.0, uiP50Millis=0.0, uiP95Millis=0.0, renderP50Millis=0.0, renderP95Mi
== clear keeps count: exit 1
   FrameLogTest: given frames so far, when cleared, then nothing is left
      java.lang.AssertionError: expected:<0> but was:<1>
== ticks always kept: exit 1
   TickLatenciesTest: given a memory only run, when many ticks are drawn, then none is kept and each is counted once
      java.lang.AssertionError: expected:<0> but was:<36000>
   TickLatenciesTest: given counted ticks, when reset, then only later ticks are counted
      java.lang.AssertionError: expected:<1> but was:<0>
== redraw counted again: exit 1
   TickLatenciesTest: given a memory only run, when many ticks are drawn, then none is kept and each is counted once
      java.lang.AssertionError: expected:<36000> but was:<72000>
   TickLatenciesTest: given counted ticks, when reset, then only later ticks are counted
      java.lang.AssertionError: expected:<1> but was:<2>
== reset keeps count: exit 1
   TickLatenciesTest: given counted ticks, when reset, then only later ticks are counted
      java.lang.AssertionError: expected:<1> but was:<2>
== memoryOnly not read: exit 1
   BenchmarkPlanTest: given every extra, when read, then the plan carries them
      java.lang.AssertionError: expected:<BenchmarkPlan(screen=rows-1000, label=rows-1000-r2, stillSeconds=5, scrollSeconds=7, memoryOnly=true)> but was:<BenchmarkPlan(screen=rows-1000, label=rows-1000-r2, stillSeconds=5, scrollSeconds=7, memoryOnly=false)>
== memoryOnly on by default: exit 1
   BenchmarkPlanTest: given no extras, when read, then it shows home with the default windows
      java.lang.AssertionError: Expected value to be false.
== absent printed as 0: exit 1
   PhaseMeasurementTest: given no frame times and no latencies, when written, then those figures are not numbers
      java.lang.AssertionError: expected:<[n/a, n/a, n/a, n/a, n/a, n/a, n/a, n/a, n/a, n/a, n/a]> but was:<[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]>
== high water swapped: exit 1
   PhaseMeasurementTest: given new numbers, when written as a line, then they follow the unchanged old figures
      org.junit.ComparisonFailure: expected:<...rssHighWaterStartMb=[5].0 rssHighWaterMb=6....> but was:<...rssHighWaterStartMb=[6].0 rssHighWaterMb=6....>
```

Finding 1:

```
== end at the draw: exit 1
   FirstScreenTimerTest: given the frame of the draw among others, when asked, then the time ends where that frame ends
      java.lang.AssertionError: expected:<270.0> but was:<250.0>
   FirstScreenTimerTest: given reports dropped before the content, when the frame of the draw comes, then it ends the time
      java.lang.AssertionError: expected:<270.0> but was:<250.0>
   FirstScreenTimerTest: given a long frame that goes on after the draw, when asked, then all of it is in the time
      java.lang.AssertionError: expected:<1000.0> but was:<250.0>
   FirstScreenTimerTest: given later connects and draws, when asked, then the first of each still counts
      java.lang.AssertionError: expected:<270.0> but was:<250.0>
   FirstScreenTimerTest: given a loading frame before the content, when asked, then that frame does not end the time
      java.lang.AssertionError: expected:<265.0> but was:<250.0>
== loading frame ends it: exit 1
   FirstScreenTimerTest: given reports dropped before the content, when the frame of the draw comes, then it ends the time
      java.lang.AssertionError: expected:<270.0> but was:<null>
   FirstScreenTimerTest: given a loading frame before the content, when asked, then that frame does not end the time
      java.lang.AssertionError: expected:<265.0> but was:<42.0>
== no vsync check: exit 0
== later frame may still decide: exit 1
   FirstScreenTimerTest: given no report for the frame of the draw, when a later frame comes, then there is no time
      java.lang.AssertionError: actual value is not null expected null, but was:<270.0>
== drop ignored: exit 1
   FirstScreenTimerTest: given reports dropped just before a frame that holds the draw, when asked, then there is no time
      java.lang.AssertionError: actual value is not null expected null, but was:<285.0>
== any drop kills it: exit 1
   FirstScreenTimerTest: given reports dropped before the content, when the frame of the draw comes, then it ends the time
      java.lang.AssertionError: expected:<270.0> but was:<null>
== first draw overwritten: exit 1
   FirstScreenTimerTest: given later connects and draws, when asked, then the first of each still counts
      java.lang.AssertionError: expected:<270.0> but was:<920.0>
== first connect overwritten: exit 1
   FirstScreenTimerTest: given later connects and draws, when asked, then the first of each still counts
      java.lang.AssertionError: expected:<270.0> but was:<-530.0>
== unreported frame reads draw: exit 1
   FirstScreenTimerTest: given reports dropped just before a frame that holds the draw, when asked, then there is no time
      java.lang.AssertionError: actual value is not null expected null, but was:<250.0>
   FirstScreenTimerTest: given the frame of the draw among others, when asked, then the time ends where that frame ends
      java.lang.AssertionError: expected:<270.0> but was:<250.0>
   FirstScreenTimerTest: given reports dropped before the content, when the frame of the draw comes, then it ends the time
      java.lang.AssertionError: expected:<270.0> but was:<250.0>
   FirstScreenTimerTest: given a long frame that goes on after the draw, when asked, then all of it is in the time
      java.lang.AssertionError: expected:<1000.0> but was:<250.0>
   FirstScreenTimerTest: given later connects and draws, when asked, then the first of each still counts
      java.lang.AssertionError: expected:<270.0> but was:<250.0>
   FirstScreenTimerTest: given a draw whose frame has not been reported, when asked, then there is no time yet
      java.lang.AssertionError: actual value is not null expected null, but was:<250.0>
   FirstScreenTimerTest: given a loading frame before the content, when asked, then that frame does not end the time
      java.lang.AssertionError: expected:<265.0> but was:<250.0>
   FirstScreenTimerTest: given no report for the frame of the draw, when a later frame comes, then there is no time
      java.lang.AssertionError: actual value is not null expected null, but was:<250.0>
== missing printed as 0: exit 1
   PhaseMeasurementTest: given no first screen time, when written, then it is not a number
      org.junit.ComparisonFailure: expected:<[n/a]> but was:<[0.0]>
```

`no vsync check` passed every test in that run. I added the test `given a first frame past the draw that starts after it`, and ran the break again:

```
== no vsync check: exit 1
   FirstScreenTimerTest: given a first frame past the draw that starts after it, when asked, then there is no time
      java.lang.AssertionError: actual value is not null expected null, but was:<289.0>
```

## Tables from made-up result files

The script without its last line was sourced, and `print_table` ran on made-up files with three runs of two cases.

```
##### normal

== still: median of 3 runs, 60 s, 0 ms delay each way ==
case                frames        over16        over33      frameP50      frameP95      frameMax     changeP50     changeP95      received         shown     heapEndMb    heapPeakMb       gcCount      gcMillis bytesReceived  serverCpuMs/shown  nativePeakMb    totalPssMb firstScreenMs rssHighWaterStartMb rssHighWaterMb
rows-16                600             5             5             5             5             5             5             5           600           598          20.1          31.5             4            80         90000                  2          18.0          90.2         812.0               140.0          152.0
rows-1000              600             5             5             5             5             5             5             5           600           598          20.1          31.5             4            80         90000                  2          18.0          90.2         812.0               140.0          152.0

== scroll: median of 3 runs, 30 s, 0 ms delay each way ==
case                frames        over16        over33      frameP50      frameP95      frameMax     changeP50     changeP95      received         shown     heapEndMb    heapPeakMb       gcCount      gcMillis bytesReceived  nativePeakMb    totalPssMb firstScreenMs rssHighWaterStartMb rssHighWaterMb
rows-16                900             5             5             5             5             5             5             5           600           598          20.1          31.5             4            80         90000          18.0          90.2         812.0               152.0          162.0
rows-1000              900             5             5             5             5             5             5             5           600           598          20.1          31.5             4            80         90000          18.0          90.2         812.0               152.0          162.0
##### memory-only

== still: median of 3 runs, 60 s, 0 ms delay each way, memory only ==
case                frames        over16        over33      frameP50      frameP95      frameMax     changeP50     changeP95      received         shown     heapEndMb    heapPeakMb       gcCount      gcMillis bytesReceived  serverCpuMs/shown  nativePeakMb    totalPssMb firstScreenMs rssHighWaterStartMb rssHighWaterMb
rows-16                600           n/a           n/a           n/a           n/a           n/a           n/a           n/a           600           598          20.1          31.5             4            80         90000                  2          18.0          90.2         812.0               140.0          152.0
rows-1000              600           n/a           n/a           n/a           n/a           n/a           n/a           n/a           600           598          20.1          31.5             4            80         90000                  2          18.0          90.2         812.0               140.0          152.0

== scroll: median of 3 runs, 30 s, 0 ms delay each way, memory only ==
case                frames        over16        over33      frameP50      frameP95      frameMax     changeP50     changeP95      received         shown     heapEndMb    heapPeakMb       gcCount      gcMillis bytesReceived  nativePeakMb    totalPssMb firstScreenMs rssHighWaterStartMb rssHighWaterMb
rows-16                900           n/a           n/a           n/a           n/a           n/a           n/a           n/a           600           598          20.1          31.5             4            80         90000          18.0          90.2         812.0               152.0          162.0
rows-1000              900           n/a           n/a           n/a           n/a           n/a           n/a           n/a           600           598          20.1          31.5             4            80         90000          18.0          90.2         812.0               152.0          162.0
##### no-first-screen

== still: median of 3 runs, 60 s, 0 ms delay each way ==
case                frames        over16        over33      frameP50      frameP95      frameMax     changeP50     changeP95      received         shown     heapEndMb    heapPeakMb       gcCount      gcMillis bytesReceived  serverCpuMs/shown  nativePeakMb    totalPssMb firstScreenMs rssHighWaterStartMb rssHighWaterMb
rows-16                600             5             5             5             5             5             5             5           600           598          20.1          31.5             4            80         90000                  2          18.0          90.2           n/a               140.0          152.0
rows-1000              600             5             5             5             5             5             5             5           600           598          20.1          31.5             4            80         90000                  2          18.0          90.2           n/a               140.0          152.0

== scroll: median of 3 runs, 30 s, 0 ms delay each way ==
case                frames        over16        over33      frameP50      frameP95      frameMax     changeP50     changeP95      received         shown     heapEndMb    heapPeakMb       gcCount      gcMillis bytesReceived  nativePeakMb    totalPssMb firstScreenMs rssHighWaterStartMb rssHighWaterMb
rows-16                900             5             5             5             5             5             5             5           600           598          20.1          31.5             4            80         90000          18.0          90.2           n/a               152.0          162.0
rows-1000              900             5             5             5             5             5             5             5           600           598          20.1          31.5             4            80         90000          18.0          90.2           n/a               152.0          162.0
```

## Commands for the phone

A normal run, from the repository root:

```sh
ANDROID_SERIAL=<serial> samples/scripts/run-update-matrix.sh
```

The ten minute pair for SC-018. It needs `rows-16` from pull request #479 in the tree. The separate `OUT` keeps the script from deleting the results of the normal run.

```sh
ANDROID_SERIAL=<serial> CASES="rows-16 rows-1000" STILL_SECONDS=600 MEMORY_ONLY=1 \
  OUT="$PWD/samples/build/update-matrix-sc018" samples/scripts/run-update-matrix.sh
```

It takes more than an hour with the default three runs. Compare in the `still` table: `rssHighWaterMb` of `rows-16` minus `rssHighWaterMb` of `rows-1000` must be at most 16. Then check `rssHighWaterStartMb` against `rssHighWaterMb` for `rows-1000` in each `rows-1000-r*.result` file, not only in the medians.

## Skipped

- Device and emulator runs: there is none on this machine. The wiring from `FrameRecorder` to the timer, the API 26 check, the reading of `/proc/self/status` and the `memoryOnly` extra on a real intent are built but not run.
- The full check of the common rules, `check-links.py` and `sync-agents.py`: the brief says only the samples change.

## Noticed and not changed

- The first screen time ends when the frame is done, not when it is on the display. The system still has to show it. A value just under 1,000 ms should not be read as a pass of SC-005.
- In a memory only run the app still creates one short lived `FrameTiming` per frame. Nothing keeps it, but the fast case makes more garbage than the slow one.
- `VmHWM` covers the whole life of the process, including startup.
- The median of each column is taken alone, so the start and end medians can come from different runs.
- `FrameRecorder` still uses `synchronized`, and `TickLatencies` still uses `ConcurrentHashMap`. Both were there before.
- I pushed the fixup commits as I went, then replaced them on my own branch with `git push --force-with-lease` after the autosquash.

## Open questions

1. The `rows-1000` baseline can reach its high water mark before the phase starts. Its true phase peak is then lower than shown, so the difference can look smaller than it is, and a pass is not proven. I kept the two columns as the brief asks and wrote the warning in the script header. Should the harness have a second way to measure the baseline?
2. Is the clock of `INTENDED_VSYNC_TIMESTAMP` the same as `System.nanoTime()` on the reference phone? I took this from the brief. I did not read the platform source. I only checked in the SDK's `api-versions.xml` that the constant starts at API 26. The first phone run should show a number and not `n/a`.
3. A dropped report just before the deciding frame gives `n/a`, even when the lost report may have been an earlier frame. I chose no number over a number that might be wrong.
