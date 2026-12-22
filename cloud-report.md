PASS

# Review: #472 first part, `32636dd5..776b400a`

No critical, major or medium finding. Two minor findings and one nit, none of them blocks.

## Findings

### Minor: no test cancels a screen while it waits in `join()`

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/SnapshotNotifier.kt:40`

The code is right. `join()` can now suspend, and it is right only because it stays outside the `try`. No committed test holds that on purpose. Case: move `join()` inside the `try`. A screen cancelled while it waits for the lock then calls `leave()`, lowers the count for another screen and disposes its write observer.

Proof: with that change, only the many-screens test failed, in 79 of 200 runs. A probe that holds the lock failed every time: `expected: <0> but was: <1>` on `registry.disposed`.

Suggested test for `SnapshotNotifierTest`, which passes on the head and fails with the change above:

```kotlin
@Test
fun `given the lock is held, when a joining screen is cancelled, then the observer stays for the others`() =
    runTest {
        // Arrange
        val registry = FakeObserverRegistry<(Any) -> Unit>()
        val mutex = Mutex()
        val notifier = SnapshotNotifier(
            dispatcher = StandardTestDispatcher(scheduler = testScheduler),
            registerWriteObserver = registry.register,
            mutex = mutex,
        )
        val staying = waitingScreen(notifier)
        mutex.lock()
        val joining = waitingScreen(notifier)

        // Act
        joining.cancel()
        runCurrent()
        mutex.unlock()
        runCurrent()

        // Assert
        assertEquals(expected = NO_OBSERVER, actual = registry.disposed)
        staying.cancelAndJoin()
    }
```

### Minor: the worker's report is wrong about who times delays

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/SceneThread.kt:16`

The report says that delays and timeouts on the scene dispatcher are now timed on the scene thread. They are not. In 1.11.0, `newFixedThreadPoolContext` wraps its pool in `Executors.unconfigurableExecutorService`. The wrapper is not a `ScheduledExecutorService`, so `ExecutorCoroutineDispatcherImpl` still uses the default executor, as before.

Proof, on base and head:

- At runtime the executor is a `DelegatedExecutorService`, and `executor instanceof ScheduledExecutorService` is false.
- A `withTimeout(100)` on the scene dispatcher, with the thread blocked for 600 ms, cancelled a child on another dispatcher after 102 ms on the head and 135 ms on the base.
- A loop on the scene thread that checks `isActive` under `withTimeout(100)` ended after 101 ms on both.

No code change is needed. Do not copy that paragraph into a pull request text.

### Nit: a plain `Runnable` that throws on the scene thread is now silent

`SceneThread.kt:16`

The pool under the wrapper is a `ScheduledThreadPoolExecutor`. It keeps the error of a task in a future that nobody reads. Probe: `sceneDispatcher.dispatch(EmptyCoroutineContext, Runnable { error("raw") })`. On the base the uncaught exception handler got the error and the pool replaced the thread. On the head the handler got nothing and the thread stayed. Coroutines handle their own errors, so I know of no path in the producer that reaches this. Keeping the same thread suits ADR 0021. No change suggested.

## The six points

1. `join()` and cancel: no fault. The count cannot go below zero. A cancel before the dispatch runs nothing. A free lock is taken with no cancel check, so the screen joins, then leaves from `receive()`. A cancel while suspended in `lock()` throws with nothing counted. A cancel after the lock is granted but before the resume releases the lock and counts nothing. One probe per case, all passed. There is no suspension point between `join()` and the `try`.
2. Order in `leave()`: same order as before, and no suspension point between `trySend` and the decrement. The woken screen never takes the lock, and could already run on another thread during the old `synchronized` block. The KDoc promises still hold. The wake can now come later, after a wait for the lock. A probe with one staying screen, 16 loops of screens joining and leaving and the real `Snapshot` got all of 20,000 writes.
3. `newSingleThreadContext`: see the second finding. Nothing changes for `withTimeout` or for the 16 ms frame pause, so no test or promise is affected.
4. Scene thread: one daemon thread. No thread exists after the first access to `sceneDispatcher`, and one exists after the first task. The property is typed `CoroutineDispatcher`, and `git grep sceneDispatcher` shows no cast and no close.
5. Speed, 100 live screens, one write until all show it. 12 fresh JVMs each, taking turns and swapping who goes first, 40 ms rest, 200 warm-up and 200 timed writes, median per JVM:

   | | base | head |
   | --- | --- | --- |
   | write, median of 12 (us) | 5919 | 6233 |
   | write, lowest and highest (us) | 5374, 6836 | 5663, 7326 |
   | write p90, median of 12 (us) | 7204 | 7469 |
   | open 100 screens (ms) | 1283 | 1245 |
   | close 100 screens (ms) | 59 | 68 |

   The head is 5 percent slower on the write, and slower in 8 of 12 pairs. That is under the 10 percent that the item calls noise. Close is about 9 ms longer. Cancelling 10,000 screens that only wait on the notifier took about 55 to 100 ms on the base and 105 to 140 ms on the head, after two warm-up rounds, in one JVM each.
6. Many-screens test: reliable when the code is right. It passed in 100 fresh JVMs (with `RevisionsTest` and the other notifier tests), 500 times on one CPU and 500 times on two. `Thread.yield()` only widens the race, so it changes how often a break is caught, not whether good code passes. Without the mutex it failed 196 of 200 times on 4 CPUs and 157 of 200 on one.

## Breaks

Each was made in the head, run 200 times in one JVM, and undone.

| Break | Result |
| --- | --- |
| `next()` reads and writes in two steps | `RevisionsTest` failed 200 of 200, on `numbers.sorted()` |
| `mutex.withLock` replaced by `run` | many-screens failed 196 of 200, `registry.active` expected 0 |
| `withContext(NonCancellable)` replaced by `run` | cancel test failed 200 of 200 on `registry.disposed`, many-screens 121 of 200 |
| `join()` moved inside `try` (mine) | many-screens failed 79 of 200, see the first finding |

## The other checks

- Item brief: done. Three files changed as asked, the three tests exist, nothing out of scope changed. The `mutex` constructor parameter is a small test seam and I see no problem with it. Keeping `SceneLock` follows the brief.
- Each commit: `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest --continue --configuration-cache` exit 0 on `044de27`, `2a0613d` and `776b400`. On the head again with `--rerun` on both test tasks, exit 0.
- Full check on `776b400`: `./gradlew build -x functionalTest --continue --configuration-cache` exit 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (this machine runs as root). `python3 .ai/scripts/check-links.py` exit 0. `python3 .ai/scripts/sync-agents.py --check` exit 0.
- Rules: the three messages are one line with no trailer, author and committer match. No `!!`, wildcard import or new `java.util.concurrent` in the change.
- Documents: `git grep -n "Executors\|AtomicLong\|synchronized\|DefaultExecutor" -- docs specs .ai producer` shows nothing that the change makes false.

## Noticed, not from this change

`LiveScreenReportQueueTest`, "given a held scene thread, when unknown-id reports force compaction", fails with `Unconsumed events found`. When the class ran 100 times in one JVM it failed 29 times on the base and 29 on the head, twice each. It also failed once in a Gradle run of mine. It may deserve its own issue.

## Skipped

Device and emulator checks: there are none on this machine. `ConfirmedShowContractTest` did not fail in my runs, and I did not study it.
