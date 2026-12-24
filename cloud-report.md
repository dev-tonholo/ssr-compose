CHANGES REQUESTED

Review of `feat/387/session-trigger`, head bd49d952, base d71d576c.

## Findings

### 1. Critical: taps that arrive faster than they run hold the one scene thread for good

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreen.kt:295-305`

Case: a trigger costs more than 10 ms (a large screen, or a lambda that does a short blocking call) and the app sends triggers at the default limit of 100 per second. While the loop runs one pass, new triggers arrive and set the wake signal. The next `select` then has a ready clause, so it returns without suspending. With the window full (the app sends no `ScreenApplied`), the loop never returns and never dispatches again. It never gives up the scene thread.

So one app, inside its limit, stops every screen of every session of the process. The screen cannot be cancelled either, so a new `OpenScreen` on that session waits too. It ends only when the taps stop.

Proof, `LiveScreen` on the real `sceneDispatcher`, a real `SendWindow` never acknowledged, one `trigger` every 10 ms:

| Screen | Another task on the scene thread | `cancelAndJoin` of the screen |
|---|---|---|
| one row, lambda sleeps 15 ms, as is | still waiting after 8 s | not done after 5 s, done 1.7 s after the taps stop |
| same, with `yield()` added after `runTriggers()` | 312 ms | 586 ms |

The probe (temporary, not committed):

```kotlin
val screen = LiveScreen(/* test setup */ dispatcher = sceneDispatcher, window = SendWindow()) {
    Box(Modifier.size(100.dp).clickable { Thread.sleep(15); taps++ }) { ShownText(text = "$taps") }
}
// collect screen.frames() on Dispatchers.Default, never call applied, take the click's action
launch(Dispatchers.Default) { while (true) { screen.trigger(tap); delay(10) } }
delay(500)
launch(sceneDispatcher) { /* never runs */ }
```

Fix: give up the thread between triggers, not only after a pass. Make `runTriggers` suspend and call `yield()` after each trigger. That also checks for a cancel, and lets an effect started by one tap run before the next. Add a test on a test dispatcher: queue two triggers, and another task posted to the scene dispatcher runs between them.

### 2. Medium: a tap on an older frame can run the action of another row

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreen.kt:319-339`

Compose never uses a semantics ID number again (one counter for the process). But without `key(...)` an ID belongs to a position (`design/R20-sending-only-what-changed.md`, "Node ids"). The node keeps its ID and gets another lambda.

Proof, rows A, B, C, each `clickable { names.remove(name) }`, on the real scene thread:

| Case | Without `key` | With `key(name)` |
|---|---|---|
| two triggers for "Delete A" in one pass | left [C], B was deleted too | left [B, C] |
| device shows A, B, C; the server removes A; frame B, C is in flight; tap on "Delete A" | left [C], B was deleted | left [B, C] |

This also answers the point about two triggers where the first removes the node of the second: it is ignored only when the rows are keyed. It goes against spec.md user story 3, scenario 4 ("Given a callback the screen no longer has ... nothing runs").

The ID scheme comes from the base, but this change is the first that runs it. Fix, owner's choice: at least say in `producer-api.md` and `limitations.md` that rows that change need `key(...)`; or open an item for action IDs that change when the meaning of the node changes.

### 3. Minor: documents still say the producer never renders while the window is full

`spec.md:374` (SC-021), `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md:33`, `.ai/skills/system-architecture/SKILL.md:45`, `design/R20-one-frame-in-flight.md:42`.

Each queued trigger can render while the window is full. The brief decided this and `messages.md` rule 14 says it. The success criterion and the ADR do not. A device that never acknowledges can now ask for 100 renders per second. The owner should confirm the exception and amend these texts.

### 4. Minor: `messages.md` rule 7a does not hold for `CancellationException`

`contracts/messages.md:110`. A lambda that throws it gets `ScreenUnavailable`, so a message is sent. `producer-api.md` says so, rule 7a does not. My probe: `frames()` ends with that `CancellationException`.

To report it as `ActionFailed` while the session goes on: in `runClick`, catch `CancellationException` around `runInSnapshot`, then call `currentCoroutineContext().ensureActive()`, then report `onActionFailed`. A real cancel of the screen makes `ensureActive()` throw, so it is not swallowed. `runInSnapshot` already throws away the writes. `runClick` must then be `suspend`, which the fix of finding 1 needs anyway. Not prototyped.

### 5. Minor: a dropped trigger carries an ID of any length

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Triggers.kt:20-21`. The budget is checked before the length, so `TriggerDropped` gives the app's events an ID as long as a frame, for as many messages as the app sends. The brief fixed this order. Fix: check the length first, or cut the ID in the event.

### Nits

- No test fails when `offered` collects the IDs of all frames (`offered = offered + ...`, `LiveScreen.kt:230`). In practice the placed-node check covers most of it.
- `ReportApplier.componentsById` is still its own tree walk, so "the tree walk exists once" in the worker's report is not so.

## The points to look at first

1. Action IDs and limits: nothing unoffered ran. A probe through two sessions showed an ID of another session ignored, an old screen's ID sent right behind `OpenScreen` ignored on the new screen, and nothing after the screen closed; the session stayed up. A trigger sent before the first `Screen` is queued and runs only if that frame offers the ID. Faults: findings 2 and 5.
2. Wake signal: no trigger is left waiting. `takeAll()` clears the signal before `takeTriggers()`, and `offerTrigger` sends before it wakes. 43,875 triggers from another thread with random gaps, acknowledgements and context changes: none waited more than 5 s.
3. 100 queued triggers, 1,000 rows of one text, each changing one text: another task waited 105, 128, 108, 137 and 112 ms (five rounds). With 100 rows: 13 to 44 ms. With rows of eight nodes one trigger cost roughly 10 ms or more on this machine, so 100 is about 1 s (estimate from single triggers, not from a queue of 100). See findings 1 and 3.
4. `remoteActions()`, 1,000 rows of eight nodes: 0.25 ms per frame with no click, 0.23 ms with a click on each row. Not a concern.
5. See finding 2.
6. Throws: `ActionFailed`, writes thrown away (test and break 08). `CancellationException`: finding 4. A 10 s block: one scene task, reported by the existing watch, other screens wait; by reading, not run. A coroutine started by a lambda that then throws still runs; by reading, not run.
7. See finding 2.
8. `componentSlots`: same nodes and same order as before, slots and every variant included. The IDs are unique, so the map is the same.
9. `messages.md` rules 4, 5, 6 and 7b and `producer-api.md` match the code. Rule 7a: finding 4. Rule 14 matches; other texts do not: finding 3.

## Security rules (`.ai/rules/security.md`)

1. Encrypted traffic: not touched.
2. End-to-end encryption: not touched.
3. Consumer validates documents: consumer not touched.
4. Version rejection: not touched.
5. Session isolation: state is separate, but finding 1 lets one session stop all others.
6. Untrusted action ID: unknown IDs ignored and reported, session goes on. See findings 2 and 5.
7. Handshake values: not touched.
8. Logging: nothing new is logged.
9. Secrets: none added.
10. Personal names: none added.

## Checks

1. Brief: every row of the table has a test, the files match, nothing out of scope changed. The extra file `DocumentNodes.kt` and test helper are fine.
2. and 3. Callers and probes: findings 1, 2, 4 and 5.
4. Breaks, each alone on the head, running `*TriggerTest`, `*MeasuringEventQueueTest` and `*RemoteClicksTest`, then restored: ignore `Trigger`, no render before the find, run only with room, reverse order, report nothing, find disabled nodes, no `runInSnapshot`, no argument check, no `tryTake`, no length check, no queue bound, context change clears triggers, report with no screen, collect direct children only, drop triggers while a frame is being sent, no offered check, full queue not reported. Each made a test fail. Only "offered collects all frames" did not (nit). I did not repeat the worker's break 05 or the 50 runs.
5. c43c17c: `:producer:test :producer:detekt` exit 0. bd49d952: covered by the full build.
6. Commit messages are one line with no trailer. I saw no `!!`, wildcard import, `java.util.concurrent` or `synchronized` added.
7. Documents: findings 3 and 4.

## Commands

| Command | Exit |
|---|---|
| `build -x functionalTest --continue --configuration-cache` on bd49d952 | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root) |
| `:producer:test :producer:detekt` on c43c17c | 0 |
| `python3 .ai/scripts/check-links.py` | 0, 292 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The first Gradle runs failed on "Could not find" for dependency jars. The runs above used an init script outside the repository that points Maven Central at its Google mirror. All probes and breaks were undone.

## Open questions

- Finding 2: document `key(...)` now, or change the action IDs? I took: the owner decides, at least the documents change.
- Finding 3: does the owner accept the exception to SC-021? I took: yes as the brief says, but the texts must say it.
