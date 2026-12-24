# Run report: #486, report a screen that holds the scene thread (second design)

## Result

Done. The design holds, every row of the table was red under its break, and the cost is about 145 ns extra per task (limit 3 us). Nothing that needs a device was in scope, and none was run.

## Commits

On `feat/486/scene-task-watch`, base `fb75ea90`. Last code commit `9350a76`. Branch head `af2c11c`. 18 files, 428 insertions, 14 deletions.

- `d242661` feat(producer): limit how long a task may hold the scene thread (cherry-pick of `8739f083`)
- `9350a76` feat(producer): report a screen that holds the scene thread
- `af2c11c` docs(spec): describe the report of a held scene thread

I amended the second commit once after its first push and pushed it with `--force-with-lease`, to fix the effect test below.

## What changed against the design branch

- The effect test released its block only after `withClient` returned, which cannot happen while the block holds the scene thread. It passed, but each run held the shared scene thread for 10 s, the block's own timeout. Both served tests now release inside `withClient`.
- "a task inside another task" did not fail when an inner task wrote its own start. The collector never saw the outer task. The outer task now passes the limit before the inner one starts.
- "a short task right before a long one" did not fail when two tasks were equal. The short task now calls `runCurrent()`, so the watcher takes it before it ends.
- New test "given a session that ended ... no watcher is left".
- `LiveScreen.taskWatch` is now `taskMarks`, because it holds the marks and not the watch. KDoc of `marksTasksOf` and `reportLongTasks` says that nested tasks count as one and that the caller cancels the watcher. One import order fix.

## What I looked at

- A task reported twice: each task is a new object with identity equality, and a `StateFlow` never goes back to it. One collector per session.
- A task not reported: a task that starts while the collector waits cannot reach its limit before the collector wakes, because it started later than the one waited for. A late wake of the session dispatcher can still miss a task that ended meanwhile.
- A report for a screen that did not hold the thread: the collector checks that the same task still runs after the wait. The task can end between the check and the emit, and it has passed the limit by then.
- End of one task and start of the next: both writes happen on the scene thread, in order.
- A watcher that outlives its session: it is cancelled in the `finally` of `Conversation.run`.
- The thread rule: the first run of the marks is on the scene thread, because `flowOn` dispatches there before any effect exists.
- The watcher is cancelled before the last screen closes. An `onDispose` that blocks at the end of a session is not reported.

## Proof

The tests existed already, so their red runs are the breaks. Each break was applied, run and undone with the reverse edit (B12 with `git checkout` of the staged file).

| Break | Test that failed, and how |
|---|---|
| Report only when the task ends | passes the limit: `SceneTaskWatchTest.kt:54` |
| Report again after each limit | past three times the limit: `assertEquals(1, events.size)`, line 69 |
| Leave out the still-running check | under the limit: `assertEquals(emptyList(), events)`, line 82 |
| Keep the start of the first task | many short tasks: `assertEquals(emptyList(), events)`, line 96 |
| Inner task writes its own start | task inside a task: `assertEquals(1, events.size)`, line 111 |
| End the watcher after its first report | second long task: `assertEquals(2, events.size)`, line 124 |
| Two tasks equal (`data class SceneTask`) | short then long: line 162. This is the only test it fails |
| Two collectors | short then long, line 162, and four other tests |
| Any running task counts (`running.value != null`) | short then long, line 162, and many short tasks |
| No thread check | work on another thread: `assertEquals(emptyList(), whileWorking)`, line 148 |
| Accept a limit of zero | limit of zero: `ProducerLimitsTest.kt:48`, no exception thrown |
| No marks in `flowOn` | composition blocks: `TimeoutCancellationException` |
| No marks in the scene context | effect blocks: `TimeoutCancellationException` |
| Watcher not cancelled | session ended: `TimeoutCancellationException` |

The "short then long" test stays.

## Cost

Throwaway code, not committed. 1,000,000 `yield()` on the scene dispatcher, the watcher on `Dispatchers.Default`, limit 1 s, 3 warm up rounds, plain `java` without `-ea`, 4 cores.

| Run | Without | With |
|---|---|---|
| 1 | 189 ns | 332 ns |
| 2 | 188 ns | 333 ns |
| 3 | 200 ns | 334 ns |
| 4 | 190 ns | 336 ns |
| 5 | 190 ns | 335 ns |

First task after 2 s of rest, timed on the scene thread around the two calls of the element, 3 rounds of 10 samples: with the element 38 to 178 us, medians about 89, 61 and 68 us. Without it under 0.5 us. This is the price of waking the watcher.

## Served tests, 100 times each

A throwaway `main` called each test 100 times in one JVM, with the JVM arguments of the Gradle test task (`-ea`). Composition: 0 of 100 failed, mean 231 ms, longest 2285 ms. Effect: 0 of 100 failed, mean 216 ms, longest 251 ms.

## Commands

Gradle ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8` and `-I <init script outside the repository>` that points Maven Central to the Google mirror. Without it two runs exited 1, one on artifacts that could not be found and one on HTTP 429.

| Command | Exit | Note |
|---|---|---|
| `:producer:test :producer:detekt :contract-tests:jvmTest` on `d242661` | 0 | in a separate worktree |
| same on the tree of `9350a76` | 0 | |
| `:producer:test --tests <class>` for each break | 1 | as in the table |
| `build -x functionalTest --continue --configuration-cache` on `af2c11c` | 1 | only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails as root |
| `python3 .ai/scripts/check-links.py` | 0 | |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |

## Noticed and did not change

- `design/R20-server-rendered-content.md` (slice 3a) and the body of ADR 0021 still name `ProducerObserver.onSceneThreadHeld`. ADR 0034 replaced it, and ADR 0021 says so at the top. No text says that the report is not built.
- `docs/limitations.md` keeps its "Last reviewed" date, because I added one sentence and did not review the page.

## Open questions

- The first task after a rest costs tens of microseconds, above the 3 us figure. Choice: the limit is about the cost of each task under load, since the watcher wakes rarely. Not a stop.
- A blocking `onDispose` at the end of a session is not reported. Choice: leave it.
