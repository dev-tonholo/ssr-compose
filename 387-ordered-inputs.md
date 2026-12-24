Crew role: worker · Dispatched by: engineering-manager · Item: #387 (T067, FR-054)

# Taps and device changes run in the order they arrive

## Goal and why

FR-054: "Callbacks and device changes from one app are handled one at a time, in the order the producer receives them." Your strict test showed that this does not hold. The base has moved since: a device change is now applied on the scene thread before a render, while taps wait in their own queue. So a tap that arrives after a device change can now run with the old device. You make the order hold and commit the strict test.

## Size and reason

Medium. One mechanism, one queue, in code that is easy to get wrong.

## Skills

`superpowers:test-driven-development`, `rafaeltonholo-skills:write-clean-code`, `rafaeltonholo-skills:kotlin-coroutines-guidance`, `build-and-verify`.

## Workspace

Your own worktree. First finish or stop the check you have running, then `git switch -c feat/387/ordered-inputs refs/tmp/join-387c`. That commit (2b4fd1d13) holds your two commits on the new base. Do not rebase or change earlier commits.

## Facts and decisions

- `LiveScreen` (`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreen.kt`) has two inputs that must be ordered: `resize(setup)`, which writes `latestSetup` (a `MutableStateFlow`), and `trigger(action)`, which calls `MeasuringEventQueue.offerTrigger`. The session calls both from one place at a time, in the order the messages arrive (`Conversation`, `DeviceChanges.apply`, `Triggers.receive`).
- At the top of the loop in `sendChanges`, the newest setup is applied: another device raises `measuringContext` and calls `applyDevice` in a snapshot, then `scene.applyIfNew(setup)` runs with `rounds.startNewChange`. `awaitWork` runs the queued triggers before the loop gets back to the top. That is why a tap after a device change sees the old device.
- Decision: one ordered queue holds both. Each entry is a new setup or a tap. The scene thread takes them in order: a setup is applied whole, the way the top of the loop does it today, and a tap runs as today (`runClick` renders first when something changed).
- Setups that follow each other with no tap between them collapse into the newest, so the queue stays bounded: at most `MAX_QUEUED_TRIGGERS` taps and one setup around each. A dropped tap (queue full) never drops a setup.
- A setup must be applied even when no tap waits and while the send window has no room. It must not cost a frame of its own then: the screen still renders and sends once when the window has room, with the newest state, as the KDoc of `frames` says.
- The first setup comes from the constructor, before the scene exists, and is applied as today.
- Reports of measurements stay in their own queue. Only setups and taps are ordered with each other. A device change must still raise `measuringContext` before any report that arrived after it is applied. Keep the current behaviour for reports that arrived before it: they become stale.
- Keep `synchronized` in `MeasuringEventQueue` as it is. Add no new lock and nothing from `java.util.concurrent`. A channel is fine.
- Keep names that read right at the call site. No comment that explains how the order works: the KDoc of `resize` and `trigger` says what holds, in one sentence each.

## Files to change

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreen.kt`
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/MeasuringEventQueue.kt`, or a new small class next to it if the two kinds of input read better apart from the measuring events. If you make a new class, `offerTrigger` and `takeTriggers` leave the measuring queue.
- Tests: `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/DeviceChangeTest.kt`, the tests of the queue, and `LiveScreenResizeTest.kt` only if a test there names something that moved.
- `specs/001-consumer-catalog-bridge/contracts/messages.md`: rule 5 says that triggers and device changes run in one order. One sentence. Check rules 5b and 4a for a sentence that no longer holds.
- `specs/001-consumer-catalog-bridge/tasks.md`: remove the last sentence of T095 about the ordering case that waits for T067, but keep what it says about the localized reasons.

## Tests first

1. The strict test in `DeviceChangeTest`: tap, `DeviceChanged` to the other theme, tap, sent back to back, gives `[Light, Dark]`. It replaces your committed test that lets the first tap run before the change.
2. The same with the change first: `DeviceChanged`, tap gives `[Dark]`.
3. Two changes with a tap after each, back to back, give both values in order.
4. While the device has not acknowledged the last frame: a change and a tap still run in order, and only one new frame leaves after the acknowledgement, with the last state.
5. The queue on its own: setups with no tap between them collapse, setups around taps do not, a full queue drops the tap and keeps the setup.
6. The tests of `LiveScreenResizeTest`, `LiveScreenResizeRoundsTest` and `DeviceChangeTest` stay green without a change of what they expect. If one must change, stop and say why.

Keep the red output of 1 to 5. For the break table: run taps before setups (1 passes or fails, 2 fails), collapse across a tap (3 fails), drop the setup with the tap (5 fails).

## Commands

Through `lbuild.sh`, as your rules say. The Linux machine takes no new build from 10:10 to about 10:50 today, so a command may wait. Write the tests and the code meanwhile.

- `:producer:test --tests '*DeviceChangeTest' --tests '*LiveScreenResize*' --tests '*MeasuringEventQueue*'`: exit 0
- `:producer:test :producer:detekt :contract-tests:check`: exit 0
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`: exit 0
- No full check. The engineering manager runs it on the joined branch.

## Done

One commit, `feat(producer): run taps and device changes in the order they arrive`, signed, that builds alone and passes detekt. Report `387-ordered-inputs.md` with the red output and the breaks.

## What could go stale

The KDoc of `frames`, `resize` and `trigger`. `producer-api.md` if it says when a device change is applied (search "DeviceChanged" and "in order").

## Out of scope

The order between taps and `Switched` (#384 adds that on top). Reports of measurements. The viewport: it goes through the same setup, so it gets the order for free, but needs no test of its own.

## When stuck

If the ordered queue makes a test of rounds or of the send window fail and the reason is not clear within 20 minutes, stop and report with the red output.
