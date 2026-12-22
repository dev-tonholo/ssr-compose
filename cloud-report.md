# Run report: #372 measurement 1, tick times

## Result

No screen on the new code missed more than 1 in 20 multiples of 16 ms. The worst was 2 of 625 (0.3%).

A phone run of SC-018 on a 1,000-row screen gets about one change every 16 ms on average, not one exactly every 16 ms. With an in-memory client that confirms at once, `single-row-16` and `rows-16` made about 62 changes per second but sent only about 40 to 42 frames per second. The median time between changes was 16.3 ms, the 95th percentile 22 to 24 ms, the 99th 25 to 30 ms and the largest 31 to 40 ms.

The 1,000-row screens can be used for SC-018, which asks for a server that changes faster than the device can draw, up to one change every 16 ms. The phone run should record the frames it really receives and confirms, and report that as its load. `single-row-16` is the cleaner of the two: `rows-16` also gets a measuring round trip on most frames. Nothing here says how fast a phone confirms.

## Work

- Branch `crew/372-probe-ticks`, one commit, amended: `58100d536676920c5c3e2585389a03ec4d741cf4`, message `test(samples): add a 100-row probe screen and 16 ms ticks`. It is on top of `32636dd5`, so it replaces `9871dd79`.
- `ProbeScreen.waitForTick(clock)` is now a plain function that returns the wait for the screen's period. `Content` remembers its result.
- The two `wasRead` tests and `FakeClock` are replaced by two tests of tick times.
- I also removed the `clock` parameter of `Content`. Only the old tests passed it.

Why the function and not a test through `Content`: the scene runs on the producer's own thread. The only way to change that is `ProducerEnvironment.sceneContext`, which is internal to the producer, and the sample uses the public `Producer`. I found this by reading the code. I did not run an attempt.

So no test now covers that `Content` uses `waitForTick` by default. The measurement below ran a wait taken from the same function, not the default of `Content`.

## Commands

| Command | Exit |
|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 |
| `./gradlew -p samples/server test --tests '*ProbeScreensTest'`, tests written, function not yet there | 1 |
| same, with the function | 0 |
| same, with each of the three breaks (runs for breaks 1 and 2 repeated to read their messages) | 1 |
| `./gradlew -p samples/server build` | 0 |
| `./gradlew -p samples/server test --tests '*TickMeasurementTest' --rerun`, first try (compiler plugin crash, see below), 3 runs | 1 |
| same, 3 runs on the new code | 0 |
| same on `d06b2115`, first try (a type error in my temporary test) | 1 |
| same on `d06b2115`, 1 run | 0 |
| `./gradlew -p samples/server build --rerun-tasks`, on the final commit with a clean tree | 0 |

Every Gradle command had `LANG` and `LC_ALL` set to `C.UTF-8`.

## Red output and breaks

Red, before the function existed:

```
e: ProbeScreensTest.kt:268:30 Unresolved reference 'waitForTick' on receiver of type 'ProbeScreen'.
e: ProbeScreensTest.kt:270:9 Unresolved reference 'waitForTick'.
```

Each break was undone after its run. Test 1 is `given a 16 ms screen with work after each tick, ...`, test 2 the 100 ms one. In each break 13 tests ran and 1 failed.

| Break | Failed test | Assertion |
|---|---|---|
| 16 ms screen uses `delay` | 1 | `expected:<[16, 32, 48, 64]> but was:<[16, 42, 68, 94]>` |
| 16 ms screen reads the clock once, then `delay` | 1 | `expected:<[16, 32, 48, 64]> but was:<[16, 42, 68, 94]>` |
| 100 ms screen uses `FixedRateWaiter` | 2 | `expected:<[100, 210, 320, 430]> but was:<[100, 200, 300, 400]>` |

## Measurement

Temporary test, not committed: real dispatchers, `InMemoryConnection`, one session per screen, the four screens one after another in one JVM, 3 s warm up after the first frame, 10 s measured. The client decodes each frame, sends a measurement when the frame has an unmeasured component, and confirms at once. 4 cores, no other load started by me. The test JVM had `maxHeapSize = "4g"` for these runs only.

- A change is a call of `tickValue`, marked on the monotonic clock.
- The grid of multiples starts at the first call of the wait.
- "Missed" is a multiple with no change between it and the next one.
- "Late A" is the time after the multiple the change waited for, which is the first one after the previous change. It can be more than 16 ms.
- "Late B" is the time after the last multiple before the change. It is always under 16 ms.
- Times are in ms. "Frames" is screen frames received in the 10 s. "Meas." is measurement messages in the whole session, about 14 s.

### New code, `58100d5`

| Run | Screen | Changes | Missed | Between: p50 / p95 / p99 / max | Late A: p50 / p95 / max | Late B: p50 / p95 / max | Under 8 ms | Frames | Meas. |
|---|---|---|---|---|---|---|---|---|---|
| 1 | home-16 | 625 | 0/625 | 15.7 / 17.1 / 18.1 / 19.4 | 1.4 / 2.4 / 4.5 | 1.4 / 2.4 / 4.5 | 0 | 562 | 778 |
| 1 | single-row-of-100rows-16 | 625 | 0/625 | 16.3 / 17.3 / 18.4 / 19.1 | 0.9 / 2.2 / 4.0 | 0.9 / 2.2 / 4.0 | 0 | 553 | 1 |
| 1 | single-row-16 | 623 | 2/625 | 16.3 / 23.8 / 26.2 / 34.6 | 1.1 / 8.7 / 19.2 | 1.1 / 8.6 / 15.3 | 26 | 402 | 1 |
| 1 | rows-16 | 623 | 2/625 | 16.3 / 24.0 / 29.7 / 33.1 | 1.1 / 8.7 / 17.6 | 1.1 / 8.5 / 15.6 | 26 | 407 | 571 |
| 2 | home-16 | 625 | 0/625 | 16.3 / 17.0 / 17.7 / 18.6 | 1.3 / 2.2 / 3.8 | 1.3 / 2.2 / 3.8 | 0 | 571 | 791 |
| 2 | single-row-of-100rows-16 | 625 | 0/625 | 16.3 / 17.6 / 18.7 / 20.5 | 0.9 / 2.3 / 5.4 | 0.9 / 2.3 / 5.4 | 0 | 547 | 1 |
| 2 | single-row-16 | 623 | 2/625 | 16.3 / 22.4 / 25.5 / 35.4 | 1.0 / 7.3 / 20.2 | 1.0 / 7.2 / 11.7 | 8 | 424 | 1 |
| 2 | rows-16 | 624 | 1/625 | 16.3 / 23.6 / 27.0 / 31.7 | 1.1 / 8.5 / 16.2 | 1.1 / 8.5 / 15.2 | 22 | 408 | 573 |
| 3 | home-16 | 625 | 0/625 | 16.2 / 16.9 / 18.0 / 24.2 | 1.4 / 2.4 / 9.2 | 1.4 / 2.4 / 9.2 | 0 | 567 | 783 |
| 3 | single-row-of-100rows-16 | 625 | 0/625 | 16.3 / 17.4 / 18.5 / 20.4 | 0.9 / 2.2 / 5.2 | 0.9 / 2.2 / 5.2 | 0 | 546 | 1 |
| 3 | single-row-16 | 625 | 0/625 | 16.3 / 23.5 / 26.6 / 31.0 | 1.1 / 8.4 / 16.0 | 1.1 / 8.4 / 16.0 | 24 | 412 | 1 |
| 3 | rows-16 | 623 | 1/625 | 16.3 / 23.0 / 25.6 / 39.8 | 1.0 / 7.9 / 25.4 | 1.0 / 7.9 / 15.7 | 17 | 419 | 586 |

### Before the fixed rate, `d06b2115`, 1 run

There is no grid in this version, so the lateness columns only show how it drifts against one.

| Screen | Changes | Missed | Between: p50 / p95 / p99 / max | Late A: p50 / p95 / max | Late B: p50 / p95 / max | Under 8 ms | Frames | Meas. |
|---|---|---|---|---|---|---|---|---|
| home-16 | 555 | 71/625 | 17.9 / 19.1 / 20.0 / 24.0 | 10.0 / 17.3 / 20.5 | 7.9 / 15.1 / 16.0 | 0 | 555 | 766 |
| single-row-of-100rows-16 | 539 | 86/625 | 18.3 / 19.9 / 22.3 / 37.5 | 10.7 / 18.1 / 23.9 | 8.1 / 15.3 / 16.0 | 0 | 539 | 1 |
| single-row-16 | 443 | 183/625 | 22.6 / 25.2 / 27.2 / 33.5 | 14.7 / 22.0 / 26.4 | 7.9 / 15.2 / 15.9 | 0 | 433 | 1 |
| rows-16 | 445 | 180/625 | 22.5 / 24.6 / 26.7 / 28.1 | 14.7 / 22.1 / 25.4 | 8.0 / 15.3 / 16.0 | 0 | 440 | 610 |

### What each screen's load is

| Screen | Load on the new code |
|---|---|
| `home-16` | All 625 changes, close to 16 ms apart (largest 24 ms). About 56 to 57 frames per second. |
| `single-row-of-100rows-16` | All 625 changes, close to 16 ms apart (largest 21 ms). About 55 frames per second. |
| `single-row-16` | 623 to 625 changes, uneven: 95th percentile 22 to 24 ms, largest 35 ms, 8 to 26 pairs under 8 ms apart. About 40 to 42 frames per second. |
| `rows-16` | 623 to 624 changes, uneven: 95th percentile 23 to 24 ms, largest 40 ms, 17 to 26 pairs under 8 ms apart. About 41 to 42 frames per second. |

Before the fixed rate the 1,000-row screens made about 44 changes per second and the small ones 54 to 56.

## Skipped

- Everything that needs a device.
- The full check of the common rules, as the brief says.
- `check-links.py` and `sync-agents.py --check`: no agent or doc file changed.

## Noticed and not changed

- The producer compiler plugin crashes on a call to a local function in a module that applies it: `IrFunctionImpl ... has no callableId` at `TextCallRewriter.visitCall` (`TextCallRewriter.kt:38`). My temporary test had local functions. It compiled once they were top-level. This looks like a real fault for any server code with a local function, and may be worth an issue.
- On `home-16` and `rows-16` the client sent about 55 measurement messages per second, because frames kept arriving with an unmeasured component. The default `measurementsPerSecond` is 30, so the producer merges some. The single row screens sent 1 in the whole session. I did not look at what this does to the frame rate.
- I did not find why the 1,000-row screens send fewer frames than they make changes.

## Open questions

- Should SC-018 use `single-row-16` alone? Choice taken: none in the code. My advice is yes for the load figure, for the reason above.
- Should `Content`'s default wait have its own test? Choice taken: no, the brief asks for a test of the function.
