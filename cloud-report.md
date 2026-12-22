# Report: 498 last points

## Result

All four points are settled, both new tests are in, and each of the four folded commits builds. `crew/498-last-points` starts at `29cd3c2b`. Its last code commit is `6dcb5f2`. No phone or emulator, so nothing ran on a device.

## Commits

- `38e7462` fixup of `29cd3c2b`: header note about `rows-16` (point 2).
- `80fd409` fixup of `29cd3c2b`: a server CPU file that cannot be written no longer fails the still phase (point 3).
- `6dcb5f2` fixup of `1c172394`: a tick equal to the latest one is neither stored nor counted, with two tests (point 1).

The fixups are not folded on the branch. Folded with `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 925cd124` in a throwaway worktree (exit 0, no conflicts), they give `70c83ed`, `ac5db02`, `420d2a6`, `4b1f55e`. The folded head has the same files as `6dcb5f2`. Those four hashes are not pushed.

The pull request is now 1,033 added and 123 removed lines, 1,156 in total (limit 1,200).

## Point 1

Red, before the fix (`./gradlew -p samples/app testCurrentBenchUnitTest --tests '*TickLatenciesTest'`, exit 1, 17 tests, 1 failed):

```
TickLatenciesTest > given a kept tick drawn before the reset, when drawn again, then it is not counted and has no latency FAILED
    java.lang.AssertionError at TickLatenciesTest.kt:108
```

Line 108 is `assertEquals(expected = 0, actual = figures.shown)`.

The test for the counting mode was not red on the old code, although the brief expected both to be. That mode already ignored a tick equal to the latest one. To show the test guards it, I removed `|| count == latestTick` from the fixed code (exit 1, 17 tests, 6 failed). Both new tests failed, the counting one at line 124, which is `assertEquals(expected = 0, actual = figures.shown)`. Four older tests failed too. The existing `given counted ticks, when reset, then only later ticks are counted` already covers part of the new counting test.

With the check back, the same command exited 0.

## Point 2

The server registers `rows-1000`, `rows-100` and `rows-0`, and no `rows-16` (`ProbeScreens.kt`). The `# SC-018:` sentence runs onto the next line, so the new line goes after the whole sentence, not between its two halves.

## Point 3

I also remove the partial `.server` file when the write fails. Without that, an empty file would leave the run out of the server CPU median with no `n/a`.

The script has no test setup, so I used a throwaway harness outside the repository. It loads `run_once`, `count_dead_run` and `run_still_phase` from the script, fakes the device, and links the `.server` path to `/dev/full`.

- Before the change (harness exit 0): `write error: No space left on device`, `Run case-r1 did not finish its still phase`, `dead_runs=1`, `still record lost`.
- After the change (harness exit 0): `write error: No space left on device`, `Could not save the server CPU of case-r1`, `dead_runs=0`, `still record kept`.

## Point 4

No change. The code does what the brief says. `scripted_swipes` runs the first swipe and then requires the phase to still be `scroll`. If not, it prints `<label> had no swipe while scrolling` and fails. `run_scroll_phase` then fails before it copies the `scroll` record, and `run_once` counts a dead run. So that run adds nothing to the scroll table. The case shows `died` there only when none of its runs finished.

## Commands

- `bash -n samples/scripts/run-update-matrix.sh`: exit 0.
- `shellcheck`: not installed on this machine, not run.
- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench`: exit 0 on `70c83ed`, `ac5db02`, `420d2a6` and `4b1f55e`, each on the first try. `detekt` ran in each.
- `TickLatenciesTest` runs in `testCurrentBenchUnitTest`, which ran on all four. On `4b1f55e` it has 17 tests and 0 failures, and it also ran with the same result in the `CatalogV1`, `EmptyCatalog` and `Showcase` bench test tasks.
- `python3 .ai/scripts/check-links.py`: exit 0. `python3 .ai/scripts/sync-agents.py --check`: exit 0.
- Maven answered 429 on the first try of the red run. After a two minute wait it worked.
- One connection to `repo.gradle.org` was refused by the network settings during the four builds. The builds passed without it.
- The full root check was skipped, as the brief says: nothing outside `samples/` changes.

## Docs

No Markdown file describes how a repeated tick is counted (`git grep` for `latencies` and the tick figures), so none changed.

## Noticed and not changed

The two modes can still differ when an older tick, not the latest one, is drawn again. With `keepsEach`, `shown` is the number of distinct ticks. Without it, `shown` is the number of changes. After a `reset()`, such an older tick would be stored with a long latency. This needs the screen to go back to an older value, which the brief did not cover.

## Open questions

- The counting mode test could not be red first. I kept it, because the brief asks for both modes, and proved it with the break above.
- The header note sits one line lower than the brief said. I kept the sentence whole.

## Range diff

`git range-diff 925cd124..29cd3c2b 925cd124..4b1f55e`

```
1:  1c17239 ! 1:  70c83ed test(samples): record the native and process memory peaks in the benchmark app
    @@ samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/TickLate
          fun onDrawn(count: Long) {
              hasDrawn = true
     -        if (count >= EPOCH_MILLIS_FLOOR) firstDrawNanos.putIfAbsent(count, nanoTime())
    -+        if (count < EPOCH_MILLIS_FLOOR) return
    ++        if (count < EPOCH_MILLIS_FLOOR || count == latestTick) return
     +        if (keepsEach) firstDrawNanos.putIfAbsent(count, nanoTime())
    -+        if (count != latestTick) onChange(tick = count)
    ++        onChange(tick = count)
          }
      
          fun latenciesMillis(offset: ClockOffset): List<Double> =
    @@ samples/app/src/bench/test/kotlin/dev/tonholo/ssrcompose/samples/app/harness/Tic
          }
     +
     +    @Test
    ++    fun `given a kept tick drawn before the reset, when drawn again, then it is not counted and has no latency`() {
    ++        // Arrange
    ++        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now)
    ++        ticks.onDrawn(count = FIRST_TICK)
    ++        ticks.reset()
    ++
    ++        // Act
    ++        ticks.onDrawn(count = FIRST_TICK)
    ++
    ++        // Assert
    ++        val figures = ticks.figures(offset = sameClock)
    ++        assertEquals(expected = 0, actual = figures.shown)
    ++        assertEquals(expected = emptyList(), actual = figures.latenciesMillis)
    ++    }
    ++
    ++    @Test
    ++    fun `given a counted tick drawn before the reset, when drawn again, then it is not counted and has no latency`() {
    ++        // Arrange
    ++        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now, keepsEach = false)
    ++        ticks.onDrawn(count = FIRST_TICK)
    ++        ticks.reset()
    ++
    ++        // Act
    ++        ticks.onDrawn(count = FIRST_TICK)
    ++
    ++        // Assert
    ++        val figures = ticks.figures(offset = sameClock)
    ++        assertEquals(expected = 0, actual = figures.shown)
    ++        assertNull(actual = figures.latenciesMillis)
    ++    }
    ++
    ++    @Test
     +    fun `given a memory only run, when many ticks are drawn, then none is kept and each is counted once`() {
     +        // Arrange
     +        val ticks = TickLatencies(nanoTime = FakeNanoClock()::now, keepsEach = false)
2:  1cff459 = 2:  ac5db02 test(samples): time the first screen from the start of the connection
3:  1475429 = 3:  420d2a6 test(samples): keep the screen on during a benchmark run
4:  29cd3c2 ! 4:  4b1f55e test(samples): pass a network delay on and print the new figures in the matrix
    @@ samples/scripts/run-update-matrix.sh
     +# MEMORY_ONLY=1 keeps nothing per frame or tick, so frame times and latencies print as n/a.
     +# SC-018: CASES="rows-16 rows-1000" STILL_SECONDS=600 MEMORY_ONLY=1. The script prints the memory of each run and no
     +# verdict: it runs the bench build, and the kernel's count of the peak can be off.
    ++# The server does not register rows-16 yet, so add that screen before this run.
      set -euo pipefail
      
      : "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the device serial}"
    @@ samples/scripts/run-update-matrix.sh: swipe() {
     +  fi
     +  wait_for_phase "${label}" scroll || true
     +  copy_record "${label}" still || return 1
    -+  [[ -z "${cpu_end}" ]] || echo "serverCpuMillis=$((cpu_end - cpu_start))" >"${OUT}/${label}.server"
    ++  [[ -z "${cpu_end}" ]] || echo "serverCpuMillis=$((cpu_end - cpu_start))" >"${OUT}/${label}.server" ||
    ++    { rm -f "${OUT}/${label}.server"; echo "Could not save the server CPU of ${label}" >&2; }
     +}
     +
     +run_scroll_phase() {
```
