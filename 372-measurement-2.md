Crew role: worker · Dispatched by: engineering-manager · Item: #372 (measurement 2: what SC-018 and SC-005 need)

# Goal and why

Two success criteria in `specs/001-consumer-catalog-bridge/spec.md` cannot be measured with today's tools: SC-018 (line 371) and SC-005 (line 358). Add what is missing to the sample server, the benchmark app and the script, so that one run on a phone can answer them. You have no phone: another person runs it.

# Base

`main` at `32636dd5`. Your branch: `test/372/slow-network-and-peaks`.

# First step

The sample builds were never tried on this machine. Before anything else, run them on the untouched base:

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server build`
- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench`


If one fails, find out in a few minutes whether the machine is the cause. If it is, stop and report the error.

# Facts

- The benchmark app is `samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/`. `BenchmarkActivity.kt` starts it, `harness/BenchmarkRun.kt` runs two phases and appends one line per phase to a result file, `harness/HeapSampler.kt` reads the Java heap twice a second, `harness/PhaseReport.kt` writes the line. Its tests are in `samples/app/src/bench/test/`.
- `samples/scripts/run-update-matrix.sh` builds both sides, runs each case and prints the medians. `COLUMNS` lists the figures it reads by name from the result line.
- The sample server is `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/`. `Main.kt` hands each `WebSocketConnection` to the producer. `SampleServerAddress.kt` shows how it reads environment variables. The library's `Connection` has `incoming`, `send` and `close`.
- Another branch changes `ProbeScreens.kt` and `ProbeScreensTest.kt`, adding `rows-16`, `home-16` and `single-row-16`. Do not touch those two files.
- Old results must stay comparable. With no new setting, the server, the app and the script behave as today. The existing columns keep their names and order, and new ones go at the end.

# What to add

1. A delay on the server's connection. `SSRCOMPOSE_SAMPLE_DELAY_MS=150` holds each message for 150 ms in each direction. It works like a slow network, not like a slow server: messages keep their order, each one is late by the delay, and a second message sent right after the first does not wait two delays. Put it in a class of its own that wraps any `Connection`. A wrong or negative value stops the server with a clear message, as the port does. Zero or no value adds no wrapper at all.
2. The native memory peak, read next to the Java heap at the same times (`Debug.getNativeHeapAllocatedSize()` is cheap). Also the process total once at the end of each phase, from `Debug.getMemoryInfo`, not in the sampling loop, because it is slow on old phones.
3. The time to the first screen for SC-005: from the moment the app starts to connect until the first document is drawn, once per run. The harness already knows when the first tick is drawn.
4. In the script: `NETWORK_DELAY_MS` passes the server setting on, the new figures appear at the end of the table, and the last line of the output, which says what is not measured, is true for the code of today. A 10 minute phase must work with `STILL_SECONDS=600`. Check that nothing in the app or the script stops it earlier.

SC-018 also says that at most one update waits on the device. Do not measure that here. The server sends the next document only after an acknowledgement (`FRAMES_IN_FLIGHT = 1` in `producer/.../internal/measuring/SendWindow.kt`), so a count on the server can only say one. In the report, name the tests that hold this rule on both sides, with `path:line`. The phone run counts what waits with a recorder of its own.

# Tests first

- The delay: with a test clock, two messages sent together both arrive at 150 ms, in order. A message sent at 100 ms arrives at 250 ms. The same for the incoming side. Closing drops what still waits and ends without an error. Breaks: delay inside `send` one after the other (the second arrives at 300 ms), and one coroutine per message with no order.
- The settings: no value, a good value, a wrong value.
- The memory peak: the highest of several readings, and a last reading at the end, as `HeapSamplerTest` does for the heap.
- The report line holds the new figures, and the old part of the line is the same as before.

# Commits

One per numbered item, for example `test(samples): add a delay to the sample server's connection`.

# Commands

- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench`
- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once, then `./gradlew -p samples/server build`
- `bash -n samples/scripts/run-update-matrix.sh`, and `shellcheck` if the machine has it
- Start the built server once with the delay and once without, connect a small JVM client or a test to it, and show the difference in the report
- The library modules do not change, so the full check of the common rules is not needed

# Report

Also add the exact commands to run on the phone for SC-018 (the 1,000-row screen for 10 minutes at 16 ms and at 1 second, the home screen every 100 ms with and without the delay) and for SC-005, with the column that answers each part of the criterion.

# Out of scope

Library code, `measurements.md`, `tasks.md`, the Wi-Fi radio test, a real run.
