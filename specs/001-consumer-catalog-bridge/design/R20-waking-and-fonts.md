# Waking and fonts for live sessions (#241, #242)

Details of [R20, waking and fonts](../research.md#waking-and-fonts-for-live-sessions-241-242).

The owner's go on 2026-11-27: design #241 and #242 together and evaluate one font resolver for all sessions. Decisions accepted by the owner on 2026-11-27: [ADR 0028](../../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md) for the wake rule and [ADR 0029](../../../docs/adr/0029-one-font-resolver-keyed-by-file-fingerprint.md) for fonts. Probes P39 to P46 ran in a scratch copy of `feat/227/memory-scale-test` (7ac55b61), which holds #227 C1's layout-only scene and #246's scale test. Every number below is from this Mac (M3 Pro) unless it says laptop. Slices S1 to S3 of "8. Slices", the wake rule, and S5, the font resolvers, are built; S4 and S6 are not, so what follows about the `AnnotatedString` node is still design.

Later that day the S5 worker found that one resolver for all sessions lets a session measure with a font another one loaded, on Linux (P48), and the owner replaced ADR 0029 with [ADR 0030](../../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md): one resolver per font bundle version. The figures below for "one font resolver" shared one among all sessions.

On 2026-12-22, [ADR 0043](../../../docs/adr/0043-each-screen-scene-has-its-own-font-resolver.md) replaced the sharing rule: each screen scene has the resolver Compose creates. What this page says about shared resolvers, resolvers per version and loading their fonts up front no longer applies.

## Why one change renders every session (#241)

Three steps, each read in the Compose 1.12.2 sources and confirmed by P39's counts, as `LiveScreen` was before slice S1:

1. Each `FrameRecomposer` registers its own trampoline dispatcher with `GlobalSnapshotManager`, which keys registrations by dispatcher, so every open scene has its own global write observer and apply pump. Any global write dispatches one pump task to every scene, and `WakingDispatcher` woke each session's loop for it, queued behind the pump task.
2. The first pump that runs applies the change on the scene thread. Every scene's `Recomposer` hears it: its apply observer (`Recomposer.kt` lines 1053 to 1069) keeps any changed state that any composition of the process has read, since `isReadIn(ReaderKind.Composition)` is a flag on the state, not per recomposer. Each recomposer counts it as pending work and queues its loop on its scene's frame queue, behind every wake already queued.
3. Each woken loop checked `hasPendingWork()` before its recomposer's loop ran. The recomposer's pending changes and its queued loop made it true, so the session rendered and read every text again. Then the recomposer's loop found no composition of its scene affected (`recordComposerModifications`, line 618) and asked for no frame.

P39, 20 sessions each showing its own state and a 21st that changes a state only it reads: 20 of 20 rendered one frame each. The terms true at those checks were the recomposer's pending work (21) and the frame queue (22); a frame request 0 times, layout 0. Opening 20 sessions cost 10.0 frames per session, N/2, because each new session's first composition is such a change for every session already open.

The 2026-11-21 measurement in "Constraints and non-functional requirements" ("one or two dispatches per idle scene, no render") wrote a state no composition read, so step 2 never happened and no session rendered (P39: 0 of 20). A `withMutableSnapshot` from a test body shows no fan-out either (P39: 0 of 20): it applies on the test thread, so each recomposer's loop is queued before the wakes and drains first. A test of #241 must use a plain write or an effect's write.

The reader then lays out every text again on each read: it needs only each text's `layoutInput`, and the only way to it, `GetTextLayoutResult`, builds a new `MultiParagraph` for a `String` text (`ParagraphLayoutCache.slowCreateTextLayoutResultOrNull`). P42: a read of the 50-row screen takes 1.22 ms and makes 100 `Paragraph`, 100 `ParagraphBuilder`, 300 `Paint` and 100 `Font` native objects, freed only when the JVM collects. With foundation's `AnnotatedString` node, whose action copies the layout it already has, a read takes 0.20 ms and makes none.

## Why a screen misses a change it reads while placing (#242)

The scene passes `frameRecomposer::runOnComposeThread` as each window's snapshot observer executor (`CanvasLayersComposeScene.skiko.kt` line 123), which runs inline on the scene thread. A state read only while placing or in a layer is watched by that window's observer, not by the recomposer. When another screen's effect writes it in `Snapshot.withMutableSnapshot`, the write is in a child snapshot, so no global write observer fires; the apply runs inline on the scene thread, and the window asks its scene for a layout through `invokeInvalidationCallbacks`. Before slice S1 the host ignored that callback (`invalidateLayout` was not set, and `invalidateDraw` only set the redraw flag), so nothing woke the screen. A plain write reached it only through #241's fan-out. P39: 0 of 5 for a placement read and 0 of 5 for a layer read.

Two more misses of the same kind (P40), each 0 of 3 when another screen's effect writes in a mutable snapshot:

- A state read only in `Modifier.semantics { }`, such as the content description the reader sends. Its change reaches the scene host only through `SemanticsOwnerListener.onSemanticsChange` (`RootNodeOwner.skiko.kt` line 674), which the host ignored before slice S2, and it sets none of Compose's pending terms. A plain write showed it 2 of 3 times, only by the fan-out's timing. The reader's observer (S3) sees such a state too, but not on every read: inspecting a `Modifier.semantics` element runs its block (`SemanticsModifier.kt` lines 118 to 141), and the element keeps what it got (`ModifierNodeElement.kt`, `inspectorValues`). So only the first read to inspect an element watches the state, and the next read drops it. S2's signal is what covers the changes after that, and every change to a state that a custom `SemanticsModifierNode` reads, since inspection does not run its `applySemantics` (P50).
- A text color read through a `ColorProducer`. Only drawing and the reader read it, nothing draws, and before slice S3 nothing watched the reader. 0 of 3 for a plain write too, under the dispatch wake and under a rule of scene callbacks alone.

## 1. Boundaries

- `SkikoSceneHost`, the compat seam: turns Compose's callbacks into one signal, `onInvalidated`, and owns the flags behind `hasPendingWork()`. It knows nothing of sessions, channels or the reader.
- `ScreenScene`: passes `onInvalidated` through and provides the session's font resolver around the screen.
- `LiveScreen`: owns the wake rule, the session's conflated wake channel and one `WatchedReads`, which keeps a `SnapshotStateObserver` around the reader. It knows no Compose internals. `WakingDispatcher` is gone.
- The reader: unchanged.
- `ScaledBasicText` for a `String`: lays out through foundation's `AnnotatedString` node, as foundation does itself whenever `onTextLayout` is set (`BasicText.kt` line 134).
- Fonts (`producer/internal/font`): the `FontFamily.Resolver`s, one per font bundle version and one shared by the sessions with no font bundle, each loading all its fonts when it is created ([ADR 0030](../../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md#decision)), and the rule that a font made from bytes takes its file's fingerprint as its identity.

## 2. Interfaces and contracts

- `openSceneHost(setup, coroutineContext, onInvalidated: () -> Unit)`. `onInvalidated` is called on any thread, while the host opens and during any call to it, so it must not block. It is called after the state `hasPendingWork()` reports is set, and not for a write the scene never read. It can be called before `openSceneHost` returns: `onSemanticsChange` fires while `CanvasLayersComposeScene` is built, as its root node attaches (P50; the `openSceneHost` KDoc).
- `SceneHost.hasPendingWork()` is also true after a semantics change since the last frame.
- Nothing public changes: no API, message or file format. The contract stays version 1.

## 3. Data flow: the wake rule

A session renders and reads only when one of these says its own screen changed:

1. its `FrameRecomposer`'s `invalidate`: a composition of this scene was invalidated, or one of its effects awaits a frame;
2. its scene's `invalidateLayout` or `invalidateDraw`: a measure, placement or layer read of this scene changed, or a window was added;
3. its semantics listener's `onSemanticsChange`, which also sets a `semanticsChangedSinceFrame` flag that the frame clears;
4. a change to a state its last read read, from the session's `WatchedReads`, which sets `haveChanged`.

Each signal sets its state first, then sends on the session's conflated channel. The loop renders, reads inside `WatchedReads`, sends the document if it differs, and waits. The wait first drops the signal left in the channel (`dropLeftoverSignal`). Then, if `haveChanged || hasPendingWork()`, it waits the frame pause; then it receives until that is true, checking first, so work that is still there after the pause renders with no new signal. A wake is never lost. A signal sets its state before it is sent, so when one is dropped, either that state is still set and the checks after the drop see it, or the frame, which clears the redraw and semantics flags before the read, has already handled it. Nothing is dropped between a check and a receive, and a send between them stays in the channel. A signal during a render is normal (the scene's draw flag never clears, so `invalidateDraw` fires at the end of every measure pass), and the drop saves the check it would cost. No test pins the drop, since without it no render changes: every producer test still passes (P50). An effect that throws closes the channel, and the flow fails with its error.

Compose's per-scene write observer and recomposer loop still run for every global write, as tasks on the scene thread, but they no longer wake or render a session.

## 4. Constraints and numbers

| | dispatch wake | wake rule | plus `AnnotatedString` node | plus one font resolver |
|---|---|---|---|---|
| Unrelated sessions that render on one change (P39, P43) | 20 of 20; 301 frames with 300 open | 0 | 0 | 0 |
| Frames per session to open N sessions | N/2 (149.6 at 300) | 2.0 | 2.0 | 2.0 |
| Opening 300 sessions | 40.1 s | 5.8 s | 5.4 s | 5.4 s |
| Scene thread CPU per unrelated change, 100 full sessions (P41) | 105 ms | 9.5 ms; 4.7 ms with every source on | | |
| A read of the 50-row screen (P42) | 1.22 ms, 100 new paragraphs | same | 0.20 ms, none | same |
| Memory per live session, 300 sessions (P43) | 12,682 KB | 7,047 KB | 4,261 KB | 3,543 KB |
| Memory per live session on the laptop (P47) | 21,397 KB at 300 | 4,069, 3,869 and 3,716 KB at 300, 1,000 and 2,000 | 3,486 KB at 3,000 | 2,778 KB at 3,000 |

Scene thread CPU per unrelated change with small sessions (P41): 15.2 ms with the dispatch wake and 3.5 to 11.3 ms with the rule at 500, 9.8 to 9.9 ms at 2,000. Most of what is left is the changed session's own frame; the per-scene tasks did not grow it measurably up to 2,000, and it moved by about a factor of two between runs. Only the last column of the memory row repeated: 3,543 KB, and 3,576 KB in a second set of runs with every source on. The middle columns moved by 1 to 1.7 MB between the two sets (5,385 and 5,279 KB in the second, P43), so how the saving splits between the wake rule and the `AnnotatedString` node is not settled; the laptop package measures each step.

On the laptop the candidate measured 2,778 KB per live session at 3,000 sessions (heap 1,105, native 1,673; P47), 89 KB under the budget of 2,867 KB, and inside the 2,700 to 2,900 KB estimated from the Mac. Collecting while opening gave 2,737 KB, three more cycles of opening and closing 2,783 KB with no growth after the trim, and jemalloc 2,839 KB, so the default allocator is kept. The owner decided on 2026-11-27 that the budget counts memory in use after a collection, not headroom for the collector, so the candidate meets it; [T129](../tasks.md) measures total memory at 10,000 sessions on the laptop, and the budget question comes back only if it runs out of room there. On the laptop most of the saving is the wake rule (21,397 to 4,069 KB at 300) and the font resolver (3,486 to 2,778 KB at 3,000, 708 KB; 736 KB for bare scenes, 3,315 to 2,579). The `AnnotatedString` node's share is not known: its step ran at 3,000 sessions, the rule alone ran only up to 2,000, and the rule alone still fell as sessions grew (4,069 KB at 300, 3,716 KB at 2,000). Telling it apart needs both measured at the same session count.

Those runs shared one resolver among all sessions and loaded no font up front. Sessions with no font bundle still share one, so 2,778 KB stays the estimate for them; whatever loading a Roboto face that no screen shows adds, once for that resolver, is not in it. With font bundles, each version with a resolver adds, once for the version and not per session, that resolver's Skia font collection, every face of the version and its own copy of the four Roboto faces. That cost is not measured, so no figure here covers sessions with a font bundle.

## 5. Invariants, and the tests that hold them

1. A change that no composition, layout, semantics or read of a session depends on renders that session zero times. `LiveScreenWakeTest`, two screens on one test dispatcher: a plain write, and one screen's effect writing its own state. Red before the rule (1 frame), green with it (0), P44.
2. A change read only while placing, in a layer, in semantics, or by the reader (a `ColorProducer`), written by another screen's effect in `withMutableSnapshot`, reaches the screen with no other event. `LiveScreenWakeTest`: one test each for placing and for a layer, and two each for semantics and for a `ColorProducer`, the second with a plain write by the screen's own effect. The semantics tests read through a custom `SemanticsModifierNode`, which the reader's inspection does not run, so they fail without S2's signal. Before the rule the placement test showed no new frame; with it, x = 50 (P44).
3. The host's signal, in `SceneHostConformanceTest`: `onInvalidated` is called, with the work already pending, after a write read in composition, in measure, only while placing, only in a layer, only in semantics, and after one that adds a popup; and a host is not told of a plain write that only another host reads.
4. A read lays out nothing: no `Paragraph` is made while the reader reads (the existing `skiaClassesAllocatedBy` helper).
5. Two font files with the same family, weight and style measure with their own bytes through one resolver (P46: 1,075 and 1,093 px), and a popup's text uses the resolver of its screen.
6. Every existing producer test passes with its assertions unchanged; `WakingDispatcherTest` went with `WakingDispatcher`. The prototype passed 189 of 189 (P45).
7. An idle screen renders nothing for a second after it settles, so a read that marks itself changed cannot loop at 16 ms. `LiveScreenWakeTest` has two such tests: a sent screen with a scrolling column and a `ColorProducer` text, and a screen with a scrolling column, a lazy list and a popup, which is not sendable (`SeveralWindows`), so the reader reads none of its nodes. Taking the observer out does not make either fail; reads that mark themselves changed make both fail (P50).
8. A text's width does not depend on which screens ran before it, as long as server code builds no font of its own. T128 tests it on Linux, with a character that the text's own font and the system's fonts lack. Across versions: the text measures the same before and after a session of another version has loaded a font that has the character, and the test is seen failing with one resolver for both. Inside a version: the text measures the same whether or not another screen showed the version's font that has it, and that test is seen failing without the load up front. Where two fonts of the version have it, the pick is the same on each run, in more than one process. macOS cannot hold any of these, since its `.LastResort` font answers every code point and they would pass with no isolation (P48). None has run.

Tests run under `runTest` must settle with `testScheduler.advanceTimeBy` and `runCurrent`, not `advanceUntilIdle()`: work started from `backgroundScope` keeps a delayed frame that `advanceUntilIdle()` does not run, and it lands after the write (P44).

## 6. Risks and edge cases

- A test may give `LiveScreen` its own dispatcher. One that resumes the screen inside the call that wakes it, such as `Dispatchers.Unconfined`, is safe only when every state write is applied on that same thread: `WatchedReads` wakes the screen under its observer's lock, and with writes applied on two threads that lock can deadlock against the scene lock (the `LiveScreen` KDoc). The default is the producer's scene thread.

- Read in the sources, not run: that a popup's text uses the resolver `ScreenScene` provides (Compose provides its own with `providesDefault`, `CompositionLocals.kt` line 266); that `FontFamily.Resolver.resolve` registers a font made from bytes as a fallback with no text laid out, loading only the face that matches the weight and style asked for (`FontListFontFamilyTypefaceAdapter.resolve`, `SkiaFontLoader.loadBlocking`, then `FontCache.load` and `registerTypeface` in `PlatformFont.skiko.kt`); that two resolvers do not share fonts through Compose's two process-wide typeface caches, whose keys hold the resolver's own font cache; and that opening costs N/2 frames per session because each new first composition is a change for every open session (the count is measured, that reason is inferred).

- 10,000 sessions. Each global write still queues one task per open scene for Compose's write observer and, for a state some composition read, one recomposer loop per scene, and each session's reader observer checks the change. Flat to 2,000 sessions on the Mac (P41); the laptop package measures up to 3,000 and T129 measures 10,000. If it grows, the fallback is one `FrameRecomposer` for many scenes (ADR 0028, option 3).
- Memory headroom for the collector is outside the 2.8 MB budget, by the owner's decision of 2026-11-27; [T129](../tasks.md) measures total memory at 10,000 sessions, and the budget question comes back only if the laptop runs out of room there.
- Font fallback on Linux: Compose makes every font it loads from bytes a last-resort fallback of its resolver, so with one resolver a session measured with another session's font (P48). One resolver per version keeps versions apart, and loading its fonts up front fixes each fallback set (invariant 8, T128). What this leaves open, the pick between two fonts of a version, equality with the device, fonts that server code builds itself and faces loaded that no screen uses, is in [ADR 0030's consequences](../../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md#consequences).
- Loading a version up front is one task on the scene thread, so it holds every screen. A bundle's size has no cap beyond 16 MiB per font file and 1 MiB for `fonts.json` by default, so a bundle may hold many large files, such as one family with large character sets in every weight. T128 measures the load's time and memory with such a bundle; nothing has been measured.
- The `AnnotatedString` node keeps about 88 KB more heap per session (P43) and is a different node: the contract tests and the 360-row replay must pass. The owner decided on 2026-11-27 that plain `String` server text is laid out through it (S4), and that server text with several styles is supported as a feature of its own, [#250](https://github.com/dev-tonholo/ssr-compose/issues/250). L2b-3 replaces the text measure policy anyway, and the reader's source of `layoutInput` is revisited then.
- Composition never blocks, as before (ADR 0021); nothing here changes the scene thread.

## 7. Rejected alternatives

See ADR 0028 and ADR 0030. Also rejected: waking on `onLayoutChange`, which fires inside every measure pass and adds nothing `invalidateLayout` does not say; and a process-wide apply observer that filters by what each scene read, which repeats what Compose's own observers and callbacks already do.

## 8. Slices

All need #227 C1 merged, since they change `SkikoSceneHost`. Each is tests first, compile and detekt per commit.

1. S1, the wake rule (medium): `onInvalidated` through `SceneHost` from `FrameRecomposer`, `invalidateLayout` and `invalidateDraw`; `LiveScreen` wakes on it, checks again after the frame pause, and drops `WakingDispatcher`. Tests: invariant 1 (both), invariant 2 for placement and layer, invariant 3 for those sources. Closes #241, and #242 for placement and layers.
2. S2, semantics (small): `onSemanticsChange` signals and sets its flag. Test: invariant 2 for semantics, plain and mutable snapshot; invariant 3's semantics case.
3. S3, the reader's reads (small): the session's `SnapshotStateObserver`. Tests: invariant 2 for a `ColorProducer`, and invariant 7.
4. S4, reads lay out nothing (small): `ScaledBasicText` for a `String` through the `AnnotatedString` node. Test: invariant 4; the existing text tests and contract tests unchanged.
5. S5, fonts (medium): fingerprint identities, Roboto's computed at load, and only the resolver for sessions with no font bundle, which today is every session. When it is created it resolves the four Roboto faces, in the order `RobotoFace` lists them, on the scene thread and before any screen uses it; `ScreenScene` provides it. Tests: invariant 5, and one for the load up front. No width of the four Roboto faces is known to show it, so the test counts native objects with `skiaClassesAllocatedBy`: once the resolver exists, the first screen with a text in each face makes no `Typeface`, and it makes one when a face was not loaded (P49). One resolver per version, invariant 8 and the `FontVersionChanged` test, which also checks that a Roboto text lays out again with the new version's resolver, go to T128.
6. S6, measuring (small): #246's scale test asserts that another session's change renders 0 frames, and the laptop package runs on the merged code; report against 2.8 MB.

S2 and S3 follow S1; S4 and S5 are independent of each other.

## 9. Validation checklist

1. No dispatcher wakes a session: `WakingDispatcher` is gone and `LiveScreen` sends on its channel only from `onInvalidated` and the reader observer.
2. `onInvalidated` is called from exactly the three scene callbacks and the semantics listener, each after its state is set. The reader observer, in the `WatchedReads` that `LiveScreen` owns, sets `haveChanged` before it calls back to send, and is checked on its own.
3. `hasPendingWork()` includes the semantics flag, cleared by the frame with the redraw flag.
4. The loop checks again after the frame pause.
5. The invariant 1 tests and the invariant 2 placement and layer tests exist and fail with S1's wiring removed. The invariant 2 semantics tests fail with S2's wiring removed. The invariant 2 `ColorProducer` tests fail with S3's reader observer removed.
6. `SceneHostConformanceTest` holds invariant 3.
7. A read makes no `Paragraph`, and an idle screen renders nothing (invariant 7).
8. Every font made from bytes has a `sha256:` identity, only `ScreenScene` provides a resolver, and S5's resolver has resolved the four Roboto faces before any screen uses it.
9. The laptop numbers are reported against 2,867 KB as memory in use after a collection; total memory at 10,000 sessions is [T129](../tasks.md)'s.

## Measuring on the laptop

The package `ssrcompose-241-wake.tar.gz` (in `.crew/reports-layoutlib/241/`, SHA-256 `2bd8e12a403045be8f9b0553783f4885ceeac7206ea9c8a35b429a5a972cde51`, run with `bash ssrcompose-241-wake/run-memory.sh` after `tar -xzf`) is the C1 package's jars with the two producer jars rebuilt from the scratch prototype; switches turn each part on, and with none set it behaves as 7ac55b61. Steps, one change each: today's rule at 300 (a check against C1's 21,278 KB); the rule at 300, 1,000 and 2,000; plus the `AnnotatedString` node at 3,000; plus one font resolver at 3,000; that with collecting, with three open and close cycles, and with jemalloc; and the bare scene with and without one resolver at 3,000. A run on this Mac at one hundredth of the counts, x86_64 under emulation, ran every step to exit 0, and the laptop ran it on 2026-11-27, 11 of 11 steps exit 0 (P47). After S6, #246's scale test measures the merged code the same way.
