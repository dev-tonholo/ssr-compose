CHANGES REQUESTED

Review of `105-device-changes`: branch `feat/105/device-changes`, head c154dd2, base fb75ea90. The behaviour held up under every probe. One new test is flaky, which blocks. The rest is minor.

## Findings

### 1. Medium: a new test fails now and then

`producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/DeviceChangeTest.kt:161`, "given the limit is reached, when the device changes twice, then the last applies next window".

Case: the held device is released at the window end, but the frame can arrive 16 ms later, one frame pause. The test asserts the exact virtual time.

Proof:

- On the untouched head, the first `./gradlew :producer:test detekt` failed with `expected: <1000> but was: <1016>` (810 tests, 1 failed).
- With every test of the class repeated 500 times, 1 of 4000 runs failed the same way. A second such run under CPU load had no failure, and the full build passed it.
- It failed 3 of 3 times with two temporary delays: 20 ms in a `Snapshot.registerApplyObserver` on the notifier's thread, and 50 ms in `LiveScreen.awaitWork` before `dropLeftoverSignal()`.

Likely cause: `SnapshotNotifier` applies the write of `consumer.device` on a real thread. When the scene renders first and the notification lands before `hasOtherWork()`, the screen takes `framePause()`.

Fix: keep the `expectNoReply()` one millisecond before the window end, and replace the equality with a bound, such as `currentTime` in `windowEnd..windowEnd + 100`.

### 2. Minor: a short pending frame with the old values can be sent

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/DeviceChanges.kt:28-29`. This is the point from the worker's report. It can happen.

Case: the scene thread renders after `contextChanged()` and before `consumer.device` is written. With a temporary `Thread.sleep(300)` between the two lines, on the real scene thread, a screen with one app component sent:

| Change | First frame | Next frame |
|---|---|---|
| theme | old text, pending | new text, not pending |
| direction | old value, pending | new value, not pending |
| font scale | old value, pending | new value, pending, confirmed by the report |
| density | old layout, pending | new layout, pending |

The first frame is never sent as settled. Its sizes are accepted, but the device measures them with its new values. The next frame corrects the screen after the acknowledgement. A screen with no app component gets no extra frame, since its document does not change. I saw no case that stays wrong.

This order was chosen by the item brief, and it keeps new values from being accepted with old reports. It does break the KDoc of `LiveScreen.contextChanged`, which says to call it after the new values are in place. No change needed for this delivery. A later one could write the value in `applyContext`, as fonts do.

### 3. Minor: `README.md` still says device changes are missing

`README.md:97`: "What does not exist yet: ... taps, and following device changes." The producer now follows them. Fix: remove the last part.

### 4. Minor: one sentence on the trigger budget is now wrong

`docs/limitations.md:180` says only unreadable-frame reports use `callbacksPerSecond`. A device out of bounds is now reported under it too (font changes already used it). Fix: name both.

### 5. Minor: no test that a held device is given out once

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ReportLimiter.kt:114`. With `heldDevice = null` removed, `DeviceChangeTest` and `ReportLimiterTest` all pass. The device would then stay held, wake the session every second and use one message of each window. Fix: in `ReportLimiterTest`, take the due reports twice and expect nothing the second time.

## Points to look at first

1. Race: a probe with the real scene thread, a device that answers every frame and random waits ran 500 iterations over all kinds of change. The last frame always had the new values and the sizes of the new device (0 bad). 25 iterations with `measurementsPerSecond = 4` also gave 0 bad. A frame can show new values under the old measuring context, but its reports are then dropped as stale, not accepted.
2. Phone turn: the consumer sends `DeviceChanged` at once, then sizes, then `ViewportChanged` after the room settles. Under the limit, one pending frame has the new device in the old viewport and the next has the new viewport. Over the limit, device and viewport are released together, device first. Old sizes were not accepted in either case.
3. No screen, opening, switching: the next screen reads the new values. A change right after opening can cost one extra pending frame. A device held over the limit stays held across `OpenScreen` and reaches the new screen at the window end.
4. Flood: 300,000 valid and 300,000 invalid messages over 3 s of test time, limit 2 and trigger limit 5, gave 8 applications, 20 reports and one held value.
5. Screen without app components: theme, language, font scale and width changes sent no frame. Direction and density changes did, because the document differs.
6. `./gradlew :contract-tests:check` passed.
7. The extra point is finding 2.

## Checks

1. Brief: each line is done. `docs/limitations.md` is outside the file list and right to change (documentation rule 8). `ProducerLimits.kt` KDoc was left for later, as the brief says while #486 is not on `main`.
2. Callers and readers: see the points above. I found no wrong end state.
3. Probes: all were temporary and are removed. Finding 2 and the flaky test have proofs.
4. Breaks: these all failed for their reason: viewport released first, drop clears the device, no write, no resize, no `contextChanged()`, apply only with a screen, keep the first held device, no bounds check (3 of 3), no equality check (3 of 3), held device left out of `untilDue()`, invalid device not reported. One break survived (finding 5). The invalid-device test pins the reason text, a nit.
5. Commits: b3586c7 and bf044e4 each passed `./gradlew :producer:test detekt` alone (exit 0). c154dd2 changes only documents.
6. Rules: commit messages are one line with no trailer. No `!!`, wildcard import, `java.util.concurrent` or new comment problem in the difference.
7. Documents: findings 3 and 4.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:test detekt` on the head, first run | 1, finding 1 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" |
| `./gradlew :contract-tests:check` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew :producer:test detekt` at b3586c7 and at bf044e4 | 0 and 0 |

## Skipped and machine notes

- No device or emulator, so nothing was checked on one.
- The first build stopped with HTTP 429 from Maven Central. A mirror was added in this machine's Gradle home, outside the repository, and the later builds used it.

## Open questions

None.
