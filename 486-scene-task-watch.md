Crew role: worker · Dispatched by: engineering-manager · Item: #486 (report a screen that holds the scene thread too long, second design)

# Goal and why

All screens of a server process run on one thread. One screen that blocks it, for example with `Thread.sleep` in its composition, freezes every other screen, and today nobody tells the server developer. After this change the producer emits `ProducerEvent.SceneThreadHeld` while the screen still holds the thread. It only reports. It cannot take the thread back.

A first delivery worked but cost 14.6 microseconds extra for each task, with a limit of 3. It started and cancelled one coroutine per task. The engineering manager has tried another design and it is ready as code. You finish it: check it, prove it, clean it and write the texts.

# Size

Medium: about 450 changed lines, most of them tests that exist already.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you touch the texts. Follow the coroutine rules in `common.md`.

# Base

- `main` at `fb75ea90`. Your branch: `feat/486/scene-task-watch`, made from that commit.
- Fetch `feat/486/scene-thread-held` (the first delivery) and `crew/486-watch-design` (the new design, one commit on top of it). Never push to either.
- Read the brief of the first delivery, `git show origin/crew/cloud-briefs:486-scene-watchdog.md`, for the background and its table of tests, and its report, `git show origin/crew/report-486-scene-watchdog:cloud-report.md`. Where they differ from this text, this text wins.

# The design

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/SceneTaskWatch.kt` on `crew/486-watch-design`:

- One `SceneTaskWatch` for each session. It holds the task that runs now in a `MutableStateFlow<SceneTask?>`, or null.
- `marksTasksOf(screen)` gives a `ThreadContextElement` for the contexts the screen's coroutines run with. When a coroutine starts to run on the scene thread and no task runs, it writes a new `SceneTask` with its start. When that coroutine gives the thread back, it writes null. A task inside a task changes nothing, and work that the screen moved to another thread changes nothing: the first thread the element runs on is the scene thread.
- `reportLongTasks()` is one coroutine of the session, on the session's dispatcher. It collects the flow. For the task it gets, it waits until that task has had its limit, and reports it if it still runs.
- Why this is cheap: while the collector waits, a new value of the flow wakes nobody. So many short tasks cost two writes each. A screen that rests costs nothing at all. Each task is an object of its own, so the flow never gives the same task twice, and no task is reported twice.
- The limits stay with each producer. Nothing is global.

Measured by the engineering manager with coroutine debug mode on: about 1.4 microseconds extra per task.

# What to do

1. Make two commits on your branch: the first is `8739f083` of the first delivery as it is (`git cherry-pick`), the second holds everything else of both branches with the message `feat(producer): report a screen that holds the scene thread`.
2. Read the new code as a critic. Look for: a task that is reported twice or not at all, a watcher that outlives its session, a race between the end of one task and the start of the next, and a report for a screen that did not hold the thread. Write what you looked at in the report. Improve names and KDoc if you can say why.
3. Prove every row of the table below. For each break: apply it, run the test, note the assertion, undo it with the reverse edit.
4. Measure the cost as the first delivery did: throwaway code, 1,000,000 times `yield()` on the scene dispatcher with and without the element, 5 runs each on a warm JVM, plain `java` without `-ea`. More than 3 microseconds extra is a stop. Give also the time of the first task after 2 seconds of rest, because that one wakes the watcher.
5. Run each of the two tests that go through `Producer.serve` 100 times in a loop and say how often it failed.
6. Write the texts.

# Proof

| Test | Break |
|---|---|
| given a task that passes the limit, when it still runs, then one event names the screen and the time | Report only when the task ends |
| given a task past three times the limit, when it runs, then there is still one event | Report again after each limit |
| given a task under the limit, when it ends, then nothing is reported, also later | Leave out the check that the task still runs |
| given many short tasks that together pass the limit, when they run, then nothing is reported | Keep the start of the first task |
| given a task inside another task, when both pass the limit, then one event is reported | Let an inner task write its own start |
| given a second long task of the same screen, when it passes the limit, then it is reported too | End the watcher after its first report |
| given a short task right before a long one, when the long one passes the limit, then one event is reported | Report from two collectors, or make two tasks equal. Say which break you found that fails it. If none does, take the test out and say so |
| given work of a screen on another thread, when it passes the limit, then nothing is reported | Take out the check of the thread |
| given a limit of zero, when the limits are made, then they are refused | Accept it |
| given a screen whose composition blocks, when the limit passes, then it is reported while it blocks | Leave the element out of `flowOn` |
| given a screen with an effect that blocks, when the limit passes, then it is reported while it blocks | Leave the element out of the scene's context |
| New: given a session that ended, when a task of its screen would pass the limit, then no watcher is left | Do not cancel the watcher. Without it `serve` never returns |

# Texts to change

Write them in the third commit, `docs(spec): describe the report of a held scene thread`.

- `specs/001-consumer-catalog-bridge/contracts/producer-api.md`: line 83 names the limits, line 86 says that a composable must never block, line 229 says that `SceneThreadHeld` is not emitted yet
- `docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md`: only its status line, which says that the watchdog is not built
- `specs/001-consumer-catalog-bridge/design/R20-scenes-and-threads.md` line 24: what is built now, in the same length
- `specs/001-consumer-catalog-bridge/research.md` line 539 and `.ai/skills/system-architecture/SKILL.md` line 46, which say that it is not built. Then run `python3 .ai/scripts/sync-agents.py` if the check asks for it
- `specs/001-consumer-catalog-bridge/tasks.md`: a new task `T153 [US1]` after T152, written like its neighbours, not ticked. Check that T153 is free
- `docs/limitations.md`, if it says something about this

Search for `SceneThreadHeld`, `sceneTaskLimit` and `watchdog` at the end. No text may still say that this is not built.

# Commands

- `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest` on each code commit
- the full check of the common rules on the last one

# Done

Every row of the table was red under its break, the cost is in the report, and the three commits are each green alone.

# Out of scope

Interrupting the thread, `TriggerIgnored` and the other events that are not emitted yet, `SceneLock.kt`, `SnapshotNotifier.kt`.

# When stuck

If the cost is above the limit, stop and give the figures. If a served test fails even once in 100 runs, do not raise a timeout: find out why and report it.

# Report

As `common.md` says, on `crew/report-486-scene-task-watch`.
