# Run report: 372-measurement-1-content

## Result

`ProbeScreensTest` now checks that `ProbeScreen.Content` uses the default wait of its screen. It passed in 60 of 60 repeated runs.

- Work branch: `crew/372-probe-content`
- Last code commit: `6100f1dc`, `test(samples): add a 100-row probe screen and 16 ms ticks`
- It is the one commit of `test/372/probe-screens` (`8ed1114f`), amended with the same message, on `0704249c`.

## What was done

An earlier run of this brief stopped at a usage limit after it pushed `6100f1dc`. This run started from that commit and read its difference against `8ed1114f` against the brief. Nothing needed a correction, so the commit is unchanged.

The difference is one file, `ProbeScreensTest.kt`, with two tests and their helpers:

- `given a 16 ms screen with the default wait, when it renders, then two ticks come under 22 ms apart`
- `given a 100 ms screen with the default wait, when it renders, then the work delays each tick`

No production code changed. The default of `Content` is reached as it is.

## Commands

| Command | Exit code |
|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 |
| `./gradlew -p samples/server test --tests '*ProbeScreensTest'` | 0, 15 tests |
| Same command with break 1 | 1, 1 of 15 failed |
| Same command with break 2 | 1, 1 of 15 failed |
| `./gradlew -p samples/server test --rerun --tests '*ProbeScreensTest'`, 30 times | 0 each time |
| Same command 30 times with all 4 cores busy | 0 each time |
| `./gradlew -p samples/server build` on `6100f1dc` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Red output

Both breaks edit the default value of `waitForTick` in `Content`. `TICK_LIMIT` was 10 seconds while they ran. Both edits and the limit were put back, and `git status` was clean before the repeated runs.

Break 1 uses a plain `delay` for every screen. Only the 16 ms test failed:

```
given a 16 ms screen with the default wait, when it renders, then two ticks come under 22 ms apart FAILED
java.lang.AssertionError: no two ticks came under 22ms apart
```

Break 2 uses `FixedRateWaiter` for every screen. Only the 100 ms test failed:

```
given a 100 ms screen with the default wait, when it renders, then the work delays each tick FAILED
java.lang.AssertionError: gaps were [94.690816ms, 100.448801ms, 100.487031ms, 99.429631ms]
```

## Repeated runs

| Machine | Failed runs | 16 ms test | 100 ms test | 1 minute load |
|---|---|---|---|---|
| Idle | 0 of 30 | 0.05 to 0.11 s | 0.57 to 0.62 s | 2.2 to 3.4 |
| 4 busy processes on 4 cores | 0 of 30 | 0.07 to 0.16 s | 0.58 to 0.73 s | 3.5 to 7.5 |

The load of the idle runs comes from the builds themselves.

## Skipped

The full check of the common rules, as the brief says, because only a sample test changes. No step needed a device.

## Noticed and not changed

- Both new tests render the Home shape only. `Content` hands the same `waitForTick` to the other shapes, and no test checks that for each of them.
- The commit message does not mention the new tests. The brief says to keep it.

## Open questions

None.
