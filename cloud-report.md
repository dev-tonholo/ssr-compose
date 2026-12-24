PASS

# Review of 486-scene-task-watch

Head `af2c11c4`, base `fb75ea90`. No critical, major or medium finding. Four minor findings, none of which blocks.

## Findings

1. Minor. `specs/001-consumer-catalog-bridge/contracts/producer-api.md:86`. A period is missing between two new sentences: "with the screen and time held It emits it once per task". Fix: add the period.

2. Minor. `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/SceneTaskWatch.kt:41`. No test checks the value of `heldFor`. Proof: with `heldFor = limit` all 812 producer tests pass. In virtual time the watcher is never late, so the two are always equal. A caller would then read the limit and not the time held. Suggested fix: start `reportLongTasks()` inside a marked task that has already run for twice the limit, and expect `heldFor` to be twice the limit (not run).

3. Minor. `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ProducerSessionSceneThreadTest.kt:80`. The test "given a session that ended ... no watcher is left" does not do what its name says: no task of its screen ever passes a limit. Its assertion, `client.isServed`, is always true once `closeAndJoin()` has returned. It does fail without `watching.cancel()`, but through the timeout in `closeAndJoin()`, and so do three tests of `ProducerSessionScreenTest` that were there before (run: 4 failures in the two classes). Suggested fix: remove it and `ScreenClient.isServed`.

4. Minor. `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt:101`. The watcher is cancelled before the last screen closes, so an `onDispose` that blocks when a session ends is not reported. Proof: a served screen with `onDispose { Thread.sleep(1500) }`, limit 200 ms, connection closed: no event. The same screen replaced by another screen is reported. The worker's report names this, and the first brief accepted that a session which ends cancels its watcher. `producer-api.md:86` and `docs/limitations.md:226` do not say it. Suggested fix: one sentence in the contract, or cancel the watcher when the screen's job has completed.

## The points to look at first

1. `running` did not stay set. Probed on a real single thread: a task that throws, is cancelled while suspended, before dispatch and from inside, an undispatched start on and off the scene thread, `withContext` with the same dispatcher and with `Unconfined` (also throwing), nested `runBlocking` with and without the marks, `coroutineScope` with `async`, a channel, `flowOn`, a timeout. After each, `running` was null. 3000 random trees of these, a third of them cancelled: 0 left set.
2. The first run of the marks is the composition, which `flowOn` dispatches to the scene thread before any effect or `rememberCoroutineScope` exists. Served probes: a block after `withContext(Dispatchers.IO)`, after `rememberCoroutineScope().launch(Dispatchers.IO)`, inside `withFrameNanos`, after `snapshotFlow`, and in `onDispose` on a screen switch were each reported once. Work only on IO and a resting screen with 30 short delays gave no report.
3. A report is sent only if the same task still runs after at least the limit was waited, so it did hold the thread that long. A task can end between the check and the emit. That report is still right. A task that passes the limit and ends before the watcher wakes is not reported; the contract says "usually while the task still holds the thread".
4. With a composition that blocked, an end by cancel, by close and by an exception from `incoming` each reported one event and let `serve` complete (with the exception for the last). The watcher is a child of the conversation's scope, so `serve` cannot complete while it lives.
5. Cost, own figures, throwaway code, 1,000,000 `yield()` on the scene dispatcher, watcher on `Dispatchers.Default`, limit 1 s, 3 warm up rounds, plain `java` without `-ea`, 4 cores.

| Run | Without | With |
|---|---|---|
| 1 | 164 ns | 296 ns |
| 2 | 160 ns | 283 ns |
| 3 | 157 ns | 282 ns |
| 4 | 160 ns | 280 ns |
| 5 | 155 ns | 311 ns |

About 0.13 us extra per task, under the limit of 3 us. With `-ea` (coroutine debug mode): without 709 to 956 ns, with 870 to 956 ns. First task after 2 s of rest, timed around the two calls of the element, 3 rounds of 10: medians 170, 186 and 130 us, range 103 to 652 us. That is higher than the worker's figures (about 60 to 90 us). It happens at most about once per limit for each session.

6. Two sessions, the second screen requested while the first one blocked for 500 ms: one report for `home` and then one for `details`, each at about 200 ms (the limit), none for the wait in the queue.
7. No text still says that this is not built. The design files of slice 3a and T051 still name `onSceneThreadHeld`; ADR 0034 replaced it and they make no claim about what is built. Apart from findings 1 and 4, the new sentences match the code.

## The checks of the brief

Scope. Every line of the item brief is done, and nothing outside it changed. `LiveScreen.taskMarks`, the fixture default and the change in `ProducerSessionScreenTest` are needed by the change. T153 is free and not ticked.

Callers and readers. Followed `LiveScreen.frames`, `ScreenOpening.open`, `OpenedScreen.close` and `cancel`, `Conversation.run` and the `unheldVersion` path. Triggers run no server code yet, so no user callback reaches the scene thread outside a screen's context. Only finding 4.

Suspected faults. Each was probed as listed above. Probes are not committed.

Tests broken. `:producer:test` for each break, in a throwaway worktree, undone with `git checkout` of the file:

| Break | Failed |
|---|---|
| report only at the end | 6, among them the composition test |
| report again after each limit | 5 |
| no check that the task still runs | 3 |
| any running task counts | 2 |
| keep the start of the first task | many short tasks |
| an inner task writes its own start | task inside a task, composition |
| the watcher ends after its first report | 3 |
| two collectors | 5 |
| two tasks of one screen are equal | 3 |
| `delay(limit)` in place of the remaining time | short task before a long one |
| no thread check | work on another thread |
| no marks in `flowOn` | composition blocks |
| no marks in the scene context | effect blocks |
| accept a limit of zero | `ProducerLimitsTest.kt:48` |
| no `watching.cancel()` | finding 3 |
| `heldFor = limit` | none, finding 2 |

Each commit. `:producer:test :producer:detekt :contract-tests:jvmTest` on `d242661` and on `9350a76`: exit 0 each. `af2c11c` changes only texts and is covered by the full check.

Rules. No `!!`, wildcard import, new comment or `java.util.concurrent` in production code. Three commits, one line each, no body or trailer.

Documents. Searched `specs/`, `docs/`, `.ai/` and `samples/` for `SceneThreadHeld`, `sceneTaskLimit`, `watchdog` and "not emitted". See point 7.

## Commands

Gradle ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8` and `-I` an init script outside the repository that points Maven Central to the Google mirror.

| Command | Exit | Note |
|---|---|---|
| `build -x functionalTest --continue --configuration-cache` on `af2c11c4` | 1 | only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails as root |
| the three targets on `d242661`, `9350a76` | 0, 0 | |
| `python3 .ai/scripts/check-links.py` | 0 | |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |

Served tests, 100 times each in one JVM with `-ea`: composition 0 of 100 failed (mean 243 ms, longest 3273 ms), effect 0 of 100 failed (mean 216 ms, longest 234 ms).

Skipped: nothing that needs a device was in scope.
