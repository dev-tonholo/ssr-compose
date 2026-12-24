# 387 session trigger (producer part of T126)

Result: DONE, with one limit broken: the change is 822 lines (765 added, 57 removed), over the 600 of the brief.

## Commits (base d71d576c, both signed `G`)

- c43c17ce feat(producer): queue a trigger for the scene thread
- bd49d952 feat(producer): run a remote click when its trigger arrives

## Base check

`git grep` found all three: `SceneTaskWatch`, `DeviceChanges`, `fun findRemoteClick`. `:producer:test :producer:detekt` on the untouched base passed (836 tests, 0 failures, 0 errors). The log and exit code 0 are from a second run (`.crew-out/base.log`); I lost the exit code of the first run.

## Size

| Part | Added | Removed |
|---|---|---|
| main | 183 | 43 |
| tests | 566 | 0 |
| docs | 16 | 14 |

The test table needs most of the test lines. Three tests are extra and can be cut if you want it smaller (about 100 lines): the full queue at session level, the trigger while a new screen waits, and the ID collection in scroll, slot and variants. I kept them because each proves a decision of the brief that no table row covers.

## What I did

- `MeasuringEventQueue`: `offerTrigger` and `takeTriggers`, a bounded channel of 100, apart from the events.
- `LiveScreen`: `trigger()`, the offered IDs from the latest `Sent` frame, and the loop of the brief inside `awaitWork`.
- `Triggers.kt`: the session checks in the order of the brief. `Conversation` has one new branch.
- `MeasuringObserver`: `onActionIgnored`, `onActionFailed`, turned into events in `Measurements.kt`.
- `ScreenDocument.remoteActions()` in `RemoteClicks.kt`. I did not copy the runner or the finder.
- Texts: messages.md (table row, line 80, rules 4, 5, 6, 7a, 7b, and the window bullet that says when the producer renders), producer-api.md, T051 design row, limitations.md (also the two new limits), KDoc of `ProducerLimits`, `TriggerBudget`, `ProducerEvent.TriggerDropped`, `MeasuringEventQueue`, `MeasuringObserver`, `SendWindow`, `LiveScreen`. data-model.md and quickstart.md are still true, so they are unchanged. T067 and T126 are not ticked. `ProducerSessionTest` passes unchanged.

## Choices beyond the brief

- New file `internal/DocumentNodes.kt` (`selfAndDescendants`), used by `remoteActions` and by `componentSlots` in `Measurements.kt`, so the tree walk exists once.
- New test helper `testing/TappedScreens.kt`. `RemoteClicksTest` and `FakeMeasuringObserver` changed.
- detekt allows 11 functions in a class. I moved `dropLeftoverSignal` and `capRevisions` (now `keepLatest`) out of their classes and made `isOverBound` a property.
- `takeTriggers()` does not clear the wake signal. Clearing it after `takeAll()` could lose the wake of a report offered in between.
- `MeasuringEventQueue` has a `maxTriggers` parameter like its other bounds.

## Red output

The queue tests were written first and seen red (`.crew-out/red-queue.log`):

```
given a full trigger queue ... FAILED  AssertionFailedError at MeasuringEventQueueTest.kt:51
given queued triggers, when the context changes ... FAILED  AssertionFailedError at MeasuringEventQueueTest.kt:72
14 tests completed, 2 failed
```

The trigger tests were not written before the code; I wrote both together. I got their red run afterwards by switching the feature off (`LiveScreen.trigger` returns true and does nothing, `Triggers` reports nothing): 14 of 14 failed (`.crew-out/red-trigger.log`). The `remoteActions` test was added later and only has its break below.

## Breaks

Each was undone with the reverse edit. Logs are `.crew-out/break-NN.log`. LS = `LiveScreenTriggerTest`, PS = `ProducerSessionTriggerTest`, the number is the line of the failed assertion at the time of the run.

| Break | Failed |
|---|---|
| 01 ignore `Trigger` in `Conversation` | 8 PS tests, among them "a trigger names it" (PS:47) |
| 02 no render before the find | captured value (LS:31), effect (LS:99), disabled (LS:130) |
| 03 take triggers only with room | frame out (LS:50), and LS:77, LS:99, LS:130, PS:206 |
| 04 reverse order | arrival order (LS:77) |
| 05 run the lambda found first | effect changed a lambda (LS:107) |
| 06 report nothing | unknown action (PS:64), LS:130, PS:161 |
| 07 find disabled nodes | disabled (LS:130), RemoteClicksTest:202 |
| 08 no `runInSnapshot` (still catches) | writes and throws (PS:88) |
| 09 no argument check | argument (PS:119) |
| 10 no `tryTake` | limit used up (PS:140) |
| 11 no length check | 33 characters (PS:255) |
| 12 no bound | full queue (MeasuringEventQueueTest:50), PS:232 |
| 13 context change clears triggers | queued triggers stay (MeasuringEventQueueTest:72) |
| 14 report with no open screen | no open screen (PS:185) |
| 15 full queue not reported by the session | PS:232 |
| 16 collect direct children only | ID collection (RemoteClicksTest:235) |

Break 05 did not fail at first. With `clickable`, the lambda found at the first read calls the newest one anyway. The test now uses `semantics { onClick }`, whose action keeps the old lambda, and then the break fails.

## Commands

`lbuild` is the remote build script. All logs are in `.crew-out/` of the workspace (untracked, not committed).

| Command | Exit | Log |
|---|---|---|
| `:producer:test :producer:detekt` on the base | 0 | base.log |
| `:producer:test :producer:detekt` before commit 1 | 0 | green-queue.log |
| `:producer:test :producer:detekt :contract-tests:jvmTest` before commit 2 | 0 | gate.log |
| `build -x functionalTest --continue --configuration-cache` on bd49d952 | 0 | full.log |
| `python3 .ai/scripts/check-links.py` | 0 | 292 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |
| `:producer:test --tests '*TriggerTest' --rerun`, 50 times on bd49d952 | 0 each, 0 failures | loop.out |

Failed runs on the way, all fixed: detekt `TooManyFunctions` on the queue (13) and on `LiveScreen` (12), and `MaxLineLength` in `LiveScreen` and `ProducerLimits`. The full build has one warning, a deprecated call in `compiler-plugin` test code, which this change does not touch.

## What a `CancellationException` from the app's lambda does

Checked with a temporary session test (`.crew-out/ZzProbeTest3.kt.txt`, not committed). The screen stops: the composition is disposed, `ScreenStopped` is emitted with the exception, the app gets `ScreenUnavailable`. The session goes on and can open another screen. There is no `ActionFailed`. I added one sentence about this to producer-api.md. messages.md rule 7a ("changes nothing, no message is sent") does not say it.

## Things to know (not changed)

- All queued triggers (up to 100) run in one pass with no suspension, with up to one render each. It is one scene-thread task, so other screens wait and `SceneThreadHeld` can fire.
- For the same reason an effect that a render between two queued triggers starts does not run before the next trigger. "Newest lambda" holds for what composition shows.
- The offered IDs are those of the latest `Sent` frame, not of the frame the app has acknowledged. A tap on a click the newest frame no longer has is ignored.
- Measuring reports of a pass are applied before its triggers, whatever their arrival order. The two are held apart, as the brief says.
- A trigger still queued when the screen closes is lost with no event.
- With the order of the brief, `TriggerDropped` on a used-up budget carries an action ID whose length nobody checked (up to the frame size).

## Security rules (`.ai/rules/security.md`)

1. Encrypted traffic: transport not touched.
2. End-to-end encryption: not touched.
3. Consumer validates documents: consumer not touched.
4. Version rejection: messages and versions not changed.
5. Session isolation: the budget is per conversation, the queue and offered IDs per screen. A trigger reaches only the own open screen.
6. Untrusted action ID: unknown IDs are ignored and reported, IDs over 32 characters refused, arguments refused (they are still decoded first; the size limit is not built), rate and queue bounded. See the last point above.
7. Handshake values: not touched.
8. Logging: nothing is logged. Events hand the server's own code the ID and the cause.
9. Secrets: none added.
10. Personal names: none added.

## QA and what is left

QA with a device does not apply yet: the consumer does not send `Trigger` (T068). Not done, as the brief says: callbacks, conversions, the 1 MB argument limit, `Switched`, local clicks.

## Open questions

- The size. I kept every row and the three extra tests; say if you want them cut.
- Should rule 7a of messages.md name the `CancellationException` case, or should it be handled as a failure later?

## What slowed me down

The first trigger tests were not written before the code, and break 05 showed one test that could not fail. My break script once failed to undo break 01 (its search text was not unique); I undid it by hand and checked the diff. The advisor timed out on the last call, so nobody reviewed the finished change.
