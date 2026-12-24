# Run report: 105 device changes

## Result

The producer now follows `DeviceChanged` and the open screen keeps its state. Branch `feat/105/device-changes`, base fb75ea90. Last code commit bf044e4, last commit c154dd2. Nothing was checked on a device or emulator.

Commits:

1. b3586c7 `feat(producer): hold a device change in the report limiter`
2. bf044e4 `feat(producer): update the open screen when the device changes`
3. c154dd2 `docs(spec): record that the producer follows device changes`

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests "*DeviceChangeTest" --tests "*ReportLimiterTest"` | 0 |
| `./gradlew :producer:test` | 0 |
| `./gradlew detekt` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache`, run once at c154dd2 (same code as bf044e4) | 1 |
| `./gradlew :producer:test detekt` on the code of commit 1, and again on the code of commit 2 | 0 |

The full build has one failure, the one the common rules allow: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache".

## Red output

On the current code, with a stub `offer(DeviceChanged)` that returned nothing (2 of 27 failed):

```
given a held device and viewport, when they are released, then the device comes first  AssertionFailedError ReportLimiterTest.kt:438
given a held device, when the viewport is dropped, then the device stays               AssertionFailedError ReportLimiterTest.kt:460
```

Session tests on the code of commit 1 (7 of 8 failed):

```
theme keeps state          TurbineAssertionError DeviceChangeTest.kt:61
density                    TurbineAssertionError DeviceChangeTest.kt:85
settled component pending  TurbineAssertionError DeviceChangeTest.kt:105
no open screen             AssertionFailedError  DeviceChangeTest.kt:125
limit, last applies        TurbineAssertionError DeviceChangeTest.kt:139
invalid device             TurbineAssertionError DeviceChangeTest.kt:167
any other device value     TurbineAssertionError DeviceChangeTest.kt:212
```

"Same device" passes while every change is ignored. So the code was first written without the equality check, and that test failed: `TurbineAssertionError DeviceChangeTest.kt:195`. In the same run the density test failed at line 85 because the test was wrong: 411.4 dp at density 2 is not a whole number of pixels (got 411.5). It now uses density 10.

## Breaks

Each one was undone afterwards.

| Break | Test that failed | Where |
|---|---|---|
| release the viewport first | device comes first | ReportLimiterTest.kt:438 |
| `dropViewport()` clears the device | device stays | ReportLimiterTest.kt:460 |
| do not write `consumer.device` | theme keeps state (also density, limit, no open screen) | :61, no frame |
| do not call resize | density | :85, no frame |
| do not call `contextChanged()` | settled component, any other value | :105 and :212, no frame |
| apply only with an open screen | no open screen | :134, expected "Dark" got "Light" |
| keep the first held device | limit | :162, expected "it" got "de" |
| remove the bounds check | invalid device | :178, unexpected frame |
| remove the equality check | same device | :206, unexpected frame |

## Security rules

1. Encrypted traffic: no change to the connection.
2. End-to-end encryption: no change.
3. Consumer validates documents: no change.
4. Versions: no change to the contract or message versions.
5. Session isolation: the new value is written only to the session's own `Consumer` and screen.
6. Unknown action IDs: not touched.
7. Handshake values are untrusted: the same bounds now apply to a later device value. One out of bounds is never held or applied. Its report uses the `callbacksPerSecond` budget.
8. Logging: nothing is logged. The report has a fixed reason and no device values.
9. Secrets: none added.
10. Personal names: none added.

## Choices and things noticed

- The brief's file list has no `docs/limitations.md`, but it said the producer ignores `DeviceChanged` and that rotation is not supported. Documentation rule 8 asks for the update, so it was edited. The rotation line was removed without a device check.
- `DeviceChanges` holds the bounds check and its report as well as the apply step, so `Conversation` keeps one branch and stays under the detekt function limit.
- A duplicate device still counts against `measurementsPerSecond`, because equality is checked when it applies. This also lets a later equal value replace a held one.
- The session tests use the virtual scene thread. With the real one, a frame could be rendered after `contextChanged()` and before the new value is written. No test shows this and it was not tried. The next write recomposes the screen.
- Ticked tasks use `[X]`, as most of `tasks.md` does.

## Follow-ups

- `ProducerLimits.kt` KDoc of `measurementsPerSecond` should name device changes. #486 is not on `main`, so the file was left alone.

## Skipped

- Device and emulator checks: none available.
- Consumer, `Trigger`, font version changes, localized reasons and samples: out of scope.

## Machine notes

- Gradle downloads failed many times (missing artifacts, then HTTP 429). A Maven Central mirror was added in this machine's Gradle home, outside the repository. The build results above used it.
- A mistyped command left an empty file `/x` at the root of the run's machine. Removing it was stopped by a safety check, so it was left.

## Open questions

- Was editing `docs/limitations.md` right? Choice taken: edit it.
