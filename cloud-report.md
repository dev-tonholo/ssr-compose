# Run report: #472, first part

## Result

The three producer files use coroutines. The work branch is `refactor/472/producer-coroutines`, from `32636dd5`. Its last code commit is `776b400`.

- `044de27` `refactor(producer): number revisions with a state flow`
- `2a0613d` `refactor(producer): guard the write observer with a mutex`
- `776b400` `refactor(producer): start the scene thread with coroutines`

The full check fails only on the allowed `LayoutlibRuntimeUnpackTest` case. There is one flaky contract test that also fails on the base, see below.

One process slip: `044de27` was committed and pushed before its checks had passed. My wrapper script returned 0 when Gradle failed. The failure was the flaky test. The same commit then passed the three tasks 4 times out of 4. The script was fixed before the next commit.

## What changed

- `Revisions` keeps a `MutableStateFlow` and numbers with `updateAndGet`.
- `SnapshotNotifier` guards `join()` and `leave()` with a `Mutex`. `leave()` runs in `withContext(NonCancellable)`. The `Mutex` is a new constructor parameter with a default, so that a test can hold the lock. No fake could hold it while a joined screen leaves, because only the first join and the last leave call the fakes.
- `sceneDispatcher` is `newSingleThreadContext(name = SCENE_THREAD_NAME)`, still lazy.
- New tests: `RevisionsTest`, two tests in `SnapshotNotifierTest`, and the fake `FakeConcurrentObserverRegistry`.

## newSingleThreadContext in 1.11.0

I read `jvmMain/ThreadPoolDispatcher.kt` and `jvmMain/Executors.kt` from the 1.11.0 sources jar.

- It builds `Executors.newScheduledThreadPool(1)` with a factory that sets `isDaemon = true`. The thread name is the given name.
- The pool starts its thread on the first task, so the lazy start is as before. A throwaway test saw `daemon=true` on the branch.
- It needs `@OptIn` for `ExperimentalCoroutinesApi` and `DelicateCoroutinesApi`.
- One difference from before: the pool is a `ScheduledExecutorService`, so `delay` and timeouts of coroutines on this dispatcher are now timed on the scene thread itself. Before, a separate default executor timed them. This includes the 16 ms frame pause. A blocked scene thread could not resume those coroutines before either.

## Commands

Every shell that started Gradle had `LANG` and `LC_ALL` set to `C.UTF-8`. All Gradle commands used `--configuration-cache`.

| Command | On | Exit |
| --- | --- | --- |
| `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest` | base `32636dd5` | 0 |
| the same | `044de27` before commit, twice (the second with `--rerun-tasks`) | 1, flaky test |
| the same with `--continue --rerun-tasks` | `044de27` | 1, flaky test |
| the same with `--continue --rerun-tasks`, 4 times | `044de27` | 0 each |
| the same with `--continue --rerun-tasks`, 4 times | base | 0 each |
| the same with `--continue` | `2a0613d` | 0 |
| the same with `--continue` | `776b400` | 0 |
| `./gradlew build -x functionalTest --continue` | `776b400` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `python3 .ai/scripts/check-links.py` | `776b400` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `776b400` | 0 |

## The flaky contract test

`ConfirmedShowContractTest`, "given a home tick with unchanged size", fails at line 37: the last expected `AppliedReceived` is not recorded yet. It also fails on the untouched base.

- `:contract-tests:jvmTest --rerun` alone, 10 times: 0 failures on the base and 0 with the `Revisions` change.
- The same with 8 busy loops running, 15 times: 1 failure on the base and 2 with the change.

My guess is that the assert after `runCurrent()` does not wait for work on the real scene thread. I did not check that.

## Red output

The work is a refactor, so the `Revisions` test and the many-screens test pass on the old code. Their red output comes from the breaks. The cancel test was red first, as a compile error: `SnapshotNotifierTest.kt:107:17 No parameter with name 'mutex' found.` Each break was undone by putting back the saved good file.

`Revisions`, `next()` changed to read the value and write it back in two steps:

- `RevisionsTest` failed with `AssertionFailedError` on `assertEquals(expected = expected, actual = numbers.sorted())`.

`SnapshotNotifier`, `mutex.withLock` replaced by `run`:

- The many-screens test failed with `assertEquals(expected = NO_OBSERVER, actual = registry.active)`, expected 0 but was 4.
- 200 loops in one JVM failed 192, 193 and 195 times in three runs. Unbroken, 0 of 200 failed.
- The fake calls `Thread.yield()` inside `register` to widen the race. The rate depends on that and on this 4 core machine.

`SnapshotNotifier`, `withContext(NonCancellable)` in `leave()` replaced by `run`:

- The cancel test failed with expected 1 but was 0 on `registry.disposed`.
- The many-screens test also failed, expected 0 but was 1 on `registry.active`.

## Speed

A throwaway test, not committed, opened 100 live screens on the scene thread with the shared notifier and the fake text layout. All read one state. It timed one write until all 100 screens had emitted the new text. Each run was a new test JVM, with 200 warm-up writes and then 100 timed writes. The numbers are the median of each run, in microseconds.

With a 50 ms rest before each write, base and branch taking turns:

| Run | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | Median |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Base | 5970 | 7388 | 5440 | 5950 | 6422 | 5333 | 5760 | 6991 | 5960 |
| Branch | 5748 | 7135 | 6085 | 6500 | 6195 | 5503 | 6470 | 5936 | 6140 |

The difference is 3 percent, which is noise here. An earlier pair of sets, not taking turns, gave 5.42 ms before and 5.93 ms after (9 percent). That is why I measured again.

With writes back to back, 7 runs each: 16152 to 16239 before and 16160 to 16277 after. That measures the 16 ms frame pause.

## SceneLock, not changed

Production code takes the lock only in `ScreenScene`: create, `setContent`, `read`, `render` and `close`. All are reached from `LiveScreen.host`.

Which callers could suspend:

- `setContent` and `render` are plain functions called from suspend code, so they could become suspend.
- Create is a property initializer. It would need a suspend factory.
- `close` comes from `use` on an `AutoCloseable`, which cannot suspend. It would need `try` and `finally` with `NonCancellable`.
- `read` is called inside the `observeReads` block of `WatchedReads`, which cannot suspend. The lock would have to be taken outside it.
- Test helpers in five files also call `withSceneLock`, several from plain functions.

Can a call nest:

- In production, the five blocks do not call each other. The scene thread dispatcher always queues, so a wake inside a block does not run another screen inline. A test dispatcher that resumes inline, such as `Dispatchers.Unconfined`, could nest. I reasoned this from the code and did not run it.
- In tests, it does nest: `placedTexts()` in `SceneHostConformanceTest` holds the lock and calls `textNodes()`, which takes it again. This works today because `synchronized` is reentrant.

What each way out costs:

- A `Mutex` with `tryLock` stays non-suspending, but it cannot wait. A second caller must fail or spin. ADR 0021 says a scene driven from the wrong dispatcher is still safe, and this would turn that into an error. It is not reentrant, so the nested test helper must change. A `Mutex` with `lock()` waits, but needs all the suspend changes above.
- Removing the lock costs no code in production but leaves safety to every caller using the scene thread. Tests that open scenes from other threads would need to move to it. ADR 0021 must change.
- Keeping it costs nothing and leaves one `synchronized` against the rule. On the scene thread it is never contended. I would keep it and record it as the exception.

## Texts that could go stale

`git grep -n "Executors\|AtomicLong\|synchronized" -- docs specs .ai producer` finds no sentence that is now false. The remaining hits are `LiveScreen.kt`, `MeasuringEventQueue.kt`, `SceneLock.kt`, two test files (`MemorySessions.kt`, `SceneEnvironmentTest.kt`), and probe P15 in `research.md`, which describes what was tried at the time.

## Skipped

Device and emulator checks: there are none on this machine.

## Noticed and not changed

- The flaky contract test above.
- `LiveScreen.kt`, `MeasuringEventQueue.kt` and `StaleReadTracker.kt` were out of bounds, as the brief says.

## Open questions

- Should `SceneLock` stay as a recorded exception to the coroutines rule? I left it as it is.
- Is the `mutex` constructor parameter acceptable as a test seam? I added it, since the cancel test cannot be written without it.
- Should the flaky contract test get its own issue? I wrote none.
