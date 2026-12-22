Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 1: the 16 ms screens keep their pace)

# Goal and why

The sample server has test screens that change every 16 ms. Today each one waits 16 ms after the previous change was handled, on the thread that also renders the screen. With a client that answers at once, the changes come every 18 to 25 ms. SC-018 in `specs/001-consumer-catalog-bridge/spec.md` (line 371) asks for one change every 16 ms, so a phone run could pass with less load than it claims. Make the 16 ms screens keep a fixed rate.

# Size

Small: one waiting rule in the sample server, its tests, one commit.

# Skills

`build-and-verify`, before the first Gradle command.

# Base

Branch `test/372/probe-screens`, commit `d06b2115`, one commit on `main` at `32636dd5`. Your branch: `crew/372-probe-rate`, made from that commit. Keep it one commit: amend, and keep the message `test(samples): add a 100-row probe screen and 16 ms ticks`.

# Facts

- `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/ProbeScreens.kt`: `FrameTick` is 16 ms. `ProbeScreen.Content` takes `waitForTick: suspend (Duration) -> Unit = { delay(it) }`. `probeScreens()` calls `probe.Content()`.
- `HomeScreenV1.kt:56` holds `TickerEffect`: a loop of `waitForTick(period)` and then the change. It is used by other sample screens too. Do not change it.
- The value of a change is the server's clock at that moment. The benchmark app uses it to measure how old a drawn value is.
- One scene thread renders all screens and also runs `TickerEffect`. So two changes can never land inside one render, whoever sends them: the screen could only ever show the last one. What matters is that a change is ready at each multiple of 16 ms, and that a late one does not push the later ones back.

# What to change

1. A waiter that keeps a fixed rate: it remembers when the next change is due, waits until then on a monotonic clock, and returns at once when that moment has passed. After a long pause it does not send the missed changes one after the other. It drops them and goes on with the next multiple of the period, so nothing queues.
2. The screens with a period of 16 ms use it, one waiter for each open screen, kept across recompositions. The screens of 100 ms and 1 second keep `delay`, because old measurements refer to them.
3. Take the clock as a parameter (`TimeSource.WithComparableMarks`), so a test can drive it. Put the waiter in a small file of its own in the sample server. Name it for what it does.

# Tests first

With the test clock of `runTest`:

- the work after each wait takes 10 ms: the changes start at 16, 32, 48 and 64 ms, not at 16, 42, 68
- one piece of work takes 40 ms after the change at 16 ms: the next change starts at 56 ms at the latest, and the one after it at 64 ms, with no burst in between
- the first wait takes one full period
- a 16 ms probe screen opened through the producer, as the other tests of `ProbeScreensTest.kt` open theirs, uses the fixed rate. A 100 ms screen does not. If this cannot be shown without a fake that repeats the code, say so in the report and leave it out.

Breaks to show: `delay(period)` in place of the waiter (the first test fails), and a waiter that catches up with every missed change (the second fails).

# Proof with a real clock

A temporary test, not committed: real dispatchers, in-memory connection, one session, 3 seconds to warm up, then 5 seconds measured. For `home-16`, `single-row-of-100rows-16`, `single-row-16` and `rows-16`, with a client that confirms at once, and with one that confirms after 500 ms: the median time between two changes, and the number of frames sent. Do it before and after the change. Say plainly in the report what the 1,000-row screens reach with a client that confirms at once, and why, if a render alone takes more than 16 ms.

# Commands

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server build`
- The full check of the common rules is not needed.

# Out of scope

`TickerEffect`, `HomeScreenV1.kt`, the other sample screens, the benchmark app, the script, library code, `spec.md`.

# When stuck

If a 16 ms screen cannot reach the rate even with an empty render, stop and report the numbers.
