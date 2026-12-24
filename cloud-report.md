# Run report: #486, report a screen that holds the scene thread

## Result

Stopped, not done. The report works, but it costs about 14.6 µs extra per task. The brief's limit is 3 µs. Do not merge the branch as it is.

## Commits

On `feat/486/scene-thread-held`, base `fb75ea90`. Last code commit `89552df04a7e788f5170b60399a790be7b735e05`. 11 files, 372 insertions, 6 deletions.

- `feat(producer): limit how long a task may hold the scene thread`
- `feat(producer): report a screen that holds the scene thread` (kept so the work is not lost; it carries the cost problem)

## Cost

Throwaway code, not committed: `repeat(1_000_000) { yield() }` inside `withContext(sceneDispatcher + element)`, with the waiting scope on `Dispatchers.Default`, 3 warm up rounds, then 5 runs. Run with plain `java` (OpenJDK 25.0.5.1, 4 cores), no `-ea`, so coroutine debug mode was off. Nanoseconds per task:

| Run | No element | Element, limit 1 s | Element, infinite limit |
|---|---|---|---|
| 1 | 177 | 15289 | 7921 |
| 2 | 182 | 14996 | 9041 |
| 3 | 173 | 15759 | 8059 |
| 4 | 185 | 14903 | 8478 |
| 5 | 176 | 14961 | 7792 |

With `-ea` (debug mode on, as in Gradle tests) the figures were about 820 without and 11400 to 13400 with.

With an infinite limit no timer is scheduled, so starting and cancelling one coroutine per task costs about 8 µs here, and the timer about 7 µs more. My guess, not verified, is that each cancel dispatches the coroutine to `Dispatchers.Default` and wakes a thread. If so, the cost comes from the design in the brief (one coroutine per task) and tuning the element will not remove it.

## Open questions

### Which design replaces one coroutine per task

My choice: stop and leave this to you. A proposal, neither written nor measured: one watcher per producer. All scenes share one thread, so at most one outermost task runs at a time. Each task only writes its screen and start mark to a volatile field and clears it at the end. One coroutine on the session side, started when a task begins and none is running, sleeps until the deadline of the current task, and ends after a whole limit with no task. An idle process then costs nothing, and limits stay per producer. It needs care where the watcher ends while a new task starts.

### Work a screen moves to another thread

The brief says everything of one screen runs on the scene thread. That is not true for `withContext(Dispatchers.IO)`, which the docs recommend: the child inherits the element. A plain counter would then be touched by two threads, and IO work would be reported. Choice taken: the element takes the first thread it runs on for the scene thread and ignores the others. It has its own test. Any new design needs the same rule.

### Test fixtures

`screenEnvironment()` gives the session a virtual clock while scenes run on the real scene thread. While a test waits for a render, virtual time jumps past 1 s, and 15 existing tests failed with unexpected `SceneThreadHeld` events. Choice taken: the default limits of `screenProducer` and `createProducer` in `SessionScreenFixtures.kt`, and one explicit limit in `ProducerSessionScreenTest.kt`, are now `Duration.INFINITE`. No production switch was added.

### One more text says it is not built

The brief's list misses `specs/001-consumer-catalog-bridge/research.md` line 539 and `.ai/skills/system-architecture/SKILL.md` line 46. Add both to the text changes.

## Commands

Gradle ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8`, `--configuration-cache` and `-I <init script outside the repository>` that points Maven Central to the Google mirror. The first run without it exited 1: `kotlin-build-tools-*` jars 2.4.21 could not be found on Maven Central.

| Command | Exit | Note |
|---|---|---|
| `:producer:test --tests '*ProducerLimitsTest'` | 1 | red, limit without its check |
| `:producer:test :producer:detekt :contract-tests:jvmTest` on commit 1 | 0 | |
| `:producer:test --tests '*SceneTaskWatchTest'` | 1 | red, element that does nothing |
| same, element without the thread check | 1 | red, only the IO test |
| `... --tests '*SceneTaskWatchTest' --tests '*ProducerSessionSceneThreadTest'` | 1 | red, nothing wired |
| `:producer:test :producer:detekt :contract-tests:jvmTest --continue`, wired | 1 | fixture clock, see above |
| same, fixtures fixed, the tree of commit 2 | 0 | |
| `python3 .ai/scripts/check-links.py` | 0 | |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |

## Red output

- `given a limit of zero, ...`: `AssertionFailedError at ProducerLimitsTest.kt:48`.
- Element that does nothing: `AssertionFailedError` at `SceneTaskWatchTest.kt` lines 38 (one event, names screen and time), 57 (past three times the limit), 96 (task inside a task), 110 (second long task).
- No thread check: `given work of a screen on another thread, ...`: `AssertionFailedError at SceneTaskWatchTest.kt:123`.
- Nothing wired: both served tests, composition and effect, `TimeoutCancellationException`.

Both served tests passed once wired, so the composition and an effect both carry the element.

## Skipped, because of the stop

- The break of each test from the brief's table. "Under the limit" and "many short tasks" were never seen red, so nothing yet shows they can fail.
- The 100 runs of each served test.
- The full check `./gradlew build -x functionalTest`.
- All text changes, including `T153`. The docs still say the report is not built.
- Anything that needs a device: none did.
