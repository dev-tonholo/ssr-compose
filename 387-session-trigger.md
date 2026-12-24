Crew role: worker · Dispatched by: engineering-manager · Item: #387 (the producer part of T126, with the no-argument part of T067)

# Goal and why

The producer ignores every `Trigger`. So a tap can never run server code. After this brief a `Trigger` for a remote click runs the lambda on the server, and the screen is sent again with what it changed. This is the middle of #387, which story 1 waits for.

# Size and reason

Complex, about 550 changed lines, never more than 600, tests included. It crosses the session and the scene thread.

# Skills

`build-and-verify`. `system-architecture` before you write code.

# Facts and decisions

Base: commit d71d576c, the head of `crew/base-387-trigger` on origin. It holds #486, #105 and `feat/387/read-remote-clicks`, joined on `main`. Branch: `feat/387/session-trigger`. The base must hold three things. Check each one first and stop if one is missing:

- #486: `git grep -l SceneTaskWatch producer/src/main` finds files.
- #105: `git grep -l DeviceChanges producer/src/main` finds files.
- `feat/387/read-remote-clicks`: `git grep -n "fun findRemoteClick" producer/src/main` finds one line.

Paths below start at `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`. Line numbers are from `main` at `fb75ea90`. #486 and #105 move them.

From `feat/387/read-remote-clicks`, in `internal/action/RemoteClicks.kt`. These are the names its brief gave. If the code differs, the code wins:

```kotlin
internal sealed interface ActionRun {
    data object Ran : ActionRun
    data class Failed(val cause: Throwable) : ActionRun
}
internal fun findRemoteClick(roots: List<SemanticsNode>, action: ActionId, offered: Set<ActionId>): (() -> Unit)?
internal fun runInSnapshot(call: () -> Unit): ActionRun
```

`ProducerEvent.kt` already has the events: `TriggerIgnored(action, screen)`, `TriggerRefused(action, screen)`, `TriggerDropped(action, screen)`, `ActionFailed(action, screen, cause)`, `MessageRefused(screen: String?, reason: String)`.

`core/.../message/ConsumerMessage.kt:47`: `Trigger(action: ActionId, arguments: List<DataValue>)`.

Rules of `specs/001-consumer-catalog-bridge/contracts/messages.md`:

- 4: "A `Trigger` for an action ID the open screen no longer has is ignored and reported. It never ends the session."
- 5: "Triggers from one session run in the order they arrive."
- 6: arguments whose number does not match are refused and reported. A remote click has none.
- 7a: "A trigger whose lambda fails changes nothing: the screen stays as it was and no message is sent for it."
- 7b: "Triggers over the session's limit (100 per second by default) are dropped and reported."

What exists:

- `internal/session/Conversation.kt:155-160`: `Trigger` shares a branch that does nothing.
- `internal/session/Conversation.kt:69-72`: `triggerBudget = TriggerBudget(perSecond = setup.limits.callbacksPerSecond, ...)`. Unreadable frames and font changes take from it too. Triggers share it.
- `internal/session/TriggerBudget.kt`: `tryTake(): Boolean`.
- `internal/session/Measurements.kt:85-103`: `ScreenMeasuring.observer(screen)` turns what a screen tells into events.
- `internal/measuring/MeasuringObserver.kt`: the interface, every method with a default.
- `internal/LiveScreen.kt`: `host()` runs on `dispatcher`, the producer's one scene thread. `sendChanges` applies what was queued in `awaitWork`, which also runs while the send window is full. `applyEvents(events.takeAll())` is at the top of its loop.
- `internal/measuring/MeasuringEventQueue.kt`: `offer` for `ContextChanged` calls `events.clear()`, and `compact()` rebuilds the list from reports only. A trigger put in that list would be lost.

Decisions:

- The lambda runs on the scene thread, inside `LiveScreen`, through `runInSnapshot`. A lambda that blocks is then reported as `SceneThreadHeld` like any other task. Do not add a dispatcher.
- A trigger does not wait for the acknowledgement of the frame in flight. It runs at once. The screen is rendered, read and sent only when the window has room, as today. So several triggers can give one `Screen`.
- Before each lambda the scene must be up to date, so that the newest lambda runs (rule 5, and T067 "always run the latest lambda"). For each queued trigger: `Snapshot.sendApplyNotifications()`, then `scene.render()` if `scene.hasInvalidations()`, then find, then run. Without this, two quick taps on a lambda that captured a value count once. This render can happen while the window is full. That is a small exception to "renders only when it may send". It costs at most one render for each trigger, which the limit bounds.
- A render in that loop clears the scene's invalidations. So after at least one queued trigger, the screen must be read again when the window has room: set `readOwed`. A read with no change sends nothing.
- The action IDs a trigger may name are those of the latest `ScreenFrame.Sent` that `LiveScreen` emitted: every `Click.Remote` in it, at any depth, in scroll children, slot nodes and every switcher variant. Collect them with an explicit stack. Do not recurse.
- The queue holds triggers apart from the measuring events, in arrival order, at most 100. A context change and compaction leave them alone. `offer` for one more returns false and the session reports `TriggerDropped`.
- The session does, in this order: no open screen, do nothing and take nothing from the budget. No budget, `TriggerDropped`. `action.value.length > 32`, `MessageRefused(screen, "an action ID too long")`: the producer's IDs are shorter, and the app's text is not trusted. Arguments not empty, `TriggerRefused`. Queue full, `TriggerDropped`.
- While a new `OpenScreen` waits for the send of the old frame, a trigger still goes to the old screen. The new screen's IDs differ.
- `MeasuringObserver` gets `onActionIgnored(action: ActionId)` and `onActionFailed(action: ActionId, cause: Throwable)`. `ScreenMeasuring.observer` turns them into `TriggerIgnored` and `ActionFailed`. Then `ScreenOpening.kt` does not change.
- Do not add a second copy of the runner or the finder.

# Files to change

Under `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`:

- add `internal/session/Triggers.kt` (the checks of the session, given `TriggerBudget` and the events flow)
- change `internal/session/Conversation.kt` (route `Trigger` to it)
- change `internal/session/OpenedScreen.kt` (`fun trigger(action: ActionId): Boolean`)
- change `internal/session/Measurements.kt` (the two observer methods)
- change `internal/measuring/MeasuringObserver.kt`
- change `internal/measuring/MeasuringEventQueue.kt` (`offerTrigger(action): Boolean`, `takeTriggers()`, both wake as `offer` does)
- change `internal/LiveScreen.kt` (`fun trigger(action: ActionId): Boolean`, the offered IDs, the run loop)
- change `internal/action/RemoteClicks.kt` (the function that collects the IDs of a `ScreenDocument`)

Under `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/`:

- add `internal/LiveScreenTriggerTest.kt` (see `internal/LiveScreenWindowTest.kt` for how to hold a window and a dispatcher)
- add `internal/session/ProducerSessionTriggerTest.kt` (`screenProducer`, `withClient` in `SessionScreenFixtures.kt`)
- change `internal/measuring/` queue tests for the new queue methods

And the texts under "What could go stale".

# Exact text or example

The loop, inside `LiveScreen`. Keep its behaviour, improve its form:

```kotlin
for (action in events.takeTriggers()) {
    Snapshot.sendApplyNotifications()
    if (scene.hasInvalidations()) scene.render()
    val call = scene.read { roots -> findRemoteClick(roots = roots, action = action, offered = offered) }
    if (call == null) {
        observer.onActionIgnored(action = action)
        continue
    }
    (runInSnapshot(call = call) as? ActionRun.Failed)?.let { failed ->
        observer.onActionFailed(action = action, cause = failed.cause)
    }
}
```

A screen for the captured-value tests:

```kotlin
var count by remember { mutableIntStateOf(0) }
val next = count + 1
Box(modifier = Modifier.size(100.dp).clickable { count = next }) {
    BasicText(text = "Tapped $count times", style = style)
}
```

The test takes the action ID from the `click` of the `Box` in the `Screen` it got, and sends `ScreenApplied` for each `Screen`.

# Commands

```
./gradlew :producer:test --tests "*TriggerTest" --tests "*MeasuringEventQueueTest"
./gradlew :producer:test :producer:detekt :contract-tests:jvmTest
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

The last three run once, on the last code commit. Run the two new test classes 50 times in a loop once and report the failures.

# Done

| Test | Break that must make it fail |
|---|---|
| given a sent screen with a click, when a trigger names it, then the next screen shows the change | ignore `Trigger` in `Conversation` |
| given two triggers queued together, when the lambda captured a value, then both count | take out the render before the find |
| given a frame not yet acknowledged, when triggers arrive, then they run and one screen follows the acknowledgement | take the triggers only when the window has room |
| given two different clicks, when both are triggered, then they run in the order they arrived | run the queued triggers in reverse |
| given an effect changed a lambda, when triggered, then the newest lambda runs | run the lambda found at the first read |
| given an action the screen no longer has, when triggered, then it is reported and the session goes on | report nothing |
| given an action of a node that is now disabled, when triggered, then nothing runs | find disabled nodes too. If the finder of the base already runs them, fix it |
| given a lambda that writes and throws, when triggered, then nothing is sent and the failure is reported | call the lambda without `runInSnapshot` |
| given a trigger with an argument, when it arrives, then it is refused and nothing runs | leave out the argument check |
| given the limit is used up, when a trigger arrives, then it is dropped and reported | leave out `tryTake` |
| given an action ID of 33 characters, when it arrives, then it is refused | leave out the length check |
| given a full trigger queue, when one more is offered, then it is refused | no bound |
| given queued triggers, when the context changes, then they are still there | keep triggers in the list that `ContextChanged` clears |
| given no open screen, when a trigger arrives, then nothing happens | report it |

If a break cannot make its test fail, say so and break the nearest line.

Commits, each green alone:

1. `feat(producer): queue a trigger for the scene thread`
2. `feat(producer): run a remote click when its trigger arrives` (with its texts)

# What could go stale

Search `Trigger`, `T067` and `not built yet` in `*.md`, `*.kt`.

- `contracts/messages.md`: the `Trigger` row (line 17) keeps "not built yet" only for the consumer's sending (T068) and for callbacks. Line 80, rules 4, 5, 7a and 7b say what the producer does now for remote clicks. Rule 6 keeps "not built yet" for conversions and the size limit.
- `contracts/producer-api.md`: the bullets on `clickable` and on a lambda that throws.
- `design/T051-producer-and-session.md`: the `Trigger` row.
- `data-model.md`, the session table, and `docs/limitations.md:186`, if they say the producer ignores `Trigger`.
- KDoc of `ProducerLimits.callbacksPerSecond`, `TriggerBudget` and `MeasuringEventQueue`.
- Do not tick T067 or T126 in `tasks.md`.
- `internal/session/ProducerSessionTest.kt` sends a `Trigger` with no open screen. It must still pass unchanged.

# Out of scope

Callbacks of app components, `Callback`, argument conversion, the 1 MB argument limit, `Switched`, `Click.Local`, everything under `consumer/`, `ScreenOpening.kt`.

# When stuck

If `scene.render()` after `sendApplyNotifications()` does not recompose, so the captured-value test stays red, stop and report what you saw. Do not add delays. A `CancellationException` thrown by the app's own lambda is thrown again by `runInSnapshot`. Do not change that. Write what it does to the screen in your report.

# Report

As `common.md` says, on `crew/report-387-session-trigger`. Name each rule of `.ai/rules/security.md`.
