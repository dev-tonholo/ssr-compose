Crew role: worker · Dispatched by: engineering-manager · Item: #472, first part (three of six files)

# Goal and why

The project rule says to use coroutines for concurrency. Six producer files still use `java.util.concurrent` or `synchronized`. This part changes the three that no other open work touches, and settles the question of the fourth.

# Base

`main` at `32636dd5`. Your branch: `refactor/472/producer-coroutines`.

# Facts

Paths start at `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/`.

- `Revisions.kt` uses `AtomicLong`. `next()` cannot suspend. Numbers start at 1, rise by one and are never given twice, also when two threads ask at the same time.
- `SnapshotNotifier.kt` uses `synchronized` in `join()` and `leave()`, which guard a count and the write observer. Both are called only from `applyWritesWhileWaiting`, inside `withContext(dispatcher)`, so they may suspend. `leave()` runs in a `finally` after a cancel, so whatever suspends there needs `withContext(NonCancellable)`. The dispatcher has many threads by default (`Dispatchers.Default`). Read the class KDoc: what it promises must stay true.
- `scene/SceneThread.kt` builds one daemon thread named `ssr-compose-scene` with `Executors`. ADR 0021 needs one real thread for all scenes, because Compose UI keeps state for the whole process with no lock. `limitedParallelism(1)` runs one task at a time but can change threads, so it does not fit. `newSingleThreadContext(name)` from kotlinx.coroutines gives one real thread. Check in its source for version 1.11.0 that the thread is a daemon, that it starts only when first used, and which opt-in annotation it needs. The thread's name and the lazy start must not change.
- `scene/SceneLock.kt` uses `synchronized` around plain functions that cannot suspend. ADR 0021 keeps this lock as a guard. Do not change it. In the report, say which callers could suspend, whether a call can nest inside another one, and what each way out would cost: a `Mutex` with `tryLock`, removing the lock because everything runs on the scene thread, or keeping it.
- `LiveScreen.kt`, `measuring/MeasuringEventQueue.kt` and `scene/StaleReadTracker.kt` are changed by other open branches. Do not touch them or their tests, nor `SceneThreadTest.kt`.

# Tests

The existing tests are `SnapshotNotifierTest`, `LiveScreenWakeTest`, `LiveScreenTest` and `SceneThreadTest`. What they check does not change. Add a test only where a promise has none today:

1. `Revisions`: many coroutines on several threads ask for numbers, and each number from 1 to N comes out once. Break: read the value and write it back in two steps.
2. `SnapshotNotifier`: many screens join and leave at the same time on several threads. At the end no write observer is registered, and there was never more than one. Break: remove the mutual exclusion. Run the test 200 times in a loop once and report how often the break makes it fail.
3. `SnapshotNotifier`: a screen that is cancelled while another one holds the lock still leaves, and the observer goes away. Break: remove `NonCancellable`.

# Speed

The issue asks for a comparison with 100 live screens. `git grep -n "100" -- producer/src/test` shows the existing test with 100 idle screens. Measure the time for a state write to reach all of 100 live screens, before and after, at least 5 runs each on a warm JVM, with throwaway code that you do not commit. Give the numbers in the report. A change under 10 percent on this machine is noise.

# Commits

One per file: `refactor(producer): number revisions with a state flow`, `refactor(producer): guard the write observer with a mutex`, `refactor(producer): start the scene thread with coroutines`. Change the words if the code ends up different.

# Commands

- `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest` on each commit
- the full check of the common rules on the last one

# What could go stale

`git grep -n "Executors\|AtomicLong\|synchronized" -- docs specs .ai producer`: list every sentence that is no longer true, and fix the ones about the three files.

# Out of scope

The other three files, `compiler-plugin`, public API, `tasks.md`.
