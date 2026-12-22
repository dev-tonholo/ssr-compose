# #372 measurement 1: the 16 ms screens keep a fixed rate

## Result

Done. The 16 ms screens now have a change ready every 16 ms. With a client that confirms at once they still send fewer frames than changes (see "Frames with a client that confirms at once").

## What changed

- Branch `crew/372-probe-rate`, one commit, the last code commit: `8aca286`, `test(samples): add a 100-row probe screen and 16 ms ticks`. It is `d06b2115` amended, on `32636dd5`. `test/372/probe-screens` is untouched.
- New `FixedRateWaiter.kt` in the sample server. It counts the multiples of the period from the first wait, waits on the given clock, returns at once when a due time has passed, and drops the multiples that passed.
- `ProbeScreen.Content` takes a `clock` (`TimeSource.WithComparableMarks`). Each open 16 ms screen remembers one waiter. The 100 ms and 1 second screens keep `delay`.
- New `FixedRateWaiterTest.kt`, and two tests in `ProbeScreensTest.kt`. Its session helper now takes the content to show.

## Commands

All Gradle commands ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command | Exit |
|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 |
| `./gradlew -p samples/server test --tests '*TempRateProofTest'`, before the change | 0 |
| `./gradlew -p samples/server test --tests '*FixedRateWaiterTest'`, two red runs | 1 |
| `./gradlew -p samples/server test --tests '*FixedRateWaiterTest' --tests '*ProbeScreensTest'`, red run and each break | 1 |
| `./gradlew -p samples/server build` | 0 |
| `./gradlew -p samples/server test --tests '*TempRateProofTest'`, after the change | 0 |
| `./gradlew -p samples/server build`, final, on the committed code, 44 tests, 0 failures | 0 |

## Red output

Changes keep the period, with a waiter that was only `delay(period)`:
`expected:<[16, 32, 48, 64]> but was:<[16, 42, 68, 94]>`

Missed changes are dropped, with a waiter that added one period each time:
`expected:<[16, 56, 64, 80]> but was:<[16, 56, 56, 64]>`

A 16 ms screen is paced by the given clock, before the screen used the waiter:
`Expected value to be true.`

The first wait takes one full period, and a 100 ms screen is not paced by the clock, passed when written. Their breaks below show that they can fail.

## Breaks

Each was undone with the reverse edit.

| Break | Failed assertion |
|---|---|
| `delay(period)` in the waiter | keeps the period: `[16, 42, 68, 94]`. Dropped changes also failed: `[16, 72, 88, 104]` |
| Catch up with every missed change | dropped: `[16, 56, 56, 64]` |
| First due time counted from the creation of the waiter | first wait: `expected:<21> but was:<16>` |
| No screen uses the waiter | 16 ms screen: `Expected value to be true.` |
| Every ticking screen uses the waiter | 100 ms screen: `Expected value to be false.` |

## Proof with a real clock

Temporary test, not committed: real dispatchers, in-memory connection, one session, 3 s warm up, 5 s measured. A change is one call of the tick value. A frame is one `Screen` message.

| Screen | Client confirms | Median before | Frames before | Changes before | Median after | Frames after | Changes after |
|---|---|---|---|---|---|---|---|
| `home-16` | at once | 18.00 ms | 276 | 276 | 15.78 ms | 280 | 312 |
| `home-16` | after 500 ms | 16.56 ms | 10 | 301 | 15.71 ms | 10 | 313 |
| `single-row-of-100rows-16` | at once | 18.45 ms | 269 | 269 | 16.29 ms | 273 | 313 |
| `single-row-of-100rows-16` | after 500 ms | 16.38 ms | 10 | 305 | 16.35 ms | 10 | 313 |
| `single-row-16` | at once | 22.09 ms | 215 | 220 | 16.30 ms | 210 | 311 |
| `single-row-16` | after 500 ms | 16.47 ms | 10 | 302 | 16.32 ms | 10 | 312 |
| `rows-16` | at once | 22.33 ms | 217 | 220 | 16.26 ms | 200 | 312 |
| `rows-16` | after 500 ms | 16.40 ms | 10 | 302 | 16.33 ms | 10 | 313 |

A rate of one change every 16 ms is 312 or 313 changes in 5 s. All screens reach it.

## Frames with a client that confirms at once

The 1,000-row screens send 200 to 210 frames in 5 s, about one every 24 to 25 ms. The small screens send 273 to 280, about one every 18 ms. So not every change reaches the client.

I did not measure a render alone. The changes kept their 16 ms median on the thread that renders, which suggests that a render takes less than 16 ms. From reading `LiveScreen.awaitWork`, the likely cause is the producer: when a change is already waiting after a frame, it pauses 16 ms (`framePause`) before the next render. A frame then takes the render time plus 16 ms. This is library code and out of scope.

## Skipped

- No phone and no emulator, so nothing was measured on a device.
- The full root check, `check-links.py` and `sync-agents.py --check`: the brief does not ask for the full check, and no file they read changed.

## Noticed and not changed

- The screen test for the clock only shows that the given clock is read by a 16 ms screen and not by a 100 ms screen. The rate itself is covered by the waiter tests and the real clock proof.
- The commit message was kept as the brief asks. It does not mention the fixed rate.

## Open questions

- SC-018 asks for one change every 16 ms. If the phone run needs one frame on the device every 16 ms, the producer's frame pause stops that. Choice taken: changed nothing in the library, and reported it here.
