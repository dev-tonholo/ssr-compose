Crew role: worker · Dispatched by: engineering-manager · Item: #486 (report a screen that holds the scene thread too long)

# Goal and why

All screens of a server process run on one thread. One screen that blocks it, for example with `Thread.sleep` in its composition, freezes every other screen, and today nobody tells the server developer. After this change the producer emits `ProducerEvent.SceneThreadHeld` while the screen still holds the thread. It only reports. It cannot take the thread back.

# Size

Medium: one new internal class, one new limit, one place that uses them. It touches concurrency, so the proof matters more than the code. About 400 changed lines, never more than 800.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code. Follow the coroutine rules in `common.md`.

# Base

`main`. Your prompt names the exact commit. Your branch: `feat/486/scene-thread-held`.

# Facts and decisions

`<producer>` is `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`.

- The plan is accepted by the owner: `docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md`, `specs/001-consumer-catalog-bridge/design/R20-scenes-and-threads.md` (line 24) and `design/R20-server-rendered-content.md` (slice 3a, invariant 14, point 21 of the checklist). ADR 0034 later replaced the observer with events, so `onSceneThreadHeld` is now `ProducerEvent.SceneThreadHeld(screen, heldFor)`. That class exists in `<producer>/ProducerEvent.kt` and nothing emits it.
- New public API: `ProducerLimits.sceneTaskLimit: Duration`, 1 second by default, the last parameter of the constructor, so that no caller breaks. It must be above zero, checked and worded like the other limits in `<producer>/ProducerLimits.kt`.
- A task is one stretch of time in which a screen's coroutine holds the scene thread, from the moment it is resumed to the moment it gives the thread back.
- How to see a task start and end: a `ThreadContextElement` from kotlinx.coroutines 1.11.0, one per open screen, in the context the screen runs with. Its `updateThreadContext` is called when a coroutine with it starts to run on a thread, and `restoreThreadContext` when it stops. Do not wrap the dispatcher: a wrapper hides that the scene dispatcher is also a `Delay`, and then `delay` in a screen under test uses the real clock.
- The two places that need the element are in `<producer>/internal/LiveScreen.kt`: the `flowOn(dispatcher)` of `frames`, and the `coroutineContext` given to `ScreenScene` for its effects. `<producer>/internal/session/ScreenOpening.kt` makes each `LiveScreen` and knows the screen's name, the session's scope and, through `ProducerSession`, the limits and the events. Pass what is needed through the constructors, with a default that watches nothing, so that tests of `LiveScreen` do not change.
- Calls nest: Compose runs queued effects inside a render, so `updateThreadContext` can be called again before the first `restoreThreadContext`. Only the outermost one counts, or one hold gives two events. An effect of a screen can also switch to another dispatcher, for example `withContext(Dispatchers.IO)`, and the element goes with it, since it is part of the context. That work does not hold the scene thread, and it can run at the same time as the screen. So the element looks at the dispatcher of the context it is given (`context[ContinuationInterceptor]`) and does nothing when that is not the scene dispatcher. What is left runs on the scene thread, one thing at a time, so a plain counter in the element is enough.
- The time limit: when the outermost task starts, start one coroutine in the session's scope, on the session's dispatcher and never on the scene thread, that waits `sceneTaskLimit` with `delay` and then emits the event. When the task ends first, cancel it. `CoroutineStart.UNDISPATCHED` avoids a thread switch for each task. The event is emitted at most once for a task. `heldFor` is the time since the task started, from an injected `TimeSource`, as `ProducerEnvironment.measuringClock` is.
- Emit without suspending. `MutableSharedFlow` with 64 places and `DROP_OLDEST` never refuses. See how the other events are emitted in `<producer>/internal/session/`.
- A session that ends or is cancelled while the thread is held cancels its waiting coroutine too. That is fine.
- With 10,000 open sessions an idle screen must cost nothing: no polling, no coroutine per open screen.
- Producers can have different limits in one process, so nothing here is a global.

# Files to change

New `<producer>/internal/scene/` file for the element, `<producer>/ProducerLimits.kt`, `<producer>/internal/LiveScreen.kt`, `<producer>/internal/session/ScreenOpening.kt` and what passes the values to it, `<producer>/ProducerEvent.kt` (only its KDoc: the task may still hold the thread). Tests next to what they test, and `ProducerLimitsTest.kt`.

# Proof

A test can hold the thread without a real clock: the body of `runTest` is itself a task, so inside `withContext(<the element>) { ... }` a call of `advanceTimeBy` lets time pass while the task runs, and the waiting coroutine in `backgroundScope` fires. Use `testScheduler.timeSource` for the clock. Never use a real `Thread.sleep` or a latch with a real timeout, except in the last test below.

| Test | Break |
|---|---|
| given a task that passes the limit, when it still runs, then one event names the screen and the time | Report only when the task ends |
| given a task past three times the limit, when it runs, then there is still one event | Report again after each limit |
| given a task under the limit, when it ends, then nothing is reported, also later | Do not cancel the wait |
| given many short tasks that together pass the limit, when they run, then nothing is reported | Count the time since the first one |
| given a task inside another task, when both pass the limit, then one event is reported | Take the counter out |
| given a second long task of the same screen, when it passes the limit, then it is reported too | Report once for each screen |
| given an effect that works on another dispatcher for longer than the limit, when it runs, then nothing is reported | Do not look at the dispatcher |
| given such work next to a long task of the same screen, when the task passes the limit, then one event is reported | The same |
| given a limit of zero, when the limits are made, then they are refused | Accept it |
| given a served screen whose composition blocks, when the limit passes, then the producer's `events` has `SceneThreadHeld` with its name, while the screen still blocks | Leave the element out of `flowOn` |
| given a served screen with an effect that blocks, when the limit passes, then the same event comes | Leave the element out of the scene's context |

The last two go through `Producer.serve` with the fixtures in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/`. They may block the real scene thread for a short time with a small limit. Release it in a `finally`, because the thread is shared by all tests of the process. Run each of these two 100 times in a loop once and say how often it failed.

Cost: with throwaway code that you do not commit, resume a coroutine 1,000,000 times on the scene dispatcher with and without the element, 5 runs each on a warm JVM, and give nanoseconds per task in the report. More than 3 microseconds extra per task is a problem: stop there and report it.

# Texts to change

- `specs/001-consumer-catalog-bridge/contracts/producer-api.md`: line 83 names the limits, line 86 says that a composable must never block, line 229 says that `SceneThreadHeld` is not emitted yet
- `docs/adr/0021-...md`: only its status line, which says that the watchdog is not built
- `design/R20-scenes-and-threads.md` line 24: what is built now, in the same length
- `tasks.md`: a new task `T153 [US1]` after T152, written like its neighbours, not ticked, because the merge ticks it. Check that T153 is free
- `docs/limitations.md`, if it says something about this

# Commits

`feat(producer): limit how long a task may hold the scene thread`, `feat(producer): report a screen that holds the scene thread`, `docs(spec): describe the report of a held scene thread`. More if that reads better. Each one green alone.

# Commands

- `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest` on each code commit
- the full check of the common rules on the last one

# Done

Every row of the table was red under its break, the numbers of the cost are in the report, and no text says that this is not built.

# Out of scope

Interrupting the thread, `TriggerIgnored` and the other events that are not emitted yet, `SceneLock.kt`, `SnapshotNotifier.kt`.

# When stuck

If effects of a screen reach the scene thread without the element (print the context once to see it), report which path and what it would take. If the two served tests fail even once in 100 runs, do not raise a timeout: find out why and report it.
