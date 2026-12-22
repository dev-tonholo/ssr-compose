Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 1: the 16 ms ticks of the probe screens)

# Goal and why

Pull request #479 adds the screens that measure how fast updates reach a phone. A review bot keeps two comments open. Both are right:

1. When a tick comes late, `FixedRateWaiter` gives the missed tick at once and the next one a few milliseconds later. In the test "missed changes are dropped" the ticks come at 56 ms and 64 ms, 8 ms apart. The screen should never tick faster than its period.
2. The only test that sees `ProbeScreen.Content` with its own waiting is a test in real time. It fails when the machine is slow, although the code is right. The test should run on a clock and a dispatcher that the test owns.

# Size

Small. One production class, one parameter, and the tests of two files.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `test/372/probe-screens`, head `38608dce`, one commit on `main` at `51f0fcba`. Run `git fetch origin main test/372/probe-screens` first. Your branch: `crew/372-probe-clock`, made from that head and then rebased on the newest `origin/main`. Amend that one commit and keep its message, `test(samples): add a 100-row probe screen and 16 ms ticks`.

# Facts

All paths are in `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/` and the same package under `src/test`.

- `FixedRateWaiter.await(period)` waits until `nextDue`, then sets `nextDue` to the next multiple. When `nextDue` has already passed at the call, it returns at once.
- `ProbeScreen.Content(waitForTick, tickValue)`. The default of `waitForTick` is `remember { waitForTick(clock = TimeSource.Monotonic) }`. `probeScreens()` calls `probe.Content()`, so the server uses the defaults.
- `ProbeScreen.waitForTick(clock)` gives `FixedRateWaiter` to a 16 ms screen and a plain `delay` to the others.
- `measureTickGaps` in `ProbeScreensTest.kt` and the two tests "with the default wait" run in real time against a real producer.
- `ImageComposeScene(width, height, density, coroutineContext)` from `androidx.compose.ui` takes a coroutine context, so its effects run on a `StandardTestDispatcher`. `scene.render(nanoTime)` draws one frame.

# What to change

## The waiter

`await` returns only at a multiple of the period that is still ahead when it is called. A multiple that has passed is dropped.

| Case, period 16 ms, first call at 0 | Work after each tick | Ticks |
|---|---|---|
| Quick work | 5 ms | 16, 32, 48 |
| One slow tick | 40 ms after the first, then nothing | 16, 64, 80 |
| Work that ends exactly on a multiple | 16 ms | 16, 48, 80 |

For the last row: the call comes at 32, and 32 is not ahead any more. If you find that a tick exactly on the multiple is the better rule, keep the rule above and say so in the report.

Change the KDoc if it is no longer true. Change the existing test for missed changes to the second row, and add the third.

## The clock of the content

Give `Content` one more parameter, `clock: TimeSource.WithComparableMarks = TimeSource.Monotonic`, and make the default of `waitForTick` use it. Then replace `measureTickGaps` and the two tests in real time by two tests that call `Content` without `waitForTick`:

1. A 16 ms screen on the test clock with 5 ms of work in `tickValue`: the ticks come at 16, 32 and 48 ms.
2. A 100 ms screen with 10 ms of work: the ticks come at 100, 210 and 320 ms, because a plain `delay` starts after the work.

Run `Content` in an `ImageComposeScene` on a `StandardTestDispatcher` of the `runTest` scheduler. `tickValue` records the time of the test clock and then moves it on by the work. Close the scene in `finally` or with `use`. If the font record or `LocalConsumer` that `Content` reads is missing in a plain scene, provide a value for it in the test. Do not change what the screen draws.

Breaks to show: the default of `Content` uses `delay` for every screen (test 1 fails), it uses `FixedRateWaiter` for every screen (test 2 fails), and it ignores the `clock` parameter (both fail).

# Commands

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server test --tests '*ProbeScreensTest' --tests '*FixedRateWaiterTest'` while you work
- `./gradlew -p samples/server build` on the final commit
- Both test classes 30 times, and 30 times more with all cores busy, with the number of failures
- The full check of the common rules is not needed: only the sample changes.

# Done

- Every row of the table is a test, and each new test has its red run.
- No test of these two classes waits in real time or has a limit in seconds.
- 0 failures in the 60 runs.

# What could go stale

`git grep -n "FixedRateWaiter\|waitForTick\|missed\|dropped" -- samples specs`: every hit must be true after your change, or be named in the report.

# Out of scope

The rate that a phone really reached. The benchmark app counts the changes it received in each run, and another pull request owns it. Library code, the shape of the screens, other sample screens.

# When stuck

If `Content` cannot run in a plain scene without a change to what it draws, stop, push the waiter alone, and give the exact error.

# Report

As in `common.md`.
