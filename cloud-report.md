# Run report: #372, measurement 1 clock

## Result

Both changes are done. The waiter returns only at a multiple that is still ahead. `ProbeScreen.Content` takes a clock, and two tests run it with its own waiting on a test clock and a test dispatcher.

Work branch: `crew/372-probe-clock`. Last code commit: `e43b74e`, `test(samples): add a 100-row probe screen and 16 ms ticks`. It is the one commit of `test/372/probe-screens`, amended and rebased on `origin/main` at `8cc24ef`. The push after the amend was a `--force-with-lease` on the work branch only.

## Commands

| Command | Exit |
|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 |
| `./gradlew -p samples/server test --tests '*FixedRateWaiterTest'` with the new tests and the old code | 1 (red) |
| the same command with the new code | 0 |
| `./gradlew -p samples/server test --tests '*ProbeScreensTest'` with the new tests, red runs | 1 (red) |
| the same command with the new code | 0 |
| `./gradlew -p samples/server build` on `e43b74e` content | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Repeated runs

`./gradlew -p samples/server test --tests '*ProbeScreensTest' --tests '*FixedRateWaiterTest' --rerun`, in a loop. The test task ran in every run.

| Load | Runs | Failures |
|---|---|---|
| idle | 30 | 0 |
| one busy loop on each of the 4 cores | 30 | 0 |

The loop script exited with 0.

## Red output

Waiter, before the change:

- missed changes: `expected:<[16, 64, 80]> but was:<[16, 56, 64]>`
- work that ends on a multiple: `expected:<[16, 48, 80]> but was:<[16, 32, 48]>`

The quick work row passed on the old code, because that behaviour did not change. Its red run is the break below.

Content tests:

- first run, both tests: compile error `No parameter with name 'clock' found.` (the same run also had a compile error of mine on `use`, which `ImageComposeScene` does not have, so the test closes the scene in `finally`)
- with the parameter present and ignored: 16 ms test `expected:<[16, 32, 48]> but was:<[16, 30, 59]>`

## Breaks, each undone with the reverse edit

| Break | Failing test | Assertion |
|---|---|---|
| waiter waits `delay(period)` | quick work | `expected:<[16, 32, 48]> but was:<[16, 37, 58]>` |
| the same | missed changes | `expected:<[16, 64, 80]> but was:<[16, 72, 88]>` |
| default of `Content` uses `delay` for every screen | 16 ms | `expected:<[16, 32, 48]> but was:<[16, 37, 58]>` |
| default uses `FixedRateWaiter` for every screen | 100 ms | `expected:<[100, 210, 320]> but was:<[100, 200, 300]>` |
| default ignores `clock` | 16 ms | `expected:<[16, 32, 48]> but was:<[16, 36, 72]>` |

The brief expects both tests to fail when `clock` is ignored. Only the 16 ms test fails. The 100 ms screen uses a plain `delay`, which reads no clock, so no test of its ticks can see the parameter.

## How the tests run

- `tickValue` cannot suspend, so it does not move the scheduler. The test owns `WorkingClock`: the scheduler time plus the work done. Work moves it on, and a later `delay` starts after that work.
- `Content` reads `LocalConsumer`. `Consumer` has an internal constructor, so the test opens one producer session, keeps its `Consumer` and provides it in the plain scene. Nothing that the screen draws changed.

## What I skipped

- The full check of the common rules: the brief says only the sample changes.
- Every device step: no device here.

## Noticed and not changed

- The two older tests that call `screen.waitForTick` directly (`given a 16 ms screen with work after each tick...` and `given a 100 ms screen with work after each tick...`) now cover nearly the same behaviour as the two new ones. The brief did not ask to remove them.
- `git grep` for `FixedRateWaiter|waitForTick|missed|dropped` in `samples` and `specs`: No hit is made false by this change. The KDoc of the waiter is still true. The other hits are about other things (frame reports of the benchmark app, dropped events, the delivery and catalog screens).

## Open questions

- "No test of these two classes waits in real time or has a limit in seconds." The older session tests of `ProbeScreensTest` still talk to a real producer scene thread, with the 60 s Turbine limit (`SETTLE_TIMEOUT`). The two new tests use that path once to get a `Consumer`. No tick time depends on it. The sample cannot give the producer a test dispatcher through its public API. Choice taken: keep it, as the smaller change.
- A tick exactly on a multiple: kept the rule of the brief, that multiple is dropped.
