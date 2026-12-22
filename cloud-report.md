# Report: four bot points on #488 and #498

Result: all four points are repaired. The five folded commits build and pass their checks. shellcheck was not run.

## Commits

Branch `crew/488-498-bot-points`, on `c278ba54`. Last code commit `03ea070`.

| Commit | Repairs | Point |
|---|---|---|
| `51f8b85` | `c278ba54` | 2, the still dump |
| `4000990` | `c278ba54` | 4, the old note |
| `9b07d0a` | `8e89b47c` | 1, the test of an answer on its way |
| `03ea070` | `9b0524a6` | 3, the longest gap |

Folded on `9aaa610a` (not pushed): `85ddd41` (#488), then `b30e817`, `a5822e4`, `5d50bce`, `8a151d2` (#498). The folded tree is the same as the tree of `03ea070`. From `85ddd41` to `8a151d2` there are 1063 added and 124 removed lines, 1187 in total.

One conflict came up while folding, in `PhaseMeasurementTest.kt`, when the repair of `9b0524a6` was applied and again at `c28ff62d`. A later commit adds a test at the same place as the new one. At `b30e817` I kept only the new test. At `a5822e4` I took the file as it is on the work branch.

## Point 1

The handler now sends the answer, closes the connection and then completes `closing`. The client waits for `closing`. The assertion is the same.

Command for each run: `./gradlew -p samples/server test --tests '*SampleSessionRouteTest.given an answer on its way*' --rerun`. The break adds `reading.cancel()` to `DelayedConnection.close()`.

| Test | Code | Passed | Failed |
|---|---|---|---|
| old | break | 8 | 12 |
| new | break | 0 | 20 |
| new | no break | 20 | 0 |

The failures with the break are `kotlinx.coroutines.TimeoutCancellationException` after the 30 s test timeout, for the old and the new test. They are not a failure of the assertion.

The old test count is from 17 runs of one loop and 3 extra runs. Three runs of the loop did not start because of Maven Central 429 answers.

## Point 3

`longestGapMillis` is null when no clock count was drawn since the app started. The report prints `n/a`.

The warm-up is long enough. `BenchmarkRun.kt` waits for the first draw and then 5 s before the still phase. The slowest screen period in `ProbeScreens.kt` is 1 s.

Red, `./gradlew -p samples/app testCurrentBenchUnitTest --tests '*TickLatenciesTest'`, exit 1:

```
given only fixed counts, when reading the longest gap, then there is none FAILED
java.lang.AssertionError: expected:<[null, null]> but was:<[30000.0, 30000.0]>
```

Red, `./gradlew -p samples/app testCurrentBenchUnitTest --tests '*PhaseMeasurementTest'`, exit 1. It is a compile failure, because the type did not allow null yet:

```
PhaseMeasurementTest.kt:115:97 Null cannot be a value of a non-null type 'Double'.
```

Green, `./gradlew -p samples/app testCurrentBenchUnitTest --rerun`, exit 0.

Breaks, each with `./gradlew -p samples/app testCurrentBenchUnitTest`, exit 1, one failed test of 58, then undone:

| Break | Failed test and assertion |
|---|---|
| `takeIf { true }` | only fixed counts: expected `[null, null]`, was `[30000.0, 30000.0]` |
| `takeIf { counted > countedAtReset }` | no tick in the phase: expected `[30000.0, 30000.0]`, was `[null, null]` |
| `?: "0.0"` in the report | no gap: expected `n/a`, was `0.0` |

`TickLatenciesTest` is run by the unit test tasks of the bench variants, which `check` includes: `testCurrentBenchUnitTest`, `testCatalogV1BenchUnitTest`, `testEmptyCatalogBenchUnitTest` and `testShowcaseBenchUnitTest`. On `8a151d2` each ran 18 tests with no failure.

## Point 2, the fake device

A fake `adb`, a fake `gradlew` and a fake server process in a throwaway folder, with a copy of the committed script. One case (`home-1000`), one run, `STILL_SECONDS=2`, `SCROLL_SECONDS=3`. Each line is `[phase] command`. The fake result lines have only a few keys, so the other table columns print `died`.

Normal order, exit 0. The still dump (frame 101) is taken at `still-ended`, the scroll dump (frame 102) at `done`:

```
== normal: exit 0
[none] shell dumpsys gfxinfo <package> reset
[warming] read status -> warming
[still] read status -> still
[still-ended] read status -> still-ended
[still-ended] shell dumpsys gfxinfo <package> framestats -> frame 101
[still-ended] read status -> still-ended
[scroll] read status -> scroll
[scroll] shell cat <files>/home-1000-r1.result
[scroll] read status -> scroll
[scroll] shell dumpsys gfxinfo <package> reset
[scroll] shell input swipe 540 1700 540 700 400
[scroll] read status -> scroll
[scroll] read status -> scroll
[scroll] shell input swipe 540 700 540 1700 400
[scroll] read status -> scroll
[scroll] read status -> scroll
[scroll-ended] read status -> scroll-ended
[done] read status -> done
[done] shell dumpsys gfxinfo <package> framestats -> frame 102
[done] shell cat <files>/home-1000-r1.result
-- stderr
-- files
home-1000-r1.result
home-1000-r1.scroll.gfxinfo
home-1000-r1.server
home-1000-r1.still.gfxinfo
server.log
home-1000-r1.scroll.gfxinfo:frame 102
home-1000-r1.still.gfxinfo:frame 101
```

Missed `still-ended`, exit 0. No still file, the message is printed, the still record is kept:

```
== missed: exit 0
[none] shell dumpsys gfxinfo <package> reset
[warming] read status -> warming
[still] read status -> still
[scroll] read status -> scroll
[scroll] read status -> scroll
[scroll] shell cat <files>/home-1000-r1.result
[scroll] read status -> scroll
[scroll] shell dumpsys gfxinfo <package> reset
[scroll] shell input swipe 540 1700 540 700 400
[scroll] read status -> scroll
[scroll] read status -> scroll
[scroll] shell input swipe 540 700 540 1700 400
[scroll] read status -> scroll
[scroll] read status -> scroll
[scroll-ended] read status -> scroll-ended
[done] read status -> done
[done] shell dumpsys gfxinfo <package> framestats -> frame 101
[done] shell cat <files>/home-1000-r1.result
-- stderr
home-1000-r1 was past still-ended before it was seen
Could not save the still frame times of home-1000-r1
-- files
home-1000-r1.result
home-1000-r1.scroll.gfxinfo
server.log
home-1000-r1.scroll.gfxinfo:frame 101
```

Dump that fails, exit 0. The partial file is deleted, the message is printed, the still record and the server CPU are kept:

```
== dumpfail: exit 0
[none] shell dumpsys gfxinfo <package> reset
[warming] read status -> warming
[still] read status -> still
[still-ended] read status -> still-ended
[still-ended] shell dumpsys gfxinfo <package> framestats -> frame 101
[still-ended] the dump failed
[still-ended] read status -> still-ended
[scroll] read status -> scroll
[scroll] shell cat <files>/home-1000-r1.result
[scroll] read status -> scroll
[scroll] shell dumpsys gfxinfo <package> reset
[scroll] shell input swipe 540 1700 540 700 400
[scroll] read status -> scroll
[scroll] read status -> scroll
[scroll] shell input swipe 540 700 540 1700 400
[scroll] read status -> scroll
[scroll] read status -> scroll
[scroll-ended] read status -> scroll-ended
[done] read status -> done
[done] shell dumpsys gfxinfo <package> framestats -> frame 102
[done] shell cat <files>/home-1000-r1.result
-- stderr
Could not save the still frame times of home-1000-r1
-- files
home-1000-r1.result
home-1000-r1.scroll.gfxinfo
home-1000-r1.server
server.log
home-1000-r1.scroll.gfxinfo:frame 102
```

The whole script with one case and one run is the normal case. It ended with exit 0 and printed the still table, the scroll table and the memory of each run.

## Point 4

The line about `rows-16` is removed.

## Builds of the folded commits

| Commit | Command | Exit |
|---|---|---|
| `85ddd41` | `./gradlew -p samples/server check` | 0 |
| `b30e817` | `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` | 0 |
| `a5822e4` | the same | 0 |
| `5d50bce` | the same | 0 |
| `8a151d2` | the same | 0 |
| `8a151d2` | `./gradlew -p samples/server check` | 0 |

Maven Central answered 429 many times. I ran the same command again after two minutes each time.

## Other commands

- `bash -n samples/scripts/run-update-matrix.sh`: exit 0
- `python3 .ai/scripts/check-links.py`: exit 0
- `python3 .ai/scripts/sync-agents.py --check`: exit 0
- `git grep -n "rows-16\|longestGap\|still.gfxinfo" -- docs specs samples/scripts`: no hit in `docs` or `specs`, and no text in the script is out of date

## Skipped

- shellcheck. It is not installed. I downloaded the `shellcheck-py` package from PyPI to get it, and auto mode blocked running that binary, so I deleted the download. Run `shellcheck samples/scripts/run-update-matrix.sh` on a machine that has it.
- Everything that needs a device.
- The full root check, as the brief says.

## Noticed and not changed

- The still dump is in the same chain as the server CPU reading. If the `still` phase is missed, or the first CPU reading fails, no dump is taken and the message is printed.
- #498 is 13 lines under the limit of 1,200.

## Open questions

- With the break, the new test fails by timeout and not by its assertion. I kept the test as the brief describes it.

## Range diff

`git range-diff 9aaa610a..c278ba54 9aaa610a..8a151d2`

```
1:  8e89b47 ! 1:  85ddd41 test(samples): add a delay to the sample server's connection
    @@ samples/server/src/test/kotlin/dev/tonholo/ssrcompose/samples/server/SampleSessi
     +            // Arrange
     +            val clock = FakeCountingClock()
     +            val answered = CompletableDeferred<Unit>()
    ++            val closing = CompletableDeferred<Unit>()
     +            val mayGoOut = CompletableDeferred<Unit>()
     +            val time = NetworkTime(clock = clock, wait = { if (answered.isCompleted) mayGoOut.await() })
     +            application {
    @@ samples/server/src/test/kotlin/dev/tonholo/ssrcompose/samples/server/SampleSessi
     +                        connection.incoming.first()
     +                        answered.complete(value = Unit)
     +                        connection.send(frame = byteArrayOf(2))
    ++                        connection.close()
    ++                        closing.complete(value = Unit)
     +                    }
     +                }
     +            }
    @@ samples/server/src/test/kotlin/dev/tonholo/ssrcompose/samples/server/SampleSessi
     +            withTimeout(TEST_TIMEOUT) {
     +                client.webSocket(urlString = "/") {
     +                    outgoing.send(Frame.Binary(fin = true, data = byteArrayOf(1)))
    -+                    answered.await()
    ++                    closing.await()
     +                    outgoing.send(Frame.Binary(fin = true, data = byteArrayOf(3)))
     +                    select {
     +                        async { clock.marks.first { it == STAMPS_WITH_LATE_MESSAGE } }.onAwait { }
2:  9b0524a ! 2:  b30e817 test(samples): record the native and process memory peaks in the benchmark app
    @@ samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/PhaseMea
     +            "rssHighWaterStartKiB" to rssHighWaterStartKilobytes.toString(),
     +            "rssHighWaterKiB" to rssHighWaterKilobytes.toString(),
     +            "rssReadGapKiB" to rssReadGapKilobytes.toString(),
    -+            "longestGapMs" to ticks.longestGapMillis.oneDecimal(),
    ++            "longestGapMs" to (ticks.longestGapMillis?.oneDecimal() ?: NOT_MEASURED),
              ),
          )
      
    @@ samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/TickLate
     +
     +/**
     + * The ticks shown in one phase. [latenciesMillis] is null when the time of each was not kept. [longestGapMillis] is
    -+ * the longest time without a new tick, the start and the end of the phase included.
    ++ * the longest time without a new tick, the start and the end of the phase included, and null when no tick was drawn
    ++ * since the app started.
     + */
    -+internal data class TickFigures(val shown: Int, val latenciesMillis: List<Double>?, val longestGapMillis: Double)
    ++internal data class TickFigures(val shown: Int, val latenciesMillis: List<Double>?, val longestGapMillis: Double?)
     +
     +private data class TickGaps(val latestChangeNanos: Long, val longestNanos: Long = 0L) {
     +    fun changedAt(nanos: Long) =
    @@ samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/TickLate
              firstDrawNanos.entries.sortedBy { it.key }.map { [tick, nanos] -> offset.serverMillisAt(nanos = nanos) - tick }
      
     +    fun figures(offset: ClockOffset): TickFigures {
    -+        val longestGapMillis = gaps.value.changedAt(nanos = nanoTime()).longestNanos / NANOS_PER_MILLI
    ++        val longestGap = gaps.value.changedAt(nanos = nanoTime()).longestNanos / NANOS_PER_MILLI
     +        val latencies = if (keepsEach) latenciesMillis(offset = offset) else null
     +        return TickFigures(
     +            shown = latencies?.size ?: (counted - countedAtReset),
     +            latenciesMillis = latencies,
    -+            longestGapMillis = longestGapMillis,
    ++            longestGapMillis = longestGap.takeIf { latestTick != 0L },
     +        )
     +    }
     +
    @@ samples/app/src/bench/test/kotlin/dev/tonholo/ssrcompose/samples/app/harness/Pha
     +        assertEquals(expected = FRAME_COUNT.toString(), actual = numbers["frames"])
     +        assertEquals(expected = SHOWN_COUNT.toString(), actual = numbers["shown"])
     +    }
    ++
    ++    @Test
    ++    fun `given no gap, when written, then it is not a number`() {
    ++        // Arrange
    ++        val measurement = measurement().copy(
    ++            ticks = TickFigures(shown = SHOWN_COUNT, latenciesMillis = null, longestGapMillis = null),
    ++        )
    ++
    ++        // Act
    ++        val numbers = measurement.toReport(phase = BenchmarkPhase.Still).numbers
    ++
    ++        // Assert
    ++        assertEquals(expected = "n/a", actual = numbers["longestGapMs"])
    ++    }
     +
          private fun measurement() = PhaseMeasurement(
     -        frames = frameStatistics(frames = emptyList()),
    @@ samples/app/src/bench/test/kotlin/dev/tonholo/ssrcompose/samples/app/harness/Tic
     +    }
     +
     +    @Test
    -+    fun `given no tick in the phase, when reading the longest gap, then it is the whole phase`() {
    ++    fun `given only fixed counts, when reading the longest gap, then there is none`() {
     +        // Arrange
    -+        val draws = emptyList<Draw>()
    ++        val draws = listOf(Draw(atMillis = 1_000, count = ROW_INDEX), Draw(atMillis = 2_000, count = ROW_INDEX))
     +
     +        // Act
     +        val gaps = longestGaps(draws = draws, endMillis = 30_000)
     +
     +        // Assert
    ++        assertEquals(expected = listOf<Double?>(null, null), actual = gaps)
    ++    }
    ++
    ++    @Test
    ++    fun `given no tick in the phase, when reading the longest gap, then it is the whole phase`() {
    ++        // Arrange
    ++        val before = listOf(tick(atMillis = 1_000))
    ++
    ++        // Act
    ++        val gaps = longestGaps(before = before, startMillis = 60_000, draws = emptyList(), endMillis = 90_000)
    ++
    ++        // Assert
     +        assertEquals(expected = listOf(30_000.0, 30_000.0), actual = gaps)
     +    }
     +
3:  c28ff62 ! 3:  a5822e4 test(samples): time the first screen from the start of the connection
    @@ samples/app/src/bench/test/kotlin/dev/tonholo/ssrcompose/samples/app/harness/Pha
     +        assertEquals(expected = "n/a", actual = numbers["firstScreenMs"])
     +    }
     +
    -     private fun measurement() = PhaseMeasurement(
    -         frames = FrameFigures(count = 0, statistics = frameStatistics(frames = emptyList())),
    -         droppedReports = DROPPED_REPORTS,
    +     @Test
    +     fun `given no gap, when written, then it is not a number`() {
    +         // Arrange
     @@ samples/app/src/bench/test/kotlin/dev/tonholo/ssrcompose/samples/app/harness/PhaseMeasurementTest.kt: class PhaseMeasurementTest {
              heapPeakKilobytes = KILOBYTES_PER_TWO_MEGABYTES,
              nativePeakKilobytes = KILOBYTES_PER_THREE_MEGABYTES,
4:  4a543c5 = 4:  5d50bce test(samples): keep the screen on during a benchmark run
5:  c278ba5 ! 5:  8a151d2 test(samples): pass a network delay on and print the new figures in the matrix
    @@ samples/scripts/run-update-matrix.sh
     +# MEMORY_ONLY=1 keeps nothing per frame or tick, so frame times and latencies print as n/a.
     +# SC-018: CASES="rows-16 rows-1000" STILL_SECONDS=600 MEMORY_ONLY=1. The script prints the memory of each run and no
     +# verdict: it runs the bench build, and the kernel's count of the peak can be off.
    -+# The server does not register rows-16 yet, so add that screen before this run.
      set -euo pipefail
      
      : "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the device serial}"
    @@ samples/scripts/run-update-matrix.sh: swipe() {
     -  cpu_start=$(server_cpu_millis) || return 1
     -  wait_for_phase "${label}" scroll || return 1
     -  cpu_end=$(server_cpu_millis) || return 1
    +-  device shell dumpsys gfxinfo "${PACKAGE}" framestats >"${OUT}/${label}.still.gfxinfo" || return 1
     +    --es label "${label}" --ei stillSeconds "${STILL_SECONDS}" --ei scrollSeconds "${SCROLL_SECONDS}" \
     +    --ez memoryOnly "$([[ "${MEMORY_ONLY}" == 1 ]] && echo true || echo false)" >/dev/null || return 1
    -+  local cpu_start cpu_end=""
    ++  local cpu_start cpu_end="" still_frames=""
     +  if wait_for_phase "${label}" still && cpu_start=$(server_cpu_millis) && wait_for_phase "${label}" still-ended; then
     +    cpu_end=$(server_cpu_millis) || cpu_end=""
    ++    device shell dumpsys gfxinfo "${PACKAGE}" framestats >"${OUT}/${label}.still.gfxinfo" && still_frames=saved
     +  fi
    ++  [[ -n "${still_frames}" ]] ||
    ++    { rm -f "${OUT}/${label}.still.gfxinfo"; echo "Could not save the still frame times of ${label}" >&2; }
     +  wait_for_phase "${label}" scroll || true
     +  copy_record "${label}" still || return 1
     +  [[ -z "${cpu_end}" ]] || echo "serverCpuMillis=$((cpu_end - cpu_start))" >"${OUT}/${label}.server" ||
    @@ samples/scripts/run-update-matrix.sh: swipe() {
     +run_scroll_phase() {
     +  local label=$1
     +  [[ "$(phase_of "${label}")" == scroll ]] || return 1
    -   device shell dumpsys gfxinfo "${PACKAGE}" framestats >"${OUT}/${label}.still.gfxinfo" || return 1
        device shell dumpsys gfxinfo "${PACKAGE}" reset >/dev/null || return 1
     -  scripted_swipes || return 1
     +  scripted_swipes "${label}" || return 1
```
