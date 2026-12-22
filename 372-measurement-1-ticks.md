Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 1: show when the 16 ms screens change)

# Goal and why

Pull request #479 gives the sample server's 16 ms test screens a fixed rate. The review bot has two open questions about it. It wants the times between two changes and the missed ones, because a count per 5 seconds can hide changes that come late and then close together. And it found two tests that would pass if the fixed rate were lost. Answer both, so a phone run of SC-018 (`specs/001-consumer-catalog-bridge/spec.md`, line 371) can say what load it really had.

# Size

Small: two tests rewritten, perhaps one small function extracted, one measurement that is not committed.

# Skills

`build-and-verify`, before the first Gradle command.

# Base

Branch `test/372/probe-screens`, commit `9871dd79`, one commit on `main` at `32636dd5`. Your branch: `crew/372-probe-ticks`, made from that commit. Keep it one commit: amend, and keep the message `test(samples): add a 100-row probe screen and 16 ms ticks`.

# Facts

All paths are under `samples/server/src/`.

- `main/kotlin/dev/tonholo/ssrcompose/samples/server/FixedRateWaiter.kt`: waits for each multiple of the period from the first call and drops the ones that passed.
- `main/.../ProbeScreens.kt`: `ProbeScreen.Content` takes `clock`, `waitForTick` and `tickValue`. `rememberWaitForTick` picks `FixedRateWaiter` when the period is 16 ms and `delay` for the others.
- `test/.../ProbeScreensTest.kt`: `given a 16 ms screen, when it ticks, then the given clock paces it` and `given a 100 ms screen, when it ticks, then the given clock does not pace it` only check `FakeClock.wasRead`. If the 16 ms screen read the clock once and then used `delay(period)`, both would pass.
- `test/.../FixedRateWaiterTest.kt` uses `testTimeSource` and `currentTime` of `runTest`. Its three tests stay.
- One scene thread renders all screens and also runs the ticks. While it renders, no change can land. So the real times between changes are never all 16 ms. The report has to show how far off they are.

# Part 1: the tests

Replace the two `wasRead` tests, and `FakeClock` with them, by tests of the times at which the ticks happen.

- a 16 ms screen with 10 ms of work after each tick ticks at 16, 32, 48 and 64 ms
- a 100 ms screen with 10 ms of work after each tick ticks at 100, 210, 320 and 430 ms

Use the timing that the screen picks by itself, not a waiter that the test makes. First try through `Content` with a producer that runs on the test's scheduler, as the other tests of the file open their screens. If the scene cannot run on the test's scheduler, take the choice out of the composable into a plain function of `ProbeScreen` that returns the wait for its period, let `Content` remember its result, and test that function. Say in the report which one it was and why.

Breaks to show, each undone after it: the 16 ms screen uses `delay` (the first test fails), the 16 ms screen reads the clock once and then uses `delay` (the first test fails), and the 100 ms screen uses `FixedRateWaiter` (the second test fails).

# Part 2: the measurement, not committed

A temporary test with real dispatchers, an in-memory connection and one session: 3 seconds to warm up, then 10 seconds measured, for `home-16`, `single-row-of-100rows-16`, `single-row-16` and `rows-16`, with a client that confirms each frame at once.

Take a mark on the monotonic clock at each call of `tickValue`, before anything renders. From those marks, for each screen:

- how many changes were made, and how many multiples of 16 ms had none (the missed ones)
- the time between two changes: median, 95th percentile, 99th percentile and largest
- how late each change was after its own multiple of 16 ms: median, 95th percentile and largest
- how many changes came less than 8 ms after the one before
- how many frames were sent, as its own column

Run it three times and give all three. Then run it once more with the same screens on `d06b2115`, the version before the fixed rate, to compare. Say in plain words what load a phone run on each screen really has, and whether the 1,000-row screens can be used for SC-018.

# Commands

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server build`, on the final commit
- The full check of the common rules is not needed.

# Out of scope

`FixedRateWaiter` itself, unless a test shows a fault in it. `TickerEffect`, `HomeScreenV1.kt`, the other sample screens, the benchmark app, library code, `spec.md`.

# When stuck

If more than 1 in 20 multiples of 16 ms has no change on a screen, do not change the code. Finish both parts and put that first in the report.
