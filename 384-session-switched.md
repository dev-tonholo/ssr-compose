Crew role: worker · Dispatched by: engineering-manager · Item: #384 (the producer session half of T127)

# Goal and why

The device switches a variant on its own and then says `Switched`. The producer ignores it. So the content around the switcher never moves into place, and the next document still names the old variant. After this brief the producer makes that variant the selected one, lays the screen out again and sends it.

# Size and reason

Complex, about 500 changed lines, never more than 600. A rate limit that must not lose the last value, and two threads.

# Skills

`build-and-verify`. `system-architecture` before you write code.

# Facts and decisions

Base: commit 5c00de5be, the head of `crew/base-384-session` on origin. It joins the coming `main` with #486, #105, the reading of remote clicks, the server side trigger and the producer switcher. Branch: `feat/384/session-switched`. It must hold both, check first and stop if one is missing:

- the producer switcher: `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/LocalSwitcher.kt`
- the trigger handling: `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Triggers.kt`

Paths below start at `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`.

- `core/.../message/ConsumerMessage.kt:80`: `Switched(val switcher: Int, val variant: Int)`. Both are untrusted.
- Rule 4a of `specs/001-consumer-catalog-bridge/contracts/messages.md`: "A `Switched` for a switcher the open screen no longer has is ignored and reported; one with a variant the switcher does not have is refused and reported. `Switched` counts against the trigger limit of rule 7b, but it is never dropped: over the limit the producer keeps the latest variant of each switcher and applies it when the next second starts, so the producer always ends on the variant the device shows. Neither ends the session."
- `internal/session/Conversation.kt`: `handleNext` waits with `onTimeout` for `measurements.untilDue()` and `fontChanges.untilDue()`. `sendScreen` calls `measurements.sending(frame)` before it sends. `receive` has a branch that does nothing for `Switched`.
- `internal/session/FontChanges.kt` is the pattern to copy: `receive`, `untilDue()` from `budget.untilNextWindow()`, `takeDue()`.
- `internal/session/TriggerBudget.kt`: `tryTake()`, `untilNextWindow()`.
- The trigger brief added to `internal/measuring/MeasuringEventQueue.kt` a queue of triggers that a context change and compaction leave alone, and to `internal/LiveScreen.kt` a loop that runs them on the scene thread. Read both first.
- The producer switcher brief added a semantics property on the switcher node with the number of variants and `select(variant: Int)`. Its node id is `SemanticsNode.id`, the same as `DocumentNode.Switcher.id`.

- `LiveScreen` and `MeasuringEventQueue` are at the detekt limit of 11 functions in a class. A helper goes outside the class or into its own file. `internal/DocumentNodes.kt` has `selfAndDescendants()`, a walk with an explicit stack through scrolls, slots and variants. Use it.
- Since the review of the trigger part, `LiveScreen.awaitWork` takes a suspending `runTriggers`, and `runClicks` calls `yield()` after each trigger, so that other work of the scene thread gets its turn. Keep that. `Triggers` checks the length of an action ID before it takes a unit of the budget.
- `SwitcherSemantics.select` does not check its argument. `Switches` checks the range against the latest frame, and the scene thread checks it again with the `variants` of the node it finds, because the screen may have changed since.

Decisions:

- New `internal/session/Switches.kt`. It remembers, from the latest frame sent, each switcher id and its number of variants, at every depth, including slot nodes and variants. Walk with an explicit stack.
- On `Switched`, in this order: no open screen, do nothing. Unknown switcher id: take one unit of the budget and report `MessageRefused(screen, "a switch for a switcher the screen does not have")`; with no unit, say nothing. Variant not in `0 until count`: the same with "a variant the switcher does not have". Else with a unit: apply now, and forget a held value of that switcher. Else hold the latest variant for that switcher.
- Held values are bounded by the switchers of the latest frame, because only known ids are held. A new frame drops held ids it no longer has, and held variants out of its range.
- When the next window starts, all held values are applied together for one unit. A value that was held and due is applied before a new message.
- Opening a screen or rejecting one forgets everything.
- `MessageRefused` is used because there is no event of its own for a switch. Add no public API.
- The screen: `LiveScreen.select(switcher: Int, variant: Int)`, from any thread. The queue keeps the latest variant of each switcher id, apart from the measuring events, so that a context change and compaction leave it. On the scene thread, find the switcher node by id and call `select` inside `Snapshot.withMutableSnapshot`. A node that is gone is left alone. Apply switches before queued triggers. No render is forced: the written state invalidates the scene.
- A frame in flight does not delay the write. The new document follows when the window has room.
- `Switched` for the variant that is already selected changes nothing and no frame is sent.

# Files to change

- add `internal/session/Switches.kt`
- change `internal/session/Conversation.kt`, `internal/session/OpenedScreen.kt`
- change `internal/measuring/MeasuringEventQueue.kt`, `internal/LiveScreen.kt`
- add `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/SwitchesTest.kt` and `ProducerSessionSwitcherTest.kt` (`screenProducer`, `withClient`, `screenEnvironment` of `SessionScreenFixtures.kt`; the virtual clock moves with `advanceTimeBy`)
- the texts under "What could go stale"

# Exact text or example

A screen for the session test: a `Column` of a `LocalSwitcher(variants = 2)` whose variants are boxes 20 dp and 60 dp high with `switchTo`, followed by a text. The first `Screen` has `selected = 0` and the text at y 20. After `ScreenApplied` and `Switched(switcher = <id>, variant = 1)` the next `Screen` has `selected = 1` and the text at y 60.

# Commands

```
./gradlew :producer:test --tests "*Switch*"
./gradlew :producer:test :producer:detekt :contract-tests:jvmTest
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

Run the two new classes 50 times in a loop once and report the failures.

# Done

| Test | Break that must make it fail |
|---|---|
| given a sent switcher, when `Switched` arrives, then the next screen selects it and moves what follows | ignore `Switched` |
| given an unknown switcher, when `Switched` arrives, then it is reported and nothing is sent | do not check the id |
| given a variant out of range, when `Switched` arrives, then it is refused and nothing is sent | pass it to the screen |
| given the limit is used up, when two switches of one switcher arrive, then the last applies in the next window | drop them, as a trigger |
| given held switches of two switchers, when the window starts, then both apply for one unit | keep one held value in all |
| given a held value, when a newer one of the same switcher passes, then the old one never applies | keep the held value |
| given a held value, when the next frame has no such switcher, then it is forgotten | never prune |
| given a new screen, when a value of the old one is due, then it is not applied | do not clear on open |
| given a frame in flight, when `Switched` arrives, then the next screen after the acknowledgement selects it | apply only when the window has room, and lose it |
| given a queued switch, when the context changes, then it is still there | keep it in the cleared list |

Commits, each green alone: `feat(producer): hold a switch for the scene thread`, then `feat(producer): select the variant the device switched to`.

# What could go stale

Search `Switched` and `T127` in `*.md`, `*.kt`. `contracts/messages.md` lines 18, 105 and 110 (rules 4a and 7b), `design/T051-producer-and-session.md`, `data-model.md` session table, `docs/limitations.md:186`, KDoc of `ProducerLimits.callbacksPerSecond`, which now covers switches. Do not tick T127. `ProducerSessionTest.kt` sends a `Switched` with no open screen and must pass unchanged.

# Out of scope

The consumer, the reader, `LocalSwitcher.kt`'s public shape, `core/`, new events.

# When stuck

If `select` in a snapshot does not give a new frame, stop and report what the scene said (`hasInvalidations`). Do not add a timer.

# Report

As `common.md` says, on `crew/report-384-session-switched`. Name each rule of `.ai/rules/security.md`.
