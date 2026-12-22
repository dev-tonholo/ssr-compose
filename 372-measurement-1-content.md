Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 1: a test for the ticks of the screen as it is registered)

# Goal and why

A review bot keeps one comment open on pull request #479. `ProbeScreensTest` checks `ProbeScreen.waitForTick(clock)` on the test clock, but nothing checks that `ProbeScreen.Content` uses it. If `Content` went back to a plain `delay`, every test would still pass.

# Size

Small: one or two tests in one file.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `test/372/probe-screens`, head `8ed1114f`, one commit on `main` at `0704249c`. Your branch: `crew/372-probe-content`, made from that head. Amend that one commit and keep its message.

# Facts

- `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/ProbeScreens.kt`: `Content(waitForTick, tickValue)`. The default of `waitForTick` is what the server uses. `tickValue` is called once for each tick.
- `Content` runs on the producer's own thread in real time, so the test clock does not reach it.
- `delay` never ends early by more than about a millisecond. So with 10 ms of work in `tickValue`, a 16 ms screen that uses a plain `delay` can never have two ticks less than about 25 ms apart. With the fixed rate, most ticks are 16 ms apart. That makes a test in real time safe: it waits until it sees one gap under 22 ms, and only a wrong wait makes it run into its time limit.

# What to add

1. A test with a real producer and the client helpers of this file, with the default `waitForTick`. `tickValue` records the time of a monotonic clock and then blocks its thread for 10 ms, as rendering would. The test ends when two ticks came less than 22 ms apart. A limit of 60 seconds ends a wrong version.
2. The other direction for a 100 ms screen with the default wait: the first four gaps are all at least 105 ms with the same 10 ms of work. This holds on a slow machine too, because work and delays can only make a gap longer.

Break for 1: the default of `Content` uses `delay` for every screen. Break for 2: it uses `FixedRateWaiter` for every screen. Show that each test fails for its own reason. Use a shorter limit while you run the break, and put it back.

Run the class 30 times, and 30 times more with all cores busy, and give the number of failures.

# Commands

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server test --tests '*ProbeScreensTest'` while you work
- `./gradlew -p samples/server build` on the final commit
- The full check of the common rules is not needed: only a sample test changes.

# Out of scope

Production code of the sample, unless a test cannot reach the default without a small change. Then say which one. Library code, Markdown files.

# When stuck

If the tests fail even once on the right code, do not raise the limits until they pass. Stop and give the gaps you measured.

# Report

As in `common.md`.
