# Scenes and threads

Details of [R20, scenes and threads](../research.md#scenes-and-threads).

Design for the threads of the producer's scenes, written on 2026-11-21 in design mode after T122 part B found that scenes built on several threads at once corrupt Compose UI ([ADR 0021](../../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). The choice among the options below is the owner's; the recommendation is the scene thread with a watchdog.

What Compose UI shares across a process, read in the 1.12.2 sources (P13): the node kind cache `classToKindSetMap` (`NodeKind.kt` line 214), the layer scope, matrix and positional properties in `NodeCoordinator`'s companion object (lines 1649 to 1654) and `reusableGraphicsLayerScope` (`GraphicsLayerModifier.kt` line 825), all with no lock. The scene composes and applies changes in one call of its own recomposer (`FrameRecomposer.skiko.kt` lines 88 and 114), inside `render()`.

| Option | Correct | A composition that blocks | Throughput of one process |
|---|---|---|---|
| Lock, scenes on each session's thread (T122 part B) | Yes, 4 of 4 | Stops every screen, and every `Dispatchers.Default` coroutine of the server (P15) | One thread: 2.3 to 2.5 ms per frame with 12 threads (P17) |
| Lock with a watchdog | Yes | As above, and reported | As above |
| One scene thread, with a watchdog (recommended) | Yes, by confinement | Stops every screen of the process; nothing else waits; reported | One thread: 2.2 to 2.5 ms of CPU per frame, 6.2 to 7.0 ms of CPU and 20 to 22 ms of wall time per new 50-row screen (P17) |
| A pool of scene threads behind one lock | Yes | As the lock | One thread; the others wait |
| Compose on a producer-owned recomposer, apply under the lock | Not possible with public API | | |
| Warm the cache, then no lock | No guarantee: new node classes and the shared layer objects stay unlocked | Stops nothing else | Not measured; 5 of 5 warm runs passed (P14) |
| Class loader lanes, one Compose per lane | Yes, 4 cold lanes with no lock (P18) | Stops the screens of its lane, 1 in N (P18) | 1.6 to 1.7 times with 2 lanes, 1.2 to 1.3 times with 4, on a loaded machine (P18) |
| Several producer processes | Yes | Stops the screens of its process | 2.1 times with 4 processes, on a loaded machine (P19) |

The design:

- `producer/internal/scene` owns one scene thread for the process, `ssr-compose-scene`, a daemon thread started by the first scene, exposed as a `CoroutineDispatcher`. `LiveScreen` uses it as its dispatcher by default, and gives the scene its dispatcher plus a context element naming the screen as `coroutineContext`. Tests still pass their own dispatchers.
- `ScreenScene` keeps `withSceneLock` around create, render, read and close. On the scene thread it is never contended; it keeps a scene driven from another dispatcher correct.
- Each session records the task its screen runs on the scene thread, through an element in the screen's context. One coroutine per session, off that thread, emits `ProducerEvent.SceneThreadHeld` once when a task passes `ProducerLimits.sceneTaskLimit` (1 second by default). It never interrupts the thread: an interrupt reaches only some blocking calls and could land on the next screen's task.
- The snapshot notifier keeps its own dispatcher, off the scene thread, as now.
- The server developer documentation says a composable never blocks, and shows blocking work in a `LaunchedEffect` with `withContext(Dispatchers.IO)`. Probe P16: such an effect that slept 1.5 seconds let another screen show two changes in 21.8 ms.
- Scale and isolation beyond one core come from running more producer processes behind the server's own load balancer. Sessions share nothing, so the library needs nothing for it.

The principle I gate for this change: it moves only where the producer's own work runs. The producer still composes, measures and arranges every screen in its scene (points 1 and 4 of [the gate](R20-server-rendered-content.md#the-principle-i-gate)), the document and the wire do not change, so the consumer gains no layout decision (point 3), and a screen with no app component takes the same path as any other, so the zero-catalog path stays open (point 2). No option above moves layout to the consumer or limits content to the app's catalog.

## A state written while a composition is open (#414)

Written on 2026-12-16 in design mode for #414. The owner chose to detect a write that lands while a screen composes (option 1 of the issue) and to make that screen compose once more. This section says how, with public API only. It changes the owner's choice in one point, for the owner to confirm: the snapshot id compare is replaced by a process-wide apply observer (close to the issue's option 2), because the id says that something was applied, not which objects, and the only public way to make Compose recompose the right scopes needs the objects. Read in the Compose runtime sources 1.13.0 and 1.13.1 (`androidx.compose.runtime:runtime`, the version Compose Multiplatform 1.13.0 resolves); line numbers are from 1.13.0 and match 1.13.1.

### Why the write is lost

- The `Recomposer`'s apply observer drops a changed object that is a `StateObjectImpl` and was never read by any composition (`Recomposer.kt` 1098, `!it.isReadIn(ReaderKind.Composition)`). The flag is process-wide on the object, set at the moment a composition reads it (`Composition.kt` 1147 to 1183), and never cleared (`StateObjectImpl.kt` 31).
- `SnapshotNotifier` sends apply notifications from `Dispatchers.Default`. When it sends one while a composition is open and before that composition first reads the state, the flag is still clear, the change is dropped, and the composition reads the old value from its snapshot. Nothing is left to wake the screen.
- When the flag is already set, nothing is lost: a change delivered while a composition runs waits in `pendingModifications` and is matched against that composition's reads when it ends (`Composition.kt` 862 to 905, 1014). So the gap is only the first composition read of an object, on a first composition or on a recomposition that reads it for the first time (a new branch, a new lazy item, a popup).
- Layout and draw reads are not affected: they run in the global snapshot and see every applied write, so `SnapshotStateObserver`'s own filter (`SnapshotStateObserver.kt` 649) has no stale window.

### The decision: tell the Recomposer again, after the step

The fix does not try to invalidate scopes itself. It hands the dropped change to Compose a second time, once the composition's read has set the flag, and Compose's own observers do the rest.

1. `StaleReadTracker` (name to taste, `producer/internal/scene`), one per process. It registers one `Snapshot.registerApplyObserver` the first time it is used, and the scene host uses it before it creates its first `FrameRecomposer`. Each open scene step has its own written set. The observer adds every changed object to the set of the step that was open when the notification arrived. When no step is open there is no written set, and the observer adds nothing.
2. A scene step has two kinds in `SkikoSceneHost`: composition steps (`setContent` and `frameRecomposer.performFrame`) and layout steps (`scene.measureAndLayout`, where subcompositions such as `BoxWithConstraints` run). Composition steps run inside `Snapshot.observe(readObserver = tracker::onRead)`. `onRead` returns at once when no step is open; otherwise, if the object read is in the written set, it adds the object to the step's stale reads. `Snapshot.observe` merges its observer into the composition's own snapshot, since `TransparentObserverMutableSnapshot` passes `mergeParentObservers = true` to the nested mutable snapshot the `Recomposer` takes (`Snapshot.kt` 482 to 545, 1915 to 1938). Subcompositions created during `measureAndLayout` run inside `Snapshot.withoutReadObservation`, which sets `mergeParentObservers = false` and hides reads from `onRead`. So a layout step (`trackLayoutStep`) has no read check: it touches every state in `written`, so every state that another thread's notification named, also when the scene thread wrote it too (#422).
3. After the step, still on the scene thread and with no composition open, the host closes the step. When there is something to touch, it takes one `Snapshot.takeMutableSnapshot()` for all the states of the step, calls `state.firstStateRecord.writable(state) {}` for each inside it, applies it and disposes it. `writable` copies the current record into the new snapshot and records the object as modified (`Snapshot.kt` 2454 to 2490, 2594), so one `apply()` tells every apply observer in one notice that those objects changed, with the same values. The flag is now set, so the `Recomposer` keeps the change, and the composition that read the old value is invalidated and composes once more with the new value.
4. If `apply()` fails, another write to one of the objects landed after the snapshot was taken, and nothing in the snapshot is applied (`Snapshot.kt` 856 to 900, 1058 to 1134). Disposing it abandons its records (958 to 963, 1025 to 1052). The tracker then touches each state in a snapshot of its own, so one conflict does not lose the others. If a touch of one state fails, the failure is ignored: the `Recomposer` keeps the other write's own notification because the flag is set.
5. The snapshot id check from the work in progress is no longer needed: an empty stale set says the same thing, per object.
6. The tracker lets go of a step's written set when the step closes. A notification that is still running then holds that set until it returns. A composition that blocks (the [invariant 13](R20-server-rendered-content.md#5-invariants) case) keeps every object written meanwhile until it is released; the bound is the objects written during the longest step, which the watchdog already reports past `sceneTaskLimit`.

### Why it is correct

- One scene thread (ADR 0021) means only one step is open at a time, and the touch in point 3 runs between steps. Its notification is sent inline by `apply()` on the scene thread, with no step open, and a mutable snapshot's apply does not fire the global write observer, so `SnapshotNotifier` does not send it again. A touch can never be caught by a later step and touched again, so there is no loop.
- Order of observers. A read that happens after the `Recomposer` dropped the change but before the tracker saw it would be missed. The tracker's observer is registered before any `Recomposer`'s, and apply observers run in the order they were registered (`Snapshot.kt` 645 appends to a list; 888 to 930 and 2197 iterate it). So the tracker sees each change before the `Recomposer` filters it: a read before that point set the flag in time, and a read after it finds the object in the written set. The second order is inside one read: the nested snapshot's observer calls the composition's observer, which sets the flag, before the tracker's (`mergedReadObserver`, `Snapshot.kt` 2057, called with the composition's observer first from `TransparentObserverMutableSnapshot.takeNestedMutableSnapshot`). This order is how the runtime works, not a documented promise. Step 1 of the worker's plan checks it, and the Compose upgrade check carries it.
- Step boundaries. A change whose notification arrives after the step has closed reaches the `Recomposer` after every read of the step, so the flag is set. A notification that arrived during a step and reaches the written set only after the step has closed is dropped with that set, so it is never counted in the next step. This is safe for the same reason: the tracker's observer runs first, so Compose's observers for that change run after the reads of the step. A change counted in a step that the composition's snapshot already held gives one extra touch, which is harmless.
- Recompositions are covered the same way as a first composition, because `performFrame` and `measureAndLayout` are steps.

### Cost per frame

- No write during the step: two volatile reads and one lookup in an empty set per state read in the step, and the reuse of a transparent snapshot for `Snapshot.observe` (`reusableTransparentSnapshot`).
- Under load the scene thread is nearly always inside a step, so the fast path rarely applies: every applied write in the process is added to the written set (one persistent set insert per changed object, published through a `MutableStateFlow`), and every read in the step pays one lookup in that set.
- A write during a composition step: one set lookup per state read, plus one record copy for each object both written during the step and first read in it, and one mutable snapshot and one apply for all of them. During a layout step (`measureAndLayout`), each state that another thread's notification named while layout is open gets one touch without a read check, also when the scene thread wrote it too; any touched state that no composition reads is dropped by the `Recomposer`'s own `ReaderKind.Composition` filter, so the cost is one record copy per such state, one extra apply notification for the step, and one more run of a layout lambda that reads it. A conflict in that one apply costs one more snapshot, apply and notification per state. For a state the scene thread wrote, the cost is at most one more render, measured on the first composition of a subcomposition that reads a state the same layout step wrote (#422). In a 100-screen run with 500 state writes across 5 rounds and 50 unrelated writes, the earlier version with one snapshot for each touched state measured 5 touches (0.01 touches per frame), 2 extra recompositions, 0 unrelated touches and 0 extra frames. The touched object's readers recompose once more; `FrameNumbering` drops a frame that did not change.
- An object written during a step that already had its flag set and is read in that step is touched too, since the flag cannot be read with public API. Layout reads in `measureAndLayout` are flagged the same way, although they need no fix.
- A touch reaches every apply observer of the process: every scene that reads the object recomposes (or lays out) once more, not only the stale one. For a state shared by many sessions that is one extra pass per reading session, each time a write to it lands in a step that reads it; at the 10,000 sessions of [Waking and fonts](R20-waking-and-fonts.md#waking-and-fonts-for-live-sessions-241-242) it is one extra recomposer loop per reading scene. T129 should measure it; if it shows, the read check can be limited to reads inside composition (the step's `performFrame` and subcompositions) once the worker finds a public way to tell them apart.

### ADR 0028 and invariant 13

- ADR 0028 holds: the touch is an ordinary change of the object, so only the sessions whose scenes read it wake, as for any write; the cost above is extra waking of those readers, not of other sessions. The tracker does not wake or render a session, so it is not the "process-wide apply observer that filters by what each scene read" that [Waking and fonts](R20-waking-and-fonts.md#waking-and-fonts-for-live-sessions-241-242) rejects as a wake rule.
- [Invariant 13](R20-server-rendered-content.md#5-invariants) holds: `SnapshotNotifier` is unchanged and never waits for the scene thread. The tracker's observer adds to a persistent set held in a `MutableStateFlow` and never waits for a step.

### APIs it relies on

All public, non-experimental, the same in 1.13.0 and 1.13.1: `Snapshot.registerApplyObserver`, `Snapshot.observe`, `Snapshot.takeMutableSnapshot`, `MutableSnapshot.apply` with `SnapshotApplyResult`, `StateObject.firstStateRecord` and `StateRecord.writable(state, block)`, the API for writing custom state objects. Runtime behaviour it relies on, unchanged in 1.13.1: the `ReaderKind.Composition` filter, the order of apply observers and the merge of observers into nested snapshots.

### Limits

- A composition that runs outside the bracketed calls is not covered. If the worker finds one (for example lazy prefetch work queued on the scene thread), the bracket moves to the scene thread's task runner, which covers every task.

### Not proven

- That the `ReaderKind` filter is the whole cause: step 1 proves it.
- That `setContent`, `performFrame` and `measureAndLayout` compose on the calling thread, which the thread-local bracket needs. `FrameRecomposer.performFrame` runs its queued dispatch inline (`FrameRecomposer.skiko.kt` 145 to 156); the worker's tests confirm it.
- That 1.13.1 is the latest released runtime: only the Gradle cache was checked, not the registry. In 1.13.1 the filter, the observer append, `DerivedState`'s visibility, `writable` and the observer merge in `Snapshot.observe` read the same; `MutableSnapshot.apply` and `mergedReadObserver` were read in 1.13.0 only.
- The cost at 10,000-session scale: 100 screens were measured above. T129 later measured a [state write that 10,200 sessions show](../measurements.md#10000-sessions-on-one-server-386).

### Rejected

- Bumping a root state or calling `key()` at the root: the wrapper and skippable content skip, and `key()` resets `remember` state.
- `Recomposer.invalidate`, `invalidateGroupsWithKey` or another invalidate-all: internal, and the scene's composition is private.
- Candidate a as given, recording every read and invalidating scopes directly: there is no public way to invalidate another scope. Its read recording is kept, cut to reads of written objects.
- Candidate b as given, calling the apply observers with an old set: there is no public call for it. The no-op `writable` in point 3 is the public way to do it.
- Candidate c, sending notifications only between steps: `SnapshotNotifier` stays off the scene thread so that other coroutines keep getting changes while a composition blocks ([invariant 13](R20-server-rendered-content.md#5-invariants)). Pausing it is the issue's rejected option 3. A `withMutableSnapshot` applied on another thread also notifies inline, so moving the notifier would not close the gap anyway.
- Candidate d, a `CompositionLocal` read at the root of each node composable: it recomposes node composables, not the lambda that read the state (in both tests the content lambda reads it), and it recomposes the whole screen.
- Touching every object written during a step, with no read check: correct, but it repeats almost every write while the scene thread is busy.

### Steps for the worker

1. Prove the cause before building. In a scratch test, read the state in a throwaway composition first; the first failing test must then pass with no fix. Then check that a no-op `writable` in an applied mutable snapshot reaches a `registerApplyObserver` and does not reach a global write observer, and that an observer registered first sees a change before one registered later. If the cause is wrong, stop and report. If only the order of observers fails, use the fallback: record every read of the step in a set and intersect it with the written set when the step closes, which does not depend on either order and costs one set insert per read.
2. Keep the two failing tests from the work in progress; drop `snapshotRefresh` and the snapshot id check from `SkikoSceneHost`.
3. Write the tracker's unit tests: an object written during a step and read after it is touched once; one read before the write, or written outside a step, is not touched; a touch never lands in the written set of the next step.
4. Build `StaleReadTracker` and register it before the first `FrameRecomposer`.
5. Bracket `setContent`, and `performFrame` with `measureAndLayout`, in `SkikoSceneHost`, and touch the stale reads after each step and before `settleStateWrittenWhileLayingOut`.
6. Look for a composition outside those calls (prefetch); if one exists, move the bracket to the scene thread's task runner.
7. Add a test for a lazy item that first reads a state while being measured, then run `SceneThreadTest`, `LiveScreenWakeTest` and the producer suite.
